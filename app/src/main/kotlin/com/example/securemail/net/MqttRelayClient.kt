package com.example.securemail.net

import com.example.securemail.core.SecureMailException
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/** Connection parameters for the public/self-hosted MQTT relay. */
data class RelayConfig(
  val host: String = DEFAULT_HOST,
  val port: Int = DEFAULT_PORT,
  val tls: Boolean = DEFAULT_TLS,
) {
  fun validated(): RelayConfig {
    val normalizedHost = host.trim().lowercase()
    if (normalizedHost.isEmpty() || normalizedHost.length > 253 || !HOST_PATTERN.matches(normalizedHost)) {
      throw SecureMailException("互联网中继地址格式无效")
    }
    if (port !in 1..65_535) throw SecureMailException("互联网中继端口无效")
    return copy(host = normalizedHost)
  }

  companion object {
    const val DEFAULT_HOST = "test.mosquitto.org"
    const val DEFAULT_PORT = 1883
    const val DEFAULT_TLS = false

    private val HOST_PATTERN = Regex("^[a-z0-9](?:[a-z0-9.-]{0,251}[a-z0-9])?$")
  }
}

/**
 * Android 17+ (API 37) blocks raw TCP to LAN addresses unless the app holds
 * ACCESS_LOCAL_NETWORK. These are the address shapes that trigger the gate.
 */
fun isLocalNetworkHost(host: String): Boolean {
  val normalized = host.trim().lowercase().trimEnd('.')
  if (normalized.isEmpty()) return false
  if (normalized == "localhost" || normalized.endsWith(".localhost")) return true
  if (
    normalized.endsWith(".local") ||
    normalized.endsWith(".lan") ||
    normalized.endsWith(".home.arpa") ||
    normalized.endsWith(".internal")
  ) {
    return true
  }
  val parts = normalized.split('.')
  if (parts.size != 4) return !normalized.contains('.')
  val numbers = parts.map { it.toIntOrNull() ?: return false }
  if (numbers.any { it !in 0..255 }) return false
  val a = numbers[0]
  val b = numbers[1]
  return a == 10 ||
    a == 127 ||
    (a == 172 && b in 16..31) ||
    (a == 192 && b == 168) ||
    (a == 169 && b == 254) ||
    (a == 100 && b in 64..127)
}

/**
 * Tiny MQTT 3.1.1 client over TLS. It only publishes retained QoS 1 chunks and subscribes
 * to a mailbox wildcard, which is exactly the "untrusted relay" SecureMail needs.
 */
class RelaySession private constructor(
  private val socket: Socket,
  private val input: InputStream,
  private val output: OutputStream,
) : Closeable {
  private var nextPacketId = 1
  private val pending = ArrayDeque<RelayMessage>()
  private var closed = false

  fun subscribe(topicFilter: String) {
    val packetId = allocatePacketId()
    write(MqttWire.encodeSubscribe(packetId, topicFilter, 1))
    while (true) {
      val packet = readPacket(IO_TIMEOUT_MS)
      when (packet.type) {
        MqttWire.TYPE_SUBACK -> {
          val (ackId, codes) = MqttWire.decodeSubAck(packet)
          if (ackId == packetId) {
            if (codes.any { it == 0x80 }) throw MqttException("互联网中继拒绝了订阅请求")
            return
          }
        }

        MqttWire.TYPE_PUBLISH -> handlePublish(packet) { pending.addLast(it) }
        else -> Unit
      }
    }
  }

  /**
   * Drains messages that arrive until [quietMillis] passes without a packet or [maxMillis]
   * elapses. Retained mailbox chunks normally all arrive immediately after SUBSCRIBE.
   */
  fun collect(quietMillis: Long, maxMillis: Long): List<RelayMessage> {
    val result = mutableListOf<RelayMessage>()
    while (pending.isNotEmpty()) result += pending.removeFirst()
    val deadline = System.currentTimeMillis() + maxMillis
    while (true) {
      val remaining = deadline - System.currentTimeMillis()
      if (remaining <= 0) break
      val timeout = minOf(quietMillis, remaining).coerceAtLeast(1L).toInt()
      val packet = tryReadPacket(timeout) ?: break
      if (packet.type == MqttWire.TYPE_PUBLISH) {
        handlePublish(packet) { result += it }
      }
    }
    return result
  }

  fun publishRetained(topic: String, payload: ByteArray) {
    val packetId = allocatePacketId()
    write(MqttWire.encodePublish(topic, payload, qos = 1, retain = true, packetId = packetId))
    while (true) {
      val packet = readPacket(IO_TIMEOUT_MS)
      when (packet.type) {
        MqttWire.TYPE_PUBACK -> {
          if (MqttWire.decodePubAck(packet) == packetId) return
        }

        MqttWire.TYPE_PUBLISH -> handlePublish(packet) { pending.addLast(it) }
        else -> Unit
      }
    }
  }

  fun publishCode(mailboxToken: String, kind: RelayKind, code: String) {
    val frames = RelayProtocol.split(code, kind)
    val transferId = RelayProtocol.transferId(code)
    frames.forEachIndexed { index, frame ->
      publishRetained(
        RelayProtocol.topic(mailboxToken, kind, transferId, index),
        frame.toByteArray(Charsets.UTF_8),
      )
    }
  }

  fun clearTransfer(mailboxToken: String, transfer: RelayTransfer) {
    RelayProtocol.topicsFor(mailboxToken, transfer).forEach { publishRetained(it, ByteArray(0)) }
  }

  fun ping() {
    write(MqttWire.encodePingReq())
    val packet = readPacket(IO_TIMEOUT_MS)
    if (packet.type != MqttWire.TYPE_PINGRESP) throw MqttException("互联网中继心跳响应无效")
  }

  override fun close() {
    if (closed) return
    closed = true
    try {
      write(MqttWire.encodeDisconnect())
    } catch (_: Exception) {
      // Best-effort graceful disconnect; the socket is closed below regardless.
    }
    try {
      socket.close()
    } catch (_: IOException) {
      // Ignore close failures.
    }
  }

  private fun handlePublish(packet: MqttPacket, sink: (RelayMessage) -> Unit) {
    val publish = MqttWire.decodePublish(packet)
    if (publish.qos == 1) {
      val id = publish.packetId ?: throw MqttException("PUBLISH 缺少报文标识")
      write(MqttWire.encodePubAck(id))
    }
    sink(RelayMessage(publish.topic, publish.payload))
  }

  private fun allocatePacketId(): Int {
    val id = nextPacketId
    nextPacketId = if (nextPacketId >= 65_535) 1 else nextPacketId + 1
    return id
  }

  private fun write(packet: ByteArray) {
    try {
      output.write(packet)
      output.flush()
    } catch (error: IOException) {
      throw MqttException("互联网中继写入失败，请检查网络连接", error)
    }
  }

  private fun readPacket(timeoutMs: Int): MqttPacket =
    tryReadPacket(timeoutMs) ?: throw MqttException("互联网中继响应超时")

  private fun tryReadPacket(timeoutMs: Int): MqttPacket? {
    val first = try {
      socket.soTimeout = timeoutMs
      input.read()
    } catch (_: SocketTimeoutException) {
      return null
    } catch (error: IOException) {
      throw MqttException("互联网中继读取失败，请检查网络连接", error)
    }
    if (first < 0) throw MqttException("互联网中继连接已关闭")
    socket.soTimeout = IO_TIMEOUT_MS
    val type = (first ushr 4) and 0x0f
    val flags = first and 0x0f
    val body = readBody()
    return MqttPacket(type, flags, body)
  }

  private fun readBody(): ByteArray {
    var multiplier = 1
    var length = 0
    var count = 0
    while (true) {
      val encoded = try {
        input.read()
      } catch (error: IOException) {
        throw MqttException("互联网中继读取失败，请检查网络连接", error)
      }
      if (encoded < 0) throw MqttException("互联网中继连接已关闭")
      length += (encoded and 0x7f) * multiplier
      count += 1
      if ((encoded and 0x80) == 0) break
      if (count >= 4) throw MqttException("互联网中继报文格式无效")
      multiplier *= 128
    }
    if (length < 0 || length > MAX_PACKET_BYTES) throw MqttException("互联网中继报文过大")
    val body = ByteArray(length)
    var offset = 0
    while (offset < length) {
      val read = try {
        input.read(body, offset, length - offset)
      } catch (error: IOException) {
        throw MqttException("互联网中继读取失败，请检查网络连接", error)
      }
      if (read < 0) throw MqttException("互联网中继连接已关闭")
      offset += read
    }
    return body
  }

  companion object {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val IO_TIMEOUT_MS = 15_000
    private const val MAX_PACKET_BYTES = 4_000_000
    private const val KEEP_ALIVE_SECONDS = 60

    fun connect(config: RelayConfig, connectTimeoutMs: Int = CONNECT_TIMEOUT_MS): RelaySession {
      val safeConfig = config.validated()
      val socket = try {
        openSocket(safeConfig, connectTimeoutMs)
      } catch (error: SecureMailException) {
        throw error
      } catch (error: IOException) {
        throw MqttException("无法连接互联网中继 ${safeConfig.host}:${safeConfig.port}，请检查网络", error)
      }
      try {
        val session = RelaySession(socket, socket.getInputStream(), socket.getOutputStream())
        session.write(MqttWire.encodeConnect("sm" + UUID.randomUUID().toString().replace("-", "").take(16), keepAliveSeconds = KEEP_ALIVE_SECONDS))
        val ack = session.readPacket(IO_TIMEOUT_MS)
        val code = MqttWire.decodeConnAck(ack)
        if (code != 0) throw MqttException("互联网中继拒绝连接（CONNACK $code）")
        return session
      } catch (error: Exception) {
        try {
          socket.close()
        } catch (_: IOException) {
          // Ignore cleanup failures.
        }
        throw error
      }
    }

    private fun openSocket(config: RelayConfig, connectTimeoutMs: Int): Socket {
      val plain = Socket()
      try {
        plain.tcpNoDelay = true
        plain.connect(InetSocketAddress(config.host, config.port), connectTimeoutMs)
        plain.soTimeout = IO_TIMEOUT_MS
        if (!config.tls) return plain
        val protocol = SSLContext.getDefault()
        val ssl = protocol.socketFactory.createSocket(plain, config.host, config.port, true) as SSLSocket
        ssl.soTimeout = IO_TIMEOUT_MS
        val parameters = ssl.sslParameters
        parameters.endpointIdentificationAlgorithm = "HTTPS"
        ssl.sslParameters = parameters
        ssl.startHandshake()
        return ssl
      } catch (error: Exception) {
        try {
          plain.close()
        } catch (_: IOException) {
          // Ignore cleanup failures.
        }
        if (error is SecureMailException) throw error
        throw error
      }
    }
  }
}
