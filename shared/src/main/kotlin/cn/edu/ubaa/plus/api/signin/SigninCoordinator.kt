package cn.edu.ubaa.plus.api.signin

/**
 * 扫码签到的编排入口，智慧教室页与今日课程共用。
 *
 * 流程固定为四步，任何一步不满足都不提交：
 * 1. 探测学校授权；不可用直接回退，不打开相机之外的任何写操作；
 * 2. 校验二维码来源与当天排课，课程不匹配时必须显式确认；
 * 3. 用 [SigninAttemptGuard] 换取票据，只提交一次；
 * 4. 回执不确定时只读核对考勤，禁止自动重发。
 *
 * 该类只做决策编排，不直接持有网络实现，便于用合成数据验证各条分支。
 */
class SigninCoordinator(
    private val guard: SigninAttemptGuard = SigninAttemptGuard(),
    private val probeAuthorization: () -> SchoolSigninAuth.Capability = {
      SchoolSigninAuth.probe()
    },
    private val submitOnce: suspend (SigninRequest) -> SigninReceiptClass,
    private val verifySigned: suspend (String) -> Boolean,
    /** 授权准备；不可用时回退官方扫码。默认按学校授权链准备。 */
    private val prepareAuthorization: suspend (String, String) -> ScanAuthorizationResult =
        { _, _ ->
          ScanAuthorizationResult.Unavailable("未配置授权准备")
        },
) {

  /**
   * 在打开相机之前准备一次扫码。
   *
   * @param account 当前账号；用于把票据绑定到账号。
   * @param route 当前连接路线；切换路线会让票据失效。
   */
  suspend fun prepare(account: String, route: String): SigninPreparation =
      when (probeAuthorization()) {
        SchoolSigninAuth.Capability.UNAVAILABLE,
        SchoolSigninAuth.Capability.EXPIRED -> {
          guard.cancel()
          SigninPreparation.Fallback(
              SchoolSigninAuth.missingConditions().joinToString("；") { it.description }
          )
        }
        SchoolSigninAuth.Capability.AVAILABLE -> {
          if (guard.hasPendingAttempt()) {
            SigninPreparation.Busy
          } else {
            // 先准备授权材料；拿不到就回退，绝不在没有签名的情况下提交。
            when (val authorization = prepareAuthorization(account, route)) {
              is ScanAuthorizationResult.Unavailable -> {
                SchoolSigninAuth.update(
                    SchoolSigninAuth.Capability.EXPIRED,
                    SchoolSigninAuth.missingConditions(),
                )
                guard.cancel()
                SigninPreparation.Fallback(authorization.reason)
              }
              is ScanAuthorizationResult.Ready -> {
                SigninPreparation.Ready(guard.begin(account, route), authorization.authorization)
              }
            }
          }
        }
      }

  /**
   * 校验扫描到的二维码是否属于当天课程。
   *
   * @param qr 解析出的二维码信息；null 表示不是课堂签到码。
   * @param todayCourseIds 学校当天课程里的排课 ID 集合。
   */
  fun validateQr(qr: ScannedSigninQr?, todayCourseIds: Set<String>): QrValidation =
      when {
        qr == null -> QrValidation.NotClassQr
        qr.courseSchedId.isBlank() -> QrValidation.NotClassQr
        qr.courseSchedId in todayCourseIds -> QrValidation.Matched
        else -> QrValidation.NotInTodayCourses(qr.courseSchedId)
      }

  /**
   * 提交一次签到。
   *
   * 只有票据有效才发请求；回执明确成功才报成功，不确定时只读核对。 任何情况下都不重发。
   */
  suspend fun submit(
      ticket: SigninAttemptTicket,
      qr: ScannedSigninQr,
      courseConfirmed: Boolean,
      authorization: ScanAuthorization? = null,
  ): SigninOutcome {
    if (!courseConfirmed) return SigninOutcome.Abandoned
    val authorization = authorization ?: return SigninOutcome.Abandoned
    if (!guard.claim(ticket)) return SigninOutcome.Abandoned
    val receipt =
        runCatching { submitOnce(SigninRequest(ticket.account, ticket.route, qr, authorization)) }
            .getOrDefault(SigninReceiptClass.Unknown)
    return when (receipt) {
      SigninReceiptClass.Success -> SigninOutcome.Signed
      is SigninReceiptClass.BusinessRejected -> SigninOutcome.Rejected(receipt.message)
      SigninReceiptClass.Unknown -> {
        val signed = runCatching { verifySigned(qr.courseSchedId) }.getOrDefault(false)
        if (signed) SigninOutcome.ReconciledSigned else SigninOutcome.Unconfirmed
      }
    }
  }

  /** 取消当前尝试：关闭扫码、退出登录、切换账号或路线时调用。 */
  suspend fun cancel() = guard.cancel()
}

/** 一次扫码签到的请求材料，含已备好的签名。 */
data class SigninRequest(
    val account: String,
    val route: String,
    val qr: ScannedSigninQr,
    val authorization: ScanAuthorization,
)

/** 课堂签到二维码里与签到相关的部分。 */
data class ScannedSigninQr(val courseSchedId: String, val timestamp: String?)

/** 扫码准备结果。 */
sealed interface SigninPreparation {
  /** 可以打开相机，并携带本次尝试票据与已备好的签名材料。 */
  data class Ready(
      val ticket: SigninAttemptTicket,
      val authorization: ScanAuthorization,
  ) : SigninPreparation

  /** 学校授权不可用，必须回退到官方智慧教室扫码。 */
  data class Fallback(val reason: String) : SigninPreparation

  /** 已有未完成的尝试，阻止重复打开。 */
  data object Busy : SigninPreparation
}

/** 二维码校验结果。 */
sealed interface QrValidation {
  /** 属于当天课程，可以直接提交。 */
  data object Matched : QrValidation

  /** 不是课堂签到码。 */
  data object NotClassQr : QrValidation

  /** 是课堂码，但不属于当天课程，必须显式确认后才能继续。 */
  data class NotInTodayCourses(val courseSchedId: String) : QrValidation
}
