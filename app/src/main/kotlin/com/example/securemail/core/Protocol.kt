package com.example.securemail.core

import java.util.Arrays
import java.util.Locale
import java.util.UUID

const val IDENTITY_CODE_PREFIX = "SMID1."
const val ENVELOPE_CODE_PREFIX = "SMENV1."
const val RECEIPT_CODE_PREFIX = "SMRCPT1."
const val RECEIPT_STATUS_RECEIVED = "RECEIVED"
const val MAX_SUBJECT_LENGTH = 200
const val MAX_BODY_LENGTH = 20_000
const val PROTOCOL_LABEL = "SecureMail v1"

private val EMAIL_PATTERN = Regex(
  "^[a-z0-9](?:[a-z0-9._%+\\-]{0,62}[a-z0-9])?@[a-z0-9](?:[a-z0-9\\-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9\\-]{0,61}[a-z0-9])?)+$",
)

fun normalizeEmail(input: String): String {
  val value = input.trim().lowercase(Locale.ROOT)
  if (value.isEmpty() || value.length > 254 || !EMAIL_PATTERN.matches(value)) {
    throw SecureMailException("邮箱地址格式无效")
  }
  return value
}

fun normalizeDisplayName(input: String): String {
  val value = input.trim()
  if (value.isEmpty()) throw SecureMailException("显示名称不能为空")
  if (value.length > 40) throw SecureMailException("显示名称不能超过 40 个字符")
  val hasControlCharacter = value.any { it == '\n' || it == '\r' || it.code < 0x20 || it.code == 0x7f }
  if (hasControlCharacter) throw SecureMailException("显示名称不能包含控制字符")
  return value
}

fun normalizeSubject(input: String): String {
  val value = input.replace(Regex("[\\r\\n]+"), " ").trim()
  if (value.length > MAX_SUBJECT_LENGTH) throw SecureMailException("邮件主题不能超过 $MAX_SUBJECT_LENGTH 个字符")
  return value.ifEmpty { "(无主题)" }
}

fun normalizeBody(input: String): String {
  val value = input.replace("\r\n", "\n").replace('\r', '\n')
  if (value.length > MAX_BODY_LENGTH) throw SecureMailException("邮件正文不能超过 $MAX_BODY_LENGTH 个字符")
  return value
}

private fun validateIdentifier(id: String) {
  if (id.isBlank() || id.length > 128 || id.any { it == '\n' || it == '\r' || it.code < 0x20 }) {
    throw SecureMailException("邮件标识格式无效")
  }
}

private fun requireBytes(text: String, expectedSize: Int?, errorMessage: String): ByteArray {
  val bytes = try {
    Crypto.b64d(text)
  } catch (error: SecureMailException) {
    throw SecureMailException(errorMessage, error)
  }
  if (expectedSize != null && bytes.size != expectedSize) throw SecureMailException(errorMessage)
  return bytes
}

private fun requirePositive(value: Long, errorMessage: String): Long {
  if (value <= 0) throw SecureMailException(errorMessage)
  return value
}

/** Plaintext that is placed inside the AES-GCM protected payload. */
data class MailPayload(val subject: String, val body: String) {
  fun encode(): ByteArray = "SM-PAYLOAD-v1\n$subject\n$body".toByteArray(Charsets.UTF_8)

  companion object {
    fun create(subject: String, body: String): MailPayload =
      MailPayload(normalizeSubject(subject), normalizeBody(body))

    fun decode(bytes: ByteArray): MailPayload {
      val text = String(bytes, Charsets.UTF_8)
      val prefix = "SM-PAYLOAD-v1\n"
      if (!text.startsWith(prefix)) throw SecureMailException("邮件载荷格式无效")
      val rest = text.removePrefix(prefix)
      val separator = rest.indexOf('\n')
      if (separator < 0) throw SecureMailException("邮件载荷格式无效")
      val subject = normalizeSubject(rest.substring(0, separator))
      val body = normalizeBody(rest.substring(separator + 1))
      return MailPayload(subject, body)
    }
  }
}

/**
 * Self-signed public identity. Its code ([encode]) is the invite code exchanged out of band.
 */
data class IdentityBundle(
  val email: String,
  val displayName: String,
  val signingKey: ByteArray,
  val encryptionKey: ByteArray,
  val createdAt: Long,
  val signature: ByteArray,
) {
  fun signingBytes(): ByteArray = identityLines(includeSignature = false).joinToString("\n").toByteArray(Charsets.UTF_8)

  fun verify(): Boolean {
    if (signingKey.size != Crypto.KEY_SIZE || encryptionKey.size != Crypto.KEY_SIZE) return false
    if (signature.size != Crypto.SIGNATURE_SIZE) return false
    return try {
      Crypto.verifyEd25519(signingKey, signingBytes(), signature)
    } catch (_: SecureMailException) {
      false
    }
  }

  /** SHA-256 over the identity fields and both public keys (not the signature). */
  fun fingerprintHex(): String = Crypto.hex(Crypto.sha256(signingBytes()))

  fun fingerprintText(): String = fingerprintHex().uppercase(Locale.ROOT).chunked(4).joinToString(" ")

  fun shortFingerprint(): String =
    fingerprintHex().uppercase(Locale.ROOT).take(12).chunked(4).joinToString(" ") + " …"

  fun encode(): String {
    val payload = identityLines(includeSignature = true).joinToString("\n").toByteArray(Charsets.UTF_8)
    return IDENTITY_CODE_PREFIX + Crypto.b64(payload)
  }

  private fun identityLines(includeSignature: Boolean): List<String> {
    val lines = mutableListOf(
      "SMID-v1",
      "1",
      email,
      displayName,
      Crypto.b64(signingKey),
      Crypto.b64(encryptionKey),
      createdAt.toString(),
    )
    if (includeSignature) lines += Crypto.b64(signature)
    return lines
  }

  companion object {
    /** Creates a self-signed bundle using the holder's long-term signing private key. */
    fun issue(
      email: String,
      displayName: String,
      signingPrivateKey: ByteArray,
      signingPublicKey: ByteArray,
      encryptionPublicKey: ByteArray,
      createdAt: Long,
    ): IdentityBundle {
      val unsigned = IdentityBundle(
        email = normalizeEmail(email),
        displayName = normalizeDisplayName(displayName),
        signingKey = signingPublicKey,
        encryptionKey = encryptionPublicKey,
        createdAt = requirePositive(createdAt, "身份创建时间无效"),
        signature = ByteArray(0),
      )
      val signature = Crypto.signEd25519(signingPrivateKey, unsigned.signingBytes())
      return unsigned.copy(signature = signature)
    }

    fun decode(code: String): IdentityBundle {
      val trimmed = code.trim()
      val errorMessage = "身份邀请码格式无效"
      if (!trimmed.startsWith(IDENTITY_CODE_PREFIX) || trimmed.length > 16_384) {
        throw SecureMailException(errorMessage)
      }
      val payload = requireBytes(trimmed.removePrefix(IDENTITY_CODE_PREFIX), null, errorMessage)
      val lines = String(payload, Charsets.UTF_8).split("\n")
      if (lines.size != 8 || lines[0] != "SMID-v1" || lines[1] != "1") {
        throw SecureMailException(errorMessage)
      }
      val email = try {
        normalizeEmail(lines[2])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val displayName = try {
        normalizeDisplayName(lines[3])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val signingKey = requireBytes(lines[4], Crypto.KEY_SIZE, errorMessage)
      val encryptionKey = requireBytes(lines[5], Crypto.KEY_SIZE, errorMessage)
      val createdAt = lines[6].toLongOrNull() ?: throw SecureMailException(errorMessage)
      if (createdAt <= 0) throw SecureMailException(errorMessage)
      val signature = requireBytes(lines[7], Crypto.SIGNATURE_SIZE, errorMessage)
      val bundle = IdentityBundle(email, displayName, signingKey, encryptionKey, createdAt, signature)
      if (!bundle.verify()) {
        throw SecureMailException("身份邀请码签名校验失败，无法确认公钥归属于该身份")
      }
      return bundle
    }
  }
}

/** Private identity material. Never leaves the encrypted vault. */
data class LocalProfile(
  val id: String,
  val email: String,
  val displayName: String,
  val signingPrivateKey: ByteArray,
  val signingPublicKey: ByteArray,
  val encryptionPrivateKey: ByteArray,
  val encryptionPublicKey: ByteArray,
  val createdAt: Long,
  val bundleSignature: ByteArray,
) {
  fun toBundle(): IdentityBundle = IdentityBundle(
    email = email,
    displayName = displayName,
    signingKey = signingPublicKey,
    encryptionKey = encryptionPublicKey,
    createdAt = createdAt,
    signature = bundleSignature,
  )

  companion object {
    fun create(
      displayName: String,
      email: String,
      createdAt: Long,
      id: String = UUID.randomUUID().toString(),
    ): LocalProfile {
      validateIdentifier(id)
      val normalizedName = normalizeDisplayName(displayName)
      val normalizedEmail = normalizeEmail(email)
      requirePositive(createdAt, "身份创建时间无效")
      val signing = Crypto.generateSigningKeyPair()
      val agreement = Crypto.generateAgreementKeyPair()
      val bundle = IdentityBundle.issue(
        email = normalizedEmail,
        displayName = normalizedName,
        signingPrivateKey = signing.privateKey,
        signingPublicKey = signing.publicKey,
        encryptionPublicKey = agreement.publicKey,
        createdAt = createdAt,
      )
      return LocalProfile(
        id = id,
        email = normalizedEmail,
        displayName = normalizedName,
        signingPrivateKey = signing.privateKey,
        signingPublicKey = signing.publicKey,
        encryptionPrivateKey = agreement.privateKey,
        encryptionPublicKey = agreement.publicKey,
        createdAt = createdAt,
        bundleSignature = bundle.signature,
      )
    }
  }
}

enum class TrustLevel {
  /** The key belongs to another identity in this app's vault. */
  LOCAL,

  /** The user explicitly compared the recipient's fingerprint out of band. */
  VERIFIED,

  /** First-use trust: the bundle is self-signed, but the fingerprint was not compared. */
  TOFU,
}

/** A recipient's pinned identity, owned by one local profile. */
data class Contact(
  val ownerEmail: String,
  val email: String,
  val displayName: String,
  val signingKey: ByteArray,
  val encryptionKey: ByteArray,
  val createdAt: Long,
  val bundleSignature: ByteArray,
  val trust: TrustLevel,
  val addedAt: Long,
) {
  fun toBundle(): IdentityBundle = IdentityBundle(
    email = email,
    displayName = displayName,
    signingKey = signingKey,
    encryptionKey = encryptionKey,
    createdAt = createdAt,
    signature = bundleSignature,
  )

  /** Key pinning compares key material, not trust labels or timestamps. */
  fun hasSameKeysAs(bundle: IdentityBundle): Boolean =
    email == bundle.email &&
      Crypto.constantTimeEquals(signingKey, bundle.signingKey) &&
      Crypto.constantTimeEquals(encryptionKey, bundle.encryptionKey)

  companion object {
    fun fromBundle(ownerEmail: String, bundle: IdentityBundle, trust: TrustLevel, addedAt: Long): Contact =
      Contact(
        ownerEmail = normalizeEmail(ownerEmail),
        email = bundle.email,
        displayName = bundle.displayName,
        signingKey = bundle.signingKey,
        encryptionKey = bundle.encryptionKey,
        createdAt = bundle.createdAt,
        bundleSignature = bundle.signature,
        trust = trust,
        addedAt = requirePositive(addedAt, "联系人添加时间无效"),
      )
  }
}

/**
 * The encrypted, signed transport object. The relay only sees this envelope.
 *
 * Confidentiality: ephemeral X25519 + HKDF-SHA256 + AES-256-GCM.
 * Origin/integrity: Ed25519 signature over every envelope field except the signature.
 */
data class MessageEnvelope(
  val id: String,
  val from: String,
  val to: String,
  val sentAt: Long,
  val ephemeralPublicKey: ByteArray,
  val salt: ByteArray,
  val nonce: ByteArray,
  val ciphertext: ByteArray,
  val senderBundle: IdentityBundle,
  val signature: ByteArray,
) {
  fun signingBytes(): ByteArray = envelopeLines(includeSignature = false).joinToString("\n").toByteArray(Charsets.UTF_8)

  fun aadBytes(): ByteArray = aadFor(id, from, to, sentAt, ephemeralPublicKey, salt)

  fun verifySignature(): Boolean =
    Crypto.verifyEd25519(senderBundle.signingKey, signingBytes(), signature)

  fun encode(): String {
    val payload = envelopeLines(includeSignature = true).joinToString("\n").toByteArray(Charsets.UTF_8)
    return ENVELOPE_CODE_PREFIX + Crypto.b64(payload)
  }

  /** SHA-256 of the canonical, signed envelope code. Receipts bind to this value. */
  fun digestHex(): String = Crypto.hex(Crypto.sha256(encode().toByteArray(Charsets.UTF_8)))

  private fun envelopeLines(includeSignature: Boolean): List<String> {
    val lines = mutableListOf(
      "SMENV-v1",
      "1",
      id,
      from,
      to,
      sentAt.toString(),
      Crypto.b64(ephemeralPublicKey),
      Crypto.b64(salt),
      Crypto.b64(nonce),
      Crypto.b64(ciphertext),
      senderBundle.encode(),
    )
    if (includeSignature) lines += Crypto.b64(signature)
    return lines
  }

  companion object {
    internal fun aadFor(
      id: String,
      from: String,
      to: String,
      sentAt: Long,
      ephemeralPublicKey: ByteArray,
      salt: ByteArray,
    ): ByteArray = listOf(
      "SM-AAD-v1",
      "1",
      id,
      from,
      to,
      sentAt.toString(),
      Crypto.b64(ephemeralPublicKey),
      Crypto.b64(salt),
    ).joinToString("\n").toByteArray(Charsets.UTF_8)

    fun decode(code: String): MessageEnvelope {
      val errorMessage = "加密信封格式无效"
      val trimmed = code.trim()
      if (!trimmed.startsWith(ENVELOPE_CODE_PREFIX) || trimmed.length > 2_000_000) {
        throw SecureMailException(errorMessage)
      }
      val payload = requireBytes(trimmed.removePrefix(ENVELOPE_CODE_PREFIX), null, errorMessage)
      val lines = String(payload, Charsets.UTF_8).split("\n")
      if (lines.size != 12 || lines[0] != "SMENV-v1" || lines[1] != "1") {
        throw SecureMailException(errorMessage)
      }
      val id = lines[2]
      try {
        validateIdentifier(id)
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val from = try {
        normalizeEmail(lines[3])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val to = try {
        normalizeEmail(lines[4])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val sentAt = lines[5].toLongOrNull()
      if (sentAt == null || sentAt <= 0) throw SecureMailException(errorMessage)
      val ephemeralPublicKey = requireBytes(lines[6], Crypto.KEY_SIZE, errorMessage)
      val salt = requireBytes(lines[7], Crypto.SALT_SIZE, errorMessage)
      val nonce = requireBytes(lines[8], Crypto.NONCE_SIZE, errorMessage)
      val ciphertext = requireBytes(lines[9], null, errorMessage)
      if (ciphertext.size < 16 || ciphertext.size > 1_500_000) throw SecureMailException(errorMessage)
      val senderBundle = try {
        IdentityBundle.decode(lines[10])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val signature = requireBytes(lines[11], Crypto.SIGNATURE_SIZE, errorMessage)
      return MessageEnvelope(id, from, to, sentAt, ephemeralPublicKey, salt, nonce, ciphertext, senderBundle, signature)
    }
  }
}

/**
 * The recipient's signed proof of receipt. It binds the receipt id, the exact signed
 * envelope digest, both parties and the recipient's local receipt timestamp.
 */
data class Receipt(
  val version: Int,
  val receiptId: String,
  val messageId: String,
  val envelopeDigest: String,
  val senderEmail: String,
  val recipientEmail: String,
  val receivedAt: Long,
  val status: String,
  val signature: ByteArray,
) {
  fun signingBytes(): ByteArray = receiptLines(includeSignature = false).joinToString("\n").toByteArray(Charsets.UTF_8)

  fun encode(): String {
    val payload = receiptLines(includeSignature = true).joinToString("\n").toByteArray(Charsets.UTF_8)
    return RECEIPT_CODE_PREFIX + Crypto.b64(payload)
  }

  private fun receiptLines(includeSignature: Boolean): List<String> {
    val lines = mutableListOf(
      "SMRCPT-v1",
      version.toString(),
      receiptId,
      messageId,
      envelopeDigest,
      senderEmail,
      recipientEmail,
      receivedAt.toString(),
      status,
    )
    if (includeSignature) lines += Crypto.b64(signature)
    return lines
  }

  companion object {
    fun decode(code: String): Receipt {
      val errorMessage = "签收回执格式无效"
      val trimmed = code.trim()
      if (!trimmed.startsWith(RECEIPT_CODE_PREFIX) || trimmed.length > 65_536) {
        throw SecureMailException(errorMessage)
      }
      val payload = requireBytes(trimmed.removePrefix(RECEIPT_CODE_PREFIX), null, errorMessage)
      val lines = String(payload, Charsets.UTF_8).split("\n")
      if (lines.size != 10 || lines[0] != "SMRCPT-v1") throw SecureMailException(errorMessage)
      val version = lines[1].toIntOrNull() ?: throw SecureMailException(errorMessage)
      val receiptId = lines[2]
      val messageId = lines[3]
      val envelopeDigest = lines[4]
      if (receiptId.isBlank() || messageId.isBlank() || !envelopeDigest.matches(Regex("[0-9a-f]{64}"))) {
        throw SecureMailException(errorMessage)
      }
      val senderEmail = try {
        normalizeEmail(lines[5])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val recipientEmail = try {
        normalizeEmail(lines[6])
      } catch (error: SecureMailException) {
        throw SecureMailException(errorMessage, error)
      }
      val receivedAt = lines[7].toLongOrNull()
      if (receivedAt == null || receivedAt <= 0) throw SecureMailException(errorMessage)
      val status = lines[8]
      if (status != RECEIPT_STATUS_RECEIVED) throw SecureMailException(errorMessage)
      val signature = requireBytes(lines[9], Crypto.SIGNATURE_SIZE, errorMessage)
      return Receipt(version, receiptId, messageId, envelopeDigest, senderEmail, recipientEmail, receivedAt, status, signature)
    }
  }
}

data class OpenedEnvelope(
  val payload: MailPayload,
  val senderBundle: IdentityBundle,
  val senderPinned: Boolean,
)

object SecureMailProtocol {
  private const val KEY_INFO_PREFIX = "SecureMail/v1"

  /**
   * Encrypts and signs a message for [recipientBundle].
   * A fresh ephemeral X25519 key is generated for every envelope.
   */
  fun seal(
    sender: LocalProfile,
    recipientBundle: IdentityBundle,
    subject: String,
    body: String,
    sentAt: Long,
    id: String = UUID.randomUUID().toString(),
  ): MessageEnvelope {
    validateIdentifier(id)
    requirePositive(sentAt, "发送时间无效")
    val payload = MailPayload.create(subject, body)
    if (!recipientBundle.verify()) throw SecureMailException("收件人公钥包签名校验失败")
    val from = sender.email
    val to = recipientBundle.email
    val ephemeral = Crypto.generateAgreementKeyPair()
    val salt = Crypto.randomBytes(Crypto.SALT_SIZE)
    val nonce = Crypto.randomBytes(Crypto.NONCE_SIZE)
    val aad = MessageEnvelope.aadFor(id, from, to, sentAt, ephemeral.publicKey, salt)
    val shared = Crypto.x25519(ephemeral.privateKey, recipientBundle.encryptionKey)
    val info = "$KEY_INFO_PREFIX|$from|$to|$id".toByteArray(Charsets.UTF_8)
    val key = Crypto.hkdfSha256(shared, salt, info, 32)
    val ciphertext = try {
      Crypto.aesGcmEncrypt(key, nonce, aad, payload.encode())
    } finally {
      Arrays.fill(shared, 0)
      Arrays.fill(key, 0)
      Arrays.fill(ephemeral.privateKey, 0)
    }
    val unsigned = MessageEnvelope(
      id = id,
      from = from,
      to = to,
      sentAt = sentAt,
      ephemeralPublicKey = ephemeral.publicKey,
      salt = salt,
      nonce = nonce,
      ciphertext = ciphertext,
      senderBundle = sender.toBundle(),
      signature = ByteArray(0),
    )
    val signature = Crypto.signEd25519(sender.signingPrivateKey, unsigned.signingBytes())
    return unsigned.copy(signature = signature)
  }

  /**
   * Verifies the sender's signed identity bundle and envelope signature before decrypting.
   * If [pinnedSender] is supplied, its keys must match the keys carried in the envelope.
   */
  fun open(
    envelope: MessageEnvelope,
    recipient: LocalProfile,
    pinnedSender: IdentityBundle? = null,
  ): OpenedEnvelope {
    if (!envelope.senderBundle.verify()) {
      throw SecureMailException("发件人身份公钥包签名无效")
    }
    if (envelope.senderBundle.email != envelope.from) {
      throw SecureMailException("发件人身份与信封声明不一致")
    }
    if (pinnedSender != null) {
      if (!pinnedSender.verify()) throw SecureMailException("已固定的发件人公钥包无效")
      if (pinnedSender.email != envelope.from ||
        !Crypto.constantTimeEquals(pinnedSender.signingKey, envelope.senderBundle.signingKey) ||
        !Crypto.constantTimeEquals(pinnedSender.encryptionKey, envelope.senderBundle.encryptionKey)
      ) {
        throw SecureMailException("发件人公钥与已固定的联系人密钥不一致，邮件可能被伪造")
      }
    }
    if (envelope.to != recipient.email) {
      throw SecureMailException("这封邮件不是发给当前身份的")
    }
    if (!envelope.verifySignature()) {
      throw SecureMailException("发件人签名校验失败，邮件可能被篡改")
    }
    val info = "$KEY_INFO_PREFIX|${envelope.from}|${envelope.to}|${envelope.id}".toByteArray(Charsets.UTF_8)
    val shared = Crypto.x25519(recipient.encryptionPrivateKey, envelope.ephemeralPublicKey)
    val key = Crypto.hkdfSha256(shared, envelope.salt, info, 32)
    val plaintext = try {
      Crypto.aesGcmDecrypt(key, envelope.nonce, envelope.aadBytes(), envelope.ciphertext)
    } finally {
      Arrays.fill(shared, 0)
      Arrays.fill(key, 0)
    }
    return OpenedEnvelope(
      payload = MailPayload.decode(plaintext),
      senderBundle = envelope.senderBundle,
      senderPinned = pinnedSender != null,
    )
  }

  /** The recipient signs only after the envelope has been authenticated and decrypted. */
  fun issueReceipt(envelope: MessageEnvelope, recipient: LocalProfile, receivedAt: Long): Receipt {
    requirePositive(receivedAt, "签收时间无效")
    if (envelope.to != recipient.email) {
      throw SecureMailException("无法为不属于当前身份的邮件签发回执")
    }
    val unsigned = Receipt(
      version = 1,
      receiptId = UUID.randomUUID().toString(),
      messageId = envelope.id,
      envelopeDigest = envelope.digestHex(),
      senderEmail = envelope.from,
      recipientEmail = recipient.email,
      receivedAt = receivedAt,
      status = RECEIPT_STATUS_RECEIVED,
      signature = ByteArray(0),
    )
    return unsigned.copy(signature = Crypto.signEd25519(recipient.signingPrivateKey, unsigned.signingBytes()))
  }

  /**
   * Verifies that [receipt] is the recipient's signature over *this exact* signed envelope
   * and that it was addressed back to [senderEmail].
   */
  fun verifyReceipt(
    receipt: Receipt,
    envelope: MessageEnvelope,
    recipientBundle: IdentityBundle,
    senderEmail: String,
  ): Boolean {
    if (receipt.version != 1 || receipt.status != RECEIPT_STATUS_RECEIVED) return false
    if (receipt.messageId != envelope.id) return false
    if (receipt.envelopeDigest != envelope.digestHex()) return false
    if (receipt.senderEmail != envelope.from || receipt.senderEmail != senderEmail) return false
    if (receipt.recipientEmail != envelope.to || recipientBundle.email != envelope.to) return false
    if (receipt.receivedAt <= 0) return false
    if (!recipientBundle.verify()) return false
    if (!envelope.verifySignature()) return false
    return Crypto.verifyEd25519(recipientBundle.signingKey, receipt.signingBytes(), receipt.signature)
  }
}
