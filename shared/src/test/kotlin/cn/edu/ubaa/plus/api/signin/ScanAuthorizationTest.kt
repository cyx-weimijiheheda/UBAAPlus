package cn.edu.ubaa.plus.api.signin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class ScanAuthorizationTest {

  @Test
  fun `HMAC 签名内容与顺序固定`() {
    // 签名内容是 JYDSIGN + taskid + nonce + stu_scan_sign，用 signSecret 做 HMAC-SHA256。
    val provider = ScanAuthorizationProvider(fetchOAuthCode = { null }, fetchSignSecret = { null })
    val mac = javax.crypto.Mac.getInstance("HmacSHA256")
    mac.init(javax.crypto.spec.SecretKeySpec("s".repeat(32).toByteArray(), "HmacSHA256"))
    val expected = mac.doFinal(("JYDSIGN" + "task123" + "abcdefgh" + "stu_scan_sign").toByteArray())
    val actual = provider.sign("s".repeat(32), "task123", "abcdefgh")
    assertEquals(expected.joinToString("") { byte -> "%02x".format(byte) }, actual)
    assertEquals(64, actual.length)
  }

  @Test
  fun `准备成功时带出签名材料`() = runTest {
    val provider =
        ScanAuthorizationProvider(
            fetchOAuthCode = { "code-1" },
            fetchSignSecret = { "task123" to "s".repeat(32) },
        )
    val result = provider.prepare()
    val ready = assertIs<ScanAuthorizationResult.Ready>(result)
    assertEquals("task123", ready.authorization.taskId)
    assertEquals(8, ready.authorization.nonce.length)
    assertEquals(64, ready.authorization.signature.length)
  }

  @Test
  fun `拿不到 code 时回退`() = runTest {
    val provider =
        ScanAuthorizationProvider(fetchOAuthCode = { null }, fetchSignSecret = { "a" to "b" })
    assertIs<ScanAuthorizationResult.Unavailable>(provider.prepare())
  }

  @Test
  fun `签名密钥长度不对时回退`() = runTest {
    val provider =
        ScanAuthorizationProvider(
            fetchOAuthCode = { "code-1" },
            fetchSignSecret = { "task" to "short" },
        )
    assertIs<ScanAuthorizationResult.Unavailable>(provider.prepare())
  }

  @Test
  fun `只接受 iClass 授权回调里的 code`() {
    assertEquals(
        "abc",
        extractOAuthCode("https://iclass.buaa.edu.cn:8346/?type=jumpMyCenter&code=abc"),
    )
    // 非 iClass 域名、端口不符、缺少 code 都要拒绝。
    assertNull(extractOAuthCode("https://evil.example.com/?code=abc"))
    assertNull(extractOAuthCode("https://iclass.buaa.edu.cn:9999/?code=abc"))
    assertNull(extractOAuthCode("https://iclass.buaa.edu.cn:8346/?type=jumpMyCenter"))
    assertNull(extractOAuthCode("not-a-url"))
  }
}
