package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.analytics.AnalyticsEngine
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AcademicYear
import com.example.data.model.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.DEFAULT_INSTITUTION_ID
import com.example.data.model.Department
import com.example.data.model.ExamStatus
import com.example.data.model.ExamType
import com.example.data.model.Examination
import com.example.data.model.Institution
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.MarkStatus
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ClassTrackRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ).also { firestore ->
            try {
                firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(100L * 1024L * 1024L)
                            .build()
                    )
                    .build()
            } catch (_: Exception) {
                // Already initialized with settings
            }
        }
    )

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun isBootstrappedAdmin(): Boolean {
        val u = auth.currentUser ?: return false
        return u.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && u.isEmailVerified
    }

    private fun <T> Flow<T>.logAndRethrow(uid: String, op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    private fun est() = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    // ---------------- User Profile ----------------

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(UserProfile::class.java, est()) else null }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    suspend fun createOrBootstrapProfile(
        uid: String,
        name: String,
        email: String,
        phone: String,
        departmentId: String = "",
        departmentName: String = "",
        language: String = "en",
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            requireUid()
            val admin = isBootstrappedAdmin()
            val cleanName = name.trim().ifBlank { email.substringBefore("@") }.take(120)
            val payload = mapOf(
                "uid" to uid,
                "name" to cleanName,
                "email" to email.trim().take(160),
                "phone" to phone.trim().take(24),
                "role" to if (admin) UserRole.ADMIN.name else UserRole.TEACHER.name,
                "status" to if (admin) UserStatus.APPROVED.name else UserStatus.PENDING.name,
                "institutionId" to DEFAULT_INSTITUTION_ID,
                "departmentId" to departmentId.take(128),
                "departmentName" to departmentName.take(120),
                "language" to if (language == "ml") "ml" else "en",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid).set(payload).await()
            if (admin) {
                ensureDefaultInstitution(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun ensureDefaultInstitution(ownerUid: String) {
        val ref = db.collection("institutions").document(DEFAULT_INSTITUTION_ID)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "name" to "Dr. Ambedkar College, Pattambi",
                    "code" to "DAC-PTB",
                    "location" to "Pattambi, Palakkad, Kerala, India",
                    "ownerUid" to ownerUid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
    }

    suspend fun updateMyLanguage(uid: String, language: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val current = requireUid()
            check(current == uid)
            val lang = if (language == "ml") "ml" else "en"
            db.collection("users").document(uid).update(
                mapOf("language" to lang, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMyContact(uid: String, name: String, phone: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val current = requireUid()
            check(current == uid)
            db.collection("users").document(uid).update(
                mapOf(
                    "name" to name.trim().take(120),
                    "phone" to phone.trim().take(24),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserRoleStatus(
        targetUid: String,
        role: UserRole,
        status: UserStatus,
        departmentId: String,
        departmentName: String,
    ): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUid()
            db.collection("users").document(targetUid).update(
                mapOf(
                    "role" to role.name,
                    "status" to status.name,
                    "departmentId" to departmentId.take(128),
                    "departmentName" to departmentName.take(120),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeUsers(profile: UserProfile): Flow<List<UserProfile>> = flow {
        val uid = requireUid()
        val base = db.collection("users")
        val query = when (profile.parsedRole) {
            UserRole.ADMIN -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            else -> { emit(listOf(profile)); return@flow }
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(UserProfile::class.java, est()).sortedBy { it.name } }
                .logAndRethrow(uid, OperationType.LIST, "users")
        )
    }

    // ---------------- Institutions, Departments, Years ----------------

    fun observeInstitution(institutionId: String): Flow<Institution?> = flow {
        val uid = requireUid()
        val path = "institutions/$institutionId"
        emitAll(
            db.collection("institutions").document(institutionId).snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(Institution::class.java, est()) else null }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    fun observeDepartments(institutionId: String): Flow<List<Department>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("departments").whereEqualTo("institutionId", institutionId).snapshots()
                .map { snap -> snap.toObjects(Department::class.java, est()).sortedBy { it.name } }
                .logAndRethrow(uid, OperationType.LIST, "departments")
        )
    }

    suspend fun saveDepartment(
        id: String?,
        institutionId: String,
        name: String,
        code: String,
        hodUid: String = "",
        hodName: String = "",
        active: Boolean = true,
    ): Result<String> {
        val docRef = if (id.isNullOrBlank()) db.collection("departments").document() else db.collection("departments").document(id)
        return try {
            requireUid()
            if (id.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "institutionId" to institutionId,
                        "name" to name.trim().take(120),
                        "code" to code.trim().uppercase().take(24),
                        "hodUid" to hodUid.take(128),
                        "hodName" to hodName.take(120),
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to name.trim().take(120),
                        "code" to code.trim().uppercase().take(24),
                        "hodUid" to hodUid.take(128),
                        "hodName" to hodName.take(120),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeAcademicYears(institutionId: String): Flow<List<AcademicYear>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("academic_years").whereEqualTo("institutionId", institutionId).snapshots()
                .map { snap -> snap.toObjects(AcademicYear::class.java, est()).sortedByDescending { it.label } }
                .logAndRethrow(uid, OperationType.LIST, "academic_years")
        )
    }

    suspend fun addAcademicYear(institutionId: String, label: String): Result<String> {
        val docRef = db.collection("academic_years").document()
        return try {
            requireUid()
            docRef.set(
                mapOf(
                    "institutionId" to institutionId,
                    "label" to label.trim().take(32),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // ---------------- Courses, Batches, Subjects ----------------

    fun observeCourses(profile: UserProfile): Flow<List<Course>> = flow {
        val uid = requireUid()
        val base = db.collection("courses").whereEqualTo("institutionId", profile.institutionId)
        val q = if (profile.parsedRole == UserRole.HOD && profile.departmentId.isNotBlank()) {
            base.whereEqualTo("departmentId", profile.departmentId)
        } else base
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(Course::class.java, est()).sortedBy { it.name } }
                .logAndRethrow(uid, OperationType.LIST, "courses")
        )
    }

    suspend fun addCourse(
        institutionId: String,
        department: Department,
        name: String,
        code: String,
        durationYears: Long,
    ): Result<String> {
        val docRef = db.collection("courses").document()
        return try {
            requireUid()
            docRef.set(
                mapOf(
                    "institutionId" to institutionId,
                    "departmentId" to department.id,
                    "departmentName" to department.name.take(120),
                    "name" to name.trim().take(140),
                    "code" to code.trim().uppercase().take(24),
                    "durationYears" to durationYears.coerceIn(1L, 6L),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeBatches(profile: UserProfile): Flow<List<Batch>> = flow {
        val uid = requireUid()
        val base = db.collection("batches").whereEqualTo("institutionId", profile.institutionId)
        val q = if (profile.parsedRole == UserRole.HOD && profile.departmentId.isNotBlank()) {
            base.whereEqualTo("departmentId", profile.departmentId)
        } else base
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(Batch::class.java, est()).sortedBy { it.name } }
                .logAndRethrow(uid, OperationType.LIST, "batches")
        )
    }

    suspend fun addBatch(
        institutionId: String,
        course: Course,
        academicYear: String,
        name: String,
        semester: String,
    ): Result<String> {
        val docRef = db.collection("batches").document()
        return try {
            requireUid()
            docRef.set(
                mapOf(
                    "institutionId" to institutionId,
                    "departmentId" to course.departmentId,
                    "courseId" to course.id,
                    "courseName" to course.name.take(140),
                    "academicYear" to academicYear.trim().take(32),
                    "name" to name.trim().take(100),
                    "semester" to semester.trim().take(32),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeSubjects(profile: UserProfile): Flow<List<Subject>> = flow {
        val uid = requireUid()
        val base = db.collection("subjects").whereEqualTo("institutionId", profile.institutionId)
        val q = when (profile.parsedRole) {
            UserRole.ADMIN, UserRole.VIEWER -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            UserRole.TEACHER -> base.whereArrayContains("assignedTeacherUids", uid)
        }
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(Subject::class.java, est()).sortedBy { it.name } }
                .logAndRethrow(uid, OperationType.LIST, "subjects")
        )
    }

    suspend fun addSubject(
        institutionId: String,
        course: Course,
        name: String,
        code: String,
        semester: String,
        assignedTeacherUids: List<String> = emptyList(),
    ): Result<String> {
        val docRef = db.collection("subjects").document()
        return try {
            requireUid()
            docRef.set(
                mapOf(
                    "institutionId" to institutionId,
                    "departmentId" to course.departmentId,
                    "courseId" to course.id,
                    "courseName" to course.name.take(140),
                    "name" to name.trim().take(140),
                    "code" to code.trim().uppercase().take(24),
                    "semester" to semester.trim().take(32),
                    "assignedTeacherUids" to assignedTeacherUids.distinct().take(50),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // ---------------- Teacher Assignments ----------------

    fun observeTeacherAssignments(profile: UserProfile): Flow<List<TeacherAssignment>> = flow {
        val uid = requireUid()
        val base = db.collection("teacher_assignments").whereEqualTo("institutionId", profile.institutionId)
        val q = when (profile.parsedRole) {
            UserRole.ADMIN -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            UserRole.TEACHER -> base.whereEqualTo("teacherUid", uid)
            UserRole.VIEWER -> { emit(emptyList()); return@flow }
        }
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(TeacherAssignment::class.java, est()).sortedBy { it.subjectName } }
                .logAndRethrow(uid, OperationType.LIST, "teacher_assignments")
        )
    }

    suspend fun assignTeacherToSubjectAndBatch(
        institutionId: String,
        teacher: UserProfile,
        course: Course,
        batch: Batch,
        subject: Subject,
        batchStudents: List<Student>,
    ): Result<String> {
        val ref = db.collection("teacher_assignments").document()
        return try {
            requireUid()
            db.runBatch { wb ->
                wb.set(
                    ref,
                    mapOf(
                        "institutionId" to institutionId,
                        "departmentId" to course.departmentId,
                        "teacherUid" to teacher.uid,
                        "teacherName" to teacher.name.take(120),
                        "courseId" to course.id,
                        "courseName" to course.name.take(140),
                        "batchId" to batch.id,
                        "batchName" to batch.name.take(100),
                        "subjectId" to subject.id,
                        "subjectName" to subject.name.take(140),
                        "academicYear" to batch.academicYear.take(32),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                wb.update(
                    db.collection("subjects").document(subject.id),
                    mapOf(
                        "assignedTeacherUids" to FieldValue.arrayUnion(teacher.uid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batchStudents.filter { it.batchId == batch.id }.forEach { st ->
                    wb.update(
                        db.collection("students").document(st.id),
                        mapOf(
                            "assignedTeacherUids" to FieldValue.arrayUnion(teacher.uid),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    // ---------------- Students ----------------

    fun observeStudents(profile: UserProfile): Flow<List<Student>> = flow {
        val uid = requireUid()
        val base = db.collection("students").whereEqualTo("institutionId", profile.institutionId)
        val q = when (profile.parsedRole) {
            UserRole.ADMIN, UserRole.VIEWER -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            UserRole.TEACHER -> base.whereArrayContains("assignedTeacherUids", uid)
        }
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(Student::class.java, est()).sortedBy { it.studentCode } }
                .logAndRethrow(uid, OperationType.LIST, "students")
        )
    }

    suspend fun saveStudent(
        existingId: String?,
        institutionId: String,
        department: Department,
        course: Course,
        batch: Batch,
        studentCode: String,
        name: String,
        rollNumber: String,
        assignedTeacherUids: List<String>,
        active: Boolean = true,
    ): Result<String> {
        val docRef = if (existingId.isNullOrBlank()) db.collection("students").document()
        else db.collection("students").document(existingId)
        return try {
            requireUid()
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "institutionId" to institutionId,
                        "departmentId" to department.id,
                        "departmentName" to department.name.take(120),
                        "courseId" to course.id,
                        "courseName" to course.name.take(140),
                        "batchId" to batch.id,
                        "batchName" to batch.name.take(100),
                        "academicYear" to batch.academicYear.take(32),
                        "studentCode" to studentCode.trim().uppercase().take(40),
                        "name" to name.trim().take(120),
                        "rollNumber" to rollNumber.trim().take(20),
                        "assignedTeacherUids" to assignedTeacherUids.distinct().take(50),
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "departmentId" to department.id,
                        "departmentName" to department.name.take(120),
                        "courseId" to course.id,
                        "courseName" to course.name.take(140),
                        "batchId" to batch.id,
                        "batchName" to batch.name.take(100),
                        "academicYear" to batch.academicYear.take(32),
                        "studentCode" to studentCode.trim().uppercase().take(40),
                        "name" to name.trim().take(120),
                        "rollNumber" to rollNumber.trim().take(20),
                        "assignedTeacherUids" to assignedTeacherUids.distinct().take(50),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    // ---------------- Examinations ----------------

    fun observeExaminations(profile: UserProfile): Flow<List<Examination>> = flow {
        val uid = requireUid()
        val base = db.collection("examinations").whereEqualTo("institutionId", profile.institutionId)
        val q = when (profile.parsedRole) {
            UserRole.ADMIN, UserRole.VIEWER -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            UserRole.TEACHER -> base.whereArrayContains("authorizedTeacherUids", uid)
        }
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(Examination::class.java, est()).sortedByDescending { it.examDate } }
                .logAndRethrow(uid, OperationType.LIST, "examinations")
        )
    }

    suspend fun createExamination(
        profile: UserProfile,
        course: Course,
        batch: Batch,
        subject: Subject,
        name: String,
        examType: ExamType,
        examDate: String,
        maxMarks: Double,
        passMarks: Double,
        allowNegative: Boolean,
        totalStudents: Long,
    ): Result<String> {
        val docRef = db.collection("examinations").document()
        return try {
            val uid = requireUid()
            require(maxMarks > 0 && maxMarks <= 1000) { "Max marks must be between 1 and 1000" }
            require(passMarks >= 0 && passMarks <= maxMarks) { "Pass marks must be between 0 and max marks" }
            val authUids = (subject.assignedTeacherUids + uid).distinct().take(50)
            docRef.set(
                mapOf(
                    "institutionId" to profile.institutionId,
                    "departmentId" to course.departmentId,
                    "courseId" to course.id,
                    "courseName" to course.name.take(140),
                    "batchId" to batch.id,
                    "batchName" to batch.name.take(100),
                    "subjectId" to subject.id,
                    "subjectName" to subject.name.take(140),
                    "academicYear" to batch.academicYear.take(32),
                    "name" to name.trim().take(140),
                    "examType" to examType.name,
                    "examDate" to examDate.trim().take(20),
                    "maxMarks" to maxMarks,
                    "passMarks" to passMarks,
                    "allowNegative" to allowNegative,
                    "status" to ExamStatus.DRAFT.name,
                    "enteredCount" to 0L,
                    "totalStudents" to totalStudents.coerceAtLeast(0L),
                    "createdByUid" to uid,
                    "createdByName" to profile.name.take(120),
                    "authorizedTeacherUids" to authUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateExamStatus(examId: String, status: ExamStatus, totalStudents: Long? = null): Result<Unit> {
        val docRef = db.collection("examinations").document(examId)
        return try {
            requireUid()
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (totalStudents != null) updates["totalStudents"] = totalStudents
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // ---------------- Marks & Immutable Audit Logs ----------------

    fun observeMarks(profile: UserProfile): Flow<List<Mark>> = flow {
        val uid = requireUid()
        val base = db.collection("marks").whereEqualTo("institutionId", profile.institutionId)
        val q = when (profile.parsedRole) {
            UserRole.ADMIN, UserRole.VIEWER -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            UserRole.TEACHER -> base.whereArrayContains("authorizedTeacherUids", uid)
        }
        emitAll(
            q.snapshots()
                .map { snap -> snap.toObjects(Mark::class.java, est()).sortedByDescending { it.examDate } }
                .logAndRethrow(uid, OperationType.LIST, "marks")
        )
    }

    fun observeAuditLogs(profile: UserProfile): Flow<List<MarkAuditLog>> = flow {
        val uid = requireUid()
        val base = db.collection("mark_audit_logs").whereEqualTo("institutionId", profile.institutionId)
        val q = when (profile.parsedRole) {
            UserRole.ADMIN -> base
            UserRole.HOD -> if (profile.departmentId.isNotBlank()) base.whereEqualTo("departmentId", profile.departmentId) else {
                emit(emptyList()); return@flow
            }
            UserRole.TEACHER -> base.whereEqualTo("changedByUid", uid)
            UserRole.VIEWER -> { emit(emptyList()); return@flow }
        }
        emitAll(
            q.snapshots()
                .map { snap ->
                    snap.toObjects(MarkAuditLog::class.java, est())
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(uid, OperationType.LIST, "mark_audit_logs")
        )
    }

    suspend fun saveMarkWithAudit(
        profile: UserProfile,
        exam: Examination,
        student: Student,
        existingMark: Mark?,
        rawMarksObtained: Double,
        absent: Boolean,
        incomplete: Boolean,
        remarks: String,
        newEnteredCount: Long,
        totalStudents: Long,
    ): Result<Unit> {
        val markDocId = "${exam.id}_${student.id}"
        val markRef = db.collection("marks").document(markDocId)
        val auditRef = db.collection("mark_audit_logs").document("log_${UUID.randomUUID().toString().replace("-", "").take(20)}")
        val examRef = db.collection("examinations").document(exam.id)

        return try {
            val uid = requireUid()
            val safeMarks = if (absent || incomplete) 0.0 else rawMarksObtained
            if (!absent && !incomplete) {
                require(safeMarks <= exam.maxMarks) { "Marks cannot exceed ${exam.maxMarks}" }
                if (!exam.allowNegative) require(safeMarks >= 0.0) { "Negative marks are not allowed" }
            }
            val pct = if (absent || incomplete) 0.0 else AnalyticsEngine.computeNormalizedPercentage(safeMarks, exam.maxMarks)
            val status = when {
                absent -> MarkStatus.ABSENT
                incomplete -> MarkStatus.INCOMPLETE
                safeMarks >= exam.passMarks -> MarkStatus.PASS
                else -> MarkStatus.FAIL
            }
            val prevMarkStr = existingMark?.let {
                if (it.absent) "ABSENT" else if (it.incomplete) "INCOMPLETE" else AnalyticsEngine.formatMark(it.marksObtained)
            } ?: "NONE"
            val updatedMarkStr = when {
                absent -> "ABSENT"
                incomplete -> "INCOMPLETE"
                else -> AnalyticsEngine.formatMark(safeMarks)
            }
            val prevStatusStr = existingMark?.status ?: "NONE"
            val authUids = (exam.authorizedTeacherUids + uid).distinct().take(50)

            db.runBatch { wb ->
                if (existingMark == null) {
                    wb.set(
                        markRef,
                        mapOf(
                            "institutionId" to exam.institutionId,
                            "departmentId" to exam.departmentId,
                            "courseId" to exam.courseId,
                            "batchId" to exam.batchId,
                            "subjectId" to exam.subjectId,
                            "subjectName" to exam.subjectName.take(140),
                            "academicYear" to exam.academicYear.take(32),
                            "examId" to exam.id,
                            "examName" to exam.name.take(140),
                            "examDate" to exam.examDate.take(20),
                            "examType" to exam.examType,
                            "examLocked" to (exam.parsedStatus == ExamStatus.LOCKED),
                            "studentId" to student.id,
                            "studentCode" to student.studentCode.take(40),
                            "studentName" to student.name.take(120),
                            "marksObtained" to safeMarks,
                            "maxMarks" to exam.maxMarks,
                            "passMarks" to exam.passMarks,
                            "allowNegative" to exam.allowNegative,
                            "percentage" to pct,
                            "status" to status.name,
                            "absent" to absent,
                            "incomplete" to incomplete,
                            "remarks" to remarks.trim().take(240),
                            "enteredByUid" to uid,
                            "enteredByName" to profile.name.take(120),
                            "authorizedTeacherUids" to authUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    wb.update(
                        markRef,
                        mapOf(
                            "marksObtained" to safeMarks,
                            "maxMarks" to exam.maxMarks,
                            "passMarks" to exam.passMarks,
                            "percentage" to pct,
                            "status" to status.name,
                            "absent" to absent,
                            "incomplete" to incomplete,
                            "remarks" to remarks.trim().take(240),
                            "enteredByUid" to uid,
                            "enteredByName" to profile.name.take(120),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                // Append immutable audit trail
                wb.set(
                    auditRef,
                    mapOf(
                        "institutionId" to exam.institutionId,
                        "departmentId" to exam.departmentId,
                        "examId" to exam.id,
                        "examName" to exam.name.take(140),
                        "subjectId" to exam.subjectId,
                        "subjectName" to exam.subjectName.take(140),
                        "studentId" to student.id,
                        "studentCode" to student.studentCode.take(40),
                        "studentName" to student.name.take(120),
                        "previousMark" to prevMarkStr,
                        "updatedMark" to updatedMarkStr,
                        "previousStatus" to prevStatusStr,
                        "updatedStatus" to status.name,
                        "changedByUid" to uid,
                        "changedByName" to profile.name.take(120),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )

                // Update exam completion count
                val nextStatus = if (exam.parsedStatus == ExamStatus.DRAFT) ExamStatus.IN_PROGRESS.name else exam.status
                wb.update(
                    examRef,
                    mapOf(
                        "enteredCount" to newEnteredCount.coerceAtLeast(0L),
                        "totalStudents" to totalStudents.coerceAtLeast(0L),
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, markRef.path)
            Result.failure(e)
        }
    }
}
