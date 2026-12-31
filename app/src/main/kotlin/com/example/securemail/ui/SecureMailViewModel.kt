package com.example.securemail.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.SecureMailException
import com.example.securemail.data.AndroidKeystoreVaultCipher
import com.example.securemail.data.SecureMailEngine
import com.example.securemail.data.VaultState
import com.example.securemail.data.VaultStore

fun Throwable.userMessage(): String =
  message?.takeIf { it.isNotBlank() } ?: "操作失败，请重试"

class SecureMailViewModel(application: Application) : AndroidViewModel(application) {
  data class UiMessage(val id: Long, val text: String)

  private val store = VaultStore(application, AndroidKeystoreVaultCipher())
  private val engine = SecureMailEngine()
  private var loadError: String? = null

  private var _vault by mutableStateOf(loadInitial())
  private var _message by mutableStateOf<UiMessage?>(null)
  private var nextMessageId = 0L

  val vault: VaultState get() = _vault
  val message: UiMessage? get() = _message
  val activeProfile: LocalProfile? get() = _vault.activeProfile ?: _vault.profiles.firstOrNull()

  init {
    loadError?.let { showMessage(it) }
  }

  private fun loadInitial(): VaultState = try {
    store.load() ?: VaultState.EMPTY
  } catch (_: Exception) {
    loadError = "本地保险库无法解密，已重新初始化"
    VaultState.EMPTY
  }

  fun showMessage(text: String) {
    if (text.isBlank()) return
    nextMessageId += 1
    _message = UiMessage(nextMessageId, text)
  }

  fun consumeMessage(id: Long) {
    if (_message?.id == id) _message = null
  }

  fun createIdentity(displayName: String, email: String): Result<Unit> =
    mutate { engine.createProfile(it, displayName, email) }

  fun loadDemo(): Result<Unit> = mutate { engine.loadDemo(it) }

  fun switchProfile(profileId: String): Result<Unit> = mutate { engine.setActive(it, profileId) }

  fun addContact(inviteCode: String): Result<Unit> = mutateActive { state, owner ->
    engine.addContact(state, owner.email, inviteCode)
  }

  fun verifyContact(contactEmail: String): Result<Unit> = mutateActive { state, owner ->
    engine.verifyContact(state, owner.email, contactEmail)
  }

  fun sendMail(recipientEmail: String, subject: String, body: String): Result<String> = runCatching {
    val owner = requireActive()
    val outcome = engine.send(_vault, owner.email, recipientEmail, subject, body)
    store.save(outcome.state)
    _vault = outcome.state
    outcome.sentId
  }

  fun importEnvelope(envelopeCode: String): Result<Boolean> = runCatching {
    val owner = requireActive()
    val outcome = engine.importEnvelope(_vault, owner.email, envelopeCode)
    store.save(outcome.state)
    _vault = outcome.state
    outcome.duplicate
  }

  fun importReceipt(sentId: String, receiptCode: String): Result<Unit> = mutateActive { state, owner ->
    engine.importReceipt(state, owner.email, sentId, receiptCode)
  }

  fun markRead(messageId: String) {
    val owner = activeProfile ?: return
    val next = engine.markRead(_vault, owner.email, messageId)
    if (next === _vault) return
    try {
      store.save(next)
      _vault = next
    } catch (error: Exception) {
      showMessage(error.userMessage())
    }
  }

  private fun mutate(block: (VaultState) -> VaultState): Result<Unit> = runCatching {
    val next = block(_vault)
    store.save(next)
    _vault = next
  }

  private fun mutateActive(block: (VaultState, LocalProfile) -> VaultState): Result<Unit> = runCatching {
    val owner = requireActive()
    val next = block(_vault, owner)
    store.save(next)
    _vault = next
  }

  private fun requireActive(): LocalProfile =
    activeProfile ?: throw SecureMailException("当前身份不存在")
}
