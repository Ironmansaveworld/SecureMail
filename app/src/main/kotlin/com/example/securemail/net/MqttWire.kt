package com.example.securemail.net

import java.io.ByteArrayOutputStream

/** A decoded MQTT 3.1.1 control packet. */
data class MqttPacket(val type: Int, val flags: Int, val body: ByteArray) {
  override fun equals(other: Any?): Boolean =
    other is MqttPacket && type == other.type && flags == other.flags && body.contentEquals(other.body)

  override fun hashCode(): Int = (type * 31 + flags) * 31 + body.contentHashCode()
}

data class MqttPublish(
  val topic: String,
  val payload: ByteArray,
  val qos: Int,
  val retain: Boolean,
  val packetId: Int?,
)

/**
 * Minimal MQTT 3.1.1 packet codec. Only the subset needed by SecureMail's relay is
 * implemented: CONNECT, SUBSCRIBE, PUBLISH, PUBACK, PING and DISCONNECT.
 */
object MqttWire {
  const val TYPE_CONNECT = 1
  const val TYPE_CONNACK = 2
  const val TYPE_PUBLISH = 3
  const val TYPE_PUBACK = 4
  const val TYPE_SUBSCRIBE = 8
  const val TYPE_SUBACK = 9
  const val TYPE_PINGREQ = 12
  const val TYPE_PINGRESP = 13
  const val TYPE_DISCONNECT = 14
  const val PROTOCOL_LEVEL = 4
  private const val MAX_UTF8 = 65_535

  fun encodeConnect(
    clientId: String,
    cleanSession: Boolean = true,
    keepAliveSeconds: Int = 60,
  ): ByteArray {
    val body = ByteArrayOutputStream()
    writeUtf8(body, "MQTT")
    body.write(PROTOCOL_LEVEL)
    body.write(if (cleanSession) 0x02 else 0x00)
    body.write((keepAliveSeconds ushr 8) and 0xff)
    body.write(keepAliveSeconds and 0xff)
    writeUtf8(body, clientId)
    return packet(TYPE_CONNECT, 0, body.toByteArray())
  }

  fun encodeSubscribe(packetId: Int, topicFilter: String, qos: Int = 1): ByteArray {
    requireQos(qos)
    val body = ByteArrayOutputStream()
    writePacketId(body, packetId)
    writeUtf8(body, topicFilter)
    body.write(qos and 0xff)
    return packet(TYPE_SUBSCRIBE, 0x02, body.toByteArray())
  }

  fun encodePublish(
    topic: String,
    payload: ByteArray,
    qos: Int = 1,
    retain: Boolean = false,
    packetId: Int? = null,
    duplicate: Boolean = false,
  ): ByteArray {
    requireQos(qos)
    if (qos > 0 && packetId == null) throw IllegalArgumentException("packetId is required for QoS > 0")
    val body = ByteArrayOutputStream()
    writeUtf8(body, topic)
    if (qos > 0) writePacketId(body, packetId!!)
    body.write(payload)
    val flags = (if (duplicate) 0x08 else 0) or (qos shl 1) or (if (retain) 0x01 else 0)
    return packet(TYPE_PUBLISH, flags, body.toByteArray())
  }

  fun encodePubAck(packetId: Int): ByteArray {
    val body = ByteArrayOutputStream()
    writePacketId(body, packetId)
    return packet(TYPE_PUBACK, 0, body.toByteArray())
  }

  fun encodePingReq(): ByteArray = byteArrayOf(typeByte(TYPE_PINGREQ, 0), 0)

  fun encodeDisconnect(): ByteArray = byteArrayOf(typeByte(TYPE_DISCONNECT, 0), 0)

  fun packet(type: Int, flags: Int, body: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(body.size + 5)
    out.write(typeByte(type, flags).toInt())
    out.write(encodeRemainingLength(body.size))
    out.write(body)
    return out.toByteArray()
  }

  fun encodeRemainingLength(length: Int): ByteArray {
    require(length in 0..268_435_455) { "MQTT remaining length out of range" }
    val bytes = ArrayList<Byte>(4)
    var value = length
    do {
      var encoded = value and 0x7f
      value = value ushr 7
      if (value > 0) encoded = encoded or 0x80
      bytes += encoded.toByte()
    } while (value > 0)
    return bytes.toByteArray()
  }

  fun requirePacketId(packetId: Int): Int {
    require(packetId in 1..65_535) { "MQTT packet id out of range" }
    return packetId
  }

  fun decodePublish(packet: MqttPacket): MqttPublish {
    if (packet.type != TYPE_PUBLISH) throw MqttException("不是 PUBLISH 报文")
    val qos = (packet.flags ushr 1) and 0x03
    if (qos == 3) throw MqttException("无效的 PUBLISH QoS")
    val retain = (packet.flags and 0x01) != 0
    var offset = 0
    val topicLength = readUInt16(packet.body, offset)
    offset += 2
    if (offset + topicLength > packet.body.size) throw MqttException("PUBLISH 主题长度无效")
    val topic = String(packet.body, offset, topicLength, Charsets.UTF_8)
    offset += topicLength
    val packetId = if (qos > 0) {
      if (offset + 2 > packet.body.size) throw MqttException("PUBLISH 报文标识缺失")
      val id = readUInt16(packet.body, offset)
      offset += 2
      id
    } else {
      null
    }
    val payload = packet.body.copyOfRange(offset, packet.body.size)
    return MqttPublish(topic, payload, qos, retain, packetId)
  }

  fun decodeConnAck(packet: MqttPacket): Int {
    if (packet.type != TYPE_CONNACK || packet.body.size != 2) throw MqttException("CONNACK 报文无效")
    return packet.body[1].toInt() and 0xff
  }

  fun decodeSubAck(packet: MqttPacket): Pair<Int, List<Int>> {
    if (packet.type != TYPE_SUBACK || packet.body.size < 3) throw MqttException("SUBACK 报文无效")
    val packetId = readUInt16(packet.body, 0)
    val codes = packet.body.drop(2).map { it.toInt() and 0xff }
    return packetId to codes
  }

  fun decodePubAck(packet: MqttPacket): Int {
    if (packet.type != TYPE_PUBACK || packet.body.size != 2) throw MqttException("PUBACK 报文无效")
    return readUInt16(packet.body, 0)
  }

  fun packetIdOf(packet: MqttPacket): Int? = when (packet.type) {
    TYPE_SUBACK, TYPE_PUBACK -> if (packet.body.size >= 2) readUInt16(packet.body, 0) else null

    else -> null
  }

  private fun typeByte(type: Int, flags: Int): Byte = ((type shl 4) or (flags and 0x0f)).toByte()

  private fun writePacketId(out: ByteArrayOutputStream, packetId: Int) {
    requirePacketId(packetId)
    out.write((packetId ushr 8) and 0xff)
    out.write(packetId and 0xff)
  }

  private fun writeUtf8(out: ByteArrayOutputStream, value: String) {
    val bytes = value.toByteArray(Charsets.UTF_8)
    if (bytes.size > MAX_UTF8) throw IllegalArgumentException("MQTT UTF-8 field too long")
    out.write((bytes.size ushr 8) and 0xff)
    out.write(bytes.size and 0xff)
    out.write(bytes)
  }

  private fun readUInt16(bytes: ByteArray, offset: Int): Int {
    if (offset < 0 || offset + 2 > bytes.size) throw MqttException("报文长度不足")
    return ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)
  }

  private fun requireQos(qos: Int) {
    if (qos !in 0..2) throw IllegalArgumentException("unsupported QoS: $qos")
  }
}

class MqttException(message: String, cause: Throwable? = null) : Exception(message, cause)
