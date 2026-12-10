package cn.edu.ubaa.plus.api.ibuaa

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText

/**
 * i 北航原生会话的建立入口。
 *
 * 复用学校部署的客户端配置与命令序列，只用于换取课堂签到所需的 OAuth 回调。 建立成功后由 [IbuaaBinding] 按账号与路线缓存，避免重复握手。
 */
internal class IbuaaClient(
    private val client: HttpClient,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
  private var cachedConfig: IbuaaConfig? = null

  /** 读取企业配置（corp_id + 登录公钥）；内容公开，不需要凭据。 */
  private suspend fun config(): IbuaaConfig {
    cachedConfig?.let {
      return it
    }
    val response = client.get(IbuaaClientInfo.CONFIG_URL)
    if (response.status.value != 200) throw IbuaaProtocolException("配置接口不可用")
    return parseIbuaaConfig(response.bodyAsText()).also { cachedConfig = it }
  }

  /**
   * 用账号密码建立原生会话。
   *
   * 顺序与官方客户端一致：5006 登录 → 3004 取票据 → 10 取会话密钥 → 13 校验挑战 → 2251 校验收登录态。
   */
  suspend fun login(username: String, password: String): IbuaaSession {
    val config = config()
    val deviceId = IbuaaClientInfo.newDeviceId()
    val responseKey = IbuaaCrypto.randomKey()
    val plain =
        IbuaaWire.uint(1, config.corpId) +
            IbuaaWire.blob(2, username.trim()) +
            IbuaaWire.blob(3, password) +
            IbuaaWire.blob(4, responseKey) +
            IbuaaWire.blob(6, IbuaaClientInfo.cliInfo(0, deviceId)) +
            IbuaaWire.uint(7, nowSeconds())
    val body = IbuaaWire.blob(1, IbuaaCrypto.rsaEncryptChunked(config.loginPublicKey, plain))

    // 先用 user_id = 0 建立临时客户端，登录成功后再补上真实 user_id。
    val bootstrap =
        IbuaaSession(
            client = client,
            userId = 0,
            corpId = config.corpId,
            deviceId = deviceId,
            ticketTgt = ByteArray(0),
            ticketKey = ByteArray(0),
            sessionKey = ByteArray(0),
            hkey = ByteArray(0),
            sessionTicket = ByteArray(0),
        )
    val encrypted = bootstrap.plain(5006, "ad_domain_login_task", body)
    val clear = IbuaaCrypto.decrypt(responseKey, encrypted)
    val login = IbuaaWire.message(IbuaaWire.message(clear).requiredBlob(1))
    val userId = login.requiredUint(1)
    val tgt = login.requiredBlob(2)
    val tgtKey = login.requiredBlob(3)
    if (tgt.isEmpty() || userId == 0L || tgtKey.size != 16) {
      throw IbuaaProtocolException("登录票据无效")
    }

    // 取会话票据（3004 get_st）。
    val stPlain =
        IbuaaWire.blob(1, IbuaaClientInfo.cliInfo(userId, deviceId)) +
            IbuaaWire.blob(2, IbuaaWire.blob(1, "wework")) +
            IbuaaWire.uint(3, nowSeconds())
    val stBody =
        IbuaaWire.uint(1, userId) +
            IbuaaWire.blob(2, IbuaaCrypto.encrypt(tgtKey, stPlain)) +
            IbuaaWire.blob(3, tgt) +
            IbuaaWire.uint(6, 1) +
            IbuaaWire.uint(7, 1) +
            IbuaaWire.uint(8, 1) +
            IbuaaWire.uint(5, 0)
    val staged =
        IbuaaSession(
            client = client,
            userId = userId,
            corpId = config.corpId,
            deviceId = deviceId,
            ticketTgt = tgt,
            ticketKey = tgtKey,
            sessionKey = ByteArray(0),
            hkey = ByteArray(0),
            sessionTicket = ByteArray(0),
        )
    val st = IbuaaWire.message(IbuaaCrypto.decrypt(tgtKey, staged.plain(3004, "get_st", stBody)))
    if (st.blob(1003)?.isNotEmpty() == true) {
      throw IbuaaProtocolException("客户端完整性校验不受支持")
    }
    val sessionKey = st.requiredBlob(1)
    if (sessionKey.size != 16) throw IbuaaProtocolException("会话密钥长度非法")
    val sessionTicket = st.blob(3) ?: ByteArray(0)

    // 取 hkey（10 get_hkey），并用挑战值校验。
    val challenge = java.security.SecureRandom().nextInt(32768).toLong()
    val hkeyPlain =
        IbuaaWire.blob(1, IbuaaClientInfo.cliInfo(userId, deviceId)) +
            IbuaaWire.uint(2, challenge) +
            IbuaaWire.blob(4, deviceId)
    val hkeyBody =
        IbuaaWire.uint(1, userId) +
            IbuaaWire.blob(2, IbuaaCrypto.encrypt(sessionKey, hkeyPlain)) +
            IbuaaWire.blob(3, st.requiredBlob(2)) +
            IbuaaWire.uint(6, 1) +
            IbuaaWire.blob(9, deviceId) +
            IbuaaWire.uint(10, 0) +
            IbuaaWire.uint(1000, 0)
    val hkeyClear = IbuaaCrypto.decrypt(sessionKey, staged.plain(10, "get_hkey", hkeyBody))
    val hkeyFields = IbuaaWire.message(hkeyClear)
    if (hkeyFields.requiredUint(1) != challenge + 1) {
      throw IbuaaProtocolException("挑战值校验失败")
    }
    val hkey = hkeyFields.requiredBlob(3)
    if (hkey.size != 16) throw IbuaaProtocolException("hkey 长度非法")

    val session =
        IbuaaSession(
            client = client,
            userId = userId,
            corpId = config.corpId,
            deviceId = deviceId,
            ticketTgt = tgt,
            ticketKey = tgtKey,
            sessionKey = sessionKey,
            hkey = hkey,
            sessionTicket = sessionTicket,
        )

    // 校验登录态（2251 check_login_status）。
    val initBody =
        IbuaaWire.blob(1, IbuaaClientInfo.cliInfo(userId, deviceId)) +
            IbuaaWire.uint(2, 0) +
            IbuaaWire.uint(3, 1)
    val initReply = session.business(2251, "/cgi-bin/key", "check_login_status", initBody)
    val initResult = IbuaaWire.message(IbuaaWire.message(initReply).requiredBlob(1))
    val code = initResult.uint(1)?.toInt() ?: 0
    if (code != 0) throw IbuaaProtocolException("登录态校验失败：$code")
    return session
  }
}
