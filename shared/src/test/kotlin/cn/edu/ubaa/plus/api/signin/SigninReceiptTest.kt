package cn.edu.ubaa.plus.api.signin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

class SigninReceiptTest {

  @Test
  fun `空正文归为未知回执`() {
    // 上游参数不合规时返回 200 加空正文，不能当成成功或明确拒绝。
    assertEquals(SigninReceiptClass.Unknown, SigninReceiptClass.classify(200, "\r\n", null, null))
    assertEquals(SigninReceiptClass.Unknown, SigninReceiptClass.classify(200, "", null, null))
  }

  @Test
  fun `非 200 归为未知回执`() {
    assertEquals(SigninReceiptClass.Unknown, SigninReceiptClass.classify(500, "boom", null, null))
  }

  @Test
  fun `明确签到结果才判成功`() {
    assertIs<SigninReceiptClass.Success>(
        SigninReceiptClass.classify(200, "{\"stuSignStatus\":1}", signedIndicator = true, null)
    )
  }

  @Test
  fun `学校明确拒绝保留原提示`() {
    val receipt =
        SigninReceiptClass.classify(
            200,
            "{\"ERRMSG\":\"签到失败！\"}",
            signedIndicator = false,
            errorMessage = "签到失败！",
        )
    assertIs<SigninReceiptClass.BusinessRejected>(receipt)
    assertEquals("签到失败！", receipt.message)
  }

  @Test
  fun `未知回执只读核对已签到`() = runTest {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = { SigninReceiptClass.Unknown },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    val outcome = coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth())
    assertEquals(SigninOutcome.ReconciledSigned, outcome)
  }

  @Test
  fun `未知回执核对仍未签到时不重发`() = runTest {
    var submits = 0
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = {
              submits++
              SigninReceiptClass.Unknown
            },
            verifySigned = { false },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    assertEquals(
        SigninOutcome.Unconfirmed,
        coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth()),
    )
    assertEquals(1, submits, "不确定的回执不得自动重发")
  }

  @Test
  fun `明确成功才报成功`() = runTest {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = { SigninReceiptClass.Success },
            verifySigned = { false },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    assertEquals(
        SigninOutcome.Signed,
        coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth()),
    )
  }

  @Test
  fun `学校拒绝时透出原文案`() = runTest {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = { SigninReceiptClass.BusinessRejected("签到失败！") },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    assertEquals(
        SigninOutcome.Rejected("签到失败！"),
        coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth()),
    )
  }

  @Test
  fun `课程不匹配未经确认不得提交`() = runTest {
    var submits = 0
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = {
              submits++
              SigninReceiptClass.Success
            },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    assertEquals(
        SigninOutcome.Abandoned,
        coordinator.submit(ticket, qr(), courseConfirmed = false, authorization = auth()),
    )
    assertEquals(0, submits)
  }

  @Test
  fun `取消扫码后提交被丢弃`() = runTest {
    var submits = 0
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = {
              submits++
              SigninReceiptClass.Success
            },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    coordinator.cancel()
    assertEquals(
        SigninOutcome.Abandoned,
        coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth()),
    )
    assertEquals(0, submits)
  }

  @Test
  fun `重复点击只产生一次请求`() = runTest {
    var submits = 0
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = {
              submits++
              SigninReceiptClass.Success
            },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val ticket = assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT")).ticket
    coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth())
    coordinator.submit(ticket, qr(), courseConfirmed = true, authorization = auth())
    assertEquals(1, submits, "同一票据只能提交一次")
  }

  @Test
  fun `二维码校验区分当天课程`() {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = { SigninReceiptClass.Success },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    assertEquals(QrValidation.Matched, coordinator.validateQr(qr("1001"), setOf("1001", "1002")))
    assertIs<QrValidation.NotInTodayCourses>(
        coordinator.validateQr(qr("9999"), setOf("1001", "1002"))
    )
    assertEquals(QrValidation.NotClassQr, coordinator.validateQr(null, setOf("1001")))
    assertEquals(QrValidation.NotClassQr, coordinator.validateQr(qr(""), setOf("1001")))
  }

  private fun qr(id: String = "1001") = ScannedSigninQr(courseSchedId = id, timestamp = "1")

  private fun auth() = ScanAuthorization("task", "abcdefgh", "signature")

  private fun readyAuthorization() =
      ScanAuthorizationResult.Ready(ScanAuthorization("task", "abcdefgh", "signature"))
}
