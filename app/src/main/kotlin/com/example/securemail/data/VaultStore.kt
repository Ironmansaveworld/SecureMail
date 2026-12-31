package com.example.securemail.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.securemail.core.SecureMailException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultCipher {
  fun encrypt(plaintext: ByteArray): ByteArray
  fun decrypt(ciphertext: ByteArray): ByteArray
}

/**
 * AES-256-GCM key held by Android Keystore (hardware-backed where the device offers it).
 * The key never enters the app process; only IV + ciphertext are persisted.
 */
class AndroidKeystoreVaultCipher(
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : VaultCipher {
  override fun encrypt(plaintext: ByteArray): ByteArray {
    try {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
      val iv = cipher.iv
      val sealed = cipher.doFinal(plaintext)
      if (iv.isEmpty() || iv.size > 255) throw SecureMailException("本地密钥生成的随机数无效")
      val output = ByteArray(1 + iv.size + sealed.size)
      output[0] = iv.size.toByte()
      iv.copyInto(output, 1)
      sealed.copyInto(output, 1 + iv.size)
      return output
    } catch (error: GeneralSecurityException) {
      throw SecureMailException("本地保险库加密失败", error)
    }
  }

  override fun decrypt(ciphertext: ByteArray): ByteArray {
    if (ciphertext.size < 1 + 12 + 16) throw SecureMailException("本地保险库密文格式无效")
    val ivLength = ciphertext[0].toInt() and 0xff
    if (ivLength <= 0 || 1 + ivLength + 16 > ciphertext.size) throw SecureMailException("本地保险库密文格式无效")
    val iv = ciphertext.copyOfRange(1, 1 + ivLength)
    val sealed = ciphertext.copyOfRange(1 + ivLength, ciphertext.size)
    try {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
      return cipher.doFinal(sealed)
    } catch (error: GeneralSecurityException) {
      throw SecureMailException("本地保险库解密失败", error)
    }
  }

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
    val specification = KeyGenParameterSpec.Builder(
      keyAlias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .setRandomizedEncryptionRequired(true)
      .build()
    generator.init(specification)
    return generator.generateKey()
  }

  companion object {
    const val DEFAULT_KEY_ALIAS = "securemail.vault.v1"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}

/** Persists the vault as a single AES-GCM ciphertext in private SharedPreferences. */
class VaultStore(
  private val preferences: SharedPreferences,
  private val cipher: VaultCipher,
) {
  constructor(context: Context, cipher: VaultCipher) : this(
    context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    cipher,
  )

  /** Returns null before the first identity exists. Throws if the blob is damaged. */
  fun load(): VaultState? {
    val encoded = preferences.getString(VAULT_KEY, null) ?: return null
    val encrypted = try {
      Base64.getDecoder().decode(encoded)
    } catch (error: IllegalArgumentException) {
      throw SecureMailException("本地保险库编码损坏", error)
    }
    return VaultCodec.decode(cipher.decrypt(encrypted))
  }

  fun save(state: VaultState) {
    val encrypted = cipher.encrypt(VaultCodec.encode(state))
    val written = preferences.edit()
      .putString(VAULT_KEY, Base64.getEncoder().encodeToString(encrypted))
      .commit()
    if (!written) throw SecureMailException("本地保险库写入失败")
  }

  companion object {
    const val PREFERENCES_NAME = "securemail_vault"
    const val VAULT_KEY = "vault_v1"
  }
}
