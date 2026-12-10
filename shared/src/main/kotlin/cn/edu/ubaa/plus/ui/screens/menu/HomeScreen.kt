package cn.edu.ubaa.plus.ui.screens.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.ubaa.plus.model.dto.LibBookBookingDto
import cn.edu.ubaa.plus.model.dto.SigninClassDto
import cn.edu.ubaa.plus.model.dto.TodayClass
import cn.edu.ubaa.plus.model.format.formatUbaaDate
import cn.edu.ubaa.plus.ui.common.components.UbaaAlertDialog
import cn.edu.ubaa.plus.ui.common.components.UbaaConfirmAction
import cn.edu.ubaa.plus.ui.common.components.UbaaIconAction
import cn.edu.ubaa.plus.ui.common.components.UbaaPullToRefresh
import cn.edu.ubaa.plus.ui.common.components.UbaaStatusBadge
import cn.edu.ubaa.plus.ui.common.components.UbaaTextButton
import cn.edu.ubaa.plus.ui.screens.grade.GradeScoreUpdateNotice
import cn.edu.ubaa.plus.ui.screens.libbook.LibBookCardAction
import cn.edu.ubaa.plus.ui.screens.libbook.LibBookHomeSeatCard
import cn.edu.ubaa.plus.ui.screens.schedule.CourseDetailDialog
import cn.edu.ubaa.plus.ui.screens.schedule.CourseDetailInfo
import cn.edu.ubaa.plus.ui.screens.schedule.displayCourseName
import cn.edu.ubaa.plus.ui.screens.schedule.toCourseDetailInfo
import cn.edu.ubaa.plus.ui.theme.ubaaGlassCardColors
import cn.edu.ubaa.plus.ui.theme.ubaaGlassSurface
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDateTime

@OptIn(ExperimentalTime::class)
@Composable
internal fun HomeScreen(
    scheduleViewModel: cn.edu.ubaa.plus.ui.screens.schedule.ScheduleViewModel,
    todayClasses: List<TodayClass>,
    isLoading: Boolean,
    isRefreshing: Boolean,
    error: String?,
    allTodoItems: List<HomeTodoItem>,
    todoLoading: Boolean,
    todoLoadingSources: List<HomeTodoSource>,
    todoFailedSources: List<HomeTodoSource>,
    signinClasses: List<SigninClassDto>,
    signinLoading: Boolean,
    signinError: String?,
    signingCourseId: String?,
    allLibBookBooking: LibBookBookingDto?,
    libBookSubmitting: Boolean,
    libBookCanceling: Boolean,
    libBookLoading: Boolean,
    libBookNow: LocalDateTime,
    scoreUpdateNotice: GradeScoreUpdateNotice?,
    onRetrySchedule: () -> Unit,
    onRefresh: () -> Unit,
    onOpenScoresClick: () -> Unit,
    onDismissScoreNotice: () -> Unit,
    onTodoClick: (HomeTodoItem) -> Unit,
    onLibBookAction: (LibBookBookingDto, LibBookCardAction) -> Unit,
    onOpenLibBookBookings: () -> Unit,
    modifier: Modifier = Modifier,
) {
  // 只读需要的两个字段：整份 preferences 变化（换主题等）不应让首页整页重组。
  val hiddenTodoSources by remember {
    derivedStateOf {
      cn.edu.ubaa.plus.api.storage.AppPreferencesStore.state.value.hiddenTodoSources
    }
  }
  val todoItems =
      remember(allTodoItems, hiddenTodoSources) {
        allTodoItems.filter { it.source.name !in hiddenTodoSources }
      }
  val libBookBooking =
      remember(allLibBookBooking, hiddenTodoSources) {
        allLibBookBooking.takeIf { "LIBBOOK" !in hiddenTodoSources }
      }
  val today = libBookNow.date
  // 课程条目要匹配签到、去重并按时间排序，成本不低；输入不变就不该重算。
  val attendanceKnown = !signinLoading && signinError == null
  val todayEntries =
      remember(todayClasses, signinClasses, attendanceKnown) {
        homeCourseEntries(todayClasses, signinClasses, attendanceKnown)
      }
  val displayDate =
      remember(libBookNow, todayEntries) {
        homeScheduleDate(libBookNow, todayEntries.map { it.course })
      }
  val tomorrow = displayDate != today
  val preview by scheduleViewModel.previewScheduleState.collectAsState()
  LaunchedEffect(displayDate) { if (tomorrow) scheduleViewModel.loadPreview(displayDate) }
  val scheduleLoading =
      if (tomorrow) preview.date != displayDate || preview.isLoading else isLoading
  val scheduleError = if (tomorrow) preview.error.takeIf { preview.date == displayDate } else error
  val dayLabel = if (tomorrow) "明日" else "今日"
  var selectedCourseInfo by remember { mutableStateOf<CourseDetailInfo?>(null) }
  var pendingLibBookAction by remember {
    mutableStateOf<Pair<LibBookBookingDto, LibBookCardAction>?>(null)
  }
  val todoLoadingSummary =
      remember(todoLoadingSources) { todoLoadingSources.joinToString("、") { it.label } }
  val courseEntries =
      remember(tomorrow, preview.classes, preview.date, displayDate, todayEntries) {
        if (tomorrow)
            homeCourseEntries(
                preview.classes.takeIf { preview.date == displayDate }.orEmpty(),
                emptyList(),
                false,
            )
        else todayEntries
      }
  UbaaPullToRefresh(
      refreshing = false,
      showIndicator = false,
      onRefresh = {
        onRefresh()
        if (tomorrow) scheduleViewModel.loadPreview(displayDate, force = true)
      },
      modifier = modifier.fillMaxSize(),
  ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Column(modifier = Modifier.padding(top = 8.dp)) {
          // 章节标题与待办区一致，并与日期底部对齐。
          Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Bottom,
          ) {
            Text(
                text = "${dayLabel}课表",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = formatUbaaDate(displayDate),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (scoreUpdateNotice != null) {
        item {
          HomeScoreUpdateBanner(
              notice = scoreUpdateNotice,
              onOpenScoresClick = onOpenScoresClick,
              onDismiss = onDismissScoreNotice,
          )
        }
      }

      when {
        scheduleError != null && courseEntries.isEmpty() ->
            item {
              HomeErrorCard(
                  message = scheduleError,
                  onRetry = {
                    if (tomorrow) scheduleViewModel.loadPreview(displayDate, force = true)
                    else onRetrySchedule()
                  },
              )
            }
        // 加载时保留与课程卡等高的骨架，避免内容塌陷再撑开导致跳动。
        scheduleLoading && courseEntries.isEmpty() ->
            items(2) { index -> HomeCourseSkeleton(isFirst = index == 0) }
        courseEntries.isEmpty() && !scheduleLoading ->
            item {
              HomeEmptyCard(
                  title = if (tomorrow) "明天没有课程安排" else "今天没有课程安排",
                  subtitle = "可以安心处理其他事项。",
              )
            }
        else ->
            items(courseEntries) { entry ->
              TodayClassCard(
                  todayClass = entry.course,
                  signin = entry.signin,
                  now = libBookNow,
                  attendanceKnown = entry.attendanceKnown,
                  preview = tomorrow,
                  isSigningIn =
                      signingCourseId != null && signingCourseId == entry.signin?.courseId,
                  onClick = {
                    selectedCourseInfo =
                        entry.course
                            .toCourseDetailInfo(displayDate)
                            .copy(signinCourseSchedId = entry.signin?.courseId)
                  },
              )
            }
      }

      item {
        // 加载指示叠进标题行：不占额外高度，加载前后列表不会纵向跳动。
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
              text = "待办区",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
          )
          if (todoLoading && todoLoadingSummary.isNotBlank()) {
            Text(
                text = "正在加载$todoLoadingSummary",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      libBookBooking?.let { booking ->
        item(key = "home-libbook-seat") {
          LibBookHomeSeatCard(
              booking = booking,
              now = libBookNow,
              isCanceling = libBookCanceling,
              isSubmitting = libBookSubmitting,
              isLoading = libBookLoading,
              onOpenBookings = onOpenLibBookBookings,
              onAction = { action ->
                if (
                    action == LibBookCardAction.CANCEL ||
                        action == LibBookCardAction.LEAVE ||
                        action == LibBookCardAction.CHECKOUT
                ) {
                  pendingLibBookAction = booking to action
                } else {
                  onLibBookAction(booking, action)
                }
              },
          )
        }
      }

      if (todoItems.isEmpty() && libBookBooking == null && !todoLoading) {
        item { HomeEmptyCard(title = "当前没有待办", subtitle = "近期事项都处理得很干净。") }
      } else {
        items(todoItems) { todoItem ->
          HomeTodoCard(item = todoItem, onClick = { onTodoClick(todoItem) })
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }

  selectedCourseInfo?.let {
    CourseDetailDialog(info = it, onDismiss = { selectedCourseInfo = null })
  }

  pendingLibBookAction?.let { (booking, action) ->
    val label =
        when (action) {
          LibBookCardAction.CANCEL -> "取消预约"
          LibBookCardAction.LEAVE -> "临时离开"
          LibBookCardAction.CHECKOUT -> "完全离开"
          else -> ""
        }
    val place = booking.nameMerge.ifBlank { booking.seatNo.ifBlank { "图书馆座位" } }
    UbaaAlertDialog(
        onDismissRequest = { pendingLibBookAction = null },
        title = { Text(label) },
        text = { Text("确认对「$place」执行$label？") },
        confirmButton = {
          UbaaConfirmAction(
              onClick = {
                pendingLibBookAction = null
                onLibBookAction(booking, action)
              },
              description = "确认",
          )
        },
        dismissButton = {
          UbaaIconAction(
              onClick = { pendingLibBookAction = null },
              description = "取消",
              icon = Icons.Default.Close,
          )
        },
    )
  }
}

/**
 * 课程卡骨架。
 *
 * 高度与真实卡片一致，加载完成时不会产生跳变；只画一层磨砂底，不显示文字。
 */
@Composable
private fun HomeCourseSkeleton(isFirst: Boolean) {
  Column(
      modifier =
          Modifier.ubaaGlassSurface()
              .fillMaxWidth()
              .height(if (isFirst) 96.dp else 84.dp)
              .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
        modifier =
            Modifier.fillMaxWidth(0.55f)
                .height(16.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    )
    Box(
        modifier =
            Modifier.fillMaxWidth(0.35f)
                .height(12.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
    )
  }
}

@Composable
internal fun TodayClassCard(
    todayClass: TodayClass,
    signin: SigninClassDto?,
    now: LocalDateTime,
    attendanceKnown: Boolean,
    isSigningIn: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    preview: Boolean = false,
) {
  val status = homeCourseStatus(todayClass, signin, now, attendanceKnown)
  val tint =
      when (status) {
        HomeCourseStatus.COMPLETE -> Color(0xFF60A873)
        HomeCourseStatus.MISSED -> Color(0xFFD5A832)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      }
  Card(
      modifier = modifier.ubaaGlassSurface().fillMaxWidth().clickable(onClick = onClick),
      colors =
          CardDefaults.cardColors(
              containerColor =
                  tint.copy(
                      alpha =
                          if (status in setOf(HomeCourseStatus.COMPLETE, HomeCourseStatus.MISSED))
                              0.16f
                          else 0.08f
                  )
          ),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
            text = todayClass.displayCourseName(),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
      }
      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
            when (status) {
              HomeCourseStatus.COMPLETE -> if (signin != null) "已签到" else "已结束"
              HomeCourseStatus.MISSED -> "未签到 · 缺勤"
              HomeCourseStatus.UNKNOWN -> if (preview) "明日课程" else "考勤状态未确认"
              HomeCourseStatus.PENDING -> if (signin != null) "待签到" else "无需签到"
            },
            color = tint,
            style = MaterialTheme.typography.labelMedium,
        )
        todayClass.time
            ?.takeIf { it.isNotBlank() }
            ?.let { time ->
              Text(
                  text = time,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
        todayClass.shortName
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != todayClass.displayCourseName() && it != "课" }
            ?.let { shortName ->
              Text(
                  text = shortName,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
      }
      todayClass.place
          ?.takeIf { it.isNotBlank() }
          ?.let { place ->
            Text(
                text = place,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
    }
  }
}

@Composable
private fun HomeTodoCard(item: HomeTodoItem, onClick: () -> Unit) {
  Card(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth().clickable(onClick = onClick),
      colors = ubaaGlassCardColors(),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
          color = sourceContainerColor(item.source),
          contentColor = sourceContentColor(item.source),
          shape = MaterialTheme.shapes.medium,
      ) {
        Box(
            modifier = Modifier.size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
          Icon(
              imageVector = sourceIcon(item.source),
              contentDescription = item.source.label,
              modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          TodoChip(
              text = item.source.label,
              color = sourceContainerColor(item.source),
              contentColor = sourceContentColor(item.source),
          )
          TodoChip(
              text = item.statusLabel,
              color = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.timeLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
      }

      Icon(
          imageVector = Icons.Default.Info,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun HomeErrorCard(message: String, onRetry: () -> Unit) {
  Card(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
      colors =
          CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
          ),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
          text = "课表加载失败",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Spacer(modifier = Modifier.height(10.dp))
      UbaaTextButton(onClick = onRetry) { Text("重试") }
    }
  }
}

@Composable
private fun HomeEmptyCard(title: String, subtitle: String) {
  Card(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
      colors = ubaaGlassCardColors(),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
          imageVector = Icons.Default.Schedule,
          contentDescription = null,
          modifier = Modifier.size(36.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun HomeScoreUpdateBanner(
    notice: GradeScoreUpdateNotice,
    onOpenScoresClick: () -> Unit,
    onDismiss: () -> Unit,
) {
  val title =
      if (notice.changedCount == 1) {
        "${notice.changedScores.first().courseName} 成绩已更新"
      } else {
        "${notice.termName} 有 ${notice.changedCount} 门成绩更新"
      }
  Surface(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      shape = MaterialTheme.shapes.medium,
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "前往成绩查询查看最新分数",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      UbaaTextButton(onClick = onOpenScoresClick) { Text("查看") }
      UbaaTextButton(onClick = onDismiss) { Text("忽略") }
    }
  }
}

@Composable
private fun TodoChip(text: String, color: Color, contentColor: Color) {
  UbaaStatusBadge(text = text, containerColor = color, contentColor = contentColor)
}

@Composable
private fun sourceContainerColor(source: HomeTodoSource): Color =
    when (source) {
      HomeTodoSource.EXAM -> MaterialTheme.colorScheme.primaryContainer
      HomeTodoSource.BYKC -> MaterialTheme.colorScheme.primaryContainer
      HomeTodoSource.SPOC -> MaterialTheme.colorScheme.tertiaryContainer
      HomeTodoSource.JUDGE -> MaterialTheme.colorScheme.primaryContainer
      HomeTodoSource.CGYY -> MaterialTheme.colorScheme.secondaryContainer
      HomeTodoSource.VENUE -> MaterialTheme.colorScheme.secondaryContainer
      HomeTodoSource.YGDK -> MaterialTheme.colorScheme.tertiaryContainer
    }

@Composable
private fun sourceContentColor(source: HomeTodoSource): Color =
    when (source) {
      HomeTodoSource.EXAM -> MaterialTheme.colorScheme.onPrimaryContainer
      HomeTodoSource.BYKC -> MaterialTheme.colorScheme.onPrimaryContainer
      HomeTodoSource.SPOC -> MaterialTheme.colorScheme.onTertiaryContainer
      HomeTodoSource.JUDGE -> MaterialTheme.colorScheme.onPrimaryContainer
      HomeTodoSource.CGYY -> MaterialTheme.colorScheme.onSecondaryContainer
      HomeTodoSource.VENUE -> MaterialTheme.colorScheme.onSecondaryContainer
      HomeTodoSource.YGDK -> MaterialTheme.colorScheme.onTertiaryContainer
    }

private fun sourceIcon(source: HomeTodoSource): ImageVector =
    when (source) {
      HomeTodoSource.EXAM -> Icons.Default.School
      HomeTodoSource.BYKC -> Icons.Default.School
      HomeTodoSource.SPOC -> Icons.Default.AssignmentTurnedIn
      HomeTodoSource.JUDGE -> Icons.Default.Code
      HomeTodoSource.CGYY -> Icons.Default.MeetingRoom
      HomeTodoSource.VENUE -> Icons.Default.SportsBasketball
      HomeTodoSource.YGDK -> Icons.AutoMirrored.Filled.DirectionsRun
    }
