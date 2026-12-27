package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.Department
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.ServerConfig
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.SyncState
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile
import com.example.data.repository.ClassTrackRepository
import com.example.ui.components.LanguageToggleChip
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.MalayalamStrings
import com.example.ui.screens.AcademicsScreen
import com.example.ui.screens.AcademicsTab
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExamsListScreen
import com.example.ui.screens.MarkEntryScreen
import com.example.ui.screens.PendingApprovalScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.ClassTrackTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.viewmodel.ClassTrackViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClassTrackRoot()
        }
    }
}

private enum class AppDestination(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD("dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    EXAMS("exams", Icons.Filled.Assignment, Icons.Outlined.Assignment),
    ANALYTICS("analytics", Icons.Filled.Analytics, Icons.Outlined.Analytics),
    ACADEMICS("academics", Icons.Filled.School, Icons.Outlined.School),
    REPORTS("reports", Icons.Filled.Description, Icons.Outlined.Description),
    PROFILE("profile", Icons.Filled.Person, Icons.Outlined.Person),
}

@Composable
private fun ClassTrackRoot() {
    val vm: ClassTrackViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                ClassTrackViewModel(repository = ClassTrackRepository(app))
            }
        }
    )

    val lang by vm.selectedLanguage.collectAsStateWithLifecycle()
    val strings = if (lang == "ml") MalayalamStrings else EnglishStrings
    val config by vm.config.collectAsStateWithLifecycle()
    val pendingCount by vm.pendingSyncCount.collectAsStateWithLifecycle()
    val hasAnyUsers by vm.hasAnyUsers.collectAsStateWithLifecycle()
    val serverNeedsSetup by vm.serverNeedsSetup.collectAsStateWithLifecycle()
    val serverStatusMessage by vm.serverStatusMessage.collectAsStateWithLifecycle()
    val authError by vm.authError.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val syncState by vm.syncState.collectAsStateWithLifecycle()
    val banner by vm.bannerMessage.collectAsStateWithLifecycle()
    val profile by vm.currentProfile.collectAsStateWithLifecycle()

    val departments by vm.departments.collectAsStateWithLifecycle()
    val academicYears by vm.academicYears.collectAsStateWithLifecycle()
    val courses by vm.courses.collectAsStateWithLifecycle()
    val batches by vm.batches.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val users by vm.users.collectAsStateWithLifecycle()
    val assignments by vm.teacherAssignments.collectAsStateWithLifecycle()
    val students by vm.students.collectAsStateWithLifecycle()
    val exams by vm.examinations.collectAsStateWithLifecycle()
    val marks by vm.marks.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(banner) {
        val msg = banner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    ClassTrackTheme(isMalayalam = lang == "ml") {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            val active = profile
            when {
                active == null -> AuthScreen(
                    config = config,
                    hasAnyUsers = hasAnyUsers,
                    serverNeedsSetup = serverNeedsSetup,
                    serverStatusMessage = serverStatusMessage,
                    authError = authError,
                    isBusy = isBusy,
                    currentLang = lang,
                    onToggleLanguage = vm::toggleLanguage,
                    onTestServer = vm::testServerConnection,
                    onSaveServerUrl = vm::saveServerUrl,
                    onLogin = vm::login,
                    onRegisterTeacher = vm::registerTeacher,
                    onSetupAdmin = vm::setupAdmin,
                    onClearError = vm::clearAuthError,
                )
                !active.approvedMember -> PendingApprovalScreen(
                    profile = active,
                    usesRemoteServer = config.usesRemoteVpnServer,
                    isBusy = isBusy,
                    onRefreshStatus = vm::syncNow,
                    onSignOut = vm::signOut,
                )
                else -> MainApprovedShell(
                    profile = active,
                    config = config,
                    pendingSyncCount = pendingCount,
                    serverStatusMessage = serverStatusMessage,
                    lang = lang,
                    syncState = syncState,
                    isBusy = isBusy,
                    snackbarHostState = snackbarHostState,
                    departments = departments,
                    academicYears = academicYears,
                    courses = courses,
                    batches = batches,
                    subjects = subjects,
                    users = users,
                    assignments = assignments,
                    students = students,
                    exams = exams,
                    marks = marks,
                    auditLogs = auditLogs,
                    vm = vm,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainApprovedShell(
    profile: UserProfile,
    config: ServerConfig,
    pendingSyncCount: Int,
    serverStatusMessage: String?,
    lang: String,
    syncState: SyncState,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    departments: List<Department>,
    academicYears: List<AcademicYear>,
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    users: List<UserProfile>,
    assignments: List<TeacherAssignment>,
    students: List<Student>,
    exams: List<Examination>,
    marks: List<Mark>,
    auditLogs: List<MarkAuditLog>,
    vm: ClassTrackViewModel,
) {
    val s = LocalAppStrings.current
    var destination by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var activeExam by remember { mutableStateOf<Examination?>(null) }
    var selectedStudent by remember { mutableStateOf<Student?>(null) }
    var academicsTab by remember { mutableStateOf(AcademicsTab.STUDENTS) }

    val labelFor: (AppDestination) -> String = { dest ->
        when (dest) {
            AppDestination.DASHBOARD -> s.navDashboard
            AppDestination.EXAMS -> s.navExams
            AppDestination.ANALYTICS -> s.navAnalytics
            AppDestination.ACADEMICS -> s.navManage
            AppDestination.REPORTS -> s.navReports
            AppDestination.PROFILE -> s.navProfile
        }
    }

    val openExam = activeExam?.let { sel -> exams.firstOrNull { it.id == sel.id } ?: sel }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        if (openExam != null) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { inner ->
                Box(modifier = Modifier.fillMaxSize().padding(inner)) {
                    MarkEntryScreen(
                        profile = profile,
                        exam = openExam,
                        students = students,
                        marks = marks,
                        syncState = syncState,
                        onSaveMark = { st, score, abs, inc, rem ->
                            vm.saveMark(openExam, st, score, abs, inc, rem)
                        },
                        onUpdateExamStatus = { status, total ->
                            vm.updateExamStatus(openExam.id, status, total)
                        },
                        onBack = { activeExam = null },
                    )
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = if (destination == AppDestination.DASHBOARD) s.appName else labelFor(destination),
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                        },
                        actions = {
                            LanguageToggleChip(
                                currentLang = lang,
                                onToggle = vm::toggleLanguage,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                            IconButton(
                                onClick = { destination = AppDestination.PROFILE },
                                modifier = Modifier.testTag("topbar_profile_button"),
                            ) {
                                Icon(
                                    imageVector = if (destination == AppDestination.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                                    contentDescription = s.navProfile,
                                    tint = Color.White,
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = NavyPrimary,
                            titleContentColor = Color.White,
                        ),
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            listOf(
                                AppDestination.DASHBOARD,
                                AppDestination.EXAMS,
                                AppDestination.ANALYTICS,
                                AppDestination.ACADEMICS,
                                AppDestination.REPORTS,
                            ).forEach { dest ->
                                val selected = destination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { destination = dest },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = labelFor(dest),
                                        )
                                    },
                                    label = { Text(labelFor(dest), maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (useRail) {
                        NavigationRail {
                            AppDestination.entries.forEach { dest ->
                                val selected = destination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { destination = dest },
                                    icon = { Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, labelFor(dest)) },
                                    label = { Text(labelFor(dest), maxLines = 1) },
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (destination) {
                            AppDestination.DASHBOARD -> DashboardScreen(
                                profile = profile,
                                departments = departments,
                                courses = courses,
                                subjects = subjects,
                                users = users,
                                students = students,
                                exams = exams,
                                marks = marks,
                                auditLogs = auditLogs,
                                syncState = syncState,
                                isBusy = isBusy,
                                onSeedSampleData = vm::seedSampleCollegeData,
                                onOpenExamMarks = { activeExam = it },
                                onOpenStudentAnalytics = {
                                    selectedStudent = it
                                    destination = AppDestination.ANALYTICS
                                },
                                onNavigateApprovals = {
                                    academicsTab = AcademicsTab.USERS
                                    destination = AppDestination.ACADEMICS
                                },
                                onNavigateExams = { destination = AppDestination.EXAMS },
                            )
                            AppDestination.EXAMS -> ExamsListScreen(
                                profile = profile,
                                courses = courses,
                                batches = batches,
                                subjects = subjects,
                                exams = exams,
                                onCreateExam = { c, b, sub, name, type, date, max, pass, neg ->
                                    vm.createExamination(c, b, sub, name, type, date, max, pass, neg)
                                },
                                onOpenExamMarks = { activeExam = it },
                            )
                            AppDestination.ANALYTICS -> AnalyticsScreen(
                                preselectedStudent = selectedStudent,
                                students = students,
                                academicYears = academicYears,
                                courses = courses,
                                batches = batches,
                                subjects = subjects,
                                marks = marks,
                                onNotify = vm::showMessage,
                            )
                            AppDestination.ACADEMICS -> AcademicsScreen(
                                profile = profile,
                                initialTab = academicsTab,
                                departments = departments,
                                academicYears = academicYears,
                                courses = courses,
                                batches = batches,
                                subjects = subjects,
                                students = students,
                                users = users,
                                assignments = assignments,
                                auditLogs = auditLogs,
                                onAddDepartment = { n, c -> vm.addDepartment(n, c) },
                                onAddAcademicYear = vm::addAcademicYear,
                                onAddCourse = vm::addCourse,
                                onAddBatch = vm::addBatch,
                                onAddSubject = vm::addSubject,
                                onAddStudent = vm::addStudent,
                                onToggleStudentActive = vm::toggleStudentActive,
                                onUpdateUserRole = vm::updateUserRoleAndStatus,
                                onAssignHod = vm::assignHodToDepartment,
                                onAssignTeacher = vm::assignTeacher,
                                onOpenStudentAnalytics = {
                                    selectedStudent = it
                                    destination = AppDestination.ANALYTICS
                                },
                            )
                            AppDestination.REPORTS -> ReportsScreen(
                                departments = departments,
                                courses = courses,
                                batches = batches,
                                subjects = subjects,
                                students = students,
                                exams = exams,
                                marks = marks,
                                onNotify = vm::showMessage,
                            )
                            AppDestination.PROFILE -> ProfileSettingsScreen(
                                profile = profile,
                                config = config,
                                pendingSyncCount = pendingSyncCount,
                                serverStatusMessage = serverStatusMessage,
                                isBusy = isBusy,
                                currentLang = lang,
                                syncState = syncState,
                                onToggleLanguage = vm::toggleLanguage,
                                onSaveContact = vm::updateMyContact,
                                onTestServer = vm::testServerConnection,
                                onSaveServerUrl = vm::saveServerUrl,
                                onSyncNow = vm::syncNow,
                                onTriggerBackup = vm::triggerBackup,
                                onSignOut = vm::signOut,
                            )
                        }
                    }
                }
            }
        }
    }
}
