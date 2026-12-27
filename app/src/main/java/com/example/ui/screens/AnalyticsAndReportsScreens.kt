package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.analytics.AnalyticsEngine
import com.example.data.export.ReportExporter
import com.example.data.export.ReportTable
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.Department
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkStatus
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.ui.components.DropdownSelector
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InteractiveBarChartCard
import com.example.ui.components.InteractiveLineChartCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MarkStatusPill
import com.example.ui.components.PassFailDonutCard
import com.example.ui.components.SectionHeader
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyPrimary

@Composable
fun AnalyticsScreen(
    preselectedStudent: Student?,
    students: List<Student>,
    academicYears: List<AcademicYear>,
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    marks: List<Mark>,
    onNotify: (String) -> Unit,
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current

    var selectedYear by remember { mutableStateOf<String?>(null) }
    var selectedCourse by remember { mutableStateOf<Course?>(null) }
    var selectedBatch by remember { mutableStateOf<Batch?>(null) }
    var selectedSubject by remember { mutableStateOf<Subject?>(null) }

    val filteredStudents = remember(students, selectedCourse, selectedBatch) {
        students.filter {
            (selectedCourse == null || it.courseId == selectedCourse?.id) &&
                (selectedBatch == null || it.batchId == selectedBatch?.id)
        }
    }
    var selectedStudent by remember(preselectedStudent, filteredStudents) {
        mutableStateOf(
            preselectedStudent?.takeIf { ps -> filteredStudents.any { it.id == ps.id } }
                ?: filteredStudents.firstOrNull()
        )
    }

    val report = remember(selectedStudent, marks, selectedYear, selectedSubject) {
        selectedStudent?.let {
            AnalyticsEngine.computeStudentReport(it, marks, selectedYear, selectedSubject?.id)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Filters", style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownSelector(
                            label = "Year",
                            items = listOf("All") + academicYears.map { it.label },
                            selectedItem = selectedYear ?: "All",
                            itemLabel = { it },
                            onItemSelected = { selectedYear = if (it == "All") null else it },
                            modifier = Modifier.weight(1f),
                        )
                        DropdownSelector(
                            label = "Course",
                            items = listOf<Course?>(null) + courses,
                            selectedItem = selectedCourse,
                            itemLabel = { it?.name ?: "All" },
                            onItemSelected = { selectedCourse = it; selectedBatch = null },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownSelector(
                            label = "Batch",
                            items = listOf<Batch?>(null) + batches.filter { selectedCourse == null || it.courseId == selectedCourse?.id },
                            selectedItem = selectedBatch,
                            itemLabel = { it?.name ?: "All" },
                            onItemSelected = { selectedBatch = it },
                            modifier = Modifier.weight(1f),
                        )
                        DropdownSelector(
                            label = "Subject",
                            items = listOf<Subject?>(null) + subjects,
                            selectedItem = selectedSubject,
                            itemLabel = { it?.name ?: "All" },
                            onItemSelected = { selectedSubject = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (filteredStudents.isNotEmpty()) {
                        DropdownSelector(
                            label = "Student",
                            items = filteredStudents,
                            selectedItem = selectedStudent,
                            itemLabel = { "${it.name} (${it.studentCode})" },
                            onItemSelected = { selectedStudent = it },
                        )
                    }
                }
            }
        }

        if (report == null) {
            item {
                EmptyStateCard(
                    title = "No student selected",
                    description = "Add students and examination marks to view normalized performance graphs and trends.",
                    icon = Icons.Filled.Analytics,
                )
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        title = s.averagePct,
                        value = AnalyticsEngine.formatPct(report.overallAveragePct),
                        icon = if (report.trendDelta >= 0) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                        accentColor = if (report.trendDelta >= 0) EmeraldPositive else CrimsonAlert,
                        subtitle = String.format("%+.1f%%", report.trendDelta),
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricCard(
                        title = s.overallPassRate,
                        value = AnalyticsEngine.formatPct(report.passRatePct),
                        icon = Icons.Filled.Analytics,
                        accentColor = NavyPrimary,
                        subtitle = "${report.passCount}P / ${report.failCount}F",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        title = s.highestSubject,
                        value = report.highestSubject?.let { AnalyticsEngine.formatPct(it.value) } ?: "--",
                        icon = Icons.Filled.ArrowUpward,
                        accentColor = EmeraldPositive,
                        subtitle = report.highestSubject?.label?.take(12),
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricCard(
                        title = s.lowestSubject,
                        value = report.lowestSubject?.let { AnalyticsEngine.formatPct(it.value) } ?: "--",
                        icon = Icons.Filled.ArrowDownward,
                        accentColor = CrimsonAlert,
                        subtitle = report.lowestSubject?.label?.take(12),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                InteractiveLineChartCard(
                    title = s.overallProgress,
                    points = report.examHistory,
                    lineColor = NavyPrimary,
                )
            }
            item {
                InteractiveBarChartCard(
                    title = s.subjectPerformance,
                    points = report.subjectBreakdown,
                )
            }
            item {
                InteractiveLineChartCard(
                    title = s.monthlyProgress,
                    points = report.monthlyProgress,
                    lineColor = EmeraldPositive,
                )
            }
            item {
                PassFailDonutCard(
                    title = s.passFailAnalysis,
                    passCount = report.passCount,
                    failCount = report.failCount,
                    absentCount = report.absentCount,
                )
            }

            // Quick Individual Mark Sheet Export
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val table = buildStudentMarkSheet(report.student, report.rawMarks, report.overallAveragePct)
                            ReportExporter.exportPdf(context, "marksheet_${report.student.studentCode}", table)
                                .onSuccess { ReportExporter.shareFile(context, it, "application/pdf", table.title) }
                                .onFailure { onNotify(it.localizedMessage ?: "PDF export failed") }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.weight(1f).testTag("export_student_pdf_button"),
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.exportPdf, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val table = buildStudentMarkSheet(report.student, report.rawMarks, report.overallAveragePct)
                            ReportExporter.exportCsv(context, "marksheet_${report.student.studentCode}", table)
                                .onSuccess { ReportExporter.shareFile(context, it, "text/csv", table.title) }
                                .onFailure { onNotify(it.localizedMessage ?: "CSV export failed") }
                        },
                        modifier = Modifier.weight(1f).testTag("export_student_csv_button"),
                    ) {
                        Icon(Icons.Filled.TableChart, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CSV", maxLines = 1)
                    }
                }
            }

            item { SectionHeader(s.examPerformance) }
            items(report.rawMarks, key = { it.id }) { m ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${m.subjectName} • ${m.examName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${m.examDate} • ${AnalyticsEngine.formatMark(m.marksObtained)} / ${AnalyticsEngine.formatMark(m.maxMarks)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(AnalyticsEngine.formatPct(m.percentage), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = NavyPrimary)
                            MarkStatusPill(m.parsedStatus)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun buildStudentMarkSheet(student: Student, marks: List<Mark>, avgPct: Double): ReportTable =
    ReportTable(
        title = "Student Mark Sheet - ${student.name}",
        subtitle = "ID: ${student.studentCode} | ${student.courseName} | ${student.batchName}",
        headers = listOf("Date", "Subject", "Exam", "Marks", "Percent", "Status"),
        rows = marks.map {
            listOf(
                it.examDate,
                it.subjectName,
                it.examName,
                "${AnalyticsEngine.formatMark(it.marksObtained)}/${AnalyticsEngine.formatMark(it.maxMarks)}",
                AnalyticsEngine.formatPct(it.percentage),
                it.status,
            )
        },
        summaryLines = listOf("Normalized Overall Average: ${AnalyticsEngine.formatPct(avgPct)} | Total Exams: ${marks.size}"),
    )

enum class ReportType(val label: String) {
    STUDENT_SHEET("Individual Mark Sheet"),
    SUBJECT("Subject-wise Report"),
    COURSE("Course-wise Report"),
    BATCH("Batch-wise Report"),
    MONTHLY("Monthly Report"),
    DEPARTMENT("Department Report"),
    EXAM_RESULT("Examination Result Sheet"),
}

@Composable
fun ReportsScreen(
    departments: List<Department>,
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    students: List<Student>,
    exams: List<Examination>,
    marks: List<Mark>,
    onNotify: (String) -> Unit,
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var reportType by remember { mutableStateOf(ReportType.DEPARTMENT) }

    fun buildReport(): ReportTable {
        return when (reportType) {
            ReportType.DEPARTMENT -> {
                val metrics = AnalyticsEngine.computeDepartmentMetrics(departments, students, exams, marks)
                ReportTable(
                    title = "Department Performance Report",
                    subtitle = "Dr. Ambedkar College, Pattambi",
                    headers = listOf("Department", "Students", "Exams", "Avg %", "Pass Rate"),
                    rows = metrics.map {
                        listOf(it.departmentName, it.studentCount.toString(), it.examCount.toString(), AnalyticsEngine.formatPct(it.averagePct), AnalyticsEngine.formatPct(it.passRatePct))
                    },
                )
            }
            ReportType.SUBJECT -> {
                val grouped = marks.groupBy { it.subjectName.ifBlank { it.subjectId } }
                ReportTable(
                    title = "Subject-wise Report",
                    subtitle = "Normalized Percentage Comparison",
                    headers = listOf("Subject", "Entries", "Pass", "Fail", "Avg %"),
                    rows = grouped.map { (subj, list) ->
                        val scored = list.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
                        val avg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
                        listOf(subj, list.size.toString(), list.count { it.parsedStatus == MarkStatus.PASS }.toString(), list.count { it.parsedStatus == MarkStatus.FAIL }.toString(), AnalyticsEngine.formatPct(avg))
                    },
                )
            }
            ReportType.COURSE -> {
                val grouped = marks.groupBy { m -> courses.firstOrNull { it.id == m.courseId }?.name ?: m.courseId }
                ReportTable(
                    title = "Course-wise Performance Report",
                    subtitle = "Normalized Percentage Comparison",
                    headers = listOf("Course", "Entries", "Pass Rate", "Avg %"),
                    rows = grouped.map { (course, list) ->
                        val scored = list.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
                        val p = scored.count { it.parsedStatus == MarkStatus.PASS }
                        val pr = if (scored.isEmpty()) 0.0 else p * 100.0 / scored.size
                        val avg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
                        listOf(course, list.size.toString(), AnalyticsEngine.formatPct(pr), AnalyticsEngine.formatPct(avg))
                    },
                )
            }
            ReportType.BATCH -> {
                val grouped = marks.groupBy { m -> batches.firstOrNull { it.id == m.batchId }?.name ?: m.batchId }
                ReportTable(
                    title = "Batch-wise Report",
                    subtitle = "Normalized Percentage Comparison",
                    headers = listOf("Batch", "Entries", "Pass", "Avg %"),
                    rows = grouped.map { (batch, list) ->
                        val scored = list.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
                        val avg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
                        listOf(batch, list.size.toString(), list.count { it.parsedStatus == MarkStatus.PASS }.toString(), AnalyticsEngine.formatPct(avg))
                    },
                )
            }
            ReportType.MONTHLY -> {
                val grouped = marks.groupBy { it.examDate.take(7).ifBlank { "Unknown" } }.toSortedMap()
                ReportTable(
                    title = "Monthly Performance Report",
                    subtitle = "Month-by-Month Normalized Scores",
                    headers = listOf("Month", "Entries", "Pass", "Fail", "Avg %"),
                    rows = grouped.map { (mo, list) ->
                        val scored = list.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
                        val avg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
                        listOf(mo, list.size.toString(), list.count { it.parsedStatus == MarkStatus.PASS }.toString(), list.count { it.parsedStatus == MarkStatus.FAIL }.toString(), AnalyticsEngine.formatPct(avg))
                    },
                )
            }
            ReportType.EXAM_RESULT -> {
                ReportTable(
                    title = "Examination Result Sheet",
                    subtitle = "All Recorded Marks",
                    headers = listOf("Exam", "Student", "ID", "Score", "Pct", "Status"),
                    rows = marks.take(200).map {
                        listOf(it.examName, it.studentName, it.studentCode, "${AnalyticsEngine.formatMark(it.marksObtained)}/${AnalyticsEngine.formatMark(it.maxMarks)}", AnalyticsEngine.formatPct(it.percentage), it.status)
                    },
                )
            }
            ReportType.STUDENT_SHEET -> {
                val rankings = AnalyticsEngine.computeStudentRankings(students, marks)
                ReportTable(
                    title = "Student Performance Summary",
                    subtitle = "All Students Ranked by Normalized %",
                    headers = listOf("ID", "Name", "Exams", "Pass", "Fail", "Avg %"),
                    rows = rankings.sortedByDescending { it.averagePercentage }.map {
                        listOf(it.student.studentCode, it.student.name, it.examsCount.toString(), it.passCount.toString(), it.failCount.toString(), AnalyticsEngine.formatPct(it.averagePercentage))
                    },
                )
            }
        }
    }

    val previewTable = remember(reportType, departments, courses, batches, students, exams, marks) { buildReport() }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        item {
            DropdownSelector(
                label = "Report Type",
                items = ReportType.entries,
                selectedItem = reportType,
                itemLabel = { it.label },
                onItemSelected = { reportType = it },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        ReportExporter.exportPdf(context, "classtrack_${reportType.name.lowercase()}", previewTable)
                            .onSuccess {
                                onNotify("PDF generated")
                                ReportExporter.shareFile(context, it, "application/pdf", previewTable.title)
                            }
                            .onFailure { onNotify(it.localizedMessage ?: "PDF failed") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_pdf_button"),
                ) {
                    Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.exportPdf)
                }
                OutlinedButton(
                    onClick = {
                        ReportExporter.exportCsv(context, "classtrack_${reportType.name.lowercase()}", previewTable)
                            .onSuccess {
                                onNotify("Excel CSV generated")
                                ReportExporter.shareFile(context, it, "text/csv", previewTable.title)
                            }
                            .onFailure { onNotify(it.localizedMessage ?: "CSV failed") }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_button"),
                ) {
                    Icon(Icons.Filled.TableChart, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Excel (CSV)")
                }
            }
        }
        item { SectionHeader("Preview (${previewTable.rows.size} rows)") }
        if (previewTable.rows.isEmpty()) {
            item { EmptyStateCard("No rows to display", "Add records to generate and export reports.", Icons.Filled.Description) }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(10.dp)) {
                        previewTable.headers.forEach { h ->
                            Text(h, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            items(previewTable.rows.take(50)) { row ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(10.dp)) {
                        row.forEach { cell ->
                            Text(cell, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
