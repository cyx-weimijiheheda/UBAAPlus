package cn.edu.ubaa.plus.api.ibuaa

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import java.util.UUID

/**
 * i 北航原生会话。
 *
 * 通过企业客户端配置接口拿到 corp_id 与登录公钥，再用原生命令完成握手： `5006` 密码登录 → `3004` 取会话票据 → `10` 取会话密钥 → `2251` 校验收登录态 →
 * `131` 换取 OAuth 回调。 这些命令沿用学校部署的客户端协议；不读写任何凭据之外的用户数据。
 */
internal class IbuaaSession(
    private val client: HttpClient,
    val userId: Long,
    val corpId: Long,
    val deviceId: String,
    private val ticketTgt: ByteArray,
    private val ticketKey: ByteArray,
    private val sessionKey: ByteArray,
    private val hkey: ByteArray,
    private val sessionTicket: ByteArray,
) {
  private var sequence: Long = 1

  /** 换取 OAuth 回调地址；返回带一次性 code 的回调。 */
  suspend fun authorizeOAuth(authorizationUrl: String): String {
    val body =
        IbuaaWire.blob(1, authorizationUrl) +
            IbuaaWire.blob(2, UUID.randomUUID().toString()) +
            IbuaaWire.uint(3, userId) +
            IbuaaWire.uint(6, 0) +
            IbuaaWire.uint(7, 0) +
            IbuaaWire.uint(8, 0)
    val reply = IbuaaWire.message(business(131, "/cgi-bin/", "check_oauth2", body))
    checkResult(IbuaaWire.message(reply.requiredBlob(1)), 1)
    val authorization = IbuaaWire.message(reply.requiredBlob(2))
    val callback = String(authorization.requiredBlob(1), Charsets.UTF_8)
    if (authorization.requiredUint(2) != 1L) throw IbuaaProtocolException("OAuth 授权未被接受")
    return callback
  }

  /** 走一条业务命令，返回解密后的负载。 */
  suspend fun business(command: Long, path: String, name: String, body: ByteArray): ByteArray {
    val compressed = body.size > 100
    val payload = if (compressed) IbuaaZlib.compress(body) else body
    val encryptedBody = IbuaaCrypto.encrypt(sessionKey, payload)
    sequence += 1
    val header =
        IbuaaClientInfo.header(
            command = command,
            sequence = sequence,
            length = encryptedBody.size,
            userId = userId,
            corpId = corpId,
            deviceId = deviceId,
            sessionTicket = sessionTicket,
        ) +
            IbuaaWire.uint(12, 1) +
            IbuaaWire.uint(13, if (compressed) 1 else 0) +
            IbuaaWire.blob(1003, ByteArray(16).also { java.security.SecureRandom().nextBytes(it) })
    val encryptedHeader = IbuaaCrypto.encrypt(hkey, header)
    val frame = IbuaaWire.Frame(IbuaaWire.ENCRYPTED, encryptedHeader, encryptedBody)
    val response = send(path, name, encryptedHeader, frame)
    val decoded = IbuaaWire.Frame.decode(response)
    val replyHeader =
        if (decoded.marker == IbuaaWire.ENCRYPTED) {
          IbuaaCrypto.decrypt(hkey, decoded.header)
        } else {
          decoded.header
        }
    val replyMessage = IbuaaWire.message(replyHeader)
    if (replyMessage.requiredUint(5) != command) throw IbuaaProtocolException("命令号不匹配")
    checkResult(replyMessage, 7)
    val replyBody =
        if (decoded.marker == IbuaaWire.ENCRYPTED) {
          IbuaaCrypto.decrypt(sessionKey, decoded.body)
        } else {
          decoded.body
        }
    return if ((replyMessage.uint(10) ?: 0L) != 0L) IbuaaZlib.decompress(replyBody) else replyBody
  }

  /** 明文命令通道：登录、取票据、取会话密钥。 */
  suspend fun plain(command: Long, name: String, body: ByteArray): ByteArray {
    val header =
        IbuaaClientInfo.header(
            command = command,
            sequence = 1,
            length = body.size,
            userId = userId,
            corpId = corpId,
            deviceId = deviceId,
            sessionTicket = ByteArray(0),
        )
    val frame = IbuaaWire.Frame(IbuaaWire.PLAIN, header, body)
    val response = send("/cgi-bin/unkey", name, header, frame)
    val decoded = IbuaaWire.Frame.decode(response)
    if (decoded.marker != IbuaaWire.PLAIN) throw IbuaaProtocolException("响应应为明文帧")
    val replyHeader = IbuaaWire.message(decoded.header)
    if (replyHeader.requiredUint(5) != command) throw IbuaaProtocolException("命令号不匹配")
    val replyBody = IbuaaWire.message(decoded.body)
    checkResult(IbuaaWire.message(replyBody.requiredBlob(1)), 1)
    return IbuaaWire.message(replyBody.requiredBlob(2)).requiredBlob(1)
  }

  private suspend fun send(
      path: String,
      name: String,
      headHex: ByteArray,
      frame: IbuaaWire.Frame,
  ): ByteArray {
    val response =
        client.post("${IbuaaClientInfo.ORIGIN}$path?inputf=pb&outputf=pb") {
          contentType(ContentType.parse("application/x-protobuf"))
          header("cgi_name", name)
          header("HeadHex", IbuaaClientInfo.base64(headHex))
          if (userId != 0L) header("uin", userId.toString())
          setBody(frame.encode())
        }
    if (response.status.value != 200)
        throw IbuaaProtocolException("原生接口返回 ${response.status.value}")
    return response.bodyAsBytes()
  }

  private fun checkResult(message: IbuaaWire.Message, field: Int) {
    val raw = message.uint(field) ?: return
    val code = raw.toInt()
    if (code != 0) throw IbuaaProtocolException("业务返回码 $code")
  }
}
