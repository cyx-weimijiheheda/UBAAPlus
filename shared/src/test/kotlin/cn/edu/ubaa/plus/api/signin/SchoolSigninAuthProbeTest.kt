package cn.edu.ubaa.plus.api.signin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SchoolSigninAuthProbeTest {

  @Test
  fun `未允许自动登录时不探测也不放开提交`() = runTest {
    SchoolSigninAuth.reset()
    val probe = SchoolSigninAuthProbe(binding = null)
    // 没有绑定就没有会话来源；不应把授权标成可用。
    val result = probe.probe(account = "u1", route = "DIRECT", allowed = false)
    assertEquals(SchoolSigninAuth.Capability.UNAVAILABLE, result)
    assertFalse(SchoolSigninAuth.allowsNativeSubmit())
  }

  @Test
  fun `清除后回到不可用并带出缺失条件`() = runTest {
    SchoolSigninAuth.update(SchoolSigninAuth.Capability.AVAILABLE)
    assertTrue(SchoolSigninAuth.allowsNativeSubmit())

    val probe = SchoolSigninAuthProbe(binding = null)
    probe.clear()

    assertEquals(SchoolSigninAuth.Capability.UNAVAILABLE, SchoolSigninAuth.probe())
    assertFalse(SchoolSigninAuth.allowsNativeSubmit())
    assertTrue(SchoolSigninAuth.missingConditions().isNotEmpty())
  }

  @Test
  fun `曾可用但会话失效时标记为过期`() = runTest {
    SchoolSigninAuth.update(SchoolSigninAuth.Capability.AVAILABLE)
    val probe = SchoolSigninAuthProbe(binding = null)

    // 没有可用会话 -> 曾经可用，因此是过期而不是全新不可用。
    val result = probe.probe(account = "u1", route = "DIRECT", allowed = true)
    assertEquals(SchoolSigninAuth.Capability.EXPIRED, result)
  }

  @Test
  fun `恢复只尝试一次且失败保持过期`() = runTest {
    SchoolSigninAuth.update(SchoolSigninAuth.Capability.EXPIRED)
    val probe = SchoolSigninAuthProbe(binding = null)

    assertFalse(probe.recoverOnce(account = "u1", route = "DIRECT"))
    assertEquals(SchoolSigninAuth.Capability.EXPIRED, SchoolSigninAuth.probe())
  }
}
