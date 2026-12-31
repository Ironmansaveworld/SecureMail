package com.example.securemail.core

import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** A user-facing protocol failure. Messages are safe to show in the UI. */
class SecureMailException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class SigningKeyPair(val privateKey: ByteArray, val publicKey: ByteArray)

data class AgreementKeyPair(val privateKey: ByteArray, val publicKey: ByteArray)

/**
 * Thin, auditable wrappers around the primitives used by SecureMail v1.
 *
 * Lightweight BouncyCastle APIs are used instead of registering a JCE provider so the
 * same code works on every Android API level >= 26 and in JVM unit tests.
 */
internal object Crypto {
  const val KEY_SIZE = 32
  const val SIGNATURE_SIZE = 64
  const val NONCE_SIZE = 12
  const val SALT_SIZE = 32
  const val GCM_TAG_BITS = 128

  private val random = SecureRandom()
  private val urlEncoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
  private val urlDecoder: Base64.Decoder = Base64.getUrlDecoder()

  fun randomBytes(size: Int): ByteArray = ByteArray(size).also { random.nextBytes(it) }

  fun b64(bytes: ByteArray): String = urlEncoder.encodeToString(bytes)

  fun b64d(text: String): ByteArray =
    try {
      urlDecoder.decode(text)
    } catch (error: IllegalArgumentException) {
      throw SecureMailException("编码格式无效", error)
    }

  fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
    for (byte in bytes) {
      val value = byte.toInt() and 0xff
      append(HEX[value ushr 4])
      append(HEX[value and 0x0f])
    }
  }

  fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

  fun constantTimeEquals(left: ByteArray, right: ByteArray): Boolean = MessageDigest.isEqual(left, right)

  fun generateSigningKeyPair(): SigningKeyPair {
    val generator = Ed25519KeyPairGenerator()
    generator.init(Ed25519KeyGenerationParameters(random))
    val pair = generator.generateKeyPair()
    val privateKey = pair.getPrivate() as Ed25519PrivateKeyParameters
    val publicKey = pair.getPublic() as Ed25519PublicKeyParameters
    return SigningKeyPair(privateKey.encoded, publicKey.encoded)
  }

  fun generateAgreementKeyPair(): AgreementKeyPair {
    val generator = X25519KeyPairGenerator()
    generator.init(X25519KeyGenerationParameters(random))
    val pair = generator.generateKeyPair()
    val privateKey = pair.getPrivate() as X25519PrivateKeyParameters
    val publicKey = pair.getPublic() as X25519PublicKeyParameters
    return AgreementKeyPair(privateKey.encoded, publicKey.encoded)
  }

  fun signEd25519(privateKey: ByteArray, message: ByteArray): ByteArray {
    requireKey(privateKey, "签名私钥")
    val signer = Ed25519Signer()
    signer.init(true, Ed25519PrivateKeyParameters(privateKey, 0))
    signer.update(message, 0, message.size)
    return signer.generateSignature()
  }

  fun verifyEd25519(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
    if (publicKey.size != KEY_SIZE || signature.size != SIGNATURE_SIZE) return false
    return try {
      val signer = Ed25519Signer()
      signer.init(false, Ed25519PublicKeyParameters(publicKey, 0))
      signer.update(message, 0, message.size)
      signer.verifySignature(signature)
    } catch (_: RuntimeException) {
      false
    }
  }

  fun x25519(privateKey: ByteArray, publicKey: ByteArray): ByteArray {
    requireKey(privateKey, "协商私钥")
    if (publicKey.size != KEY_SIZE) throw SecureMailException("公钥格式无效")
    return try {
      val agreement = X25519Agreement()
      agreement.init(X25519PrivateKeyParameters(privateKey, 0))
      val shared = ByteArray(agreement.agreementSize)
      agreement.calculateAgreement(X25519PublicKeyParameters(publicKey, 0), shared, 0)
      shared
    } catch (error: RuntimeException) {
      throw SecureMailException("密钥协商失败", error)
    }
  }

  fun hkdfSha256(inputKeyMaterial: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
    if (length <= 0 || length > 255 * 32) throw SecureMailException("密钥派生长度无效")
    return try {
      val generator = HKDFBytesGenerator(SHA256Digest())
      generator.init(HKDFParameters(inputKeyMaterial, salt, info))
      val output = ByteArray(length)
      generator.generateBytes(output, 0, length)
      output
    } catch (error: RuntimeException) {
      throw SecureMailException("密钥派生失败", error)
    }
  }

  fun aesGcmEncrypt(key: ByteArray, nonce: ByteArray, aad: ByteArray, plaintext: ByteArray): ByteArray {
    requireSymmetricKey(key)
    if (nonce.size != NONCE_SIZE) throw SecureMailException("加密随机数长度无效")
    return try {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
      cipher.updateAAD(aad)
      cipher.doFinal(plaintext)
    } catch (error: GeneralSecurityException) {
      throw SecureMailException("邮件加密失败", error)
    }
  }

  fun aesGcmDecrypt(key: ByteArray, nonce: ByteArray, aad: ByteArray, ciphertext: ByteArray): ByteArray {
    requireSymmetricKey(key)
    if (nonce.size != NONCE_SIZE) throw SecureMailException("加密随机数长度无效")
    return try {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
      cipher.updateAAD(aad)
      cipher.doFinal(ciphertext)
    } catch (error: GeneralSecurityException) {
      throw SecureMailException("邮件密文完整性校验失败，或解密密钥不匹配", error)
    }
  }

  fun requireKey(key: ByteArray, label: String) {
    if (key.size != KEY_SIZE) throw SecureMailException("$label 长度无效")
  }

  fun requireSymmetricKey(key: ByteArray) {
    if (key.size != 32) throw SecureMailException("对称密钥长度无效")
  }

  private const val HEX = "0123456789abcdef"
}
