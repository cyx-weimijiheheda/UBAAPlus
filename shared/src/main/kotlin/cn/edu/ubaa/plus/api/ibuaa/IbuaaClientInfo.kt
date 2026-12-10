package cn.edu.ubaa.plus.api.ibuaa

import java.util.Base64
import java.util.UUID

/**
 * i 北航企业客户端的设备标识与请求封装。
 *
 * 这些常量与学校部署的客户端配置一致：`platform=windows`、`app_version=3.5.0.4370`、 客户端版本
 * `3.5.0.4370`。配置接口本身就是公开的，服务端据此下发 corp_id 与登录公钥。
 */
internal object IbuaaClientInfo {
  const val ORIGIN = "https://qywx.buaa.edu.cn"
  const val VERSION = "3.5.0.4370"
  const val CONFIG_URL =
      "https://qywx.buaa.edu.cn/wework_admin/client_corp_conf" +
          "?version=2&platform=windows&app_version=3.5.0.4370&agency=beihang&is_pad=0"

  /** 客户端信息（cli_info）。 */
  fun cliInfo(userId: Long, deviceId: String): ByteArray =
      IbuaaWire.uint(1, 6) +
          IbuaaWire.uint(2, userId) +
          IbuaaWire.blob(3, "") +
          IbuaaWire.blob(4, deviceId) +
          IbuaaWire.uint(5, 65537) +
          IbuaaWire.blob(6, VERSION) +
          IbuaaWire.blob(7, "UBAAPlus") +
          IbuaaWire.blob(1008, "Windows-10-10.0.19045-SP0") +
          IbuaaWire.blob(1011, "8388608") +
          IbuaaWire.blob(1012, "0")

  /** 原生请求头（header）。 */
  fun header(
      command: Long,
      sequence: Long,
      length: Int,
      userId: Long,
      corpId: Long,
      deviceId: String,
      sessionTicket: ByteArray,
  ): ByteArray =
      IbuaaWire.uint(1, 1) +
          IbuaaWire.uint(2, 6) +
          IbuaaWire.uint(3, userId) +
          IbuaaWire.uint(4, 65537) +
          IbuaaWire.uint(5, command) +
          IbuaaWire.uint(6, sequence) +
          IbuaaWire.uint(7, length.toLong()) +
          IbuaaWire.blob(8, deviceId) +
          IbuaaWire.blob(9, VERSION) +
          IbuaaWire.uint(10, corpId) +
          IbuaaWire.blob(11, sessionTicket) +
          IbuaaWire.uint(15, 0) +
          IbuaaWire.blob(1001, "WXWorkLocal") +
          IbuaaWire.blob(1002, "x64") +
          IbuaaWire.blob(1004, ByteArray(0))

  /** 新的设备标识。 */
  fun newDeviceId(): String = UUID.randomUUID().toString()

  fun base64(value: ByteArray): String = Base64.getEncoder().encodeToString(value)
}

/** 从配置接口解析出的企业配置。 */
internal data class IbuaaConfig(val corpId: Long, val loginPublicKey: java.security.PublicKey)

/** 解析配置响应：取 corp_id 与登录公钥。 */
internal fun parseIbuaaConfig(body: String): IbuaaConfig {
  val obj = body.asJsonObjectOrNull() ?: throw IbuaaProtocolException("配置不是对象")
  val corpRaw = obj.stringValue("corp_id") ?: throw IbuaaProtocolException("缺少 corp_id")
  val corpId =
      corpRaw.toLongOrNull()?.takeIf { it != 0L } ?: throw IbuaaProtocolException("corp_id 非法")
  // certificateinfo 既可能是内嵌对象，也可能是被转义成字符串的 JSON，两种都要支持。
  val loginType =
      (obj["login_type"] as? kotlinx.serialization.json.JsonObject)
          ?: throw IbuaaProtocolException("缺少 login_type")
  val certificateObj =
      when (val raw = loginType["certificateinfo"]) {
        is kotlinx.serialization.json.JsonObject -> raw
        is kotlinx.serialization.json.JsonPrimitive ->
            raw.content.asJsonObjectOrNull() ?: throw IbuaaProtocolException("证书不是对象")
        else -> throw IbuaaProtocolException("缺少登录证书")
      }
  val content =
      certificateObj.stringValue("content") ?: throw IbuaaProtocolException("证书缺少 content")
  val encoded =
      content
          .split('&')
          .mapNotNull { part -> part.splitOnce("=") }
          .firstOrNull { it.first == "corprsa" }
          ?.second ?: throw IbuaaProtocolException("证书缺少 corprsa")
  val der = Base64.getDecoder().decode(encoded)
  return IbuaaConfig(corpId, IbuaaCrypto.publicKey(der))
}

/** 宽松解析 JSON 对象；失败返回 null。 */
private fun String.asJsonObjectOrNull(): kotlinx.serialization.json.JsonObject? =
    runCatching {
          kotlinx.serialization.json.Json.parseToJsonElement(this)
              as? kotlinx.serialization.json.JsonObject
        }
        .getOrNull()

/** 取字符串或数字字段的文本值。 */
private fun kotlinx.serialization.json.JsonObject.stringValue(key: String): String? =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

private fun String.splitOnce(separator: String): Pair<String, String>? {
  val index = indexOf(separator)
  if (index <= 0) return null
  return substring(0, index) to substring(index + separator.length)
}
