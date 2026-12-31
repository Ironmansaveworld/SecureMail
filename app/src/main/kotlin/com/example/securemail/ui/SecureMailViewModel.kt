package com.example.securemail.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.Receipt
import com.example.securemail.core.SecureMailException
import com.example.securemail.data.AndroidKeystoreVaultCipher
import com.example.securemail.data.RelaySettingsStore
import com.example.securemail.data.SecureMailEngine
import com.example.securemail.data.VaultState
import com.example.securemail.data.VaultStore
import com.example.securemail.net.RelayConfig
import com.example.securemail.net.RelayKind
import com.example.securemail.net.RelayProtocol
import com.example.securemail.net.RelaySession
import com.example.securemail.net.RelayTransfer
import com.example.securemail.net.isLocalNetworkHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

fun Throwable.userMessage(): String =
  message?.takeIf { it.isNotBlank() } ?: "操作失败，请重试"

/** Observable state of the internet relay connection and the last sync result. */
data class RelayState(
  val host: String = RelayConfig.DEFAULT_HOST,
  val port: Int = RelayConfig.DEFAULT_PORT,
  val tls: Boolean = RelayConfig.DEFAULT_TLS,
  val syncing: Boolean = false,
  val connected: Boolean = false,
  val lastSyncAt: Long? = null,
  val lastError: String? = null,
  val lastEnvelopeCount: Int = 0,
  val lastReceiptCount: Int = 0,
)

private data class RelayOutbound(
  val mailboxToken: String,
  val kind: RelayKind,
  val code: String,
)

private data class RelayPlan(
  val envelopes: Int,
  val receipts: Int,
  val outbound: List<RelayOutbound>,
)

class SecureMailViewModel(application: Application) : AndroidViewModel(application) {
  data class UiMessage(val id: Long, val text: String)

  private val store = VaultStore(application, AndroidKeystoreVaultCipher())
  private val engine = SecureMailEngine()
  private val relaySettings = RelaySettingsStore(application)
  private val syncMutex = Mutex()
  private var loadError: String? = null

  private var _vault by mutableStateOf(loadInitial())
  private var _message by mutableStateOf<UiMessage?>(null)
  private var _relay by mutableStateOf(
    relaySettings.load().let { RelayState(host = it.host, port = it.port, tls = it.tls) },
  )
  private var nextMessageId = 0L

  val vault: VaultState get() = _vault
  val message: UiMessage? get() = _message
  val relay: RelayState get() = _relay
  val activeProfile: LocalProfile? get() = _vault.activeProfile ?: _vault.profiles.firstOrNull()

  init {
    loadError?.let { showMessage(it) }
    viewModelScope.launch {
      while (isActive) {
        if (activeProfile != null) syncNow(silent = true)
        delay(SYNC_INTERVAL_MS)
      }
    }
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
    .also { if (it.isSuccess) requestSync() }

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
    requestSync()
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

  /** Schedule an internet relay sync; [silent] hides background success/failure notices. */
  fun requestSync(silent: Boolean = true) {
    viewModelScope.launch { syncNow(silent) }
  }

  fun saveRelaySettings(host: String, port: Int, tls: Boolean): Result<Unit> = runCatching {
    val config = RelayConfig(host, port, tls).validated()
    relaySettings.save(config)
    _relay = _relay.copy(
      host = config.host,
      port = config.port,
      tls = config.tls,
      connected = false,
      lastError = null,
    )
    requestSync()
  }

  /**
   * One full internet exchange for the active identity:
   *  1. collect retained envelope/receipt chunks for this identity's mailbox;
   *  2. verify+decrypt imported envelopes and verify receipts locally;
   *  3. upload fresh receipts and any still-unacknowledged external envelopes;
   *  4. clear consumed chunks from the untrusted broker.
   */
  private suspend fun syncNow(silent: Boolean): Boolean = syncMutex.withLock {
    val owner = activeProfile ?: return@withLock false
    val config = relaySettings.load()
    val missingLocalNetworkPermission =
      Build.VERSION.SDK_INT >= 37 &&
        isLocalNetworkHost(config.host) &&
        getApplication<Application>().checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) !=
        PackageManager.PERMISSION_GRANTED
    if (missingLocalNetworkPermission) {
      val text = "需要允许本地网络访问，才能连接局域网内的自建中继"
      _relay = _relay.copy(
        host = config.host,
        port = config.port,
        tls = config.tls,
        syncing = false,
        connected = false,
        lastError = text,
      )
      if (!silent) showMessage(text)
      return@withLock false
    }
    _relay = _relay.copy(
      host = config.host,
      port = config.port,
      tls = config.tls,
      syncing = true,
      lastError = null,
    )
    val token = RelayProtocol.mailboxToken(owner.toBundle())
    try {
      val plan = withContext(Dispatchers.IO) {
        RelaySession.connect(config).use { session ->
          session.subscribe(RelayProtocol.mailboxFilter(token))
          val messages = session.collect(quietMillis = QUIET_MS, maxMillis = COLLECT_MS)
          val transfers = RelayProtocol.collectTransfers(messages, token)
          val result = withContext(Dispatchers.Main) { applyRelayTransfers(owner.email, transfers) }
          result.outbound.forEach { item ->
            session.publishCode(item.mailboxToken, item.kind, item.code)
          }
          transfers.forEach { session.clearTransfer(token, it) }
          result
        }
      }
      _relay = _relay.copy(
        syncing = false,
        connected = true,
        lastSyncAt = System.currentTimeMillis(),
        lastError = null,
        lastEnvelopeCount = plan.envelopes,
        lastReceiptCount = plan.receipts,
      )
      if (!silent) {
        showMessage("互联网同步完成：新邮件 ${plan.envelopes} 封，回执 ${plan.receipts} 份")
      }
      true
    } catch (error: CancellationException) {
      _relay = _relay.copy(syncing = false)
      throw error
    } catch (error: Exception) {
      val text = error.userMessage()
      _relay = _relay.copy(syncing = false, connected = false, lastError = text)
      if (!silent) showMessage("互联网同步失败：$text")
      false
    }
  }

  /**
   * Runs on the main thread. Returns receipts to publish and external envelopes that are
   * still waiting for a verified receipt (so a later sync can retry them idempotently).
   */
  private fun applyRelayTransfers(ownerEmail: String, transfers: List<RelayTransfer>): RelayPlan {
    val owner = _vault.profileByEmail(ownerEmail) ?: return RelayPlan(0, 0, emptyList())
    var state = _vault
    var envelopes = 0
    var receipts = 0
    val outbound = mutableListOf<RelayOutbound>()

    for (transfer in transfers) {
      when (transfer.kind) {
        RelayKind.ENVELOPE -> {
          try {
            val outcome = engine.importEnvelope(state, owner.email, transfer.code)
            if (outcome.state !== state) state = outcome.state
            if (!outcome.duplicate) envelopes += 1
            val received = state.inbox.firstOrNull {
              it.ownerEmail == owner.email && it.id == outcome.messageId
            }
            if (received != null && state.profiles.none { it.email == received.senderEmail }) {
              outbound += RelayOutbound(
                mailboxToken = RelayProtocol.mailboxToken(received.senderBundle),
                kind = RelayKind.RECEIPT,
                code = received.receipt.encode(),
              )
            }
          } catch (_: Exception) {
            // Invalid or forged transfer: the protocol refused it, so drop the broker chunks.
          }
        }

        RelayKind.RECEIPT -> {
          try {
            val messageId = Receipt.decode(transfer.code).messageId
            val before = state.sent.firstOrNull {
              it.ownerEmail == owner.email && it.id == messageId
            }
            val next = engine.importReceipt(state, owner.email, transfer.code)
            if (next !== state) state = next
            if (before != null && before.receipt == null) receipts += 1
          } catch (_: Exception) {
            // Not a valid receipt for this sender: ignore it.
          }
        }
      }
    }

    val pending = state.sent.filter { mail ->
      mail.ownerEmail == owner.email &&
        mail.receipt == null &&
        state.profiles.none { it.email == mail.recipientEmail }
    }
    pending.forEach { mail ->
      outbound += RelayOutbound(
        mailboxToken = RelayProtocol.mailboxToken(mail.recipientBundle),
        kind = RelayKind.ENVELOPE,
        code = mail.envelope.encode(),
      )
    }

    if (state !== _vault) {
      store.save(state)
      _vault = state
    }
    return RelayPlan(envelopes, receipts, outbound)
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

  companion object {
    private const val SYNC_INTERVAL_MS = 15_000L
    private const val QUIET_MS = 3_000L
    private const val COLLECT_MS = 25_000L
  }
}
