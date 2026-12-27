package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.analytics.AnalyticsEngine
import com.example.data.analytics.ChartPoint
import com.example.data.model.Course
import com.example.data.model.Department
import com.example.data.model.ExamStatus
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.MarkStatus
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.SyncState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.ui.components.InteractiveBarChartCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PassFailDonutCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.performanceColor
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyPrimary

@Composable
fun DashboardScreen(
    profile: UserProfile,
    departments: List<Department>,
    courses: List<Course>,
    subjects: List<Subject>,
    users: List<UserProfile>,
    students: List<Student>,
    exams: List<Examination>,
    marks: List<Mark>,
    auditLogs: List<MarkAuditLog>,
    syncState: SyncState,
    isBusy: Boolean,
    onSeedSampleData: () -> Unit,
    onOpenExamMarks: (Examination) -> Unit,
    onOpenStudentAnalytics: (Student) -> Unit,
    onNavigateApprovals: () -> Unit,
    onNavigateExams: () -> Unit,
) {
    val s = LocalAppStrings.current
    val role = profile.parsedRole

    val scoredMarks = remember(marks) { marks.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL } }
    val passCount = remember(scoredMarks) { scoredMarks.count { it.parsedStatus == MarkStatus.PASS } }
    val failCount = remember(scoredMarks) { scoredMarks.count { it.parsedStatus == MarkStatus.FAIL } }
    val absentCount = remember(marks) { marks.count { it.parsedStatus == MarkStatus.ABSENT } }
    val passRate = if (scoredMarks.isEmpty()) 0.0 else (passCount.toDouble() / scoredMarks.size) * 100.0

    val rankings = remember(students, marks) {
        AnalyticsEngine.computeStudentRankings(students, marks)
    }
    val topPerformers = remember(rankings) {
        rankings.filter { it.examsCount > 0 }.sortedByDescending { it.averagePercentage }.take(5)
    }
    val attentionList = remember(rankings) {
        rankings.filter { it.examsCount > 0 && it.averagePercentage < 50.0 }.sortedBy { it.averagePercentage }.take(5)
    }
    val deptMetrics = remember(departments, students, exams, marks) {
        AnalyticsEngine.computeDepartmentMetrics(departments, students, exams, marks)
    }
    val subjectPoints = remember(marks) {
        marks.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
            .groupBy { it.subjectName.ifBlank { it.subjectId } }
            .map { (name, list) -> ChartPoint(name, list.map { it.percentage }.average(), "${list.size} marks") }
            .sortedByDescending { it.value }
    }
    val teacherCompletion = remember(exams) { AnalyticsEngine.computeTeacherCompletion(exams) }
    val pendingUsers = remember(users) { users.count { it.parsedStatus == UserStatus.PENDING } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        // Welcome Header Banner
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(NavyDeep, NavyPrimary)))
                        .padding(18.dp),
                ) {
                    Column {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RoleBadge(role)
                            SyncStatusPill(syncState)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Welcome, ${profile.name}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(s.collegeName)
                                if (profile.departmentName.isNotBlank()) append(" • ${profile.departmentName}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }

        // Empty-DB Admin Sample Setup Banner (Explicit opt-in only)
        if (role == UserRole.ADMIN && departments.isEmpty() && students.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Dataset, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Initial Institution Setup", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            s.sampleDataHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onSeedSampleData,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            modifier = Modifier.testTag("seed_sample_data_button"),
                        ) {
                            if (isBusy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            else Text(s.loadSampleSetup)
                        }
                    }
                }
            }
        }

        // Admin Pending Approvals Alert
        if (role == UserRole.ADMIN && pendingUsers > 0) {
            item {
                Surface(
                    onClick = onNavigateApprovals,
                    shape = MaterialTheme.shapes.medium,
                    color = AmberContainer,
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("pending_approvals_banner"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(Icons.Filled.PendingActions, contentDescription = null, tint = AmberWarning)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("$pendingUsers Teacher Registration(s) Pending", style = MaterialTheme.typography.titleSmall, color = Color(0xFF78350F))
                            Text("Tap to review and approve accounts", style = MaterialTheme.typography.bodySmall, color = Color(0xFF92400E))
                        }
                    }
                }
            }
        }

        // Role-Specific KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        title = s.totalStudents,
                        value = students.count { it.active }.toString(),
                        icon = Icons.Filled.Groups,
                        accentColor = NavyPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricCard(
                        title = s.overallPassRate,
                        value = AnalyticsEngine.formatPct(passRate),
                        icon = Icons.Filled.CheckCircle,
                        accentColor = EmeraldPositive,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (role == UserRole.ADMIN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricCard(s.totalCourses, courses.size.toString(), Icons.Filled.School, Color(0xFF1E4E8C), modifier = Modifier.weight(1f))
                        KpiMetricCard(s.totalTeachers, users.count { it.parsedRole == UserRole.TEACHER }.toString(), Icons.Filled.Person, Color(0xFF7C3AED), modifier = Modifier.weight(1f))
                        KpiMetricCard(s.totalHods, users.count { it.parsedRole == UserRole.HOD }.toString(), Icons.Filled.School, AmberWarning, modifier = Modifier.weight(1f))
                    }
                } else if (role == UserRole.TEACHER) {
                    val pendingExams = exams.count { it.parsedStatus == ExamStatus.DRAFT || it.parsedStatus == ExamStatus.IN_PROGRESS }
                    val completedExams = exams.count { it.parsedStatus == ExamStatus.SUBMITTED || it.parsedStatus == ExamStatus.LOCKED }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricCard(s.assignedSubjects, subjects.size.toString(), Icons.Filled.Book, Color(0xFF1E4E8C), modifier = Modifier.weight(1f))
                        KpiMetricCard(s.pendingMarkEntries, pendingExams.toString(), Icons.Filled.PendingActions, AmberWarning, modifier = Modifier.weight(1f))
                        KpiMetricCard(s.completedExams, completedExams.toString(), Icons.Filled.CheckCircle, EmeraldPositive, modifier = Modifier.weight(1f))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricCard(s.totalCourses, courses.size.toString(), Icons.Filled.School, Color(0xFF1E4E8C), modifier = Modifier.weight(1f))
                        KpiMetricCard(s.totalExams, exams.size.toString(), Icons.Filled.Assignment, AmberWarning, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Pass/Fail Donut
        item {
            PassFailDonutCard(
                title = s.passFailAnalysis,
                passCount = passCount,
                failCount = failCount,
                absentCount = absentCount,
            )
        }

        // Admin: Department Comparison Chart
        if (role == UserRole.ADMIN || role == UserRole.VIEWER) {
            item {
                InteractiveBarChartCard(
                    title = s.departmentComparison,
                    points = deptMetrics.map { ChartPoint(it.departmentName, it.averagePct, "${it.studentCount} students") },
                )
            }
        }

        // HOD / Teacher: Subject-wise Performance
        if (subjectPoints.isNotEmpty()) {
            item {
                InteractiveBarChartCard(
                    title = s.subjectPerformance,
                    points = subjectPoints.take(6),
                )
            }
        }

        // HOD: Teacher Mark Entry Completion
        if ((role == UserRole.HOD || role == UserRole.ADMIN) && teacherCompletion.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(s.teacherCompletion, style = MaterialTheme.typography.titleMedium)
                        teacherCompletion.forEach { tc ->
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(tc.teacherName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${tc.submittedExams}/${tc.totalExams} • ${AnalyticsEngine.formatPct(tc.averageCompletionPct)}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono))
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (tc.averageCompletionPct / 100.0).toFloat().coerceIn(0f, 1f) },
                                    color = performanceColor(tc.averageCompletionPct),
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Teacher Quick Pending Exams
        if (role == UserRole.TEACHER && exams.isNotEmpty()) {
            item { SectionHeader(s.pendingMarkEntries, trailing = { Text("See all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onNavigateExams).padding(8.dp)) }) }
            val pendingList = exams.filter { it.parsedStatus != ExamStatus.LOCKED }.take(4)
            items(pendingList.size) { idx ->
                val ex = pendingList[idx]
                Surface(
                    onClick = { onOpenExamMarks(ex) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.titleSmall)
                            Text("${ex.subjectName} • ${ex.batchName} • Max ${AnalyticsEngine.formatMark(ex.maxMarks)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${ex.enteredCount}/${ex.totalStudents}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = NavyPrimary)
                    }
                }
            }
        }

        // Top Performers
        if (topPerformers.isNotEmpty()) {
            item { SectionHeader(s.topPerformers) }
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topPerformers.forEachIndexed { idx, metric ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenStudentAnalytics(metric.student) }
                                    .padding(8.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(30.dp).clip(CircleShape).background(EmeraldContainer),
                                ) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, color = EmeraldPositive)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(metric.student.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${metric.student.studentCode} • ${metric.student.departmentName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (metric.trendDelta >= 0) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                                        contentDescription = null,
                                        tint = if (metric.trendDelta >= 0) EmeraldPositive else CrimsonAlert,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        AnalyticsEngine.formatPct(metric.averagePercentage),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                        color = EmeraldPositive,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Students Requiring Attention (< 50%)
        if (attentionList.isNotEmpty()) {
            item { SectionHeader(s.needsAttention) }
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CrimsonContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        attentionList.forEach { metric ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenStudentAnalytics(metric.student) }
                                    .padding(8.dp),
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(metric.student.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${metric.student.studentCode} • ${metric.failCount} failed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    AnalyticsEngine.formatPct(metric.averagePercentage),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                    color = CrimsonAlert,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Mark Entry Activity (Admin / HOD)
        if ((role == UserRole.ADMIN || role == UserRole.HOD) && auditLogs.isNotEmpty()) {
            item { SectionHeader(s.recentActivity) }
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        auditLogs.take(6).forEach { log ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${log.studentName} • ${log.subjectName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${log.examName} by ${log.changedByName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    "${log.previousMark} → ${log.updatedMark}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
