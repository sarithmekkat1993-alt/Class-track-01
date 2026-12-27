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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.signOutUser
import com.example.data.model.Examination
import com.example.data.model.Student
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.ClassTrackRepository
import com.example.ui.components.EmptyStateCard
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
import com.example.ui.screens.TeacherOnboardingScreen
import com.example.ui.theme.ClassTrackTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.viewmodel.ClassTrackViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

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
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var preAuthLang by remember { mutableStateOf("en") }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        val strings = if (preAuthLang == "ml") MalayalamStrings else EnglishStrings
        ClassTrackTheme(isMalayalam = preAuthLang == "ml") {
            CompositionLocalProvider(LocalAppStrings provides strings) {
                AuthScreen(
                    currentLang = preAuthLang,
                    onToggleLanguage = { preAuthLang = it },
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                )
            }
        }
    } else {
        val uid = user.uid
        key(uid) {
            val vm: ClassTrackViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        ClassTrackViewModel(
                            repository = ClassTrackRepository(app),
                            currentUserId = uid,
                            currentEmail = user.email ?: "",
                            currentDisplayName = user.displayName ?: "",
                        )
                    }
                }
            )
            AuthenticatedApp(vm = vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedApp(vm: ClassTrackViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val lang by vm.selectedLanguage.collectAsStateWithLifecycle()
    val strings = if (lang == "ml") MalayalamStrings else EnglishStrings
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val syncState by vm.syncState.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val banner by vm.bannerMessage.collectAsStateWithLifecycle()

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

    val doSignOut: () -> Unit = {
        signOutUser(credentialManager, scope)
    }

    ClassTrackTheme(isMalayalam = lang == "ml") {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            when (val state = profileState) {
                UiState.Loading -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = NavyPrimary)
                    }
                }
                is UiState.Error -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        EmptyStateCard(
                            title = "Could not load account",
                            description = state.message,
                        )
                    }
                }
                is UiState.Success -> {
                    val profile = state.data
                    if (profile == null) {
                        TeacherOnboardingScreen(
                            email = vm.currentEmail,
                            defaultName = vm.currentDisplayName,
                            isBusy = isBusy,
                            currentLang = lang,
                            onToggleLanguage = vm::toggleLanguage,
                            onSubmit = vm::completeOnboarding,
                            onSignOut = doSignOut,
                        )
                    } else if (!profile.approvedMember) {
                        PendingApprovalScreen(profile = profile, onSignOut = doSignOut)
                    } else {
                        MainApprovedShell(
                            profile = profile,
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
                            onSignOut = doSignOut,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainApprovedShell(
    profile: UserProfile,
    lang: String,
    syncState: com.example.data.model.SyncState,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    departments: List<com.example.data.model.Department>,
    academicYears: List<com.example.data.model.AcademicYear>,
    courses: List<com.example.data.model.Course>,
    batches: List<com.example.data.model.Batch>,
    subjects: List<com.example.data.model.Subject>,
    users: List<UserProfile>,
    assignments: List<com.example.data.model.TeacherAssignment>,
    students: List<Student>,
    exams: List<Examination>,
    marks: List<com.example.data.model.Mark>,
    auditLogs: List<com.example.data.model.MarkAuditLog>,
    vm: ClassTrackViewModel,
    onSignOut: () -> Unit,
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
                                text = when (destination) {
                                    AppDestination.DASHBOARD -> s.appName
                                    else -> labelFor(destination)
                                },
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
                            androidx.compose.material3.IconButton(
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
                                currentLang = lang,
                                syncState = syncState,
                                onToggleLanguage = vm::toggleLanguage,
                                onSaveContact = vm::updateMyContact,
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}
