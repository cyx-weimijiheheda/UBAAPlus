package cn.edu.ubaa.plus.api.ibuaa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class IbuaaProtocolTest {

  @Test
  fun `wire 编码解析往返`() {
    val encoded = IbuaaWire.uint(1, 42) + IbuaaWire.blob(2, "北航") + IbuaaWire.uint(3, 300)
    val message = IbuaaWire.message(encoded)
    assertEquals(42L, message.requiredUint(1))
    assertEquals("北航", String(message.requiredBlob(2), Charsets.UTF_8))
    assertEquals(300L, message.requiredUint(3))
  }

  @Test
  fun `缺失字段报错`() {
    val message = IbuaaWire.message(IbuaaWire.uint(1, 1))
    assertFailsWith<IbuaaProtocolException> { message.requiredBlob(9) }
  }

  @Test
  fun `长度越界被拒绝`() {
    // 字段号 1、长度 999，但没有对应内容。
    val truncated = byteArrayOf(0x0a, 0xe7.toByte(), 0x07)
    assertFailsWith<IbuaaProtocolException> { IbuaaWire.message(truncated) }
  }

  @Test
  fun `帧编码解码往返`() {
    val header = IbuaaWire.uint(5, 131)
    val body = byteArrayOf(1, 2, 3)
    val frame = IbuaaWire.Frame(IbuaaWire.PLAIN, header, body)
    val decoded = IbuaaWire.Frame.decode(frame.encode())
    assertEquals(IbuaaWire.PLAIN, decoded.marker)
    assertEquals(131L, IbuaaWire.message(decoded.header).requiredUint(5))
    assertEquals(body.toList(), decoded.body.toList())
  }

  @Test
  fun `帧标记不闭合被拒绝`() {
    val frame = IbuaaWire.Frame(IbuaaWire.PLAIN, byteArrayOf(), byteArrayOf())
    val broken = frame.encode().copyOf().also { it[it.size - 1] = 0x2f }
    assertFailsWith<IbuaaProtocolException> { IbuaaWire.Frame.decode(broken) }
  }

  @Test
  fun `AES 加解密往返并校验`() {
    val key = IbuaaCrypto.randomKey()
    val payload = "课堂签到".toByteArray(Charsets.UTF_8)
    val envelope = IbuaaCrypto.encrypt(key, payload)
    assertEquals(payload.toList(), IbuaaCrypto.decrypt(key, envelope).toList())
  }

  @Test
  fun `密文被篡改时校验失败`() {
    val key = IbuaaCrypto.randomKey()
    val envelope = IbuaaCrypto.encrypt(key, "abc".toByteArray())
    // 篡改最后一个字节属于填充，改中间字节会破坏校验和。
    envelope[envelope.size / 2] = (envelope[envelope.size / 2].toInt() xor 0xff).toByte()
    assertFailsWith<IbuaaProtocolException> { IbuaaCrypto.decrypt(key, envelope) }
  }

  @Test
  fun `错误密钥无法解密`() {
    val envelope = IbuaaCrypto.encrypt(IbuaaCrypto.randomKey(), "abc".toByteArray())
    assertFailsWith<IbuaaProtocolException> {
      IbuaaCrypto.decrypt(IbuaaCrypto.randomKey(), envelope)
    }
  }

  @Test
  fun `FNV1a 与协议一致`() {
    // 空输入应等于 FNV 偏移基数。
    assertEquals(2166136261L, IbuaaCrypto.fnv1a(ByteArray(0)))
  }

  @Test
  fun `zlib 压缩往返`() {
    val payload = ByteArray(2048) { (it % 251).toByte() }
    assertEquals(payload.toList(), IbuaaZlib.decompress(IbuaaZlib.compress(payload)).toList())
  }

  @Test
  fun `配置解析取 corp_id 与公钥`() {
    // 公钥内容非法时应明确报错，而不是静默返回空配置。
    val inner = buildJsonObject { put("content", JsonPrimitive("a=1&corprsa=QUJD")) }.toString()
    val body =
        buildJsonObject {
              put("corp_id", JsonPrimitive("1970324978471846"))
              put("login_type", buildJsonObject { put("certificateinfo", JsonPrimitive(inner)) })
            }
            .toString()
    assertFailsWith<IbuaaProtocolException> { parseIbuaaConfig(body) }
  }

  @Test
  fun `配置缺少 corp_id 报错`() {
    assertFailsWith<IbuaaProtocolException> { parseIbuaaConfig("""{"login_type":{}}""") }
  }

  @Test
  fun `客户端信息与请求头包含必要字段`() {
    val cli = IbuaaClientInfo.cliInfo(100, "device-1")
    val cliMessage = IbuaaWire.message(cli)
    assertEquals(100L, cliMessage.requiredUint(2))
    assertEquals(IbuaaClientInfo.VERSION, String(cliMessage.requiredBlob(6), Charsets.UTF_8))

    val header =
        IbuaaClientInfo.header(
            command = 131,
            sequence = 1,
            length = 10,
            userId = 100,
            corpId = 200,
            deviceId = "device-1",
            sessionTicket = ByteArray(0),
        )
    val headerMessage = IbuaaWire.message(header)
    assertEquals(131L, headerMessage.requiredUint(5))
    assertEquals(200L, headerMessage.requiredUint(10))
    assertEquals("WXWorkLocal", String(headerMessage.requiredBlob(1001), Charsets.UTF_8))
  }
}
