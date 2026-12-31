package com.example.securemail.net

import com.example.securemail.core.Crypto
import com.example.securemail.core.ENVELOPE_CODE_PREFIX
import com.example.securemail.core.IdentityBundle
import com.example.securemail.core.RECEIPT_CODE_PREFIX
import com.example.securemail.core.SecureMailException

/**
 * Wire format for the untrusted internet relay.
 *
 * The relay is a plain MQTT 3.1.1 broker. Envelopes and receipts are split into small
 * retained messages because public brokers commonly cap the payload size of retained
 * messages. Chunks are self-describing and authenticated end-to-end by the envelope and
 * receipt signatures; the broker is never trusted for integrity.
 *
 * Topics look like:
 *   securemail/v1/<mailbox-token>/e/<transfer-id>/<index>
 *   securemail/v1/<mailbox-token>/r/<transfer-id>/<index>
 */
enum class RelayKind(val wire: String, val topicSegment: String, val codePrefix: String) {
  ENVELOPE("E", "e", ENVELOPE_CODE_PREFIX),
  RECEIPT("R", "r", RECEIPT_CODE_PREFIX),
}

/** A raw message received from the broker. */
data class RelayMessage(val topic: String, val payload: ByteArray) {
  override fun equals(other: Any?): Boolean =
    other is RelayMessage && topic == other.topic && payload.contentEquals(other.payload)

  override fun hashCode(): Int = 31 * topic.hashCode() + payload.contentHashCode()
}

/** A fully reassembled envelope or receipt ready to be verified by the local protocol. */
data class RelayTransfer(
  val kind: RelayKind,
  val transferId: String,
  val code: String,
  val chunkCount: Int,
)

/** One encoded relay frame carried as the payload of a retained MQTT message. */
data class RelayFrame(
  val kind: RelayKind,
  val transferId: String,
  val index: Int,
  val count: Int,
  val totalLength: Int,
  val data: String,
)

object RelayProtocol {
  const val TOPIC_PREFIX = "securemail/v1/"
  const val FRAME_PREFIX = "SMRELAY1"
  const val FRAME_VERSION = "1"
  /** Kept well below the payload cap of public brokers for retained messages. */
  const val MAX_CHUNK_CHARS = 6_000
  const val MAX_CODE_CHARS = 2_000_000
  const val MAX_CHUNKS = 1_000
  private const val MAX_FRAME_BYTES = 8_192
  private val TRANSFER_ID_PATTERN = Regex("^[0-9a-f]{32}$")
  private val DATA_PATTERN = Regex("^[A-Za-z0-9._-]*$")

  /**
   * Opaque mailbox address derived from the recipient's public identity. Anyone who holds
   * the invitation code can derive it; the relay itself learns nothing beyond the token.
   */
  fun mailboxToken(bundle: IdentityBundle): String {
    val material = buildString {
      append("SecureMail relay v1\n")
      append(bundle.email).append('\n')
      append(Crypto.b64(bundle.signingKey)).append('\n')
      append(Crypto.b64(bundle.encryptionKey))
    }.toByteArray(Charsets.UTF_8)
    return Crypto.hex(Crypto.sha256(material)).take(32)
  }

  fun mailboxFilter(token: String): String = TOPIC_PREFIX + token + "/#"

  fun topic(token: String, kind: RelayKind, transferId: String, index: Int): String =
    TOPIC_PREFIX + token + "/" + kind.topicSegment + "/" + transferId + "/" + index

  fun topicsFor(token: String, transfer: RelayTransfer): List<String> =
    (0 until transfer.chunkCount).map { topic(token, transfer.kind, transfer.transferId, it) }

  fun transferId(code: String): String =
    Crypto.hex(Crypto.sha256(code.toByteArray(Charsets.UTF_8))).take(32)

  fun split(code: String, kind: RelayKind): List<String> {
    if (code.isEmpty() || code.length > MAX_CODE_CHARS) throw SecureMailException("中继邮件内容长度无效")
    if (!code.startsWith(kind.codePrefix)) throw SecureMailException("中继邮件类型无效")
    val total = code.length
    val count = (total + MAX_CHUNK_CHARS - 1) / MAX_CHUNK_CHARS
    if (count <= 0 || count > MAX_CHUNKS) throw SecureMailException("中继邮件分片数量超出限制")
    val id = transferId(code)
    return buildList(count) {
      for (index in 0 until count) {
        val start = index * MAX_CHUNK_CHARS
        val end = minOf(start + MAX_CHUNK_CHARS, total)
        val frame = RelayFrame(kind, id, index, count, total, code.substring(start, end))
        add(encodeFrame(frame))
      }
    }
  }

  fun encodeFrame(frame: RelayFrame): String =
    listOf(
      FRAME_PREFIX,
      FRAME_VERSION,
      frame.kind.wire,
      frame.transferId,
      frame.index.toString(),
      frame.count.toString(),
      frame.totalLength.toString(),
      frame.data,
    ).joinToString("|")

  fun decodeFrame(text: String): RelayFrame {
    val errorMessage = "中继分片格式无效"
    if (text.length > MAX_FRAME_BYTES) throw SecureMailException(errorMessage)
    val parts = text.split("|", limit = 8)
    if (parts.size != 8 || parts[0] != FRAME_PREFIX || parts[1] != FRAME_VERSION) {
      throw SecureMailException(errorMessage)
    }
    val kind = RelayKind.entries.firstOrNull { it.wire == parts[2] } ?: throw SecureMailException(errorMessage)
    val transferId = parts[3]
    if (!TRANSFER_ID_PATTERN.matches(transferId)) throw SecureMailException(errorMessage)
    val index = parts[4].toIntOrNull() ?: throw SecureMailException(errorMessage)
    val count = parts[5].toIntOrNull() ?: throw SecureMailException(errorMessage)
    val totalLength = parts[6].toIntOrNull() ?: throw SecureMailException(errorMessage)
    val data = parts[7]
    if (count <= 0 || count > MAX_CHUNKS || index < 0 || index >= count) throw SecureMailException(errorMessage)
    if (totalLength <= 0 || totalLength > MAX_CODE_CHARS) throw SecureMailException(errorMessage)
    if (data.isEmpty() || data.length > MAX_CHUNK_CHARS || !DATA_PATTERN.matches(data)) {
      throw SecureMailException(errorMessage)
    }
    return RelayFrame(kind, transferId, index, count, totalLength, data)
  }

  /**
   * Groups broker messages by transfer, reassembles complete transfers and validates their
   * length/type/hash. Incomplete or malformed transfers are simply skipped; their retained
   * chunks remain available for a later sync.
   */
  fun collectTransfers(messages: List<RelayMessage>, token: String): List<RelayTransfer> {
    data class Group(
      val kind: RelayKind,
      val transferId: String,
      val count: Int,
      val totalLength: Int,
      val chunks: MutableMap<Int, String> = mutableMapOf(),
      var conflict: Boolean = false,
    )

    val groups = mutableMapOf<String, Group>()
    for (message in messages) {
      if (!message.topic.startsWith(TOPIC_PREFIX + token + "/")) continue
      val frame = try {
        decodeFrame(String(message.payload, Charsets.UTF_8))
      } catch (_: SecureMailException) {
        continue
      }
      val expectedTopic = topic(token, frame.kind, frame.transferId, frame.index)
      if (message.topic != expectedTopic) continue
      val key = frame.kind.wire + ":" + frame.transferId
      val group = groups[key]
      if (group == null) {
        groups[key] = Group(frame.kind, frame.transferId, frame.count, frame.totalLength).also {
          it.chunks[frame.index] = frame.data
        }
      } else {
        if (group.count != frame.count || group.totalLength != frame.totalLength) {
          group.conflict = true
          continue
        }
        val existing = group.chunks[frame.index]
        if (existing != null && existing != frame.data) {
          group.conflict = true
          continue
        }
        group.chunks[frame.index] = frame.data
      }
    }

    return groups.values.mapNotNull { group ->
      if (group.conflict || group.chunks.size != group.count) return@mapNotNull null
      val code = buildString {
        for (index in 0 until group.count) {
          val chunk = group.chunks[index] ?: return@mapNotNull null
          append(chunk)
        }
      }
      if (code.length != group.totalLength) return@mapNotNull null
      if (!code.startsWith(group.kind.codePrefix)) return@mapNotNull null
      if (transferId(code) != group.transferId) return@mapNotNull null
      RelayTransfer(group.kind, group.transferId, code, group.count)
    }.sortedWith(compareBy({ it.kind.ordinal }, { it.transferId }))
  }
}
