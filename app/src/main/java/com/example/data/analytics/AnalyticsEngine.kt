package com.example.data.analytics

import com.example.data.model.Department
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkStatus
import com.example.data.model.Student

data class ChartPoint(
    val label: String,
    val value: Double,
    val subtitle: String = "",
)

data class StudentSummaryMetric(
    val student: Student,
    val averagePercentage: Double,
    val examsCount: Int,
    val passCount: Int,
    val failCount: Int,
    val absentCount: Int,
    val trendDelta: Double, // Latest minus previous percentage
)

data class StudentAnalyticsReport(
    val student: Student,
    val overallAveragePct: Double,
    val passRatePct: Double,
    val passCount: Int,
    val failCount: Int,
    val absentCount: Int,
    val incompleteCount: Int,
    val highestSubject: ChartPoint?,
    val lowestSubject: ChartPoint?,
    val trendDelta: Double,
    val subjectBreakdown: List<ChartPoint>,
    val monthlyProgress: List<ChartPoint>,
    val examHistory: List<ChartPoint>,
    val rawMarks: List<Mark>,
)

data class DepartmentMetric(
    val departmentId: String,
    val departmentName: String,
    val averagePct: Double,
    val passRatePct: Double,
    val studentCount: Int,
    val examCount: Int,
)

data class TeacherCompletionMetric(
    val teacherName: String,
    val totalExams: Int,
    val submittedExams: Int,
    val averageCompletionPct: Double,
)

object AnalyticsEngine {

    fun computeNormalizedPercentage(marksObtained: Double, maxMarks: Double): Double {
        if (maxMarks <= 0.0) return 0.0
        return ((marksObtained / maxMarks) * 100.0).coerceIn(-100.0, 100.0)
    }

    fun computeStudentReport(
        student: Student,
        allMarks: List<Mark>,
        academicYearFilter: String? = null,
        subjectIdFilter: String? = null,
    ): StudentAnalyticsReport {
        val filtered = allMarks
            .filter { it.studentId == student.id }
            .filter { academicYearFilter.isNullOrBlank() || it.academicYear == academicYearFilter }
            .filter { subjectIdFilter.isNullOrBlank() || it.subjectId == subjectIdFilter }
            .sortedBy { it.examDate }

        val scored = filtered.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
        val passCount = filtered.count { it.parsedStatus == MarkStatus.PASS }
        val failCount = filtered.count { it.parsedStatus == MarkStatus.FAIL }
        val absentCount = filtered.count { it.parsedStatus == MarkStatus.ABSENT }
        val incompleteCount = filtered.count { it.parsedStatus == MarkStatus.INCOMPLETE }

        val overallAvg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
        val passRate = if (passCount + failCount == 0) 0.0 else (passCount.toDouble() / (passCount + failCount)) * 100.0

        val subjectBreakdown = scored
            .groupBy { it.subjectName.ifBlank { it.subjectId } }
            .map { (subj, list) ->
                ChartPoint(
                    label = subj,
                    value = list.map { it.percentage }.average(),
                    subtitle = "${list.size} exams"
                )
            }
            .sortedByDescending { it.value }

        val monthlyProgress = scored
            .groupBy { it.examDate.take(7).ifBlank { "Other" } }
            .toSortedMap()
            .map { (month, list) ->
                ChartPoint(
                    label = month,
                    value = list.map { it.percentage }.average(),
                    subtitle = "${list.size} entries"
                )
            }

        val examHistory = scored.map { m ->
            ChartPoint(
                label = m.examName.take(12),
                value = m.percentage,
                subtitle = "${m.subjectName}: ${formatMark(m.marksObtained)}/${formatMark(m.maxMarks)}"
            )
        }

        val trendDelta = if (scored.size >= 2) {
            scored.last().percentage - scored[scored.size - 2].percentage
        } else 0.0

        return StudentAnalyticsReport(
            student = student,
            overallAveragePct = overallAvg,
            passRatePct = passRate,
            passCount = passCount,
            failCount = failCount,
            absentCount = absentCount,
            incompleteCount = incompleteCount,
            highestSubject = subjectBreakdown.maxByOrNull { it.value },
            lowestSubject = subjectBreakdown.minByOrNull { it.value },
            trendDelta = trendDelta,
            subjectBreakdown = subjectBreakdown,
            monthlyProgress = monthlyProgress,
            examHistory = examHistory,
            rawMarks = filtered.sortedByDescending { it.examDate },
        )
    }

    fun computeStudentRankings(
        students: List<Student>,
        marks: List<Mark>,
    ): List<StudentSummaryMetric> {
        val byStudent = marks.groupBy { it.studentId }
        return students.map { s ->
            val list = (byStudent[s.id] ?: emptyList()).sortedBy { it.examDate }
            val scored = list.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
            val avg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
            val delta = if (scored.size >= 2) scored.last().percentage - scored[scored.size - 2].percentage else 0.0
            StudentSummaryMetric(
                student = s,
                averagePercentage = avg,
                examsCount = scored.size,
                passCount = list.count { it.parsedStatus == MarkStatus.PASS },
                failCount = list.count { it.parsedStatus == MarkStatus.FAIL },
                absentCount = list.count { it.parsedStatus == MarkStatus.ABSENT },
                trendDelta = delta,
            )
        }
    }

    fun computeDepartmentMetrics(
        departments: List<Department>,
        students: List<Student>,
        exams: List<Examination>,
        marks: List<Mark>,
    ): List<DepartmentMetric> {
        return departments.map { dept ->
            val deptMarks = marks.filter { it.departmentId == dept.id }
            val scored = deptMarks.filter { it.parsedStatus == MarkStatus.PASS || it.parsedStatus == MarkStatus.FAIL }
            val avg = if (scored.isEmpty()) 0.0 else scored.map { it.percentage }.average()
            val passCnt = scored.count { it.parsedStatus == MarkStatus.PASS }
            val passRate = if (scored.isEmpty()) 0.0 else (passCnt.toDouble() / scored.size) * 100.0
            DepartmentMetric(
                departmentId = dept.id,
                departmentName = dept.name,
                averagePct = avg,
                passRatePct = passRate,
                studentCount = students.count { it.departmentId == dept.id && it.active },
                examCount = exams.count { it.departmentId == dept.id },
            )
        }
    }

    fun computeTeacherCompletion(exams: List<Examination>): List<TeacherCompletionMetric> {
        return exams
            .groupBy { it.createdByName.ifBlank { "Teacher" } }
            .map { (name, list) ->
                val submitted = list.count { it.status == "SUBMITTED" || it.status == "LOCKED" }
                val avgPct = if (list.isEmpty()) 0.0 else list.map { it.completionFraction * 100.0 }.average()
                TeacherCompletionMetric(
                    teacherName = name,
                    totalExams = list.size,
                    submittedExams = submitted,
                    averageCompletionPct = avgPct,
                )
            }
            .sortedByDescending { it.averageCompletionPct }
    }

    fun formatMark(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString() else String.format("%.1f", value)
    }

    fun formatPct(value: Double): String = String.format("%.1f%%", value)
}
