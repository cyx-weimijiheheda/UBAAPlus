package cn.edu.ubaa.plus.ui.screens.schedule

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.ubaa.plus.api.feature.IclassSigninLink
import cn.edu.ubaa.plus.api.feature.SigninApi
import cn.edu.ubaa.plus.model.dto.SigninClassDto
import cn.edu.ubaa.plus.model.format.parseUbaaTime
import cn.edu.ubaa.plus.ui.common.components.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import kotlin.time.Clock
import kotlinx.coroutines.*
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal fun isSigninQrOpen(begin: String?, end: String?, nowSeconds: Int): Boolean {
  val start = parseUbaaTime(begin)?.toSecondOfDay() ?: return false
  val finish = parseUbaaTime(end)?.toSecondOfDay() ?: return false
  return nowSeconds in (start - 600)..finish
}

private fun campusNow() = Clock.System.now().toLocalDateTime(TimeZone.of("Asia/Shanghai"))

internal fun signinQrBitmap(link: String): Bitmap {
  val matrix = MultiFormatWriter().encode(link, BarcodeFormat.QR_CODE, 768, 768)
  val pixels =
      IntArray(768 * 768) { i ->
        if (matrix[i % 768, i / 768]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
      }
  return Bitmap.createBitmap(pixels, 768, 768, Bitmap.Config.ARGB_8888)
}

@Composable
internal fun CourseSigninQr(info: CourseDetailInfo) {
  var now by remember { mutableStateOf(campusNow()) }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (isActive) {
        now = campusNow()
        delay(1_000)
      }
    }
  }
  var show by remember(info) { mutableStateOf(false) }
  if (
      info.date != now.date ||
          !isSigninQrOpen(info.beginTime, info.endTime, now.time.toSecondOfDay())
  ) {
    return
  }
  UbaaTextButton(onClick = { show = true }) { Text("上课二维码") }
  if (show) SigninQrDialog(info, onDismiss = { show = false })
}

@Composable
private fun SigninQrDialog(info: CourseDetailInfo, onDismiss: () -> Unit) {
  val scope = rememberCoroutineScope()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val context = LocalContext.current
  val api = remember { SigninApi() }
  var bitmap by remember { mutableStateOf<Bitmap?>(null) }
  var error by remember { mutableStateOf<String?>(null) }
  var retry by remember { mutableIntStateOf(0) }
  var saving by remember { mutableStateOf(false) }
  var course by remember { mutableStateOf<SigninClassDto?>(null) }
  val close by rememberUpdatedState(onDismiss)

  suspend fun render(target: SigninClassDto, offsetMs: Long): Bitmap {
    val now = campusNow()
    check(
        now.date == info.date &&
            isSigninQrOpen(target.classBeginTime, target.classEndTime, now.time.toSecondOfDay())
    ) {
      "当前不在上课二维码开放时段"
    }
    val timestamp = withContext(Dispatchers.IO) { api.currentTimestamp() } ?: error("无法获取学校服务器时间")
    val url = IclassSigninLink.build(target.courseId, Math.addExact(timestamp, offsetMs))
    return withContext(Dispatchers.Default) { signinQrBitmap(url) }
  }

  LaunchedEffect(lifecycle, retry) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      bitmap = null
      course = null
      error = null
      try {
        val classes = api.getTodayClassesStrict().getOrThrow().data
        val target =
            classes.singleOrNull {
              IclassSigninLink.isUsableCourseSchedId(it.courseId) &&
                  if (info.signinCourseSchedId != null) it.courseId == info.signinCourseSchedId
                  else
                      it.courseName.replace(" ", "") == info.courseName.replace(" ", "") &&
                          parseUbaaTime(it.classBeginTime) == parseUbaaTime(info.beginTime) &&
                          parseUbaaTime(it.classEndTime) == parseUbaaTime(info.endTime)
            } ?: error("未找到当前课程的在线签到信息")
        course = target
        coroutineScope {
          if (target.signStatus != 1)
              launch {
                while (isActive) {
                  delay(3_000)
                  val latest = api.getTodayClassesStrict().getOrNull()?.data.orEmpty()
                  if (latest.any { it.courseId == target.courseId && it.signStatus == 1 }) {
                    close()
                    break
                  }
                }
              }
          try {
            while (isActive) {
              bitmap = render(target, 0)
              delay(2_000)
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            bitmap = null
            error = e.message ?: "二维码获取失败"
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        error = "无法读取在线课程，请重试"
      } finally {
        bitmap = null
      }
    }
  }

  fun saveImage(destination: android.net.Uri? = null) {
    val target = course ?: return
    if (saving) return
    saving = true
    scope.launch {
      try {
        val image = render(target, 2_000)
        withContext(Dispatchers.IO) {
          if (destination == null) saveSigninQrToAlbum(context, image)
          else
              context.contentResolver.openOutputStream(destination)?.use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
              } ?: error("无法保存图片")
        }
        UbaaToast.show("二维码已保存，请在保存后 2–7 秒内扫描")
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        UbaaToast.show("二维码保存失败，请重试")
      } finally {
        saving = false
      }
    }
  }

  val document =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) {
        if (it != null) saveImage(it)
      }
  UbaaAlertDialog(
      onDismissRequest = onDismiss,
      title = { Text("上课二维码") },
      text = {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("打开智慧教室扫码上课")
          val current = bitmap
          when {
            current != null -> Image(current.asImageBitmap(), "上课二维码", Modifier.size(240.dp))
            error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            else -> UbaaProgressIndicator()
          }
          if (current != null) Text("二维码每 2 秒自动刷新")
        }
      },
      confirmButton = {
        if (error != null) {
          UbaaIconAction(onClick = { retry++ }, description = "重新获取", icon = Icons.Default.Refresh)
        } else {
          UbaaIconAction(
              onClick = {
                if (android.os.Build.VERSION.SDK_INT < 29) document.launch("课堂签到.png")
                else saveImage()
              },
              description = "保存二维码",
              icon = Icons.Default.Download,
              enabled = bitmap != null && !saving,
          )
        }
      },
  )
}

private fun saveSigninQrToAlbum(context: Context, image: Bitmap) {
  val values =
      android.content.ContentValues().apply {
        put(
            android.provider.MediaStore.Images.Media.DISPLAY_NAME,
            "课堂签到-${System.currentTimeMillis()}.png",
        )
        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(
            android.provider.MediaStore.Images.Media.RELATIVE_PATH,
            "Pictures/UBAAPlus",
        )
        put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
      }
  val resolver = context.contentResolver
  val uri =
      resolver.insert(
          android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          values,
      ) ?: error("无法保存图片")
  try {
    resolver.openOutputStream(uri)?.use {
      check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
    } ?: error("无法保存图片")
    values.clear()
    values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
  } catch (e: Exception) {
    resolver.delete(uri, null, null)
    throw e
  }
}
