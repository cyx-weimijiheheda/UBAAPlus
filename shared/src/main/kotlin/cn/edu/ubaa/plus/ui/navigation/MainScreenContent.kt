package cn.edu.ubaa.plus.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.ubaa.plus.api.ConnectionMode
import cn.edu.ubaa.plus.api.storage.FeatureLayout
import cn.edu.ubaa.plus.model.dto.BykcCourseDto
import cn.edu.ubaa.plus.model.dto.CourseClass
import cn.edu.ubaa.plus.model.dto.LibBookBookingDto
import cn.edu.ubaa.plus.model.dto.UserData
import cn.edu.ubaa.plus.model.dto.UserInfo
import cn.edu.ubaa.plus.ui.screens.bykc.*
import cn.edu.ubaa.plus.ui.screens.bykc.BykcChosenCoursesUiState
import cn.edu.ubaa.plus.ui.screens.bykc.BykcCourseDetailUiState
import cn.edu.ubaa.plus.ui.screens.bykc.BykcCourseFilters
import cn.edu.ubaa.plus.ui.screens.bykc.BykcCoursesUiState
import cn.edu.ubaa.plus.ui.screens.bykc.BykcViewModel
import cn.edu.ubaa.plus.ui.screens.campus.CampusCardScreen
import cn.edu.ubaa.plus.ui.screens.campus.CampusCardViewModel
import cn.edu.ubaa.plus.ui.screens.campus.CampusNetworkScreen
import cn.edu.ubaa.plus.ui.screens.campus.CampusNetworkViewModel
import cn.edu.ubaa.plus.ui.screens.cgyy.CgyyLockCodeScreen
import cn.edu.ubaa.plus.ui.screens.cgyy.CgyyOrdersScreen
import cn.edu.ubaa.plus.ui.screens.cgyy.CgyyReserveFormScreen
import cn.edu.ubaa.plus.ui.screens.cgyy.CgyyReservePickerScreen
import cn.edu.ubaa.plus.ui.screens.cgyy.CgyyViewModel
import cn.edu.ubaa.plus.ui.screens.classroom.ClassroomQueryScreen
import cn.edu.ubaa.plus.ui.screens.classroom.ClassroomViewModel
import cn.edu.ubaa.plus.ui.screens.dorm.DormElectricityScreen
import cn.edu.ubaa.plus.ui.screens.dorm.DormElectricityViewModel
import cn.edu.ubaa.plus.ui.screens.evaluation.EvaluationScreen
import cn.edu.ubaa.plus.ui.screens.evaluation.EvaluationViewModel
import cn.edu.ubaa.plus.ui.screens.exam.ExamScreen
import cn.edu.ubaa.plus.ui.screens.exam.ExamViewModel
import cn.edu.ubaa.plus.ui.screens.grade.GradeScoreWatchUiState
import cn.edu.ubaa.plus.ui.screens.grade.GradeScoreWatchViewModel
import cn.edu.ubaa.plus.ui.screens.grade.GradeScreen
import cn.edu.ubaa.plus.ui.screens.grade.GradeViewModel
import cn.edu.ubaa.plus.ui.screens.judge.JudgeAssignmentDetailScreen
import cn.edu.ubaa.plus.ui.screens.judge.JudgeAssignmentsScreen
import cn.edu.ubaa.plus.ui.screens.judge.JudgeViewModel
import cn.edu.ubaa.plus.ui.screens.libbook.LibBookBookingsScreen
import cn.edu.ubaa.plus.ui.screens.libbook.LibBookCardAction
import cn.edu.ubaa.plus.ui.screens.libbook.LibBookReserveScreen
import cn.edu.ubaa.plus.ui.screens.libbook.LibBookViewModel
import cn.edu.ubaa.plus.ui.screens.library.LibraryBorrowScreen
import cn.edu.ubaa.plus.ui.screens.library.LibraryBorrowViewModel
import cn.edu.ubaa.plus.ui.screens.menu.*
import cn.edu.ubaa.plus.ui.screens.menu.HomeTodoItem
import cn.edu.ubaa.plus.ui.screens.menu.HomeTodoSource
import cn.edu.ubaa.plus.ui.screens.profile.ProfileScreen
import cn.edu.ubaa.plus.ui.screens.schedule.CourseDetailScreen
import cn.edu.ubaa.plus.ui.screens.schedule.ScheduleScreen
import cn.edu.ubaa.plus.ui.screens.schedule.ScheduleUiState
import cn.edu.ubaa.plus.ui.screens.schedule.ScheduleViewModel
import cn.edu.ubaa.plus.ui.screens.schedule.TodayScheduleState
import cn.edu.ubaa.plus.ui.screens.signin.IclassHomeScreen
import cn.edu.ubaa.plus.ui.screens.signin.SigninUiState
import cn.edu.ubaa.plus.ui.screens.signin.SigninViewModel
import cn.edu.ubaa.plus.ui.screens.spoc.SpocAssignmentDetailScreen
import cn.edu.ubaa.plus.ui.screens.spoc.SpocAssignmentsScreen
import cn.edu.ubaa.plus.ui.screens.spoc.SpocViewModel
import cn.edu.ubaa.plus.ui.screens.venue.VenueScreen
import cn.edu.ubaa.plus.ui.screens.venue.VenueViewModel
import cn.edu.ubaa.plus.ui.screens.ygdk.YgdkClockinFormScreen
import cn.edu.ubaa.plus.ui.screens.ygdk.YgdkHomeScreen
import cn.edu.ubaa.plus.ui.screens.ygdk.YgdkUiState
import cn.edu.ubaa.plus.ui.screens.ygdk.YgdkViewModel
import kotlinx.datetime.LocalDateTime

/** 主界面各屏幕渲染所需的只读状态与 ViewModel。 */
internal class MainScreenContentState(
    val isAuthenticated: Boolean,
    val currentScreen: AppScreen,
    val userData: UserData,
    val userInfo: UserInfo?,
    val connectionMode: ConnectionMode,
    val effectiveConnectionMode: ConnectionMode,
    val availableConnectionModes: List<ConnectionMode>,
    val todayScheduleState: TodayScheduleState,
    val homeIsRefreshing: Boolean,
    val homeTodoItems: List<HomeTodoItem>,
    val homeTodoLoading: Boolean,
    val homeTodoLoadingSources: List<HomeTodoSource>,
    val homeTodoFailedSources: List<HomeTodoSource>,
    val signinUiState: SigninUiState,
    val homeLibBookBooking: LibBookBookingDto?,
    val homeLibBookSubmitting: Boolean,
    val homeLibBookCanceling: Boolean,
    val homeLibBookLoading: Boolean,
    val homeNow: LocalDateTime,
    val gradeScoreWatchUiState: GradeScoreWatchUiState,
    val scheduleUiState: ScheduleUiState,
    val bykcCoursesState: BykcCoursesUiState,
    val bykcDetailState: BykcCourseDetailUiState,
    val bykcChosenState: BykcChosenCoursesUiState,
    val bykcGrabState: BykcGrabState,
    val bykcCourseFilters: BykcCourseFilters,
    val features: List<FeatureItem>,
    val featureLayout: FeatureLayout,
    val ygdkUiState: YgdkUiState,
    val selectedCourse: CourseClass?,
    val selectedBykcCourseId: Long?,
    val selectedBykcCourseSnapshot: BykcCourseDto?,
    val selectedSpocAssignmentId: String?,
    val selectedJudgeCourseId: String?,
    val selectedJudgeAssignmentId: String?,
    val scheduleViewModel: ScheduleViewModel,
    val examViewModel: ExamViewModel?,
    val gradeViewModel: GradeViewModel?,
    val gradeScoreWatchViewModel: GradeScoreWatchViewModel,
    val signinViewModel: SigninViewModel,
    val evaluationViewModel: EvaluationViewModel?,
    val cgyyViewModel: CgyyViewModel?,
    val venueViewModel: VenueViewModel?,
    val libBookViewModel: LibBookViewModel?,
    val dormElectricityViewModel: DormElectricityViewModel?,
    val campusNetworkViewModel: CampusNetworkViewModel?,
    val campusCardViewModel: CampusCardViewModel?,
    val financeViewModel: cn.edu.ubaa.plus.ui.screens.finance.FinanceViewModel?,
    val libraryBorrowViewModel: LibraryBorrowViewModel?,
    val classroomViewModel: ClassroomViewModel?,
    val spocViewModel: SpocViewModel,
    val judgeViewModel: JudgeViewModel,
    val bykcViewModel: BykcViewModel,
    val ygdkViewModel: YgdkViewModel?,
    val bykcCoursesListState: LazyListState,
)

/** 主界面各屏幕需要的导航与事件回调。 */
internal class MainScreenActions(
    val onLoginRequired: () -> Unit,
    val navigateTo: (AppScreen) -> Unit,
    val navigateBack: () -> Unit,
    val refreshHomeData: () -> Unit,
    val openScoresFromHomeNotice: () -> Unit,
    val handleHomeTodoClick: (HomeTodoItem) -> Unit,
    val handleHomeLibBookAction: (LibBookBookingDto, LibBookCardAction) -> Unit,
    val openLibBookBookings: () -> Unit,
    val onConnectionModeSelected: (ConnectionMode) -> Unit,
    val onFeatureLongPressWeb: (FeatureItem) -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onSelectedCourseChange: (CourseClass?) -> Unit,
    val onSelectedBykcCourseChange: (Long?, BykcCourseDto?) -> Unit,
    val onSelectedSpocAssignmentChange: (String?) -> Unit,
    val onSelectedJudgeAssignmentChange: (String?, String?) -> Unit,
    val onLogoutClick: (Boolean) -> Unit,
)

/**
 * 按 [MainScreenContentState.currentScreen] 渲染对应页面。
 *
 * 从 MainAppScreen 中拆出，避免单个 Composable 同时承担导航分发与全部状态管理。
 */
@Composable
internal fun MainScreenContent(state: MainScreenContentState, actions: MainScreenActions) {
  with(state) {
    with(actions) {
      when (currentScreen) {
        AppScreen.HOME ->
            HomeScreen(
                scheduleViewModel = scheduleViewModel,
                todayClasses = todayScheduleState.todayClasses,
                isLoading = todayScheduleState.isLoading,
                isRefreshing = homeIsRefreshing,
                error = todayScheduleState.error,
                allTodoItems = homeTodoItems,
                todoLoading = homeTodoLoading,
                todoLoadingSources = homeTodoLoadingSources,
                todoFailedSources = homeTodoFailedSources,
                signinClasses = signinUiState.classes,
                signinLoading = signinUiState.isLoading,
                signinError = signinUiState.error,
                signingCourseId = signinUiState.signingInCourseId,
                allLibBookBooking = homeLibBookBooking,
                libBookSubmitting = homeLibBookSubmitting,
                libBookCanceling = homeLibBookCanceling,
                libBookLoading = homeLibBookLoading,
                libBookNow = homeNow,
                scoreUpdateNotice = gradeScoreWatchUiState.notice,
                onRetrySchedule = { scheduleViewModel.loadTodaySchedule() },
                onRefresh = { refreshHomeData() },
                onOpenScoresClick = { openScoresFromHomeNotice() },
                onDismissScoreNotice = { gradeScoreWatchViewModel.consumeNotice() },
                onTodoClick = { todoItem -> handleHomeTodoClick(todoItem) },
                onLibBookAction = { booking, action -> handleHomeLibBookAction(booking, action) },
                onOpenLibBookBookings = { openLibBookBookings() },
            )
        AppScreen.REGULAR,
        AppScreen.CAMPUS ->
            RegularFeaturesScreen(
                features =
                    features.filter {
                      cn.edu.ubaa.plus.ui.screens.menu.isStudyFeature(it.id) ==
                          (currentScreen == AppScreen.REGULAR)
                    },
                layout = featureLayout,
                onFeatureClick = { feature ->
                  when (feature.id) {
                    "schedule" -> navigateTo(AppScreen.SCHEDULE)
                    "exam" -> navigateTo(AppScreen.EXAM)
                    "grade" -> navigateTo(AppScreen.GRADE)
                    "bykc" ->
                        navigateTo(
                            if (isAuthenticated) AppScreen.BYKC_COURSES else AppScreen.BYKC_CHOSEN
                        )
                    "classroom" -> navigateTo(AppScreen.CLASSROOM_QUERY)
                    "iclass" -> navigateTo(AppScreen.ICLASS_HOME)
                    "spoc" -> navigateTo(AppScreen.SPOC_ASSIGNMENTS)
                    "judge" -> navigateTo(AppScreen.JUDGE_ASSIGNMENTS)
                    "libbook" -> navigateTo(AppScreen.LIBBOOK_RESERVE)
                    "venue" -> navigateTo(AppScreen.VENUE_HOME)
                    "cgyy" -> navigateTo(AppScreen.CGYY_RESERVE_PICKER)
                    "ygdk" -> navigateTo(AppScreen.YGDK_HOME)
                    "evaluation" -> navigateTo(AppScreen.EVALUATION)
                    "libservice" -> navigateTo(AppScreen.LIBRARY_BORROW)
                    "dorm" -> navigateTo(AppScreen.DORM_ELECTRICITY)
                    "network" -> navigateTo(AppScreen.CAMPUS_NETWORK)
                    "card" -> navigateTo(AppScreen.CAMPUS_CARD)
                    "finance" -> navigateTo(AppScreen.FINANCE)
                  }
                },
                onLongPressWeb = onFeatureLongPressWeb,
            )
        AppScreen.PROFILE ->
            ProfileScreen(
                userData = userData,
                userInfo = userInfo,
                connectionMode = connectionMode,
                onSettingsClick = { navigateTo(AppScreen.SETTINGS) },
                onAboutClick = { navigateTo(AppScreen.ABOUT) },
                onLogoutClick = onLogoutClick,
                isAuthenticated = isAuthenticated,
                onCardClick = { navigateTo(AppScreen.CAMPUS_CARD) },
                onNetworkClick = { navigateTo(AppScreen.CAMPUS_NETWORK) },
            )
        AppScreen.VENUE_HOME ->
            venueViewModel?.let { VenueScreen(viewModel = it, onOpenUrl = onOpenUrl) }
        AppScreen.NETWORK_DIAGNOSTICS ->
            cn.edu.ubaa.plus.ui.screens.diagnostics.NetworkDiagnosticsRoute(
                effectiveConnectionMode,
                isAuthenticated,
            )
        AppScreen.SETTINGS ->
            SettingsScreen(
                currentMode = connectionMode,
                availableModes = availableConnectionModes,
                onModeSelected = onConnectionModeSelected,
                allowSchoolReads = isAuthenticated,
                onLoginRequired = onLoginRequired,
                onBeforeClearCache = {
                  bykcViewModel.stopGrab()
                  venueViewModel?.stopGrab()
                },
                onFeatureOrderClick = { navigateTo(AppScreen.FEATURE_ORDER) },
                onNetworkDiagnosticsClick = { navigateTo(AppScreen.NETWORK_DIAGNOSTICS) },
            )
        AppScreen.ABOUT -> AboutScreen()
        AppScreen.SCHEDULE ->
            ScheduleScreen(
                terms = scheduleUiState.terms,
                weeks = scheduleUiState.weeks,
                weeklySchedule = scheduleUiState.weeklySchedule,
                weekSchedules = scheduleUiState.weekSchedules,
                selectedTerm = scheduleUiState.selectedTerm,
                selectedWeek = scheduleUiState.selectedWeek,
                isLoading = scheduleUiState.isLoading,
                error = scheduleUiState.error,
                isUpdating = scheduleUiState.isUpdating,
                updatedAt = scheduleUiState.updatedAt,
                diagnosticResponse = scheduleUiState.diagnosticResponse,
                onUpdate = {
                  if (isAuthenticated) scheduleViewModel.updateSchedule() else onLoginRequired()
                },
                onRefresh = {
                  if (isAuthenticated) scheduleViewModel.ensureScheduleLoaded(forceRefresh = true)
                  else onLoginRequired()
                },
                onImportCurrentTerm = {
                  if (isAuthenticated) scheduleViewModel.updateSchedule(currentTerm = true)
                  else onLoginRequired()
                },
                onTermSelected = { scheduleViewModel.selectTerm(it) },
                onWeekSelected = { scheduleViewModel.selectWeek(it) },
                onNavigateBack = { navigateBack() },
            )
        AppScreen.EXAM -> examViewModel?.let { ExamScreen(viewModel = it) }
        AppScreen.GRADE -> gradeViewModel?.let { GradeScreen(viewModel = it) }
        AppScreen.COURSE_DETAIL -> selectedCourse?.let { CourseDetailScreen(course = it) }
        AppScreen.BYKC_STATISTICS -> BykcStatisticsScreen(viewModel = bykcViewModel)
        AppScreen.ICLASS_HOME ->
            IclassHomeScreen(
                viewModel = signinViewModel,
                connectionMode = effectiveConnectionMode,
                todayClasses = todayScheduleState.todayClasses,
                scheduleLoading = todayScheduleState.isLoading,
                scheduleError = todayScheduleState.error,
                now = homeNow,
                onRefreshSchedule = { scheduleViewModel.loadTodaySchedule() },
            )
        AppScreen.BYKC_COURSES ->
            BykcCoursesScreen(
                courses = bykcCoursesState.courses,
                isLoading = bykcCoursesState.isLoading,
                isLoadingMore = bykcCoursesState.isLoadingMore,
                hasMorePages = bykcCoursesState.hasMorePages,
                filters = bykcCourseFilters,
                error = bykcCoursesState.error,
                listState = bykcCoursesListState,
                onCourseClick = {
                  onSelectedBykcCourseChange(it.id, it)
                  bykcViewModel.loadCourseDetail(it.id)
                  navigateTo(AppScreen.BYKC_DETAIL)
                },
                onChosenClick = { navigateTo(AppScreen.BYKC_CHOSEN) },
                onStatisticsClick = {
                  bykcViewModel.ensureStatisticsLoaded()
                  navigateTo(AppScreen.BYKC_STATISTICS)
                },
                onRefresh = {
                  bykcViewModel.loadCourses(includeExpired = bykcCourseFilters.requiresAllCourses())
                },
                onLoadMore = {
                  bykcViewModel.loadMoreCourses(
                      includeExpired = bykcCourseFilters.requiresAllCourses()
                  )
                },
            )
        AppScreen.BYKC_DETAIL ->
            BykcCourseDetailScreen(
                course = bykcDetailState.course,
                listSnapshot = selectedBykcCourseSnapshot,
                isLoading = bykcDetailState.isLoading,
                error = bykcDetailState.error,
                operationInProgress = bykcDetailState.operationInProgress,
                operationMessage = bykcDetailState.operationMessage,
                onSelectClick = {
                  if (!isAuthenticated) onLoginRequired()
                  else selectedBykcCourseId?.let { bykcViewModel.selectCourse(it) { _, _ -> } }
                },
                onDeselectClick = {
                  if (!isAuthenticated) onLoginRequired()
                  else selectedBykcCourseId?.let { bykcViewModel.deselectCourse(it) { _, _ -> } }
                },
                onSignInClick = {
                  if (!isAuthenticated) onLoginRequired()
                  else
                      selectedBykcCourseId?.let {
                        bykcViewModel.signCourse(it, null, null, 1) { _, _ -> }
                      }
                },
                onSignOutClick = {
                  if (!isAuthenticated) onLoginRequired()
                  else
                      selectedBykcCourseId?.let {
                        bykcViewModel.signCourse(it, null, null, 2) { _, _ -> }
                      }
                },
                onClearMessage = { bykcViewModel.clearOperationMessage() },
                grabState = bykcGrabState,
                onGrabStart = { scheduledStart, retrySeconds ->
                  if (!isAuthenticated) onLoginRequired()
                  else
                      selectedBykcCourseId?.let { courseId ->
                        bykcViewModel.startGrab(
                            courseId = courseId,
                            courseName = bykcDetailState.course?.courseName ?: "",
                            scheduledStart = scheduledStart,
                            retrySeconds = retrySeconds,
                            selectEnd = bykcDetailState.course?.courseSelectEndDate,
                        )
                      }
                },
                onGrabStop = { bykcViewModel.stopGrab() },
                onRefresh = { selectedBykcCourseId?.let { bykcViewModel.loadCourseDetail(it) } },
            )
        AppScreen.BYKC_CHOSEN ->
            BykcChosenCoursesScreen(
                courses = bykcChosenState.courses,
                isLoading = bykcChosenState.isLoading,
                error = bykcChosenState.error,
                onCourseClick = {
                  onSelectedBykcCourseChange(it.courseId, null)
                  bykcViewModel.loadCourseDetail(it.courseId)
                  navigateTo(AppScreen.BYKC_DETAIL)
                },
                onRefresh = { bykcViewModel.loadChosenCourses() },
            )
        AppScreen.CLASSROOM_QUERY ->
            classroomViewModel?.let {
              ClassroomQueryScreen(viewModel = it, onBackClick = { navigateBack() })
            }
        AppScreen.CGYY_RESERVE_PICKER ->
            cgyyViewModel?.let {
              CgyyReservePickerScreen(
                  viewModel = it,
                  onNext = { navigateTo(AppScreen.CGYY_RESERVE_FORM) },
                  onOrdersClick = {
                    cgyyViewModel.ensureOrdersLoaded()
                    navigateTo(AppScreen.CGYY_ORDERS)
                  },
                  onLockCodeClick = { navigateTo(AppScreen.CGYY_LOCK_CODE) },
              )
            }
        AppScreen.CGYY_RESERVE_FORM ->
            cgyyViewModel?.let {
              CgyyReserveFormScreen(
                  viewModel = it,
                  onBackToSelection = { navigateBack() },
                  onSubmitSuccess = { navigateTo(AppScreen.CGYY_ORDERS) },
              )
            }
        AppScreen.CGYY_ORDERS -> cgyyViewModel?.let { CgyyOrdersScreen(viewModel = it) }
        AppScreen.CGYY_LOCK_CODE -> cgyyViewModel?.let { CgyyLockCodeScreen(viewModel = it) }
        AppScreen.EVALUATION -> evaluationViewModel?.let { EvaluationScreen(viewModel = it) }
        AppScreen.YGDK_HOME ->
            ygdkViewModel?.let {
              YgdkHomeScreen(
                  uiState = ygdkUiState,
                  onRefresh = { it.refreshAll() },
                  onLoadMore = { it.loadMoreRecords() },
                  onAddClick = { navigateTo(AppScreen.YGDK_FORM) },
                  onHomeReminderEnabledChange = { enabled -> it.setHomeReminderEnabled(enabled) },
                  onMessageConsumed = { it.clearSubmitMessage() },
              )
            }
        AppScreen.YGDK_FORM ->
            ygdkViewModel?.let { viewModel ->
              YgdkClockinFormScreen(
                  uiState = ygdkUiState,
                  imagePicker =
                      cn.edu.ubaa.plus.ui.common.util.rememberPlatformImagePicker(
                          onImagePicked = { viewModel.setPhoto(it) },
                          onError = { viewModel.showMessage(it) },
                      ),
                  onItemSelected = { viewModel.updateItemId(it) },
                  onStartTimeChange = { viewModel.updateStartTime(it) },
                  onEndTimeChange = { viewModel.updateEndTime(it) },
                  onPlaceChange = { viewModel.updatePlace(it) },
                  onShareChange = { viewModel.setShareToSquare(it) },
                  onClearPhoto = { viewModel.clearPhoto() },
                  onSubmit = { viewModel.submitClockin { navigateBack() } },
              )
            }
        AppScreen.SPOC_ASSIGNMENTS ->
            SpocAssignmentsScreen(
                viewModel = spocViewModel,
                onAssignmentClick = {
                  onSelectedSpocAssignmentChange(it.assignmentId)
                  spocViewModel.loadAssignmentDetail(it.assignmentId)
                  navigateTo(AppScreen.SPOC_ASSIGNMENT_DETAIL)
                },
            )
        AppScreen.SPOC_ASSIGNMENT_DETAIL ->
            SpocAssignmentDetailScreen(
                viewModel = spocViewModel,
                onRetry = {
                  selectedSpocAssignmentId?.let { assignmentId ->
                    spocViewModel.loadAssignmentDetail(assignmentId)
                  }
                },
            )
        AppScreen.JUDGE_ASSIGNMENTS ->
            JudgeAssignmentsScreen(
                viewModel = judgeViewModel,
                onAssignmentClick = {
                  onSelectedJudgeAssignmentChange(it.courseId, it.assignmentId)
                  judgeViewModel.loadAssignmentDetail(it.courseId, it.assignmentId)
                  navigateTo(AppScreen.JUDGE_ASSIGNMENT_DETAIL)
                },
            )
        AppScreen.JUDGE_ASSIGNMENT_DETAIL ->
            JudgeAssignmentDetailScreen(
                viewModel = judgeViewModel,
                onRetry = {
                  val courseId = selectedJudgeCourseId
                  val assignmentId = selectedJudgeAssignmentId
                  if (courseId != null && assignmentId != null) {
                    judgeViewModel.loadAssignmentDetail(courseId, assignmentId)
                  }
                },
            )
        AppScreen.LIBBOOK_RESERVE ->
            libBookViewModel?.let {
              LibBookReserveScreen(
                  viewModel = it,
                  onBookingsClick = {
                    libBookViewModel.ensureBookingsLoaded()
                    navigateTo(AppScreen.LIBBOOK_BOOKINGS)
                  },
              )
            }
        AppScreen.LIBBOOK_BOOKINGS ->
            libBookViewModel?.let { LibBookBookingsScreen(viewModel = it) }
        AppScreen.FEATURE_ORDER -> FeatureOrderScreen()
        AppScreen.DORM_ELECTRICITY ->
            dormElectricityViewModel?.let {
              DormElectricityScreen(viewModel = it, onOpenUrl = onOpenUrl)
            }
        AppScreen.CAMPUS_NETWORK ->
            campusNetworkViewModel?.let {
              CampusNetworkScreen(viewModel = it, onOpenUrl = onOpenUrl)
            }
        AppScreen.FINANCE ->
            financeViewModel?.let {
              cn.edu.ubaa.plus.ui.screens.finance.FinanceScreen(it, onOpenUrl)
            }
        AppScreen.CAMPUS_CARD ->
            campusCardViewModel?.let { CampusCardScreen(viewModel = it, onOpenUrl = onOpenUrl) }
        AppScreen.LIBRARY_BORROW ->
            libraryBorrowViewModel?.let {
              LibraryBorrowScreen(viewModel = it, onOpenUrl = onOpenUrl)
            }
      }
    }
  }
}
