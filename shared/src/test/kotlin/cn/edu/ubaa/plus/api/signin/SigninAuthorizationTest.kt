package cn.edu.ubaa.plus.api.signin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SigninAuthorizationTest {

  @Test
  fun `授权未探测通过时不放开原生提交`() {
    // 初始状态与登录失败后都应为不可用，避免误走原生提交。
    SchoolSigninAuth.reset()
    assertEquals(SchoolSigninAuth.Capability.UNAVAILABLE, SchoolSigninAuth.probe())
    assertFalse(SchoolSigninAuth.allowsNativeSubmit())
  }

  @Test
  fun `缺失条件逐项可解释`() {
    SchoolSigninAuth.reset()
    val missing = SchoolSigninAuth.missingConditions()
    assertTrue(missing.contains(SchoolSigninAuth.MissingCondition.REGISTERED_CLIENT))
    assertTrue(missing.contains(SchoolSigninAuth.MissingCondition.DELEGATED_CALLBACK))
    assertTrue(missing.contains(SchoolSigninAuth.MissingCondition.NATIVE_CLIENT_PROTOCOL))
  }

  @Test
  fun `授权不可用时准备阶段直接回退`() = runTest {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.UNAVAILABLE },
            submitOnce = { SigninReceiptClass.Success },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    val prepared = coordinator.prepare(account = "u1", route = "DIRECT")
    assertIs<SigninPreparation.Fallback>(prepared)
    assertTrue((prepared as SigninPreparation.Fallback).reason.contains("未为 UBAAPlus 登记"))
  }

  @Test
  fun `授权过期时同样回退而不是提交`() = runTest {
    var submitted = 0
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.EXPIRED },
            submitOnce = {
              submitted++
              SigninReceiptClass.Success
            },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    assertIs<SigninPreparation.Fallback>(coordinator.prepare("u1", "DIRECT"))
    assertEquals(0, submitted, "授权不可用不得发起任何写请求")
  }

  @Test
  fun `授权可用时才允许准备`() = runTest {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = { SigninReceiptClass.Success },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT"))
  }

  @Test
  fun `账号切换后旧票据失效`() = runTest {
    val guard = SigninAttemptGuard()
    val old = guard.begin("u1", "DIRECT")
    // 切换到另一个账号会重新开始，旧票据不再可提交。
    guard.begin("u2", "DIRECT")
    assertFalse(guard.claim(old))
  }

  @Test
  fun `路线切换后旧票据失效`() = runTest {
    val guard = SigninAttemptGuard()
    val old = guard.begin("u1", "DIRECT")
    guard.begin("u1", "WEBVPN")
    assertFalse(guard.claim(old))
  }

  @Test
  fun `取消后不能继续提交`() = runTest {
    val guard = SigninAttemptGuard()
    val ticket = guard.begin("u1", "DIRECT")
    guard.cancel()
    assertFalse(guard.claim(ticket))
  }

  @Test
  fun `重复点击只能提交一次`() = runTest {
    val guard = SigninAttemptGuard()
    val ticket = guard.begin("u1", "DIRECT")
    assertTrue(guard.claim(ticket))
    assertFalse(guard.claim(ticket), "同一票据不得复用")
  }

  @Test
  fun `有未完成尝试时阻止重复打开`() = runTest {
    val coordinator =
        SigninCoordinator(
            probeAuthorization = { SchoolSigninAuth.Capability.AVAILABLE },
            submitOnce = { SigninReceiptClass.Success },
            verifySigned = { true },
            prepareAuthorization = { _, _ -> readyAuthorization() },
        )
    assertIs<SigninPreparation.Ready>(coordinator.prepare("u1", "DIRECT"))
    assertEquals(SigninPreparation.Busy, coordinator.prepare("u1", "DIRECT"))
  }

  private fun readyAuthorization() =
      ScanAuthorizationResult.Ready(ScanAuthorization("task", "abcdefgh", "signature"))
}
