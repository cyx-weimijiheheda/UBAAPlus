package cn.edu.ubaa.plus.api.signin

import cn.edu.ubaa.plus.api.feature.SigninApi
import cn.edu.ubaa.plus.api.ibuaa.IbuaaBinding

/**
 * 用真实 iClass 接口驱动的扫码签到协调器。
 *
 * 把上层（对话框）需要的四件事接起来：授权准备、二维码校验、单次提交、未知回执核对。 授权准备依赖 i 北航原生会话；没有会话时回退官方扫码，不伪造签名。
 */
object SigninCoordinatorFactory {
  /** OAuth 授权地址，与学校「我的」页面一致。 */
  private const val OAUTH_URL =
      "https://open.weixin.qq.com/connect/oauth2/authorize?appid=ww11558f83e7dcb7cb" +
          "&redirect_uri=https%3A%2F%2Ficlass.buaa.edu.cn%3A8346%2F%3Ftype%3DjumpMyCenter%23%2FMyCenter" +
          "&response_type=code&scope=snsapi_base&state=STATE&agentid=1000191#wechat_redirect"

  /**
   * 构造一个接好真实接口的协调器。
   *
   * @param binding 原生会话来源；为 null 时授权一律回退。
   * @param api 签到接口。
   */
  fun create(
      binding: IbuaaBinding?,
      api: SigninApi = SigninApi(),
  ): SigninCoordinator {
    val authorizationProvider =
        ScanAuthorizationProvider(
            fetchOAuthCode = {
              val session =
                  binding?.session(account = currentAccount(), route = currentRoute())
                      ?: return@ScanAuthorizationProvider null
              val callback =
                  runCatching { session.authorizeOAuth(OAUTH_URL) }.getOrNull()
                      ?: return@ScanAuthorizationProvider null
              extractOAuthCode(callback)
            },
            fetchSignSecret = { code ->
              api.signSecret(code).getOrNull()?.let { it.taskId to it.signSecret }
            },
        )
    return SigninCoordinator(
        submitOnce = { request ->
          val userId = api.currentUserId().getOrNull()
          if (userId == null) {
            SigninReceiptClass.Unknown
          } else {
            val result = api.submitScan(request.qr, request.authorization, userId)
            result.fold(
                onSuccess = { response ->
                  when {
                    response.success -> SigninReceiptClass.Success
                    response.message.isNotBlank() ->
                        SigninReceiptClass.BusinessRejected(response.message)
                    else -> SigninReceiptClass.Unknown
                  }
                },
                onFailure = { SigninReceiptClass.Unknown },
            )
          }
        },
        verifySigned = { courseSchedId ->
          val classes = api.getTodayClassesStrict().getOrNull()?.data.orEmpty()
          classes.firstOrNull { it.courseId == courseSchedId }?.signStatus == 1
        },
        prepareAuthorization = { account, route ->
          // 授权准备与票据绑定同一个作用域，避免跨账号复用。
          signinAccount = account
          signinRoute = route
          try {
            authorizationProvider.prepare()
          } finally {
            signinAccount = null
            signinRoute = null
          }
        },
    )
  }

  private var signinAccount: String? = null
  private var signinRoute: String? = null

  private fun currentAccount(): String = signinAccount.orEmpty()

  private fun currentRoute(): String = signinRoute.orEmpty().ifBlank { "DIRECT" }
}
