package com.example.securemail.data

import com.example.securemail.core.Contact
import com.example.securemail.core.Crypto
import com.example.securemail.core.IdentityBundle
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.MessageEnvelope
import com.example.securemail.core.Receipt
import com.example.securemail.core.SecureMailException
import com.example.securemail.core.TrustLevel
import java.nio.charset.StandardCharsets

/**
 * Canonical, line-oriented serialization of the complete mailbox.
 *
 * The output is always encrypted by [VaultCipher] before it reaches disk. Every field is
 * URL-safe base64 so arbitrary mail bodies (newlines, pipes, Unicode) cannot break the format.
 */
object VaultCodec {
  private const val HEADER = "SMVAULT1"
  private const val END = "END"
  private const val NULL_FIELD = "~"

  fun encode(state: VaultState): ByteArray {
    val lines = mutableListOf(HEADER)
    lines += record("ACTIVE", state.activeProfileId)
    lines += "PROFILES"
    state.profiles.forEach { profile ->
      lines += record(
        "PROFILE",
        profile.id,
        profile.email,
        profile.displayName,
        Crypto.b64(profile.signingPrivateKey),
        Crypto.b64(profile.signingPublicKey),
        Crypto.b64(profile.encryptionPrivateKey),
        Crypto.b64(profile.encryptionPublicKey),
        profile.createdAt.toString(),
        Crypto.b64(profile.bundleSignature),
      )
    }
    lines += "CONTACTS"
    state.contacts.forEach { contact ->
      lines += record(
        "CONTACT",
        contact.ownerEmail,
        contact.email,
        contact.displayName,
        Crypto.b64(contact.signingKey),
        Crypto.b64(contact.encryptionKey),
        contact.createdAt.toString(),
        Crypto.b64(contact.bundleSignature),
        contact.trust.name,
        contact.addedAt.toString(),
      )
    }
    lines += "INBOX"
    state.inbox.forEach { mail ->
      lines += record(
        "INBOX",
        mail.ownerEmail,
        mail.envelope.encode(),
        mail.senderBundle.encode(),
        mail.subject,
        mail.body,
        mail.receivedAt.toString(),
        mail.receipt.encode(),
        if (mail.isRead) "1" else "0",
      )
    }
    lines += "SENT"
    state.sent.forEach { mail ->
      lines += record(
        "SENT",
        mail.ownerEmail,
        mail.envelope.encode(),
        mail.recipientBundle.encode(),
        mail.subject,
        mail.body,
        mail.sentAt.toString(),
        mail.receipt?.encode(),
      )
    }
    lines += END
    return (lines.joinToString("\n") + "\n").toByteArray(StandardCharsets.UTF_8)
  }

  fun decode(bytes: ByteArray): VaultState {
    try {
      val text = String(bytes, StandardCharsets.UTF_8)
      val lines = text.split("\n")
      if (lines.firstOrNull() != HEADER) throw SecureMailException("本地保险库数据损坏")
      var activeProfileId: String? = null
      val profiles = mutableListOf<LocalProfile>()
      val contacts = mutableListOf<Contact>()
      val inbox = mutableListOf<ReceivedMail>()
      val sent = mutableListOf<SentMail>()
      var ended = false

      for (line in lines.drop(1)) {
        if (line.isEmpty()) continue
        if (line == END) {
          ended = true
          break
        }
        if (line == "PROFILES" || line == "CONTACTS" || line == "INBOX" || line == "SENT") continue
        val (marker, fields) = parseRecord(line)
        when (marker) {
          "ACTIVE" -> activeProfileId = fields.getOrNull(0)

          "PROFILE" -> profiles += LocalProfile(
            id = textField(fields, 0),
            email = textField(fields, 1),
            displayName = textField(fields, 2),
            signingPrivateKey = bytesField(fields, 3),
            signingPublicKey = bytesField(fields, 4),
            encryptionPrivateKey = bytesField(fields, 5),
            encryptionPublicKey = bytesField(fields, 6),
            createdAt = longField(fields, 7),
            bundleSignature = bytesField(fields, 8),
          )

          "CONTACT" -> contacts += Contact(
            ownerEmail = textField(fields, 0),
            email = textField(fields, 1),
            displayName = textField(fields, 2),
            signingKey = bytesField(fields, 3),
            encryptionKey = bytesField(fields, 4),
            createdAt = longField(fields, 5),
            bundleSignature = bytesField(fields, 6),
            trust = TrustLevel.valueOf(textField(fields, 7)),
            addedAt = longField(fields, 8),
          )

          "INBOX" -> inbox += ReceivedMail(
            ownerEmail = textField(fields, 0),
            envelope = MessageEnvelope.decode(textField(fields, 1)),
            senderBundle = IdentityBundle.decode(textField(fields, 2)),
            subject = textField(fields, 3),
            body = textField(fields, 4),
            receivedAt = longField(fields, 5),
            receipt = Receipt.decode(textField(fields, 6)),
            isRead = textField(fields, 7) == "1",
          )

          "SENT" -> sent += SentMail(
            ownerEmail = textField(fields, 0),
            envelope = MessageEnvelope.decode(textField(fields, 1)),
            recipientBundle = IdentityBundle.decode(textField(fields, 2)),
            subject = textField(fields, 3),
            body = textField(fields, 4),
            sentAt = longField(fields, 5),
            receipt = fields.getOrNull(6)?.let { Receipt.decode(it) },
          )

          else -> throw SecureMailException("本地保险库数据损坏")
        }
      }
      if (!ended) throw SecureMailException("本地保险库数据损坏")
      return VaultState(
        activeProfileId = activeProfileId,
        profiles = profiles,
        contacts = contacts,
        inbox = inbox,
        sent = sent,
      )
    } catch (error: SecureMailException) {
      throw error
    } catch (error: RuntimeException) {
      throw SecureMailException("本地保险库数据损坏", error)
    }
  }

  private fun record(marker: String, vararg fields: String?): String =
    (listOf(marker) + fields.map { field -> field?.let { Crypto.b64(it.toByteArray(StandardCharsets.UTF_8)) } ?: NULL_FIELD })
      .joinToString("|")

  private fun parseRecord(line: String): Pair<String, List<String?>> {
    val parts = line.split("|")
    if (parts.isEmpty() || parts[0].isEmpty()) throw SecureMailException("本地保险库数据损坏")
    val fields = parts.drop(1).map { part ->
      if (part == NULL_FIELD) null else String(Crypto.b64d(part), StandardCharsets.UTF_8)
    }
    return parts[0] to fields
  }

  private fun textField(fields: List<String?>, index: Int): String =
    fields.getOrNull(index) ?: throw SecureMailException("本地保险库数据损坏")

  private fun longField(fields: List<String?>, index: Int): Long =
    textField(fields, index).toLongOrNull() ?: throw SecureMailException("本地保险库数据损坏")

  private fun bytesField(fields: List<String?>, index: Int): ByteArray =
    Crypto.b64d(textField(fields, index))
}
