package cn.edu.ubaa.plus.ui.screens.schedule

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.ubaa.plus.api.feature.*
import cn.edu.ubaa.plus.ui.common.components.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.io.File
import kotlinx.coroutines.*

internal fun signinOffsetMillis(value: String): Long? =
    value.toLongOrNull()?.takeIf { it >= 0 && it <= Long.MAX_VALUE / 1000 }?.times(1000)

internal fun signinQrTimestamp(base: Long, elapsed: Long, offset: String): Long? {
  val delta = signinOffsetMillis(offset) ?: return null
  return runCatching { Math.addExact(Math.addExact(base, elapsed), delta) }.getOrNull()
}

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
  val context = LocalContext.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val scope = rememberCoroutineScope()
  val api = remember { SigninApi() }
  var offset by remember(info) { mutableStateOf("10") }
  var courseId by remember(info) { mutableStateOf<String?>(null) }
  var error by remember(info) { mutableStateOf<String?>(null) }
  var baseTime by remember(info) { mutableStateOf<Long?>(null) }
  var receivedAt by remember(info) { mutableLongStateOf(0L) }
  var link by remember(info) { mutableStateOf<String?>(null) }
  var bitmap by remember(info) { mutableStateOf<Bitmap?>(null) }
  var refresh by remember { mutableIntStateOf(0) }
  var exporting by remember { mutableStateOf(false) }
  suspend fun generate(): Pair<String, Bitmap>? {
    val id = courseId ?: return null
    val base = baseTime ?: return null
    val delta =
        signinOffsetMillis(offset)
            ?: run {
              link = null
              bitmap = null
              return null
            }
    val stamp =
        signinQrTimestamp(base, android.os.SystemClock.elapsedRealtime() - receivedAt, offset)
    if (stamp == null) {
      link = null
      bitmap = null
      error = "时间偏移过大"
      return null
    }
    if (error == "时间偏移过大") error = null
    val url = IclassSigninLink.build(id, stamp)
    val image = withContext(Dispatchers.Default) { signinQrBitmap(url) }
    link = url
    bitmap = image
    return url to image
  }
  val save =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri
        ->
        if (uri != null)
            scope.launch {
              exporting = true
              try {
                val image = generate()?.second ?: error("二维码不可用")
                withContext(Dispatchers.IO) {
                  context.contentResolver.openOutputStream(uri)?.use {
                    check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                  } ?: error("无法保存图片")
                }
                UbaaToast.show("二维码已保存")
              } catch (e: CancellationException) {
                throw e
              } catch (_: Exception) {
                UbaaToast.show("保存失败，请重试")
              } finally {
                exporting = false
              }
            }
      }
  LaunchedEffect(info, refresh) {
    error = null
    courseId = null
    baseTime = null
    link = null
    bitmap = null
    val date = info.date
    if (date == null) {
      error = "缺少课程日期"
      return@LaunchedEffect
    }
    if (info.signinCourseSchedId != null) courseId = info.signinCourseSchedId
    else {
      val result =
          withContext(Dispatchers.IO) { api.getClassesForDate(date.toString().replace("-", "")) }
      fun time(raw: String?) =
          cn.edu.ubaa.plus.model.format.parseUbaaTime(raw)?.let {
            cn.edu.ubaa.plus.model.format.formatUbaaTime(it)
          }
      val matches =
          result.getOrNull()?.data.orEmpty().filter {
            it.courseName.replace(" ", "") == info.courseName.replace(" ", "") &&
                time(it.classBeginTime) == time(info.beginTime) &&
                time(it.classEndTime) == time(info.endTime)
          }
      if (matches.size != 1) {
        error = if (result.isFailure) "课时信息读取失败，请刷新" else "未匹配到唯一课时，暂无法生成二维码"
        return@LaunchedEffect
      }
      courseId = matches.single().courseId.takeIf(IclassSigninLink::isUsableCourseSchedId)
    }
    val timestamp = withContext(Dispatchers.IO) { api.currentTimestamp() }
    if (timestamp == null) {
      error = "服务器时间读取失败，请刷新"
      return@LaunchedEffect
    }
    baseTime = timestamp
    receivedAt = android.os.SystemClock.elapsedRealtime()
  }
  LaunchedEffect(courseId, baseTime, offset, lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (isActive) {
        generate()
        delay(3000)
      }
    }
  }
  Text("课程签到二维码", style = MaterialTheme.typography.titleMedium)
  UbaaTextField(
      value = offset,
      onValueChange = { offset = it },
      label = { Text("时间偏移（秒）") },
      singleLine = true,
      isError = signinOffsetMillis(offset) == null,
      modifier = Modifier.fillMaxWidth(),
  )
  error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
  bitmap?.let { Image(it.asImageBitmap(), "课程签到二维码", Modifier.fillMaxWidth().aspectRatio(1f)) }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
    UbaaIconAction(onClick = { refresh++ }, description = "刷新二维码", icon = Icons.Default.Refresh)
    UbaaIconAction(
        onClick = {
          scope.launch {
            generate()?.first?.let {
              (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                  .setPrimaryClip(ClipData.newPlainText("签到链接", it))
              UbaaToast.show("签到链接已复制")
            }
          }
        },
        description = "复制签到链接",
        icon = Icons.Default.Link,
        enabled = link != null && signinOffsetMillis(offset) != null,
    )
    UbaaIconAction(
        onClick = {
          scope.launch {
            exporting = true
            try {
              val image = generate()?.second ?: return@launch
              val uri =
                  withContext(Dispatchers.IO) {
                    val folder = File(context.cacheDir, "signin-qr").apply { mkdirs() }
                    folder
                        .listFiles()
                        ?.filter { System.currentTimeMillis() - it.lastModified() > 3600000 }
                        ?.forEach { it.delete() }
                    val file = File(folder, "qr-${System.nanoTime()}.png")
                    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(context, context.packageName + ".qr", file)
                  }
              (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                  .setPrimaryClip(ClipData.newUri(context.contentResolver, "签到二维码", uri))
              UbaaToast.show("二维码图片已复制")
            } catch (e: CancellationException) {
              throw e
            } catch (_: Exception) {
              UbaaToast.show("复制图片失败")
            } finally {
              exporting = false
            }
          }
        },
        description = "复制二维码图片",
        icon = Icons.Default.ContentCopy,
        enabled = bitmap != null && !exporting && signinOffsetMillis(offset) != null,
    )
    UbaaIconAction(
        onClick = {
          if (android.os.Build.VERSION.SDK_INT < 29) save.launch("课堂签到.png")
          else
              scope.launch {
                exporting = true
                try {
                  val image = generate()?.second ?: return@launch
                  withContext(Dispatchers.IO) {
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
                  UbaaToast.show("二维码已保存到相册")
                } catch (e: CancellationException) {
                  throw e
                } catch (_: Exception) {
                  UbaaToast.show("保存失败，请重试")
                } finally {
                  exporting = false
                }
              }
        },
        description = "下载二维码",
        icon = Icons.Default.Download,
        enabled = bitmap != null && !exporting && signinOffsetMillis(offset) != null,
    )
  }
}
