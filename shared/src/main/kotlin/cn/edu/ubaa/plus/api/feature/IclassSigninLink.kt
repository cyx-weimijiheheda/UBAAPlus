package cn.edu.ubaa.plus.api.feature

/** iClass 展示二维码使用的校方地址，与当前连接路线无关。 */
object IclassSigninLink {
  const val BASE_URL = "http://iclass.buaa.edu.cn:8081/eschool/app/course/stu_scan_sign.action"

  fun build(courseSchedId: String, timestamp: Long): String =
      "$BASE_URL?courseSchedId=${encode(courseSchedId)}&timestamp=$timestamp"

  fun isUsableCourseSchedId(value: String?): Boolean =
      value != null && value != "0" && value.matches(Regex("[A-Za-z0-9_.-]+"))

  private fun encode(value: String): String =
      java.net.URLEncoder.encode(value, Charsets.UTF_8.name())
}
