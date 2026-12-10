package cn.edu.ubaa.plus.api

import cn.edu.ubaa.plus.api.feature.parseIclassSigninPayload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IclassScanPayloadTest {

  @Test
  fun `解析完整签到 URL`() {
    val payload =
        parseIclassSigninPayload(
            "http://iclass.buaa.edu.cn:8081/eschool/app/course/stu_scan_sign.action" +
                "?courseSchedId=12345&timestamp=1713600123456"
        )

    assertEquals("12345", payload?.courseSchedId)
    assertEquals("1713600123456", payload?.timestamp)
  }

  @Test
  fun `仅接受学校签到地址和唯一的十进制时间戳`() {
    val path = "/app/course/stu_scan_sign.action"
    val query = "?courseSchedId=abc-1&timestamp=99"
    assertEquals("abc-1", parseIclassSigninPayload(path + query)?.courseSchedId)
    assertEquals(
        "99",
        parseIclassSigninPayload("https://iclass.buaa.edu.cn:8346$path$query")?.timestamp,
    )
    for (invalid in
        listOf(
            "https://example.com$path$query",
            "https://fake@iclass.buaa.edu.cn$path$query",
            "https://iclass.buaa.edu.cn:1234$path$query",
            "/other$query",
            path + "?courseSchedId=abc-1",
            path + query + "&timestamp=11",
            path + "?courseSchedId=abc-1&timestamp=1.1",
            query.drop(1),
            """{"courseSchedId":"abc-1","timestamp":"99"}""",
        )) assertNull(parseIclassSigninPayload(invalid), invalid)
  }

  @Test
  fun `缺少课程安排 ID 时返回 null`() {
    assertNull(parseIclassSigninPayload("https://example.com/foo?timestamp=1"))
    assertNull(parseIclassSigninPayload("随便一段文字"))
    assertNull(parseIclassSigninPayload(""))
  }
}
