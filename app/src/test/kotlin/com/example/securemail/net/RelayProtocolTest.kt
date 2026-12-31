package com.example.securemail.net

import com.example.securemail.core.ENVELOPE_CODE_PREFIX
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.RECEIPT_CODE_PREFIX
import com.example.securemail.core.SecureMailException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class RelayProtocolTest {
  private fun profile(seed: String): LocalProfile = LocalProfile.create(
    displayName = "User $seed",
    email = "$seed@example.com",
    createdAt = 1_800_000_000_000L,
    id = "id-$seed",
  )

  private fun fakeEnvelopeCode(length: Int): String =
    ENVELOPE_CODE_PREFIX + "A".repeat(length - ENVELOPE_CODE_PREFIX.length)

  @Test
  fun mailboxTokenIsDeterministicPerIdentityAndOpaque() {
    val alice = profile("alice").toBundle()
    val bob = profile("bob").toBundle()
    val token = RelayProtocol.mailboxToken(alice)
    assertEquals(token, RelayProtocol.mailboxToken(alice))
    assertNotEquals(token, RelayProtocol.mailboxToken(bob))
    assertTrue(token.matches(Regex("[0-9a-f]{32}")))
    assertFalse(token.contains("alice"))
  }

  @Test
  fun longEnvelopeIsSplitIntoBoundedChunksAndReassembled() {
    val code = fakeEnvelopeCode(20_000)
    val frames = RelayProtocol.split(code, RelayKind.ENVELOPE)
    assertEquals(4, frames.size)
    frames.forEach { frame ->
      assertTrue(frame.toByteArray(Charsets.UTF_8).size <= 8_192)
    }
    val token = "a".repeat(32)
    val id = RelayProtocol.transferId(code)
    val messages = frames.mapIndexed { index, frame ->
      RelayMessage(RelayProtocol.topic(token, RelayKind.ENVELOPE, id, index), frame.toByteArray())
    }
    val transfers = RelayProtocol.collectTransfers(messages, token)
    assertEquals(1, transfers.size)
    assertEquals(code, transfers.single().code)
    assertEquals(4, transfers.single().chunkCount)
    assertEquals(RelayKind.ENVELOPE, transfers.single().kind)
  }

  @Test
  fun receiptAndEnvelopeTransfersCanBeCollectedTogether() {
    val token = "b".repeat(32)
    val envelope = fakeEnvelopeCode(12_000)
    val receipt = RECEIPT_CODE_PREFIX + "B".repeat(7_000 - RECEIPT_CODE_PREFIX.length)
    val messages = mutableListOf<RelayMessage>()
    listOf(
      RelayKind.ENVELOPE to envelope,
      RelayKind.RECEIPT to receipt,
    ).forEach { (kind, code) ->
      val id = RelayProtocol.transferId(code)
      RelayProtocol.split(code, kind).forEachIndexed { index, frame ->
        messages += RelayMessage(RelayProtocol.topic(token, kind, id, index), frame.toByteArray())
      }
    }
    val transfers = RelayProtocol.collectTransfers(messages.shuffled(), token)
    assertEquals(2, transfers.size)
    assertEquals(setOf(envelope, receipt), transfers.map { it.code }.toSet())
  }

  @Test
  fun incompleteTransferIsNotReturnedUntilAllChunksArrive() {
    val token = "c".repeat(32)
    val code = fakeEnvelopeCode(13_000)
    val id = RelayProtocol.transferId(code)
    val messages = RelayProtocol.split(code, RelayKind.ENVELOPE).mapIndexed { index, frame ->
      RelayMessage(RelayProtocol.topic(token, RelayKind.ENVELOPE, id, index), frame.toByteArray())
    }
    val partial = messages.dropLast(1)
    assertTrue(RelayProtocol.collectTransfers(partial, token).isEmpty())
    assertEquals(1, RelayProtocol.collectTransfers(messages, token).size)
  }

  @Test
  fun tamperedOrMisroutedChunksAreRejected() {
    val token = "d".repeat(32)
    val code = fakeEnvelopeCode(7_000)
    val id = RelayProtocol.transferId(code)
    val messages = RelayProtocol.split(code, RelayKind.ENVELOPE).mapIndexed { index, frame ->
      RelayMessage(RelayProtocol.topic(token, RelayKind.ENVELOPE, id, index), frame.toByteArray())
    }.toMutableList()
    // Change chunk data without changing the transfer id: the final hash check must fail.
    val frame = RelayProtocol.decodeFrame(String(messages[1].payload, Charsets.UTF_8))
    val tampered = RelayProtocol.encodeFrame(frame.copy(data = "Z" + frame.data.drop(1)))
    messages[1] = RelayMessage(messages[1].topic, tampered.toByteArray())
    assertTrue(RelayProtocol.collectTransfers(messages, token).isEmpty())

    // Correct data, but routed under another mailbox token.
    val correct = RelayProtocol.split(code, RelayKind.ENVELOPE).mapIndexed { index, frameText ->
      RelayMessage(RelayProtocol.topic(token, RelayKind.ENVELOPE, id, index), frameText.toByteArray())
    }
    assertTrue(RelayProtocol.collectTransfers(correct, "e".repeat(32)).isEmpty())
  }

  @Test
  fun malformedFramesAndOversizedPayloadsAreRejected() {
    assertThrows(SecureMailException::class.java) { RelayProtocol.decodeFrame("SMRELAY1|1|E|bad") }
    assertThrows(SecureMailException::class.java) {
      RelayProtocol.decodeFrame("SMRELAY1|1|E|${"a".repeat(32)}|0|1|1|")
    }
    val longData = "A".repeat(RelayProtocol.MAX_CHUNK_CHARS + 1)
    assertThrows(SecureMailException::class.java) {
      RelayProtocol.decodeFrame("SMRELAY1|1|E|${"a".repeat(32)}|0|1|${longData.length}|$longData")
    }
    assertThrows(SecureMailException::class.java) {
      RelayProtocol.split("SMID1.abc", RelayKind.ENVELOPE)
    }
  }
}
