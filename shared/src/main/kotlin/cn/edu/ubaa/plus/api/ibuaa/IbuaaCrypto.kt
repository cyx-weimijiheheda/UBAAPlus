package cn.edu.ubaa.plus.api.ibuaa

import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import kotlin.random.Random

/**
 * i 北航原生协议的加密封包。
 *
 * 结构与官方客户端一致：AES-128-CBC + PKCS7，明文尾部追加 4 字节 little-endian nonce 与 4 字节 FNV-1a 校验，密文前面带上 16 字节
 * IV。RSA 用 PKCS#1 v1.5 按块加密。
 */
internal object IbuaaCrypto {
  private const val IV_SIZE = 16
  private const val CHECKSUM_SIZE = 8
  private val random = SecureRandom()

  /** FNV-1a 32 位哈希，与协议一致。 */
  fun fnv1a(data: ByteArray): Long {
    // 按无符号 32 位计算，与 Rust 侧一致；有符号 int 会在高位置产生不同的十六进制结果。
    var hash = 2166136261L
    for (byte in data) {
      hash = (hash xor (byte.toLong() and 0xff)) and 0xffffffffL
      hash = (hash * 16777619L) and 0xffffffffL
    }
    return hash
  }

  /**
   * AES-128-CBC + PKCS7 加密，并在明文尾部追加 nonce 与校验。
   *
   * 明文结构：`payload | nonce(4, LE) | checksum(4, BE)`，校验范围是前两段。
   *
   * @param key 16 字节密钥。
   * @param payload 待加密内容。
   */
  fun encrypt(
      key: ByteArray,
      payload: ByteArray,
      nonce: Int = Random.nextInt(0, 32768),
  ): ByteArray {
    require(key.size == 16) { "AES 密钥必须 16 字节" }
    val bodySize = payload.size + 4
    val plain = ByteArray(bodySize + 4)
    payload.copyInto(plain, 0)
    plain[payload.size] = (nonce and 0xff).toByte()
    plain[payload.size + 1] = ((nonce ushr 8) and 0xff).toByte()
    plain[payload.size + 2] = ((nonce ushr 16) and 0xff).toByte()
    plain[payload.size + 3] = ((nonce ushr 24) and 0xff).toByte()
    val checksum = fnv1a(plain.copyOfRange(0, bodySize)).toInt()
    plain[bodySize] = ((checksum ushr 24) and 0xff).toByte()
    plain[bodySize + 1] = ((checksum ushr 16) and 0xff).toByte()
    plain[bodySize + 2] = ((checksum ushr 8) and 0xff).toByte()
    plain[bodySize + 3] = (checksum and 0xff).toByte()
    val iv = ByteArray(IV_SIZE).also { random.nextBytes(it) }
    return iv + cbc(Cipher.ENCRYPT_MODE, pkcs7Pad(plain), key, iv)
  }

  /** 解密并校验校验和；格式不符直接抛异常。 */
  fun decrypt(key: ByteArray, envelope: ByteArray): ByteArray {
    require(key.size == 16) { "AES 密钥必须 16 字节" }
    if (envelope.size < 32 || envelope.size % 16 != 0) {
      throw IbuaaProtocolException("密文长度非法")
    }
    val iv = envelope.copyOfRange(0, IV_SIZE)
    val ciphertext = envelope.copyOfRange(IV_SIZE, envelope.size)
    val clear = pkcs7Unpad(cbc(Cipher.DECRYPT_MODE, ciphertext, key, iv))
    if (clear.size < CHECKSUM_SIZE) throw IbuaaProtocolException("明文过短")
    // 校验和占最后 4 字节，之前的全部内容（payload + nonce）都在校验范围内。
    val checksumOffset = clear.size - 4
    if (checksumOffset < 4) throw IbuaaProtocolException("明文过短")
    val expected =
        ((clear[checksumOffset].toLong() and 0xff) shl 24) or
            ((clear[checksumOffset + 1].toLong() and 0xff) shl 16) or
            ((clear[checksumOffset + 2].toLong() and 0xff) shl 8) or
            (clear[checksumOffset + 3].toLong() and 0xff)
    if (fnv1a(clear.copyOfRange(0, checksumOffset)) != expected) {
      throw IbuaaProtocolException("校验和不匹配")
    }
    // 校验和之后往前还有 4 字节 nonce，剩下才是原始 payload。
    return clear.copyOfRange(0, checksumOffset - 4)
  }

  /** 解析公钥；只接受 2048 位 RSA。 */
  fun publicKey(der: ByteArray): java.security.PublicKey {
    val key =
        try {
          KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
        } catch (error: java.security.GeneralSecurityException) {
          throw IbuaaProtocolException("公钥格式无效")
        }
    val bits = (key as java.security.interfaces.RSAPublicKey).modulus.bitLength()
    if (bits != 2048) throw IbuaaProtocolException("RSA 密钥长度不是 2048")
    return key
  }

  /** 按 key.size - 11 分块做 PKCS#1 v1.5 加密。 */
  fun rsaEncryptChunked(key: java.security.PublicKey, payload: ByteArray): ByteArray {
    val chunkSize = ((key as java.security.interfaces.RSAPublicKey).modulus.bitLength() / 8) - 11
    if (chunkSize <= 0) throw IbuaaProtocolException("RSA 分块非法")
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val out = java.io.ByteArrayOutputStream()
    var offset = 0
    while (offset < payload.size) {
      val end = minOf(offset + chunkSize, payload.size)
      out.write(cipher.doFinal(payload, offset, end - offset))
      offset = end
    }
    return out.toByteArray()
  }

  /** 生成 16 字节非零随机密钥。 */
  fun randomKey(): ByteArray {
    val key = ByteArray(16)
    for (index in key.indices) {
      val value = random.nextInt(255) + 1
      key[index] = value.toByte()
    }
    return key
  }

  private fun cbc(mode: Int, input: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/CBC/NoPadding")
    cipher.init(
        mode,
        javax.crypto.spec.SecretKeySpec(key, "AES"),
        javax.crypto.spec.IvParameterSpec(iv),
    )
    return cipher.doFinal(input)
  }

  private fun pkcs7Pad(input: ByteArray): ByteArray {
    val pad = 16 - (input.size % 16)
    val out = ByteArray(input.size + pad)
    input.copyInto(out)
    for (index in input.size until out.size) out[index] = pad.toByte()
    if (out.size % 16 != 0) throw IbuaaProtocolException("分组填充失败")
    return out
  }

  private fun pkcs7Unpad(input: ByteArray): ByteArray {
    if (input.isEmpty() || input.size % 16 != 0) throw IbuaaProtocolException("填充长度非法")
    val pad = input[input.size - 1].toInt() and 0xff
    if (pad !in 1..16 || pad > input.size) throw IbuaaProtocolException("填充值非法")
    for (index in input.size - pad until input.size) {
      if ((input[index].toInt() and 0xff) != pad) throw IbuaaProtocolException("填充不一致")
    }
    return input.copyOfRange(0, input.size - pad)
  }
}
