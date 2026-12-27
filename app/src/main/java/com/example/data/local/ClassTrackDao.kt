package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassTrackDao {
    // Config & Session
    @Query("SELECT * FROM app_config WHERE id = 1")
    fun observeConfig(): Flow<AppConfigEntity?>

    @Query("SELECT * FROM app_config WHERE id = 1")
    suspend fun getConfig(): AppConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConfig(config: AppConfigEntity)

    // Offline Sync Queue
    @Query("SELECT * FROM pending_sync_ops ORDER BY opId ASC")
    fun observePendingOps(): Flow<List<PendingSyncOpEntity>>

    @Query("SELECT * FROM pending_sync_ops ORDER BY opId ASC")
    suspend fun getPendingOps(): List<PendingSyncOpEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE opId IN (:ids)")
    suspend fun deletePendingOps(ids: List<Long>)

    @Query("DELETE FROM pending_sync_ops")
    suspend fun clearPendingOps()

    // Institutions
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstitutions(items: List<InstitutionEntity>)

    // Users
    @Query("SELECT * FROM users ORDER BY name ASC")
    fun observeUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE uid = :uid")
    fun observeUser(uid: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE uid = :uid")
    suspend fun getUserByUid(uid: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users")
    suspend fun getUserCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsers(items: List<UserEntity>)

    // Departments
    @Query("SELECT * FROM departments ORDER BY name ASC")
    fun observeDepartments(): Flow<List<DepartmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDepartment(item: DepartmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDepartments(items: List<DepartmentEntity>)

    @Query("DELETE FROM departments")
    suspend fun clearDepartments()

    // Academic Years
    @Query("SELECT * FROM academic_years ORDER BY label DESC")
    fun observeAcademicYears(): Flow<List<AcademicYearEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAcademicYear(item: AcademicYearEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAcademicYears(items: List<AcademicYearEntity>)

    // Courses
    @Query("SELECT * FROM courses ORDER BY name ASC")
    fun observeCourses(): Flow<List<CourseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourse(item: CourseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourses(items: List<CourseEntity>)

    // Batches
    @Query("SELECT * FROM batches ORDER BY name ASC")
    fun observeBatches(): Flow<List<BatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatch(item: BatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatches(items: List<BatchEntity>)

    // Subjects
    @Query("SELECT * FROM subjects ORDER BY name ASC")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE id = :id")
    suspend fun getSubject(id: String): SubjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubject(item: SubjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjects(items: List<SubjectEntity>)

    // Teacher Assignments
    @Query("SELECT * FROM teacher_assignments ORDER BY subjectName ASC")
    fun observeAssignments(): Flow<List<TeacherAssignmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAssignment(item: TeacherAssignmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAssignments(items: List<TeacherAssignmentEntity>)

    // Students
    @Query("SELECT * FROM students ORDER BY studentCode ASC")
    fun observeStudents(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE batchId = :batchId")
    suspend fun getStudentsByBatch(batchId: String): List<StudentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudent(item: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudents(items: List<StudentEntity>)

    // Examinations
    @Query("SELECT * FROM examinations ORDER BY examDate DESC")
    fun observeExaminations(): Flow<List<ExaminationEntity>>

    @Query("SELECT * FROM examinations WHERE id = :id")
    suspend fun getExamination(id: String): ExaminationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExamination(item: ExaminationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExaminations(items: List<ExaminationEntity>)

    // Marks
    @Query("SELECT * FROM marks ORDER BY examDate DESC")
    fun observeMarks(): Flow<List<MarkEntity>>

    @Query("SELECT * FROM marks WHERE id = :id")
    suspend fun getMark(id: String): MarkEntity?

    @Query("SELECT * FROM marks WHERE examId = :examId")
    suspend fun getMarksForExam(examId: String): List<MarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMark(item: MarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarks(items: List<MarkEntity>)

    // Audit Logs (append-only!)
    @Query("SELECT * FROM mark_audit_logs ORDER BY createdAtMs DESC")
    fun observeAuditLogs(): Flow<List<MarkAuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditLog(item: MarkAuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditLogs(items: List<MarkAuditLogEntity>)
}
