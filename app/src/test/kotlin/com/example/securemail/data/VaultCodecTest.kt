package com.example.securemail.data

import com.example.securemail.core.SecureMailException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class VaultCodecTest {
  private val now = 1_800_000_000_000L

  @Test
  fun emptyVaultRoundTrips() {
    val state = VaultState.EMPTY
    val decoded = VaultCodec.decode(VaultCodec.encode(state))
    assertEquals(state, decoded)
    assertNull(decoded.activeProfileId)
    assertTrue(decoded.profiles.isEmpty())
  }

  @Test
  fun emptyActiveProfileIdSurvivesRoundTrip() {
    val state = VaultState(
      activeProfileId = null,
      profiles = listOf(com.example.securemail.core.LocalProfile.create("测试", "test@example.com", now, "p1")),
    )
    val decoded = VaultCodec.decode(VaultCodec.encode(state))
    assertNull(decoded.activeProfileId)
    assertEquals("p1", decoded.profiles.single().id)
  }

  @Test
  fun fullDemoVaultRoundTripsLosslessly() {
    val state = SecureMailEngine { now }.loadDemo(VaultState.EMPTY, now)
    val encoded = VaultCodec.encode(state)
    val decoded = VaultCodec.decode(encoded)
    assertEquals(state.activeProfileId, decoded.activeProfileId)
    assertEquals(state.profiles.map { it.id }, decoded.profiles.map { it.id })
    assertEquals(state.profiles.map { it.email }, decoded.profiles.map { it.email })
    assertEquals(state.profiles.map { it.displayName }, decoded.profiles.map { it.displayName })
    state.profiles.zip(decoded.profiles).forEach { (original, copy) ->
      assertArrayEquals(original.signingPrivateKey, copy.signingPrivateKey)
      assertArrayEquals(original.signingPublicKey, copy.signingPublicKey)
      assertArrayEquals(original.encryptionPrivateKey, copy.encryptionPrivateKey)
      assertArrayEquals(original.encryptionPublicKey, copy.encryptionPublicKey)
      assertArrayEquals(original.bundleSignature, copy.bundleSignature)
    }
    assertEquals(state.contacts.map { Triple(it.ownerEmail, it.email, it.trust) }, decoded.contacts.map { Triple(it.ownerEmail, it.email, it.trust) })
    assertEquals(state.inbox.map { Triple(it.ownerEmail, it.id, it.subject) }, decoded.inbox.map { Triple(it.ownerEmail, it.id, it.subject) })
    assertEquals(state.inbox.map { it.receipt.encode() }, decoded.inbox.map { it.receipt.encode() })
    assertEquals(state.sent.map { it.receipt?.encode() }, decoded.sent.map { it.receipt?.encode() })
    assertEquals(state.inbox.map { it.body }, decoded.inbox.map { it.body })
    assertEquals(state.sent.map { it.envelope.encode() }, decoded.sent.map { it.envelope.encode() })
    assertArrayEquals(encoded, VaultCodec.encode(decoded))
  }

  @Test
  fun multibytePipesAndNewlinesInMailContentRoundTrip() {
    var state = SecureMailEngine { now }.loadDemo(VaultState.EMPTY, now)
    val lin = SecureMailEngine.DEMO_LIN_EMAIL
    state = SecureMailEngine { now }.send(
      state,
      lin,
      SecureMailEngine.DEMO_ZHOU_EMAIL,
      "含分隔符 | 的主题",
      "第一行\n第二行 | 竖线\n\n第四行 🔐 结束",
      now + 1000,
    ).state
    val decoded = VaultCodec.decode(VaultCodec.encode(state))
    val mail = decoded.sentFor(lin).first()
    assertEquals("含分隔符 | 的主题", mail.subject)
    assertEquals("第一行\n第二行 | 竖线\n\n第四行 🔐 结束", mail.body)
  }

  @Test
  fun corruptedOrTruncatedVaultsAreRejected() {
    val state = SecureMailEngine { now }.loadDemo(VaultState.EMPTY, now)
    val text = String(VaultCodec.encode(state), StandardCharsets.UTF_8)
    assertThrows(SecureMailException::class.java) {
      VaultCodec.decode("NOT-A-VAULT\n".toByteArray(StandardCharsets.UTF_8))
    }
    assertThrows(SecureMailException::class.java) {
      VaultCodec.decode(text.replace("SMVAULT1", "SMVAULT2").toByteArray(StandardCharsets.UTF_8))
    }
    assertThrows(SecureMailException::class.java) {
      VaultCodec.decode(text.replace("\nEND\n", "\n").toByteArray(StandardCharsets.UTF_8))
    }
    assertThrows(SecureMailException::class.java) {
      VaultCodec.decode(text.substring(0, text.length / 2).toByteArray(StandardCharsets.UTF_8))
    }
    assertThrows(SecureMailException::class.java) {
      VaultCodec.decode(text.replace("\nPROFILES\n", "\nPROFILES\nBOGUS|abc\n").toByteArray(StandardCharsets.UTF_8))
    }
  }
}
