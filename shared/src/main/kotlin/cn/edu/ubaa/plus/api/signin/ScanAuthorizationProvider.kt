package cn.edu.ubaa.plus.api.signin

import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 扫码签到的授权材料。
 *
 * 由 i 北航原生会话换取：企业微信 OAuth 回调里的 code → iClass 的 taskid/signSecret → 对
 * `JYDSIGN+taskid+nonce+stu_scan_sign` 做 HMAC-SHA256。 材料只活在一次扫码的内存里，不落盘、不打印。
 */
class ScanAuthorization(
    val taskId: String,
    val nonce: String,
    val signature: String,
)

/** 扫码授权的准备结果。 */
sealed interface ScanAuthorizationResult {
  data class Ready(val authorization: ScanAuthorization) : ScanAuthorizationResult

  /** 学校没有可用的原生会话或签名材料，需要回退。 */
  data class Unavailable(val reason: String) : ScanAuthorizationResult
}

/**
 * 扫码授权的准备器。
 *
 * 该组件只负责用学校支持的入口取得签名材料，不做提交；提交由 [SigninCoordinator] 单次驱动。
 */
internal class ScanAuthorizationProvider(
    private val fetchOAuthCode: suspend () -> String?,
    private val fetchSignSecret: suspend (String) -> Pair<String, String>?,
    private val random: SecureRandom = SecureRandom(),
) {
  suspend fun prepare(): ScanAuthorizationResult {
    val code =
        runCatching { fetchOAuthCode() }.getOrNull()
            ?: return ScanAuthorizationResult.Unavailable("无法取得学校授权回调")
    val secret =
        runCatching { fetchSignSecret(code) }.getOrNull()
            ?: return ScanAuthorizationResult.Unavailable("无法取得签到签名材料")
    val (taskId, signSecret) = secret
    if (taskId.isBlank() || signSecret.length != 32) {
      return ScanAuthorizationResult.Unavailable("签名材料格式不符合预期")
    }
    val nonce = buildNonce()
    return ScanAuthorizationResult.Ready(
        ScanAuthorization(taskId, nonce, sign(signSecret, taskId, nonce)),
    )
  }

  private fun buildNonce(): String {
    val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    return buildString(8) { repeat(8) { append(alphabet[random.nextInt(alphabet.length)]) } }
  }

  /** HMAC-SHA256(signSecret, "JYDSIGN"+taskId+nonce+"stu_scan_sign")，输出小写十六进制。 */
  internal fun sign(signSecret: String, taskId: String, nonce: String): String {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(signSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    val payload = "JYDSIGN$taskId$nonce" + "stu_scan_sign"
    val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte) }
  }
}

/** 从 OAuth 回调里取 `code`；不是预期的 iClass 回调时返回 null。 */
internal fun extractOAuthCode(callback: String): String? {
  val uri = runCatching { java.net.URI(callback) }.getOrNull() ?: return null
  if (!uri.scheme.equals("https", ignoreCase = true)) return null
  if (!uri.host.equals("iclass.buaa.edu.cn", ignoreCase = true)) return null
  if (uri.port != 8346) return null
  val query = uri.rawQuery ?: return null
  for (part in query.split('&')) {
    val name = part.substringBefore('=')
    if (name != "code") continue
    val value = java.net.URLDecoder.decode(part.substringAfter('=', ""), "UTF-8")
    if (value.isNotBlank()) return value
  }
  return null
}
