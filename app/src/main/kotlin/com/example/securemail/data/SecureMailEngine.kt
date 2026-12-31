package com.example.securemail.data

import com.example.securemail.core.Contact
import com.example.securemail.core.Crypto
import com.example.securemail.core.IdentityBundle
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.MailPayload
import com.example.securemail.core.MessageEnvelope
import com.example.securemail.core.OpenedEnvelope
import com.example.securemail.core.Receipt
import com.example.securemail.core.SecureMailException
import com.example.securemail.core.SecureMailProtocol
import com.example.securemail.core.TrustLevel
import com.example.securemail.core.normalizeDisplayName
import com.example.securemail.core.normalizeEmail
import java.util.UUID

data class SendOutcome(val state: VaultState, val sentId: String)

data class ImportOutcome(val state: VaultState, val messageId: String, val duplicate: Boolean)

/**
 * Pure state machine for SecureMail. Every operation returns a new [VaultState]; the caller
 * persists the returned state atomically through the encrypted vault.
 *
 * The local mailbox acts as a small, untrusted relay: it only ever routes signed ciphertext
 * envelopes and signed receipts. All security decisions are made by [SecureMailProtocol].
 */
class SecureMailEngine(private val clock: () -> Long = { System.currentTimeMillis() }) {

  fun setActive(state: VaultState, profileId: String): VaultState {
    if (state.profiles.none { it.id == profileId }) throw SecureMailException("身份不存在")
    return state.copy(activeProfileId = profileId)
  }

  /**
   * Generates a fresh Ed25519 + X25519 identity. Other local identities become pinned
   * contacts of the new identity (and vice versa), because they share the same vault owner.
   */
  fun createProfile(
    state: VaultState,
    displayName: String,
    email: String,
    now: Long = clock(),
    id: String = UUID.randomUUID().toString(),
  ): VaultState {
    val name = normalizeDisplayName(displayName)
    val address = normalizeEmail(email)
    if (state.profiles.any { it.email == address }) {
      throw SecureMailException("该邮箱已有本机身份")
    }
    if (state.contacts.any { it.email == address }) {
      throw SecureMailException("该邮箱已被登记为联系人，无法创建同名身份")
    }
    val profile = LocalProfile.create(name, address, now, id)
    val newBundle = profile.toBundle()
    val addedContacts = mutableListOf<Contact>()
    state.profiles.forEach { existing ->
      addedContacts += Contact.fromBundle(existing.email, newBundle, TrustLevel.LOCAL, now)
      addedContacts += Contact.fromBundle(profile.email, existing.toBundle(), TrustLevel.LOCAL, now)
    }
    return state.copy(
      profiles = state.profiles + profile,
      contacts = state.contacts + addedContacts,
      activeProfileId = profile.id,
    )
  }

  /** Adds a contact from a self-signed invite code. Existing pinned keys are never overwritten. */
  fun addContact(state: VaultState, ownerEmail: String, inviteCode: String, now: Long = clock()): VaultState {
    val owner = requireProfile(state, ownerEmail)
    val bundle = IdentityBundle.decode(inviteCode)
    if (bundle.email == owner.email) throw SecureMailException("不能把自己添加为联系人")
    val existing = state.contactFor(owner.email, bundle.email)
    if (existing != null) {
      if (existing.hasSameKeysAs(bundle)) throw SecureMailException("该联系人已在列表中")
      throw SecureMailException("联系人公钥发生变化，已拒绝覆盖。请通过可信渠道重新核对新指纹")
    }
    val localMatch = state.profiles.firstOrNull { it.email == bundle.email }
    val trust = if (localMatch != null) {
      val localBundle = localMatch.toBundle()
      val sameKeys = Crypto.constantTimeEquals(localBundle.signingKey, bundle.signingKey) &&
        Crypto.constantTimeEquals(localBundle.encryptionKey, bundle.encryptionKey)
      if (!sameKeys) throw SecureMailException("该邮箱对应的本机身份公钥不一致，无法添加")
      TrustLevel.LOCAL
    } else {
      TrustLevel.TOFU
    }
    val contact = Contact.fromBundle(owner.email, bundle, trust, now)
    return state.copy(contacts = state.contacts + contact)
  }

  /** Trust on first use is upgraded only by this explicit, user-driven action. */
  fun verifyContact(state: VaultState, ownerEmail: String, contactEmail: String): VaultState {
    val owner = requireProfile(state, ownerEmail)
    val contact = state.contactFor(owner.email, contactEmail) ?: throw SecureMailException("联系人不存在")
    if (contact.trust == TrustLevel.VERIFIED) return state
    return state.copy(
      contacts = state.contacts.map {
        if (it.ownerEmail == owner.email && it.email == contact.email) it.copy(trust = TrustLevel.VERIFIED) else it
      },
    )
  }

  /**
   * Encrypts and signs a message. If the recipient is one of the local identities, the
   * untrusted local relay delivers it and the recipient immediately returns a signed receipt.
   */
  fun send(
    state: VaultState,
    senderEmail: String,
    recipientEmail: String,
    subject: String,
    body: String,
    now: Long = clock(),
    messageId: String = UUID.randomUUID().toString(),
  ): SendOutcome {
    val sender = requireProfile(state, senderEmail)
    val recipientAddress = normalizeEmail(recipientEmail)
    val contact = state.contactFor(sender.email, recipientAddress)
      ?: throw SecureMailException("请先添加收件人为可信联系人")
    val recipientBundle = contact.toBundle()
    if (!recipientBundle.verify()) throw SecureMailException("收件人公钥包校验失败")
    val payload = MailPayload.create(subject, body)
    val envelope = SecureMailProtocol.seal(
      sender = sender,
      recipientBundle = recipientBundle,
      subject = payload.subject,
      body = payload.body,
      sentAt = now,
      id = messageId,
    )
    val sentMail = SentMail(
      ownerEmail = sender.email,
      envelope = envelope,
      recipientBundle = recipientBundle,
      subject = payload.subject,
      body = payload.body,
      sentAt = now,
      receipt = null,
    )
    var next = state.copy(sent = state.sent + sentMail)
    val localRecipient = state.profiles.firstOrNull { it.email == recipientAddress }
    if (localRecipient != null) {
      val localBundle = localRecipient.toBundle()
      val sameKeys = Crypto.constantTimeEquals(localBundle.signingKey, recipientBundle.signingKey) &&
        Crypto.constantTimeEquals(localBundle.encryptionKey, recipientBundle.encryptionKey)
      if (!sameKeys) throw SecureMailException("收件人本机身份与已固定的联系人密钥不一致，已取消投递")
      next = deliver(next, envelope, localRecipient, now, isRead = false)
    }
    return SendOutcome(next, envelope.id)
  }

  /**
   * Imports an envelope received through an arbitrary untrusted channel (clipboard, file,
   * chat, ...). The active recipient verifies, decrypts, stores it and signs a receipt.
   */
  fun importEnvelope(
    state: VaultState,
    recipientEmail: String,
    envelopeCode: String,
    now: Long = clock(),
  ): ImportOutcome {
    val recipient = requireProfile(state, recipientEmail)
    val envelope = MessageEnvelope.decode(envelopeCode)
    if (envelope.to != recipient.email) throw SecureMailException("该加密信封的收件人不是当前身份")
    val pinned = state.contactFor(recipient.email, envelope.from)?.toBundle()
    val opened = SecureMailProtocol.open(envelope, recipient, pinned)
    val duplicate = state.inbox.any { it.ownerEmail == recipient.email && it.id == envelope.id }
    val next = acceptOpened(state, envelope, recipient, opened, now, isRead = false)
    return ImportOutcome(next, envelope.id, duplicate)
  }

  /**
   * Imports a receipt (received out of band) into a sent message. Only receipts that verify
   * against the exact envelope and the pinned recipient keys are accepted.
   */
  fun importReceipt(state: VaultState, senderEmail: String, sentId: String, receiptCode: String): VaultState {
    val owner = requireProfile(state, senderEmail)
    val sent = state.sent.firstOrNull { it.ownerEmail == owner.email && it.id == sentId }
      ?: throw SecureMailException("找不到对应的已发送邮件")
    val receipt = Receipt.decode(receiptCode)
    if (!SecureMailProtocol.verifyReceipt(receipt, sent.envelope, sent.recipientBundle, owner.email)) {
      throw SecureMailException("回执签名校验失败：它不是收件人对这封邮件的有效签收凭证")
    }
    val existing = sent.receipt
    if (existing != null) {
      if (existing.encode() == receipt.encode()) return state
      throw SecureMailException("这封邮件已有另一份有效回执，已保留原回执")
    }
    return state.copy(
      sent = state.sent.map { if (it === sent) it.copy(receipt = receipt) else it },
    )
  }

  /**
   * Imports a receipt fetched from the internet relay. The receipt itself names the sent
   * message it belongs to; the same signature and envelope-digest checks as manual import
   * still apply before anything is persisted.
   */
  fun importReceipt(state: VaultState, senderEmail: String, receiptCode: String): VaultState {
    val owner = requireProfile(state, senderEmail)
    val receipt = Receipt.decode(receiptCode)
    if (receipt.senderEmail != owner.email) {
      throw SecureMailException("回执不是发给当前身份的")
    }
    val sent = state.sent.firstOrNull { it.ownerEmail == owner.email && it.id == receipt.messageId }
      ?: throw SecureMailException("找不到对应的已发送邮件")
    return importReceipt(state, owner.email, sent.id, receiptCode)
  }

  fun markRead(state: VaultState, ownerEmail: String, messageId: String): VaultState {
    val owner = requireProfile(state, ownerEmail)
    var changed = false
    val nextInbox = state.inbox.map { mail ->
      if (mail.ownerEmail == owner.email && mail.id == messageId && !mail.isRead) {
        changed = true
        mail.copy(isRead = true)
      } else {
        mail
      }
    }
    return if (changed) state.copy(inbox = nextInbox) else state
  }

  /**
   * Loads two local demo identities and a short, cryptographically real conversation.
   * Running this again is idempotent once the demo identities exist.
   */
  fun loadDemo(state: VaultState, now: Long = clock()): VaultState {
    val existingLin = state.profileByEmail(DEMO_LIN_EMAIL)
    val existingZhou = state.profileByEmail(DEMO_ZHOU_EMAIL)
    if (existingLin != null || existingZhou != null) {
      if (existingLin == null || existingZhou == null) {
        throw SecureMailException("演示身份不完整，无法载入")
      }
      var next = state
      val hasDemoMail = next.inbox.any { it.ownerEmail == existingLin.email || it.ownerEmail == existingZhou.email } ||
        next.sent.any { it.ownerEmail == existingLin.email || it.ownerEmail == existingZhou.email }
      if (!hasDemoMail) {
        next = seedDemoMessages(next, existingLin.email, existingZhou.email, now)
      }
      return next.copy(activeProfileId = existingLin.id)
    }
    if (state.contacts.any { it.email == DEMO_LIN_EMAIL || it.email == DEMO_ZHOU_EMAIL }) {
      throw SecureMailException("演示身份邮箱已作为联系人存在，无法载入")
    }
    var next = createProfile(state, "林夏", DEMO_LIN_EMAIL, now - 7 * DAY)
    next = createProfile(next, "周远", DEMO_ZHOU_EMAIL, now - 6 * DAY)
    next = seedDemoMessages(next, DEMO_LIN_EMAIL, DEMO_ZHOU_EMAIL, now)
    return next.copy(activeProfileId = next.profileByEmail(DEMO_LIN_EMAIL)!!.id)
  }

  private fun seedDemoMessages(state: VaultState, linEmail: String, zhouEmail: String, now: Long): VaultState {
    var next = state

    val first = send(
      next,
      zhouEmail,
      linEmail,
      "季度安全评审结论",
      "林夏：\n\n新版加密模块的评审已通过。请确认发布清单中的三项内容，特别是回执验签流程。\n\n周远",
      now = now - 3 * HOUR,
    )
    next = markRead(first.state, linEmail, first.sentId)

    val second = send(
      next,
      linEmail,
      zhouEmail,
      "发布清单已确认",
      "周远：\n\n清单已核对：加密套件、密钥指纹与回执验签均无误。可以按计划进入发布。\n\n林夏",
      now = now - 2 * HOUR - 30 * MINUTE,
    )
    next = second.state

    val third = send(
      next,
      zhouEmail,
      linEmail,
      "下周联调安排",
      "林夏：\n\n下周二上午做端到端联调，请带上测试设备。\n\n周远",
      now = now - HOUR,
    )
    next = third.state

    val fourth = send(
      next,
      linEmail,
      zhouEmail,
      "回执验签补充说明",
      "周远：\n\n外部信封的回执需由收件人复制后传回，本机投递则会自动回签。\n\n林夏",
      now = now - 30 * MINUTE,
    )
    next = fourth.state
    return next
  }

  private fun deliver(
    state: VaultState,
    envelope: MessageEnvelope,
    recipient: LocalProfile,
    now: Long,
    isRead: Boolean,
  ): VaultState {
    val pinned = state.contactFor(recipient.email, envelope.from)?.toBundle()
    val opened = SecureMailProtocol.open(envelope, recipient, pinned)
    return acceptOpened(state, envelope, recipient, opened, now, isRead)
  }

  /**
   * Called only after the envelope has been authenticated and decrypted. Pins an unknown
   * sender on first use, rejects replay collisions, signs the receipt and attaches it to a
   * local sender's copy when one exists.
   */
  private fun acceptOpened(
    state: VaultState,
    envelope: MessageEnvelope,
    recipient: LocalProfile,
    opened: OpenedEnvelope,
    now: Long,
    isRead: Boolean,
  ): VaultState {
    if (!opened.senderBundle.verify()) throw SecureMailException("发件人身份公钥包签名无效")
    val pinned = state.contactFor(recipient.email, envelope.from)
    var next = state
    if (pinned == null) {
      val localSender = state.profiles.firstOrNull { it.email == envelope.from }
      val localBundle = localSender?.toBundle()
      val isLocal = localBundle != null &&
        Crypto.constantTimeEquals(localBundle.signingKey, opened.senderBundle.signingKey) &&
        Crypto.constantTimeEquals(localBundle.encryptionKey, opened.senderBundle.encryptionKey)
      val trust = if (isLocal) TrustLevel.LOCAL else TrustLevel.TOFU
      next = state.copy(
        contacts = state.contacts + Contact.fromBundle(recipient.email, opened.senderBundle, trust, now),
      )
    } else if (!pinned.hasSameKeysAs(opened.senderBundle)) {
      throw SecureMailException("发件人公钥与已固定的联系人密钥不一致，邮件可能被伪造")
    }

    val existing = next.inbox.firstOrNull { it.ownerEmail == recipient.email && it.id == envelope.id }
    if (existing != null) {
      if (existing.envelope.encode() != envelope.encode()) {
        throw SecureMailException("邮件标识冲突，已拒绝处理")
      }
      return next
    }

    val receipt = SecureMailProtocol.issueReceipt(envelope, recipient, now)
    val received = ReceivedMail(
      ownerEmail = recipient.email,
      envelope = envelope,
      senderBundle = opened.senderBundle,
      subject = opened.payload.subject,
      body = opened.payload.body,
      receivedAt = now,
      receipt = receipt,
      isRead = isRead,
    )
    var result = next.copy(inbox = next.inbox + received)
    val sentMail = result.sent.firstOrNull { it.ownerEmail == envelope.from && it.id == envelope.id }
    if (sentMail != null) {
      if (!SecureMailProtocol.verifyReceipt(receipt, sentMail.envelope, sentMail.recipientBundle, envelope.from)) {
        throw SecureMailException("回执自检失败，已取消签收")
      }
      result = result.copy(
        sent = result.sent.map {
          if (it === sentMail) it.copy(receipt = receipt) else it
        },
      )
    }
    return result
  }

  private fun requireProfile(state: VaultState, email: String): LocalProfile {
    val address = normalizeEmail(email)
    return state.profileByEmail(address) ?: throw SecureMailException("当前身份不存在")
  }

  companion object {
    const val DEMO_LIN_EMAIL = "linxia@securemail.local"
    const val DEMO_ZHOU_EMAIL = "zhouyuan@securemail.local"
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR
  }
}
