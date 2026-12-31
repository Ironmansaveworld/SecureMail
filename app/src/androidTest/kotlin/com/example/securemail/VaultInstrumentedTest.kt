package com.example.securemail

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.securemail.core.SecureMailException
import com.example.securemail.data.AndroidKeystoreVaultCipher
import com.example.securemail.data.SecureMailEngine
import com.example.securemail.data.VaultState
import com.example.securemail.data.VaultStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class VaultInstrumentedTest {
  private val now = 1_800_000_000_000L
  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    if (keyStore.containsAlias(TEST_ALIAS)) keyStore.deleteEntry(TEST_ALIAS)
    context.getSharedPreferences(TEST_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun androidKeystoreCipherUsesRandomIvAndAuthenticatesCiphertext() {
    val cipher = AndroidKeystoreVaultCipher(TEST_ALIAS)
    val plaintext = "密邮端到端加密保险库测试".toByteArray(Charsets.UTF_8)
    val first = cipher.encrypt(plaintext)
    val second = cipher.encrypt(plaintext)
    assertFalse(first.contentEquals(second))
    assertFalse(String(first, Charsets.ISO_8859_1).contains("密邮"))
    assertTrue(plaintext.contentEquals(cipher.decrypt(first)))
    assertTrue(plaintext.contentEquals(cipher.decrypt(second)))

    val tampered = first.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
    assertThrows(SecureMailException::class.java) { cipher.decrypt(tampered) }
    val truncated = first.copyOf(first.size - 1)
    assertThrows(SecureMailException::class.java) { cipher.decrypt(truncated) }
  }

  @Test
  fun vaultStorePersistsOnlyCiphertextAndRestoresTheDemoState() {
    val cipher = AndroidKeystoreVaultCipher(TEST_ALIAS)
    val preferences = context.getSharedPreferences(TEST_PREFS, Context.MODE_PRIVATE)
    val store = VaultStore(preferences, cipher)
    val state = SecureMailEngine { now }.loadDemo(VaultState.EMPTY, now)
    store.save(state)

    val raw = preferences.getString(VaultStore.VAULT_KEY, null)
    assertTrue(raw != null && raw.isNotBlank())
    assertFalse(raw!!.contains("linxia@securemail.local"))
    assertFalse(raw.contains("季度安全评审结论"))
    assertFalse(raw.contains("PRIVATE KEY"))

    val restored = store.load()!!
    assertEquals(state.activeProfileId, restored.activeProfileId)
    assertEquals(state.profiles.map { it.email }, restored.profiles.map { it.email })
    assertEquals(state.contacts.size, restored.contacts.size)
    assertEquals(state.inbox.map { it.id }, restored.inbox.map { it.id })
    assertEquals(state.sent.map { it.id }, restored.sent.map { it.id })
    assertTrue(state.inbox.first().receipt.encode() == restored.inbox.first().receipt.encode())
  }

  companion object {
    private const val TEST_ALIAS = "securemail.instrumented.test.vault"
    private const val TEST_PREFS = "securemail_instrumented_test_vault"
  }
}
