package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.DEFAULT_INSTITUTION_ID
import com.example.data.model.Department
import com.example.data.model.Examination
import com.example.data.model.Institution
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.ServerConfig
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile

private fun List<String>.encodeUids(): String = filter { it.isNotBlank() }.distinct().joinToString(",")
private fun String.decodeUids(): List<String> = if (isBlank()) emptyList() else split(",").filter { it.isNotBlank() }

@Entity(tableName = "app_config")
data class AppConfigEntity(
    @PrimaryKey val id: Int = 1,
    val serverUrl: String = "",
    val activeSessionUid: String = "",
    val authToken: String = "",
    val lastSyncMs: Long = 0L,
    val language: String = "en",
) {
    fun toModel() = ServerConfig(serverUrl, activeSessionUid, authToken, lastSyncMs, language)
}

@Entity(tableName = "pending_sync_ops")
data class PendingSyncOpEntity(
    @PrimaryKey(autoGenerate = true) val opId: Long = 0L,
    val entity: String,
    val action: String,
    val payloadJson: String,
    val createdAtMs: Long,
)

@Entity(tableName = "institutions")
data class InstitutionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val code: String,
    val location: String,
    val ownerUid: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Institution(id, name, code, location, ownerUid, active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val uid: String,
    val name: String,
    val email: String,
    val phone: String,
    val role: String,
    val status: String,
    val institutionId: String,
    val departmentId: String,
    val departmentName: String,
    val language: String,
    val passwordHash: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = UserProfile(uid, uid, name, email, phone, role, status, institutionId, departmentId, departmentName, language, passwordHash, createdAtMs, updatedAtMs)
}

@Entity(tableName = "departments")
data class DepartmentEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val name: String,
    val code: String,
    val hodUid: String,
    val hodName: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Department(id, institutionId, name, code, hodUid, hodName, active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "academic_years")
data class AcademicYearEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val label: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = AcademicYear(id, institutionId, label, active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val departmentName: String,
    val name: String,
    val code: String,
    val durationYears: Long,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Course(id, institutionId, departmentId, departmentName, name, code, durationYears, active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "batches")
data class BatchEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val courseId: String,
    val courseName: String,
    val academicYear: String,
    val name: String,
    val semester: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Batch(id, institutionId, departmentId, courseId, courseName, academicYear, name, semester, active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val courseId: String,
    val courseName: String,
    val name: String,
    val code: String,
    val semester: String,
    val assignedTeacherUidsCsv: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Subject(id, institutionId, departmentId, courseId, courseName, name, code, semester, assignedTeacherUidsCsv.decodeUids(), active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "teacher_assignments")
data class TeacherAssignmentEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val teacherUid: String,
    val teacherName: String,
    val courseId: String,
    val courseName: String,
    val batchId: String,
    val batchName: String,
    val subjectId: String,
    val subjectName: String,
    val academicYear: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = TeacherAssignment(id, institutionId, departmentId, teacherUid, teacherName, courseId, courseName, batchId, batchName, subjectId, subjectName, academicYear, active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "students")
data class StudentEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val departmentName: String,
    val courseId: String,
    val courseName: String,
    val batchId: String,
    val batchName: String,
    val academicYear: String,
    val studentCode: String,
    val name: String,
    val rollNumber: String,
    val assignedTeacherUidsCsv: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Student(id, institutionId, departmentId, departmentName, courseId, courseName, batchId, batchName, academicYear, studentCode, name, rollNumber, assignedTeacherUidsCsv.decodeUids(), active, createdAtMs, updatedAtMs)
}

@Entity(tableName = "examinations")
data class ExaminationEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val courseId: String,
    val courseName: String,
    val batchId: String,
    val batchName: String,
    val subjectId: String,
    val subjectName: String,
    val academicYear: String,
    val name: String,
    val examType: String,
    val examDate: String,
    val maxMarks: Double,
    val passMarks: Double,
    val allowNegative: Boolean,
    val status: String,
    val enteredCount: Long,
    val totalStudents: Long,
    val createdByUid: String,
    val createdByName: String,
    val authorizedTeacherUidsCsv: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Examination(id, institutionId, departmentId, courseId, courseName, batchId, batchName, subjectId, subjectName, academicYear, name, examType, examDate, maxMarks, passMarks, allowNegative, status, enteredCount, totalStudents, createdByUid, createdByName, authorizedTeacherUidsCsv.decodeUids(), createdAtMs, updatedAtMs)
}

@Entity(tableName = "marks")
data class MarkEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val courseId: String,
    val batchId: String,
    val subjectId: String,
    val subjectName: String,
    val academicYear: String,
    val examId: String,
    val examName: String,
    val examDate: String,
    val examType: String,
    val examLocked: Boolean,
    val studentId: String,
    val studentCode: String,
    val studentName: String,
    val marksObtained: Double,
    val maxMarks: Double,
    val passMarks: Double,
    val allowNegative: Boolean,
    val percentage: Double,
    val status: String,
    val absent: Boolean,
    val incomplete: Boolean,
    val remarks: String,
    val enteredByUid: String,
    val enteredByName: String,
    val authorizedTeacherUidsCsv: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel() = Mark(id, institutionId, departmentId, courseId, batchId, subjectId, subjectName, academicYear, examId, examName, examDate, examType, examLocked, studentId, studentCode, studentName, marksObtained, maxMarks, passMarks, allowNegative, percentage, status, absent, incomplete, remarks, enteredByUid, enteredByName, authorizedTeacherUidsCsv.decodeUids(), createdAtMs, updatedAtMs)
}

@Entity(tableName = "mark_audit_logs")
data class MarkAuditLogEntity(
    @PrimaryKey val id: String,
    val institutionId: String,
    val departmentId: String,
    val examId: String,
    val examName: String,
    val subjectId: String,
    val subjectName: String,
    val studentId: String,
    val studentCode: String,
    val studentName: String,
    val previousMark: String,
    val updatedMark: String,
    val previousStatus: String,
    val updatedStatus: String,
    val changedByUid: String,
    val changedByName: String,
    val createdAtMs: Long,
) {
    fun toModel() = MarkAuditLog(id, institutionId, departmentId, examId, examName, subjectId, subjectName, studentId, studentCode, studentName, previousMark, updatedMark, previousStatus, updatedStatus, changedByUid, changedByName, createdAtMs)
}

fun UserProfile.toEntity() = UserEntity(uid, name, email, phone, role, status, institutionId, departmentId, departmentName, language, passwordHash, createdAtMs, updatedAtMs)
fun Department.toEntity() = DepartmentEntity(id, institutionId, name, code, hodUid, hodName, active, createdAtMs, updatedAtMs)
fun AcademicYear.toEntity() = AcademicYearEntity(id, institutionId, label, active, createdAtMs, updatedAtMs)
fun Course.toEntity() = CourseEntity(id, institutionId, departmentId, departmentName, name, code, durationYears, active, createdAtMs, updatedAtMs)
fun Batch.toEntity() = BatchEntity(id, institutionId, departmentId, courseId, courseName, academicYear, name, semester, active, createdAtMs, updatedAtMs)
fun Subject.toEntity() = SubjectEntity(id, institutionId, departmentId, courseId, courseName, name, code, semester, assignedTeacherUids.encodeUids(), active, createdAtMs, updatedAtMs)
fun TeacherAssignment.toEntity() = TeacherAssignmentEntity(id, institutionId, departmentId, teacherUid, teacherName, courseId, courseName, batchId, batchName, subjectId, subjectName, academicYear, active, createdAtMs, updatedAtMs)
fun Student.toEntity() = StudentEntity(id, institutionId, departmentId, departmentName, courseId, courseName, batchId, batchName, academicYear, studentCode, name, rollNumber, assignedTeacherUids.encodeUids(), active, createdAtMs, updatedAtMs)
fun Examination.toEntity() = ExaminationEntity(id, institutionId, departmentId, courseId, courseName, batchId, batchName, subjectId, subjectName, academicYear, name, examType, examDate, maxMarks, passMarks, allowNegative, status, enteredCount, totalStudents, createdByUid, createdByName, authorizedTeacherUids.encodeUids(), createdAtMs, updatedAtMs)
fun Mark.toEntity() = MarkEntity(id, institutionId, departmentId, courseId, batchId, subjectId, subjectName, academicYear, examId, examName, examDate, examType, examLocked, studentId, studentCode, studentName, marksObtained, maxMarks, passMarks, allowNegative, percentage, status, absent, incomplete, remarks, enteredByUid, enteredByName, authorizedTeacherUids.encodeUids(), createdAtMs, updatedAtMs)
fun MarkAuditLog.toEntity() = MarkAuditLogEntity(id, institutionId, departmentId, examId, examName, subjectId, subjectName, studentId, studentCode, studentName, previousMark, updatedMark, previousStatus, updatedStatus, changedByUid, changedByName, createdAtMs)
