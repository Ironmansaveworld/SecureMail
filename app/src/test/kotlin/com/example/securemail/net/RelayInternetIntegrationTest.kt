package com.example.securemail.net

import com.example.securemail.core.LocalProfile
import com.example.securemail.core.SecureMailProtocol
import com.example.securemail.data.SecureMailEngine
import com.example.securemail.data.VaultState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

/**
 * Opt-in integration test against a real MQTT relay. Enable with:
 *   SECUREMAIL_RELAY_TEST=1 .\gradlew.bat testDebugUnitTest --tests ...
 *
 * By default it uses the public broker. To point it at a self-hosted relay, also set
 * SECUREMAIL_RELAY_HOST, SECUREMAIL_RELAY_PORT and SECUREMAIL_RELAY_TLS (true/false).
 *
 * It models two independent devices/processes: the "sender" publishes an envelope and the
 * "receiver" fetches it through a separate connection, then publishes its signed receipt
 * back. Nothing is shared between the two sides except the configured broker.
 */
class RelayInternetIntegrationTest {
  private fun collect(config: RelayConfig, token: String): List<RelayTransfer> {
    RelaySession.connect(config).use { session ->
      session.subscribe(RelayProtocol.mailboxFilter(token))
      val messages = session.collect(quietMillis = 2_000, maxMillis = 10_000)
      return RelayProtocol.collectTransfers(messages, token)
    }
  }

  @Test
  fun internetRelayRoundTripCarriesEncryptedEnvelopeAndVerifiedReceipt() {
    assumeTrue("set SECUREMAIL_RELAY_TEST=1 to run", System.getenv("SECUREMAIL_RELAY_TEST") == "1")
    val config = RelayConfig(
      host = System.getenv("SECUREMAIL_RELAY_HOST") ?: RelayConfig.DEFAULT_HOST,
      port = System.getenv("SECUREMAIL_RELAY_PORT")?.toIntOrNull() ?: RelayConfig.DEFAULT_PORT,
      tls = System.getenv("SECUREMAIL_RELAY_TLS")?.toBooleanStrictOrNull() ?: RelayConfig.DEFAULT_TLS,
    ).validated()
    val now = System.currentTimeMillis()
    val engine = SecureMailEngine { now }
    val runId = UUID.randomUUID().toString().take(8)
    val aliceEmail = "alice-$runId@example.com"
    val bobEmail = "bob-$runId@example.com"

    var aliceState = engine.createProfile(VaultState.EMPTY, "Alice Relay", aliceEmail, now - 10_000, "alice-$runId")
    val bob = LocalProfile.create("Bob Relay", bobEmail, now - 9_000, "bob-$runId")
    aliceState = engine.addContact(aliceState, aliceEmail, bob.toBundle().encode(), now - 8_000)
    val sent = engine.send(
      aliceState,
      aliceEmail,
      bobEmail,
      "互联网跨端测试",
      "只有 Bob 能解密并通过公网中继回执。",
      now,
      "relay-$runId",
    )
    assertEquals("互联网跨端测试", sent.state.sent.single().subject)
    val envelopeCode = sent.state.sent.single().envelope.encode()

    val bobToken = RelayProtocol.mailboxToken(bob.toBundle())
    val aliceToken = RelayProtocol.mailboxToken(aliceState.profileByEmail(aliceEmail)!!.toBundle())

    // Sender device uploads the encrypted envelope to Bob's mailbox.
    RelaySession.connect(config).use { session ->
      session.publishCode(bobToken, RelayKind.ENVELOPE, envelopeCode)
    }

    // Receiver device fetches it through an independent connection and verifies it.
    val received = collect(config, bobToken)
    assertEquals(1, received.size)
    val bobState = VaultState(profiles = listOf(bob), activeProfileId = bob.id)
    val imported = engine.importEnvelope(bobState, bobEmail, received.single().code, now + 1_000)
    assertEquals(1, imported.state.inbox.size)
    assertTrue(imported.state.inbox.single().body.contains("只有 Bob 能解密"))
    val receiptCode = imported.state.inbox.single().receipt.encode()

    // Receiver signs and uploads the receipt to Alice's mailbox.
    RelaySession.connect(config).use { session ->
      session.publishCode(aliceToken, RelayKind.RECEIPT, receiptCode)
    }

    // Sender device fetches and verifies the receipt through a third connection.
    val receipts = collect(config, aliceToken)
    assertEquals(1, receipts.size)
    val withReceipt = engine.importReceipt(sent.state, aliceEmail, receipts.single().code)
    val storedSent = withReceipt.sent.single()
    assertNotNull(storedSent.receipt)
    assertTrue(
      SecureMailProtocol.verifyReceipt(
        storedSent.receipt!!,
        storedSent.envelope,
        storedSent.recipientBundle,
        aliceEmail,
      ),
    )

    // Best-effort cleanup; public brokers may rate-limit a burst of new connections.
    runCatching {
      RelaySession.connect(config).use { session ->
        received.forEach { session.clearTransfer(bobToken, it) }
        receipts.forEach { session.clearTransfer(aliceToken, it) }
      }
    }
  }
}
