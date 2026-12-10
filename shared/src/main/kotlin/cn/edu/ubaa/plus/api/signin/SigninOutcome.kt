package cn.edu.ubaa.plus.api.signin

/**
 * 一次扫码签到的结果。
 *
 * 只有学校回执明确成功才报 [SigninOutcome.Signed]；回执不确定时一律只读核对，不做自动重发 —— 未知结果被当成失败后重试，可能造成重复签到或误记违约。
 */
sealed interface SigninOutcome {
  /** 学校回执明确成功。 */
  data object Signed : SigninOutcome

  /** 学校回执明确失败，保留学校原文案。 */
  data class Rejected(val message: String) : SigninOutcome

  /**
   * 回执不确定；只读核对后确认已签到。
   *
   * 语义上门表示「当前学校记录显示已签到」，不表示本次请求促成了签到。
   */
  data object ReconciledSigned : SigninOutcome

  /** 回执不确定，只读核对仍未签到；提示用户先查询考勤、不要重复提交。 */
  data object Unconfirmed : SigninOutcome

  /** 学校授权不可用，需要回退到官方智慧教室扫码。 */
  data class AuthorizationUnavailable(val reason: String) : SigninOutcome

  /** 本次尝试已被取消或作用域失效（切换账号/路线、重复点击等），未提交。 */
  data object Abandoned : SigninOutcome
}

/**
 * 回执分类。
 *
 * 上游 stu_scan_sign 在参数不合规时会返回 200 加空正文，这既不是成功也不是明确拒绝， 因此必须单独归为 [Unknown]，交给只读核对处理。
 */
sealed interface SigninReceiptClass {
  /** 明确的业务成功。 */
  data object Success : SigninReceiptClass

  /** 学校明确拒绝，带原文案。 */
  data class BusinessRejected(val message: String) : SigninReceiptClass

  /** 空正文、非 200、缺少业务状态等，无法判断。 */
  data object Unknown : SigninReceiptClass

  companion object {
    /**
     * 按 HTTP 状态与正文归类回执。
     *
     * @param status HTTP 状态码。
     * @param body 正文；空白视为无业务状态。
     * @param signedIndicator 正文里表示「已签到」的判定结果；null 表示没有该字段。
     * @param errorMessage 学校给出的错误文案，仅在被明确拒绝时有意义。
     */
    fun classify(
        status: Int,
        body: String,
        signedIndicator: Boolean?,
        errorMessage: String?,
    ): SigninReceiptClass {
      if (status != 200) return Unknown
      if (body.isBlank()) return Unknown
      if (signedIndicator == true) return Success
      val message = errorMessage?.trim().orEmpty()
      if (message.isNotEmpty()) return BusinessRejected(message)
      return Unknown
    }
  }
}
