package cn.edu.ubaa.plus.api.feature

import java.net.URI
import java.net.URLDecoder

internal data class IclassSigninPayload(val courseSchedId: String, val timestamp: String)

internal fun parseIclassSigninPayload(raw: String): IclassSigninPayload? {
  val input = raw.trim()
  val target = input.substringBefore('?')
  if ('?' !in input || input.any(Char::isISOControl) || '\\' in target) return null
  val path = "/app/course/stu_scan_sign.action"
  val uri = runCatching { URI(input) }.getOrNull() ?: return null
  if (uri.isAbsolute) {
    if (
        uri.scheme.lowercase() !in setOf("http", "https") ||
            !uri.host.equals("iclass.buaa.edu.cn", ignoreCase = true) ||
            uri.rawAuthority?.lowercase() !in
                setOf(
                    "iclass.buaa.edu.cn",
                    "iclass.buaa.edu.cn:8081",
                    "iclass.buaa.edu.cn:8346",
                    "iclass.buaa.edu.cn:8347",
                ) ||
            uri.rawPath !in setOf(path, "/eschool$path")
    )
        return null
  } else if (target != path && target != path.drop(1)) {
    return null
  }

  val fields = mutableMapOf<String, String>()
  for (part in uri.rawQuery.orEmpty().split('&')) {
    val name = decodeSigninField(part.substringBefore('=')) ?: return null
    if (name != "courseSchedId" && name != "timestamp") continue
    val value = decodeSigninField(part.substringAfter('=', "")) ?: return null
    if (fields.put(name, value) != null) return null
  }
  val id = fields["courseSchedId"]?.takeIf(IclassSigninLink::isUsableCourseSchedId) ?: return null
  val stamp =
      fields["timestamp"]?.takeIf {
        it.isNotEmpty() && it.all { digit -> digit in '0'..'9' } && it.toULongOrNull() != null
      } ?: return null
  return IclassSigninPayload(id, stamp)
}

private fun decodeSigninField(value: String): String? =
    runCatching { URLDecoder.decode(value, "UTF-8") }.getOrNull()
