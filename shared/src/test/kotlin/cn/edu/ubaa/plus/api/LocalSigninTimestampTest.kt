package cn.edu.ubaa.plus.api

import cn.edu.ubaa.plus.api.local.*
import cn.edu.ubaa.plus.model.dto.UserData
import cn.edu.ubaa.plus.testing.TestSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.request.HttpResponseData
import io.ktor.http.*
import kotlin.test.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

class LocalSigninTimestampTest {
  @BeforeTest
  fun setup() {
    TestSettings.installInMemorySettings()
    ConnectionRuntime.clearSelectedMode()
    ConnectionModeStore.save(ConnectionMode.DIRECT)
    ConnectionRuntime.resolveSelectedMode()
    LocalAuthSessionStore.save(
        LocalAuthSession(
            "synthetic",
            UserData("Test", "synthetic"),
            "2026-11-20T00:00:00Z",
            "2026-11-20T00:00:00Z",
        )
    )
    LocalUpstreamClientProvider.reset()
  }

  @AfterTest
  fun cleanup() {
    LocalUpstreamClientProvider.reset()
    LocalAuthSessionStore.clearAllScopes()
    ConnectionRuntime.clearSelectedMode()
  }

  private fun timestampBackend(
      response: suspend MockRequestHandleScope.() -> HttpResponseData
  ): LocalSigninApiBackend {
    val engine = MockEngine { request ->
      assertEquals(HttpMethod.Get, request.method)
      assertEquals("/app/common/get_timestamp.action", request.url.encodedPath)
      response()
    }
    LocalUpstreamClientProvider.clientFactory = { HttpClient(engine) { followRedirects = it } }
    return LocalSigninApiBackend()
  }

  @Test
  fun `每次读取采用该次响应的毫秒时间戳`() = runTest {
    var count = 0
    val backend = timestampBackend {
      count++
      respond(
          if (count == 1) """{"timestamp":1713600000001}""" else """{"timestamp":"1713600002002"}"""
      )
    }
    assertEquals(1713600000001L, backend.currentTimestamp())
    assertEquals(1713600002002L, backend.currentTimestamp())
    assertEquals(2, count)
  }

  @Test
  fun `拒绝错误响应及无效毫秒时间戳`() = runTest {
    for ((body, status) in
        listOf(
            """{"timestamp":1713600000000}""" to HttpStatusCode.BadGateway,
            """{"timestamp":"not-a-number"}""" to HttpStatusCode.OK,
            """{"timestamp":-1}""" to HttpStatusCode.OK,
        )) {
      assertNull(timestampBackend { respond(body, status) }.currentTimestamp())
      LocalUpstreamClientProvider.reset()
    }
  }

  @Test
  fun `切到后台可取消取时请求`() = runTest {
    val backend = timestampBackend { throw CancellationException("fixture") }
    assertFailsWith<CancellationException> { backend.currentTimestamp() }
  }
}
