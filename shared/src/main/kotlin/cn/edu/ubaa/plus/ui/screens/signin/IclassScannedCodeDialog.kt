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
import cn.edu.ubaa.plus.api.ibuaa.IbuaaBinding
import cn.edu.ubaa.plus.api.local.LocalUpstreamClientProvider
import cn.edu.ubaa.plus.api.signin.QrValidation
import cn.edu.ubaa.plus.api.signin.ScannedSigninQr
import cn.edu.ubaa.plus.api.signin.SchoolSigninAuth
import cn.edu.ubaa.plus.api.signin.SigninCoordinatorFactory
import cn.edu.ubaa.plus.api.storage.CredentialStore
import cn.edu.ubaa.plus.ui.common.components.UbaaAlertDialog
import cn.edu.ubaa.plus.ui.common.components.UbaaConfirmAction
import cn.edu.ubaa.plus.ui.common.components.UbaaIconAction
import cn.edu.ubaa.plus.ui.common.components.UbaaProgressIndicator

/**
 * 课堂二维码结果对话框，智慧教室页与通用扫一扫共用。
 *
 * 只读核对始终保留：回执是否由本应用提交并不影响「学校考勤记录当前显示什么」。 应用内原生提交是否可用由 [SchoolSigninAuth] 决定，不可用时明确提示改用官方应用扫码。
 */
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
  // 协调器接真实接口：授权准备走 i 北航原生会话，提交走 iClass 扫码接口。
  val coordinator = remember {
    SigninCoordinatorFactory.create(
        binding =
            IbuaaBinding(
                clientFactory = { LocalUpstreamClientProvider.shared() },
                credentials = {
                  val username = CredentialStore.getUsername()?.takeIf { it.isNotBlank() }
                  val password = CredentialStore.getPassword()?.takeIf { it.isNotBlank() }
                  if (username != null && password != null) username to password else null
                },
            ),
        api = api,
    )
  }
  var status by remember(content) { mutableStateOf<String?>(null) }
  var courseName by remember(content) { mutableStateOf<String?>(null) }
  var mismatch by remember(content) { mutableStateOf<String?>(null) }
  var refresh by remember(content) { mutableIntStateOf(0) }

  LaunchedEffect(qr, lifecycle, refresh) {
    if (qr == null) return@LaunchedEffect
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      status = null
      courseName = null
      mismatch = null
      api.getTodayClassesStrict()
          .fold(
              onSuccess = { response ->
                val ids = response.data.map { it.courseId }.toSet()
                val validation =
                    coordinator.validateQr(
                        ScannedSigninQr(qr.courseSchedId, qr.timestamp),
                        ids,
                    )
                when (validation) {
                  is QrValidation.NotInTodayCourses -> {
                    mismatch = qr.courseSchedId
                    status = "该二维码不属于你今天的课程，请确认是否为当前课堂的原码。"
                  }
                  QrValidation.NotClassQr -> status = "二维码不含有效的课堂签到信息，请扫描课堂原码。"
                  QrValidation.Matched -> {
                    val course = response.data.singleOrNull { it.courseId == qr.courseSchedId }
                    courseName = course?.courseName
                    status =
                        when (course?.signStatus) {
                          1 -> "学校考勤记录显示已签到"
                          0 ->
                              if (SchoolSigninAuth.allowsNativeSubmit()) {
                                "学校考勤记录尚未显示签到"
                              } else {
                                "学校要求企业微信授权的课堂签名，本应用无法代为提交。请用智慧教室官方应用扫描课堂原码，返回后会重新核对。"
                              }
                          else -> "该课程的签到状态暂无法确认"
                        }
                    if (course?.signStatus == 1) confirmed()
                  }
                }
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
        if (mismatch != null) {
          // 课程不匹配必须显式确认，确认后才允许继续核对。
          UbaaConfirmAction(
              onClick = {
                mismatch = null
                refresh++
              },
              description = "确认这是当前课堂的二维码",
          )
        } else if (qr != null) {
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
