package cn.edu.ubaa.plus.ui.screens.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.edu.ubaa.plus.api.ConnectionMode
import cn.edu.ubaa.plus.model.dto.IclassAttendanceRecordDto
import cn.edu.ubaa.plus.model.dto.TodayClass
import cn.edu.ubaa.plus.model.format.formatUbaaDate
import cn.edu.ubaa.plus.ui.common.components.UbaaDropdownSelector
import cn.edu.ubaa.plus.ui.common.components.UbaaProgressIndicator
import cn.edu.ubaa.plus.ui.common.components.UbaaPullToRefresh
import cn.edu.ubaa.plus.ui.common.components.UbaaSectionHeader
import cn.edu.ubaa.plus.ui.common.components.UbaaTextButton
import cn.edu.ubaa.plus.ui.common.components.UbaaToastEffect
import cn.edu.ubaa.plus.ui.screens.menu.TodayClassCard
import cn.edu.ubaa.plus.ui.screens.menu.homeCourseEntries
import cn.edu.ubaa.plus.ui.screens.schedule.CourseDetailDialog
import cn.edu.ubaa.plus.ui.screens.schedule.CourseDetailInfo
import cn.edu.ubaa.plus.ui.screens.schedule.toCourseDetailInfo
import cn.edu.ubaa.plus.ui.theme.ubaaGlassSurface
import kotlinx.datetime.LocalDateTime

/** 智慧教室：今日课程一键签到 + 本学期考勤查询。扫码入口在标题栏。 */
@Composable
internal fun IclassHomeScreen(
    viewModel: SigninViewModel,
    connectionMode: ConnectionMode,
    todayClasses: List<TodayClass>,
    scheduleLoading: Boolean,
    scheduleError: String?,
    now: LocalDateTime,
    onRefreshSchedule: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()
  var selectedInfo by remember { mutableStateOf<CourseDetailInfo?>(null) }
  val entries =
      homeCourseEntries(todayClasses, uiState.classes, !uiState.isLoading && uiState.error == null)
  selectedInfo?.let { CourseDetailDialog(it) { selectedInfo = null } }

  UbaaToastEffect(uiState.signinResult) { viewModel.clearSigninResult() }

  Scaffold(
      containerColor = androidx.compose.ui.graphics.Color.Transparent,
      contentWindowInsets =
          WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
  ) { padding ->
    UbaaPullToRefresh(
        refreshing = uiState.isLoading || scheduleLoading,
        onRefresh = {
          onRefreshSchedule()
          viewModel.loadTodayClasses()
          viewModel.reloadAttendanceIndex(preserveSelection = true)
        },
        modifier = Modifier.padding(padding),
    ) {
      LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (connectionMode != ConnectionMode.WEBVPN) {
          item {
            Card(
                modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor =
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                    ),
            ) {
              Text(
                  text = "直连模式下智慧教室需要校园网；校外请切换到 WebVPN 后使用。",
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }
        }

        item { SectionTitle("今日课程") }

        when {
          scheduleLoading && entries.isEmpty() -> item { EmptyHint("正在加载今日课程…") }
          scheduleError != null && entries.isEmpty() ->
              item { RetryRow(scheduleError, onRefreshSchedule) }
          entries.isEmpty() && uiState.error != null ->
              item { RetryRow(uiState.error.orEmpty(), viewModel::loadTodayClasses) }
          entries.isEmpty() -> item { EmptyHint("今日无课程安排") }
          else ->
              items(entries) { entry ->
                TodayClassCard(
                    todayClass = entry.course,
                    signin = entry.signin,
                    now = now,
                    attendanceKnown = entry.attendanceKnown,
                    isSigningIn =
                        uiState.signingInCourseId != null &&
                            uiState.signingInCourseId == entry.signin?.courseId,
                    onClick = {
                      selectedInfo =
                          entry.course
                              .toCourseDetailInfo(now.date)
                              .copy(signinCourseSchedId = entry.signin?.courseId)
                    },
                )
              }
        }

        item {
          Spacer(modifier = Modifier.height(4.dp))
          HorizontalDivider()
          Spacer(modifier = Modifier.height(4.dp))
        }

        item {
          SectionTitle(
              text = "考勤查询",
              subtitle = uiState.attendanceTermName,
          )
        }

        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AttendanceDropdown(
                label = "学年学期",
                selectedText = uiState.selectedAttendanceTerm?.name ?: "选择学年学期",
                options = uiState.attendanceTerms.map { it.code to it.name },
                enabled = uiState.attendanceTerms.isNotEmpty() && !uiState.attendanceTermsLoading,
                onSelected = viewModel::selectAttendanceTerm,
            )
            AttendanceDropdown(
                label = "课程",
                selectedText =
                    uiState.selectedAttendanceCourse?.let { course ->
                      course.courseName +
                          course.teacherName.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    } ?: "选择课程",
                options =
                    uiState.attendanceCourses.map { course ->
                      course.courseId to
                          course.courseName +
                              course.teacherName
                                  .takeIf { it.isNotBlank() }
                                  ?.let { " · $it" }
                                  .orEmpty()
                    },
                enabled =
                    uiState.attendanceCourses.isNotEmpty() && !uiState.attendanceCoursesLoading,
                onSelected = viewModel::selectAttendanceCourse,
            )
          }
        }

        when {
          uiState.attendanceTermsLoading ||
              uiState.attendanceCoursesLoading ||
              (uiState.attendanceLoading && uiState.attendanceRecords.isEmpty()) ->
              item {
                Box(
                    modifier = Modifier.fillMaxWidth().height(80.dp),
                    contentAlignment = Alignment.Center,
                ) {
                  UbaaProgressIndicator()
                }
              }
          uiState.attendanceError != null ->
              item {
                RetryRow(
                    message = uiState.attendanceError.orEmpty(),
                    onRetry = viewModel::retryAttendance,
                )
              }
          uiState.attendanceCourses.isEmpty() -> item { EmptyHint("该学期暂无课程") }
          uiState.attendanceSelectedCourseId == null -> item { EmptyHint("请选择课程") }
          uiState.attendanceRecords.isEmpty() -> item { EmptyHint("该课程暂无考勤记录") }
          else -> {
            val groups =
                uiState.attendanceRecords.groupBy { record ->
                  recordDate(record).ifBlank { "未知日期" }
                }
            groups.forEach { (date, records) ->
              item(key = "attendance-date-$date") {
                Text(
                    text = if (date == "未知日期") date else formatUbaaDate(date),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
              }
              items(records) { record -> AttendanceRecordCard(record) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AttendanceDropdown(
    label: String,
    selectedText: String,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    onSelected: (String) -> Unit,
) {
  UbaaDropdownSelector(
      selectedText = selectedText,
      label = label,
      options = options.map { it.second },
      enabled = enabled,
      onSelected = { index -> options.getOrNull(index)?.let { onSelected(it.first) } },
  )
}

@Composable
private fun SectionTitle(text: String, subtitle: String? = null) {
  UbaaSectionHeader(title = text, subtitle = subtitle)
}

@Composable
private fun EmptyHint(text: String) {
  Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
  )
}

@Composable
private fun RetryRow(message: String, onRetry: () -> Unit) {
  Card(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
      colors =
          CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
          ),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
      Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
      )
      UbaaTextButton(onClick = onRetry) { Text("重试") }
    }
  }
}

@Composable
private fun AttendanceRecordCard(record: IclassAttendanceRecordDto) {
  val signed = record.signStatus == 1
  Card(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
      colors =
          CardDefaults.cardColors(
              containerColor =
                  if (signed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
          ),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
            text = record.courseName.ifBlank { "未知课程" },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        if (record.teacherName.isNotBlank()) {
          Text(
              text = record.teacherName,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
              imageVector = Icons.Default.AccessTime,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
              text = attendanceTimeText(record),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (signed) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = "已签到",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
      } else {
        Text(
            text = attendanceStatusText(record.signStatus),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

private fun recordDate(record: IclassAttendanceRecordDto): String {
  val raw = record.teachTime.ifBlank { record.classBeginTime }
  return Regex("""\d{4}-\d{2}-\d{2}""").find(raw)?.value ?: raw
}

private fun attendanceTimeText(record: IclassAttendanceRecordDto): String {
  val begin = record.classBeginTime.takeIf { it.isNotBlank() }?.take(5)
  val end = record.classEndTime.takeIf { it.isNotBlank() }?.take(5)
  return when {
    begin != null && end != null -> "$begin-$end"
    begin != null -> begin
    else -> record.teachTime
  }
}

private fun attendanceStatusText(status: Int): String =
    when (status) {
      0 -> "未签到"
      1 -> "已签到"
      else -> "状态 $status"
    }
