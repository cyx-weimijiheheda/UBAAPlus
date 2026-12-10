package cn.edu.ubaa.plus.api.ibuaa

/**
 * i 北航原生协议的 Protobuf wire 类型与帧编码。
 *
 * 只实现协议需要的子集：变长整数、长度前缀字节串，以及 `[marker][len:4][header][body][marker]` 帧。 解码带边界检查，避免恶意长度撑爆内存。
 */
internal object IbuaaWire {
  const val MAX_BYTES = 1024 * 1024
  private const val MAX_FIELDS = 256

  /** 明文帧标记。 */
  const val PLAIN: Byte = 0x1f

  /** 加密帧标记。 */
  const val ENCRYPTED: Byte = 0x2f

  fun varint(value: Long): ByteArray {
    var remaining = value
    val out = ArrayList<Byte>(10)
    while (remaining and 0x7f.inv().toLong() != 0L) {
      out.add(((remaining and 0x7f) or 0x80).toByte())
      remaining = remaining ushr 7
    }
    out.add((remaining and 0x7f).toByte())
    return out.toByteArray()
  }

  /** 编码一个 varint 字段。 */
  fun uint(field: Int, value: Long): ByteArray {
    val out = ArrayList<Byte>()
    varint((field.toLong() shl 3)).forEach { out.add(it) }
    varint(value).forEach { out.add(it) }
    return out.toByteArray()
  }

  /** 编码一个长度前缀字节串字段。 */
  fun blob(field: Int, value: ByteArray): ByteArray {
    val out = ArrayList<Byte>()
    varint((field.toLong() shl 3) or 2L).forEach { out.add(it) }
    varint(value.size.toLong()).forEach { out.add(it) }
    value.forEach { out.add(it) }
    return out.toByteArray()
  }

  fun blob(field: Int, value: String): ByteArray = blob(field, value.toByteArray(Charsets.UTF_8))

  /** 把一个已编码字段追加到缓冲区。 */
  fun append(target: MutableList<Byte>, field: ByteArray) {
    field.forEach { target.add(it) }
  }

  /** 解析后的字段值。 */
  sealed interface FieldValue {
    data class Uint(val value: Long) : FieldValue

    data class Blob(val value: ByteArray) : FieldValue

    /** 定长字段，协议里用不到，存在即视为格式异常。 */
    data object Fixed : FieldValue
  }

  /** 解析出的消息：字段号到值。 */
  class Message(private val fields: Map<Int, FieldValue>) {
    fun uint(field: Int): Long? = (fields[field] as? FieldValue.Uint)?.value

    fun blob(field: Int): ByteArray? = (fields[field] as? FieldValue.Blob)?.value

    fun requiredUint(field: Int): Long = uint(field) ?: throw IbuaaProtocolException("缺少字段 $field")

    fun requiredBlob(field: Int): ByteArray =
        blob(field) ?: throw IbuaaProtocolException("缺少字段 $field")
  }

  /** 按 wire 规则解析一条消息；遇到定长或非法 wire type 直接报错。 */
  fun message(data: ByteArray): Message {
    if (data.size > MAX_BYTES) throw IbuaaProtocolException("消息超长")
    val fields = HashMap<Int, FieldValue>()
    var index = 0
    var count = 0
    while (index < data.size) {
      count += 1
      if (count > MAX_FIELDS) throw IbuaaProtocolException("字段过多")
      val (tag, afterTag) = readVarint(data, index)
      index = afterTag
      val field = (tag ushr 3).toInt()
      if (field <= 0 || field >= (1 shl 29)) throw IbuaaProtocolException("字段号越界")
      when ((tag and 7L).toInt()) {
        0 -> {
          val (value, next) = readVarint(data, index)
          index = next
          fields[field] = FieldValue.Uint(value)
        }
        2 -> {
          val (size, next) = readVarint(data, index)
          index = next
          if (size < 0 || index + size > data.size) throw IbuaaProtocolException("长度越界")
          fields[field] = FieldValue.Blob(data.copyOfRange(index, index + size.toInt()))
          index += size.toInt()
        }
        else -> throw IbuaaProtocolException("不支持的 wire type")
      }
    }
    return Message(fields)
  }

  private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int> {
    var result = 0L
    var index = start
    var shift = 0
    while (true) {
      if (index >= data.size) throw IbuaaProtocolException("varint 截断")
      val byte = data[index].toInt() and 0xff
      index += 1
      result = result or ((byte and 0x7f).toLong() shl shift)
      if (byte and 0x80 == 0) return result to index
      shift += 7
      if (shift >= 64) throw IbuaaProtocolException("varint 过长")
    }
  }

  /** 一帧原生报文。 */
  class Frame(val marker: Byte, val header: ByteArray, val body: ByteArray) {
    fun encode(): ByteArray {
      val out = ByteArray(6 + header.size + body.size)
      out[0] = marker
      val size = header.size
      out[1] = ((size ushr 24) and 0xff).toByte()
      out[2] = ((size ushr 16) and 0xff).toByte()
      out[3] = ((size ushr 8) and 0xff).toByte()
      out[4] = (size and 0xff).toByte()
      header.copyInto(out, 5)
      body.copyInto(out, 5 + header.size)
      out[out.size - 1] = marker
      return out
    }

    companion object {
      fun decode(data: ByteArray): Frame {
        if (data.size < 6 || data.size > MAX_BYTES) throw IbuaaProtocolException("帧长度非法")
        if (data[0] != PLAIN && data[0] != ENCRYPTED) throw IbuaaProtocolException("帧标记非法")
        if (data[data.size - 1] != data[0]) throw IbuaaProtocolException("帧未闭合")
        val size =
            ((data[1].toInt() and 0xff) shl 24) or
                ((data[2].toInt() and 0xff) shl 16) or
                ((data[3].toInt() and 0xff) shl 8) or
                (data[4].toInt() and 0xff)
        val headerEnd = 5 + size
        if (size < 0 || headerEnd > data.size - 1) throw IbuaaProtocolException("帧头长度越界")
        return Frame(
            marker = data[0],
            header = data.copyOfRange(5, headerEnd),
            body = data.copyOfRange(headerEnd, data.size - 1),
        )
      }
    }
  }
}

/** i 北航原生协议出错。 */
internal class IbuaaProtocolException(message: String) : Exception(message)
