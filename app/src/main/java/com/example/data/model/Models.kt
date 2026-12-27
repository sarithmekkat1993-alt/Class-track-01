package com.example.data.model

const val DEFAULT_INSTITUTION_ID = "dac_pattambi"

enum class UserRole {
    ADMIN, HOD, TEACHER, VIEWER;

    companion object {
        fun fromRaw(raw: String): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEACHER
    }
}

enum class UserStatus {
    PENDING, APPROVED, REJECTED, INACTIVE;

    companion object {
        fun fromRaw(raw: String): UserStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class ExamType(val label: String) {
    MONTHLY_TEST("Monthly Test"),
    WEEKLY_TEST("Weekly Test"),
    INTERNAL_EXAM("Internal Exam"),
    ASSIGNMENT("Assignment"),
    MODEL_EXAM("Model Exam"),
    PRACTICAL_EXAM("Practical Exam"),
    SPECIAL_TEST("Special Test");

    companion object {
        fun fromRaw(raw: String): ExamType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MONTHLY_TEST
    }
}

enum class ExamStatus {
    DRAFT, IN_PROGRESS, SUBMITTED, LOCKED;

    companion object {
        fun fromRaw(raw: String): ExamStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAFT
    }
}

enum class MarkStatus {
    PASS, FAIL, ABSENT, INCOMPLETE;

    companion object {
        fun fromRaw(raw: String): MarkStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INCOMPLETE
    }
}

enum class SyncState {
    IDLE, SAVING, SAVED, OFFLINE_PENDING, ERROR
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class Institution(
    val id: String = DEFAULT_INSTITUTION_ID,
    val name: String = "Dr. Ambedkar College, Pattambi",
    val code: String = "DAC-PTB",
    val location: String = "Pattambi, Palakkad, Kerala, India",
    val ownerUid: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class UserProfile(
    val id: String = "",
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = UserRole.TEACHER.name,
    val status: String = UserStatus.PENDING.name,
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val language: String = "en",
    val passwordHash: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
    val parsedStatus: UserStatus get() = UserStatus.fromRaw(status)
    val approvedMember: Boolean get() = parsedStatus == UserStatus.APPROVED
}

data class Department(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val name: String = "",
    val code: String = "",
    val hodUid: String = "",
    val hodName: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class AcademicYear(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val label: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class Course(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val name: String = "",
    val code: String = "",
    val durationYears: Long = 3L,
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class Batch(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val academicYear: String = "",
    val name: String = "",
    val semester: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class Subject(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val name: String = "",
    val code: String = "",
    val semester: String = "",
    val assignedTeacherUids: List<String> = emptyList(),
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class TeacherAssignment(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val teacherUid: String = "",
    val teacherName: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val batchId: String = "",
    val batchName: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val academicYear: String = "",
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class Student(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val batchId: String = "",
    val batchName: String = "",
    val academicYear: String = "",
    val studentCode: String = "",
    val name: String = "",
    val rollNumber: String = "",
    val assignedTeacherUids: List<String> = emptyList(),
    val active: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class Examination(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val batchId: String = "",
    val batchName: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val academicYear: String = "",
    val name: String = "",
    val examType: String = ExamType.MONTHLY_TEST.name,
    val examDate: String = "",
    val maxMarks: Double = 25.0,
    val passMarks: Double = 10.0,
    val allowNegative: Boolean = false,
    val status: String = ExamStatus.DRAFT.name,
    val enteredCount: Long = 0L,
    val totalStudents: Long = 0L,
    val createdByUid: String = "",
    val createdByName: String = "",
    val authorizedTeacherUids: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val parsedType: ExamType get() = ExamType.fromRaw(examType)
    val parsedStatus: ExamStatus get() = ExamStatus.fromRaw(status)
    val completionFraction: Float
        get() = if (totalStudents <= 0L) 0f else (enteredCount.toFloat() / totalStudents.toFloat()).coerceIn(0f, 1f)
}

data class Mark(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val courseId: String = "",
    val batchId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val academicYear: String = "",
    val examId: String = "",
    val examName: String = "",
    val examDate: String = "",
    val examType: String = ExamType.MONTHLY_TEST.name,
    val examLocked: Boolean = false,
    val studentId: String = "",
    val studentCode: String = "",
    val studentName: String = "",
    val marksObtained: Double = 0.0,
    val maxMarks: Double = 25.0,
    val passMarks: Double = 10.0,
    val allowNegative: Boolean = false,
    val percentage: Double = 0.0,
    val status: String = MarkStatus.INCOMPLETE.name,
    val absent: Boolean = false,
    val incomplete: Boolean = false,
    val remarks: String = "",
    val enteredByUid: String = "",
    val enteredByName: String = "",
    val authorizedTeacherUids: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val parsedStatus: MarkStatus get() = MarkStatus.fromRaw(status)
}

data class MarkAuditLog(
    val id: String = "",
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val departmentId: String = "",
    val examId: String = "",
    val examName: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val studentId: String = "",
    val studentCode: String = "",
    val studentName: String = "",
    val previousMark: String = "",
    val updatedMark: String = "",
    val previousStatus: String = "",
    val updatedStatus: String = "",
    val changedByUid: String = "",
    val changedByName: String = "",
    val createdAtMs: Long = 0L,
)

data class ServerConfig(
    val serverUrl: String = "",
    val activeSessionUid: String = "",
    val authToken: String = "",
    val lastSyncMs: Long = 0L,
    val language: String = "en",
) {
    val usesRemoteVpnServer: Boolean get() = serverUrl.isNotBlank()
}
