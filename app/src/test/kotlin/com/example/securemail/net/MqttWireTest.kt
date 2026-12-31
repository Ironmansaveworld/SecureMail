package com.example.securemail.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MqttWireTest {
  private fun parsePacket(encoded: ByteArray): Pair<MqttPacket, Int> {
    val first = encoded[0].toInt() and 0xff
    var offset = 1
    var multiplier = 1
    var length = 0
    while (true) {
      val value = encoded[offset++].toInt() and 0xff
      length += (value and 0x7f) * multiplier
      if ((value and 0x80) == 0) break
      multiplier *= 128
    }
    val body = encoded.copyOfRange(offset, offset + length)
    return MqttPacket((first ushr 4) and 0x0f, first and 0x0f, body) to (offset + length)
  }

  @Test
  fun remainingLengthMatchesMqttExamples() {
    assertArrayEquals(byteArrayOf(0), MqttWire.encodeRemainingLength(0))
    assertArrayEquals(byteArrayOf(127), MqttWire.encodeRemainingLength(127))
    assertArrayEquals(byteArrayOf(0x80.toByte(), 0x01), MqttWire.encodeRemainingLength(128))
    assertArrayEquals(byteArrayOf(0xff.toByte(), 0x7f), MqttWire.encodeRemainingLength(16_383))
    assertArrayEquals(byteArrayOf(0x80.toByte(), 0x80.toByte(), 0x01), MqttWire.encodeRemainingLength(16_384))
    assertArrayEquals(
      byteArrayOf(0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x7f),
      MqttWire.encodeRemainingLength(268_435_455),
    )
  }

  @Test
  fun connectPacketUsesMqtt311AndCleanSession() {
    val bytes = MqttWire.encodeConnect("sm-test-client", cleanSession = true, keepAliveSeconds = 60)
    val (packet, consumed) = parsePacket(bytes)
    assertEquals(MqttWire.TYPE_CONNECT, packet.type)
    assertEquals(0, packet.flags)
    assertEquals(bytes.size, consumed)
    val text = String(packet.body, Charsets.ISO_8859_1)
    assertTrue(text.contains("MQTT"))
    assertEquals(MqttWire.PROTOCOL_LEVEL, packet.body[6].toInt() and 0xff)
    assertEquals(0x02, packet.body[7].toInt() and 0xff)
  }

  @Test
  fun publishRoundTripsTopicPayloadQosAndRetain() {
    val payload = ByteArray(6_000) { index -> (index % 251).toByte() }
    val bytes = MqttWire.encodePublish(
      topic = "securemail/v1/abc/e/def/0",
      payload = payload,
      qos = 1,
      retain = true,
      packetId = 42,
    )
    val (packet, consumed) = parsePacket(bytes)
    assertEquals(MqttWire.TYPE_PUBLISH, packet.type)
    assertEquals(bytes.size, consumed)
    val publish = MqttWire.decodePublish(packet)
    assertEquals("securemail/v1/abc/e/def/0", publish.topic)
    assertEquals(1, publish.qos)
    assertTrue(publish.retain)
    assertEquals(42, publish.packetId)
    assertArrayEquals(payload, publish.payload)
  }

  @Test
  fun qosZeroPublishHasNoPacketIdAndCanClearRetainedMessages() {
    val bytes = MqttWire.encodePublish("topic", ByteArray(0), qos = 0, retain = true)
    val (packet, _) = parsePacket(bytes)
    val publish = MqttWire.decodePublish(packet)
    assertEquals(0, publish.qos)
    assertNull(publish.packetId)
    assertTrue(publish.retain)
    assertEquals(0, publish.payload.size)

    val clear = MqttWire.encodePublish("topic", ByteArray(0), qos = 1, retain = true, packetId = 7)
    val (clearPacket, _) = parsePacket(clear)
    val clearPublish = MqttWire.decodePublish(clearPacket)
    assertEquals(7, clearPublish.packetId)
    assertEquals(0, clearPublish.payload.size)
    assertTrue(clearPublish.retain)
  }

  @Test
  fun subscribeAndAckPacketsDecode() {
    val subscribe = MqttWire.encodeSubscribe(9, "securemail/v1/abc/#", 1)
    val (subPacket, _) = parsePacket(subscribe)
    assertEquals(MqttWire.TYPE_SUBSCRIBE, subPacket.type)
    assertEquals(0x02, subPacket.flags)
    assertEquals(9, ((subPacket.body[0].toInt() and 0xff) shl 8) or (subPacket.body[1].toInt() and 0xff))

    val ack = MqttWire.encodePubAck(77)
    val (ackPacket, _) = parsePacket(ack)
    assertEquals(MqttWire.TYPE_PUBACK, ackPacket.type)
    assertEquals(77, MqttWire.decodePubAck(ackPacket))

    val ping = parsePacket(MqttWire.encodePingReq()).first
    assertEquals(MqttWire.TYPE_PINGREQ, ping.type)
    assertEquals(0, ping.body.size)
    assertFalse(parsePacket(MqttWire.encodeDisconnect()).first.type == MqttWire.TYPE_PINGREQ)
  }
}
