package cn.edu.ubaa.plus.api.ibuaa

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/** i 北航原生协议用的 zlib 压缩与有界解压。 */
internal object IbuaaZlib {
  private const val MAX_BYTES = 1024 * 1024

  fun compress(input: ByteArray): ByteArray {
    val deflater = Deflater()
    deflater.setInput(input)
    deflater.finish()
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (!deflater.finished()) {
      val size = deflater.deflate(buffer)
      out.write(buffer, 0, size)
    }
    deflater.end()
    return out.toByteArray()
  }

  /** 解压并限制上限，避免恶意压缩数据撑爆内存。 */
  fun decompress(input: ByteArray): ByteArray {
    val inflater = Inflater()
    inflater.setInput(input)
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    try {
      while (!inflater.finished()) {
        val size = inflater.inflate(buffer)
        if (size == 0) {
          if (inflater.needsInput() || inflater.needsDictionary()) break
        }
        out.write(buffer, 0, size)
        if (out.size() > MAX_BYTES) throw IbuaaProtocolException("解压后超长")
      }
    } finally {
      inflater.end()
    }
    return out.toByteArray()
  }
}
