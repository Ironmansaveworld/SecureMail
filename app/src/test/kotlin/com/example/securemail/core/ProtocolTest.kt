package com.example.securemail.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class ProtocolTest {
  private val now = 1_800_000_000_000L

  private val alice = LocalProfile.create("林夏", "linxia@securemail.local", now - 5_000, "alice")
  private val bob = LocalProfile.create("周远", "zhouyuan@securemail.local", now - 4_000, "bob")
  private val carol = LocalProfile.create("Carol", "carol@example.com", now - 3_000, "carol")

  private fun seal(
    sender: LocalProfile = alice,
    recipient: LocalProfile = bob,
    subject: String = "季度安全评审结论",
    body: String = "这是一封只有收件人才能读到的正文。",
    id: String = "message-001",
    sentAt: Long = now,
  ): MessageEnvelope = SecureMailProtocol.seal(sender, recipient.toBundle(), subject, body, sentAt, id)

  @Test
  fun identityBundleRoundTripsAndVerifiesItsOwnSignature() {
    val profile = alice
    val code = profile.toBundle().encode()
    assertTrue(code.startsWith(IDENTITY_CODE_PREFIX))
    val decoded = IdentityBundle.decode(code)
    assertEquals(profile.email, decoded.email)
    assertEquals(profile.displayName, decoded.displayName)
    assertTrue(profile.signingPublicKey.contentEquals(decoded.signingKey))
    assertTrue(profile.encryptionPublicKey.contentEquals(decoded.encryptionKey))
    assertTrue(decoded.verify())
    assertEquals(decoded.fingerprintHex(), profile.toBundle().fingerprintHex())
    assertEquals(64, decoded.fingerprintHex().length)
  }

  @Test
  fun tamperedIdentityInviteIsRejected() {
    val bundle = alice.toBundle()
    val payload = String(Crypto.b64d(bundle.encode().removePrefix(IDENTITY_CODE_PREFIX)), StandardCharsets.UTF_8)
    val tampered = payload.replace("linxia@securemail.local", "mallory@securemail.local")
    val code = IDENTITY_CODE_PREFIX + Crypto.b64(tampered.toByteArray(StandardCharsets.UTF_8))
    val error = assertThrows(SecureMailException::class.java) { IdentityBundle.decode(code) }
    assertTrue(error.message!!.contains("签名校验失败"))
  }

  @Test
  fun garbageInviteCodesAreRejected() {
    assertThrows(SecureMailException::class.java) { IdentityBundle.decode("not-a-code") }
    assertThrows(SecureMailException::class.java) { IdentityBundle.decode("SMID1.%%%") }
    assertThrows(SecureMailException::class.java) { IdentityBundle.decode(IDENTITY_CODE_PREFIX) }
  }

  @Test
  fun sealedEnvelopeOpensOnlyForItsRecipient() {
    val sender = alice
    val recipient = bob
    val envelope = seal(sender, recipient)
    assertTrue(envelope.verifySignature())
    assertTrue(envelope.senderBundle.verify())
    assertFalse(envelope.encode().contains("季度安全评审"))
    assertFalse(String(envelope.ciphertext, StandardCharsets.ISO_8859_1).contains("只有收件人"))

    val opened = SecureMailProtocol.open(envelope, recipient, sender.toBundle())
    assertEquals("季度安全评审结论", opened.payload.subject)
    assertEquals("这是一封只有收件人才能读到的正文。", opened.payload.body)
    assertTrue(opened.senderPinned)

    val otherRecipient = LocalProfile.create("Carol", "carol@example.com", now, "carol")
    val error = assertThrows(SecureMailException::class.java) {
      SecureMailProtocol.open(envelope, otherRecipient, sender.toBundle())
    }
    assertTrue(error.message!!.contains("不是发给当前身份"))
  }

  @Test
  fun everyEnvelopeUsesFreshEphemeralKeyMaterial() {
    val sender = alice
    val recipient = bob
    val first = seal(sender, recipient, id = "message-a")
    val second = seal(sender, recipient, id = "message-b", sentAt = now + 1)
    assertFalse(first.ephemeralPublicKey.contentEquals(second.ephemeralPublicKey))
    assertFalse(first.salt.contentEquals(second.salt))
    assertFalse(first.nonce.contentEquals(second.nonce))
    assertFalse(first.ciphertext.contentEquals(second.ciphertext))
    assertNotEquals(first.encode(), second.encode())
    assertEquals("这是一封只有收件人才能读到的正文。", SecureMailProtocol.open(second, recipient, sender.toBundle()).payload.body)
  }

  @Test
  fun modifiedMetadataBreaksTheSenderSignature() {
    val envelope = seal()
    val tampered = envelope.copy(sentAt = envelope.sentAt + 60_000)
    val error = assertThrows(SecureMailException::class.java) {
      SecureMailProtocol.open(tampered, bob, alice.toBundle())
    }
    assertTrue(error.message!!.contains("签名校验失败"))
  }

  @Test
  fun modifiedCiphertextIsRejectedEvenIfTheSenderSignatureIsRefreshed() {
    val sender = alice
    val recipient = bob
    val envelope = seal(sender, recipient)
    val tamperedCiphertext = envelope.ciphertext.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
    val unsigned = envelope.copy(ciphertext = tamperedCiphertext, signature = ByteArray(0))
    val forged = unsigned.copy(signature = Crypto.signEd25519(sender.signingPrivateKey, unsigned.signingBytes()))
    assertTrue(forged.verifySignature())
    val error = assertThrows(SecureMailException::class.java) {
      SecureMailProtocol.open(forged, recipient, sender.toBundle())
    }
    assertTrue(error.message!!.contains("密文完整性校验失败"))
  }

  @Test
  fun modifiedCiphertextWithoutResigningFailsSignatureCheck() {
    val envelope = seal()
    val tampered = envelope.copy(
      ciphertext = envelope.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() },
    )
    val error = assertThrows(SecureMailException::class.java) {
      SecureMailProtocol.open(tampered, bob, alice.toBundle())
    }
    assertTrue(error.message!!.contains("签名校验失败"))
  }

  @Test
  fun pinnedSenderKeysPreventKeySubstitution() {
    val envelope = seal(alice, bob)
    val attackerBundle = carol.toBundle()
    val error = assertThrows(SecureMailException::class.java) {
      SecureMailProtocol.open(envelope, bob, attackerBundle)
    }
    assertTrue(error.message!!.contains("已固定的联系人密钥不一致"))
  }

  @Test
  fun senderBundleEmailMustMatchEnvelopeFrom() {
    val envelope = seal(alice, bob)
    val claimsAnotherSender = envelope.copy(from = carol.email, signature = ByteArray(0))
    val resigned = claimsAnotherSender.copy(
      signature = Crypto.signEd25519(alice.signingPrivateKey, claimsAnotherSender.signingBytes()),
    )
    val error = assertThrows(SecureMailException::class.java) {
      SecureMailProtocol.open(resigned, bob, null)
    }
    assertTrue(error.message!!.contains("发件人身份与信封声明不一致"))
  }

  @Test
  fun receiptBindsTheExactSignedEnvelopeAndRecipient() {
    val sender = alice
    val recipient = bob
    val envelope = seal(sender, recipient)
    val receipt = SecureMailProtocol.issueReceipt(envelope, recipient, now + 1_000)
    assertTrue(SecureMailProtocol.verifyReceipt(receipt, envelope, recipient.toBundle(), sender.email))
    assertEquals(envelope.digestHex(), receipt.envelopeDigest)
    assertEquals(envelope.id, receipt.messageId)

    val tamperedReceipt = receipt.copy(receivedAt = receipt.receivedAt + 1)
    assertFalse(SecureMailProtocol.verifyReceipt(tamperedReceipt, envelope, recipient.toBundle(), sender.email))

    val anotherEnvelope = seal(sender, recipient, id = "message-002", sentAt = now + 1)
    assertFalse(SecureMailProtocol.verifyReceipt(receipt, anotherEnvelope, recipient.toBundle(), sender.email))
    assertFalse(SecureMailProtocol.verifyReceipt(receipt, envelope, sender.toBundle(), sender.email))
    assertFalse(SecureMailProtocol.verifyReceipt(receipt, envelope, recipient.toBundle(), recipient.email))
  }

  @Test
  fun receiptEncodedFormRoundTrips() {
    val envelope = seal()
    val receipt = SecureMailProtocol.issueReceipt(envelope, bob, now + 500)
    val decoded = Receipt.decode(receipt.encode())
    assertEquals(receipt.encode(), decoded.encode())
    assertTrue(SecureMailProtocol.verifyReceipt(decoded, envelope, bob.toBundle(), alice.email))
  }

  @Test
  fun payloadRoundTripsMultilineBodies() {
    val payload = MailPayload.create("主题", "第一行\n\n第二行：包含 | 和表情 🔐")
    assertEquals(payload, MailPayload.decode(payload.encode()))
  }

  @Test
  fun oversizedOrMalformedPayloadsAreRejected() {
    assertThrows(SecureMailException::class.java) { normalizeBody("x".repeat(MAX_BODY_LENGTH + 1)) }
    assertThrows(SecureMailException::class.java) { normalizeSubject("x".repeat(MAX_SUBJECT_LENGTH + 1)) }
    assertThrows(SecureMailException::class.java) { normalizeEmail("not-an-email") }
    assertThrows(SecureMailException::class.java) { normalizeDisplayName("bad\nname") }
    assertThrows(SecureMailException::class.java) { MessageEnvelope.decode("SMENV1.garbage") }
    assertThrows(SecureMailException::class.java) { Receipt.decode("SMRCPT1.garbage") }
  }

  @Test
  fun subjectNewlinesAreCollapsedAndEmptySubjectIsNamed() {
    assertEquals("one two", normalizeSubject("one\n\ntwo"))
    assertEquals("(无主题)", normalizeSubject("   "))
  }
}
