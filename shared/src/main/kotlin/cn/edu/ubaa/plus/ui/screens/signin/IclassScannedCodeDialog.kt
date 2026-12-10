package cn.edu.ubaa.plus.ui.screens.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.ubaa.plus.api.feature.SigninApi
import cn.edu.ubaa.plus.api.feature.parseIclassSigninPayload
import cn.edu.ubaa.plus.ui.common.components.UbaaAlertDialog
import cn.edu.ubaa.plus.ui.common.components.UbaaIconAction
import cn.edu.ubaa.plus.ui.common.components.UbaaProgressIndicator

@Composable
internal fun IclassScannedCodeDialog(
    content: String,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit,
) {
  val qr = remember(content) { parseIclassSigninPayload(content) }
  val api = remember { SigninApi() }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val confirmed by rememberUpdatedState(onConfirmed)
  var status by remember(content) { mutableStateOf<String?>(null) }
  var courseName by remember(content) { mutableStateOf<String?>(null) }
  var refresh by remember(content) { mutableIntStateOf(0) }

  LaunchedEffect(qr, lifecycle, refresh) {
    if (qr == null) return@LaunchedEffect
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      status = null
      courseName = null
      api.getTodayClassesStrict()
          .fold(
              onSuccess = { response ->
                val course = response.data.singleOrNull { it.courseId == qr.courseSchedId }
                courseName = course?.courseName
                status =
                    when (course?.signStatus) {
                      1 -> "学校考勤记录显示已签到"
                      0 -> "学校考勤记录尚未显示签到。请用智慧教室官方应用扫描课堂原码，返回后会重新核对。"
                      else -> if (course == null) "该二维码未匹配到你今天的课程" else "该课程的签到状态暂无法确认"
                    }
                if (course?.signStatus == 1) confirmed()
              },
              onFailure = { status = "无法读取学校考勤，请重试" },
          )
    }
  }

  UbaaAlertDialog(
      title = { Text(courseName?.takeIf(String::isNotBlank) ?: "课堂二维码") },
      onDismissRequest = onDismiss,
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          when {
            qr == null -> Text("二维码不含有效的课堂签到信息，请扫描课堂原码。")
            status == null -> UbaaProgressIndicator()
            else -> Text(status.orEmpty())
          }
        }
      },
      confirmButton = {
        if (qr != null) {
          UbaaIconAction(
              onClick = { refresh++ },
              enabled = status != null,
              description = "刷新签到状态",
              icon = Icons.Default.Refresh,
          )
        }
      },
  )
}
