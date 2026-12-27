package com.example.data.repository

import android.content.Context
import com.example.data.analytics.AnalyticsEngine
import com.example.data.local.AppConfigEntity
import com.example.data.local.ClassTrackDao
import com.example.data.local.ClassTrackDatabase
import com.example.data.local.InstitutionEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.toEntity
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.DEFAULT_INSTITUTION_ID
import com.example.data.model.Department
import com.example.data.model.ExamStatus
import com.example.data.model.ExamType
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.MarkStatus
import com.example.data.model.ServerConfig
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.data.network.LocalLanApiClient
import com.example.data.network.LocalLanApiClient.Companion.markSavePayload
import com.example.data.network.LocalLanApiClient.Companion.toAdminUpdateJson
import com.example.data.network.LocalLanApiClient.Companion.toJson
import com.example.data.network.LocalLanApiClient.Companion.toSelfUpdateJson
import com.example.data.network.ServerHealth
import com.example.data.security.PasswordHasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

enum class SaveOutcome { SAVED_LOCAL, SAVED_AND_SYNCED, OFFLINE_PENDING }

data class SyncReport(
    val pushedCount: Int,
    val pulled: Boolean,
    val rejectedErrors: List<String> = emptyList(),
    val approved: Boolean = true,
)

/**
 * Local-first repository backed by on-device Room SQLite + optional self-hosted
 * College Local VPN / LAN Node.js server via OkHttp REST sync.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ClassTrackRepository(
    val dao: ClassTrackDao,
    private val api: LocalLanApiClient = LocalLanApiClient(),
) {
    constructor(context: Context) : this(ClassTrackDatabase.getInstance(context).dao())

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(14)}"

    private suspend fun currentConfig(): AppConfigEntity = dao.getConfig() ?: AppConfigEntity()

    private suspend fun saveConfig(config: AppConfigEntity) {
        dao.saveConfig(config.copy(id = 1))
    }

    // ---------------- Config & Session Observations ----------------

    fun observeConfig(): Flow<ServerConfig> =
        dao.observeConfig().map { (it ?: AppConfigEntity()).toModel() }

    fun observePendingCount(): Flow<Int> =
        dao.observePendingOps().map { it.size }

    fun observeHasAnyUsers(): Flow<Boolean> =
        dao.observeUsers().map { it.isNotEmpty() }

    fun observeActiveProfile(): Flow<UserProfile?> =
        observeConfig().flatMapLatest { cfg ->
            if (cfg.activeSessionUid.isBlank()) flowOf(null)
            else dao.observeUser(cfg.activeSessionUid).map { it?.toModel() }
        }

    // ---------------- Server Config & Connectivity ----------------

    suspend fun saveServerUrl(rawUrl: String): Result<String> = try {
        val clean = rawUrl.trim().trimEnd('/')
        if (clean.isNotBlank() && !clean.startsWith("http://") && !clean.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Server URL must start with http:// or https://"))
        }
        val cfg = currentConfig()
        saveConfig(cfg.copy(serverUrl = clean, authToken = if (clean != cfg.serverUrl) "" else cfg.authToken))
        Result.success(clean)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun testServer(serverUrl: String): Result<ServerHealth> =
        api.checkHealth(serverUrl)

    suspend fun updateDeviceLanguage(language: String) {
        val lang = if (language == "ml") "ml" else "en"
        val cfg = currentConfig()
        saveConfig(cfg.copy(language = lang))
    }

    // ---------------- Local & VPN Authentication ----------------

    suspend fun setupFirstAdmin(
        name: String,
        email: String,
        phone: String,
        password: String,
    ): Result<UserProfile> = try {
        val cleanName = name.trim().take(120)
        val cleanEmail = email.trim().lowercase().take(160)
        val cleanPhone = phone.trim().take(24)
        require(cleanName.length >= 2) { "Enter a valid full name." }
        require(cleanEmail.contains("@")) { "Enter a valid email address." }
        require(password.length >= 6) { "Password must be at least 6 characters." }

        val cfg = currentConfig()
        if (cfg.serverUrl.isNotBlank()) {
            val session = api.setupAdmin(cfg.serverUrl, cleanName, cleanEmail, cleanPhone, password, cfg.language)
                .getOrThrow()
            dao.upsertUser(session.user.toEntity())
            ensureDefaultInstitutionLocal(session.user.uid)
            saveConfig(cfg.copy(activeSessionUid = session.user.uid, authToken = session.token, lastSyncMs = System.currentTimeMillis()))
            pullSnapshotIntoRoom(cfg.serverUrl, session.token)
            Result.success(session.user)
        } else {
            if (dao.getUserCount() > 0) {
                return Result.failure(IllegalStateException("Admin account already exists on this device. Please sign in."))
            }
            val now = System.currentTimeMillis()
            val uid = newId("usr_admin")
            val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
            val admin = UserProfile(
                id = uid, uid = uid, name = cleanName, email = cleanEmail, phone = cleanPhone,
                role = UserRole.ADMIN.name, status = UserStatus.APPROVED.name,
                institutionId = DEFAULT_INSTITUTION_ID, language = cfg.language,
                passwordHash = hash, createdAtMs = now, updatedAtMs = now,
            )
            dao.upsertUser(admin.toEntity())
            ensureDefaultInstitutionLocal(uid)
            saveConfig(cfg.copy(activeSessionUid = uid, authToken = ""))
            Result.success(admin)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun registerTeacher(
        name: String,
        email: String,
        phone: String,
        password: String,
    ): Result<UserProfile> = try {
        val cleanName = name.trim().take(120)
        val cleanEmail = email.trim().lowercase().take(160)
        val cleanPhone = phone.trim().take(24)
        require(cleanName.length >= 2) { "Enter a valid full name." }
        require(cleanEmail.contains("@")) { "Enter a valid email address." }
        require(password.length >= 6) { "Password must be at least 6 characters." }

        val cfg = currentConfig()
        if (cfg.serverUrl.isNotBlank()) {
            val session = api.registerTeacher(cfg.serverUrl, cleanName, cleanEmail, cleanPhone, password, cfg.language)
                .getOrThrow()
            dao.upsertUser(session.user.toEntity())
            saveConfig(cfg.copy(activeSessionUid = session.user.uid, authToken = session.token))
            Result.success(session.user)
        } else {
            val existing = dao.getUserByEmail(cleanEmail)
            if (existing != null) {
                return Result.failure(IllegalStateException("An account with this email already exists."))
            }
            val now = System.currentTimeMillis()
            val uid = newId("usr")
            val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
            // Always TEACHER + PENDING — never self-escalate role
            val teacher = UserProfile(
                id = uid, uid = uid, name = cleanName, email = cleanEmail, phone = cleanPhone,
                role = UserRole.TEACHER.name, status = UserStatus.PENDING.name,
                institutionId = DEFAULT_INSTITUTION_ID, language = cfg.language,
                passwordHash = hash, createdAtMs = now, updatedAtMs = now,
            )
            dao.upsertUser(teacher.toEntity())
            saveConfig(cfg.copy(activeSessionUid = uid, authToken = ""))
            Result.success(teacher)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun login(email: String, password: String): Result<UserProfile> = try {
        val cleanEmail = email.trim().lowercase()
        require(cleanEmail.contains("@")) { "Enter a valid email address." }
        require(password.isNotEmpty()) { "Enter your password." }

        val cfg = currentConfig()
        if (cfg.serverUrl.isNotBlank()) {
            val remote = api.login(cfg.serverUrl, cleanEmail, password)
            if (remote.isSuccess) {
                val session = remote.getOrThrow()
                val existingLocal = dao.getUserByUid(session.user.uid)
                val cachedHash = withContext(Dispatchers.Default) {
                    existingLocal?.passwordHash?.takeIf { it.isNotBlank() } ?: PasswordHasher.hash(password)
                }
                val saved = session.user.copy(passwordHash = cachedHash)
                dao.upsertUser(saved.toEntity())
                saveConfig(cfg.copy(activeSessionUid = saved.uid, authToken = session.token, lastSyncMs = System.currentTimeMillis()))
                if (saved.approvedMember) {
                    pullSnapshotIntoRoom(cfg.serverUrl, session.token)
                }
                return Result.success(saved)
            }
            // If offline/unreachable on VPN, allow cached local login if matching PBKDF2 hash exists
            val err = remote.exceptionOrNull()
            if (err is com.example.data.network.LocalApiException && err.statusCode in 400..499) {
                return Result.failure(err)
            }
        }

        val local = dao.getUserByEmail(cleanEmail)
            ?: return Result.failure(IllegalArgumentException("No account found for $cleanEmail."))
        val valid = withContext(Dispatchers.Default) {
            PasswordHasher.verify(password, local.passwordHash)
        }
        if (!valid) {
            return Result.failure(IllegalArgumentException("Invalid email or password."))
        }
        saveConfig(cfg.copy(activeSessionUid = local.uid))
        Result.success(local.toModel())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun signOut() {
        val cfg = currentConfig()
        saveConfig(cfg.copy(activeSessionUid = "", authToken = ""))
    }

    private suspend fun ensureDefaultInstitutionLocal(ownerUid: String) {
        val now = System.currentTimeMillis()
        dao.upsertInstitutions(
            listOf(
                InstitutionEntity(
                    id = DEFAULT_INSTITUTION_ID,
                    name = "Dr. Ambedkar College, Pattambi",
                    code = "DAC-PTB",
                    location = "Pattambi, Palakkad, Kerala, India",
                    ownerUid = ownerUid,
                    active = true,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            )
        )
    }

    // ---------------- Sync Engine ----------------

    suspend fun syncNow(): Result<SyncReport> {
        val cfg = currentConfig()
        if (cfg.serverUrl.isBlank()) {
            return Result.failure(IllegalStateException("Running in On-Device Local Mode. Configure a Local VPN Server URL to sync."))
        }
        if (cfg.authToken.isBlank()) {
            return Result.failure(IllegalStateException("Sign in while connected to the Local VPN server to sync."))
        }

        var pushed = 0
        var rejectedErrors: List<String> = emptyList()
        val pending = dao.getPendingOps()
        if (pending.isNotEmpty()) {
            val pushRes = api.pushOperations(cfg.serverUrl, cfg.authToken, pending)
            if (pushRes.isFailure) {
                return Result.failure(pushRes.exceptionOrNull() ?: IllegalStateException("Sync push failed"))
            }
            val pr = pushRes.getOrThrow()
            pushed = pr.appliedCount
            rejectedErrors = pr.rejectedErrors
            // Clear ops processed by server so queue stays accurate
            dao.deletePendingOps(pending.map { it.opId })
        }

        val snapRes = pullSnapshotIntoRoom(cfg.serverUrl, cfg.authToken)
        return snapRes.map { approved ->
            saveConfig(cfg.copy(lastSyncMs = System.currentTimeMillis()))
            SyncReport(pushedCount = pushed, pulled = approved, rejectedErrors = rejectedErrors, approved = approved)
        }
    }

    private suspend fun pullSnapshotIntoRoom(serverUrl: String, token: String): Result<Boolean> =
        api.pullSnapshot(serverUrl, token).map { snap ->
            val existingLocal = dao.getUserByUid(snap.user.uid)
            dao.upsertUser(snap.user.copy(passwordHash = existingLocal?.passwordHash.orEmpty()).toEntity())
            val d = snap.data
            if (snap.approved && d != null) {
                if (d.institutions.isNotEmpty()) {
                    dao.upsertInstitutions(d.institutions.map {
                        InstitutionEntity(it.id, it.name, it.code, it.location, it.ownerUid, it.active, it.createdAtMs, it.updatedAtMs)
                    })
                }
                if (d.users.isNotEmpty()) {
                    val preserved = d.users.map { remote ->
                        val localHash = dao.getUserByUid(remote.uid)?.passwordHash.orEmpty()
                        remote.copy(passwordHash = localHash).toEntity()
                    }
                    dao.upsertUsers(preserved)
                }
                if (d.departments.isNotEmpty()) dao.upsertDepartments(d.departments.map { it.toEntity() })
                if (d.academicYears.isNotEmpty()) dao.upsertAcademicYears(d.academicYears.map { it.toEntity() })
                if (d.courses.isNotEmpty()) dao.upsertCourses(d.courses.map { it.toEntity() })
                if (d.batches.isNotEmpty()) dao.upsertBatches(d.batches.map { it.toEntity() })
                if (d.subjects.isNotEmpty()) dao.upsertSubjects(d.subjects.map { it.toEntity() })
                if (d.teacherAssignments.isNotEmpty()) dao.upsertAssignments(d.teacherAssignments.map { it.toEntity() })
                if (d.students.isNotEmpty()) dao.upsertStudents(d.students.map { it.toEntity() })
                if (d.examinations.isNotEmpty()) dao.upsertExaminations(d.examinations.map { it.toEntity() })
                if (d.marks.isNotEmpty()) dao.upsertMarks(d.marks.map { it.toEntity() })
                if (d.auditLogs.isNotEmpty()) dao.insertAuditLogs(d.auditLogs.map { it.toEntity() })
            }
            snap.approved
        }

    private suspend fun queueAndTryFlush(entity: String, action: String, payloadJson: String): SaveOutcome {
        val cfg = currentConfig()
        if (cfg.serverUrl.isBlank()) return SaveOutcome.SAVED_LOCAL
        val op = PendingSyncOpEntity(entity = entity, action = action, payloadJson = payloadJson, createdAtMs = System.currentTimeMillis())
        dao.enqueueOp(op)
        if (cfg.authToken.isBlank()) return SaveOutcome.OFFLINE_PENDING
        val pending = dao.getPendingOps()
        val push = api.pushOperations(cfg.serverUrl, cfg.authToken, pending)
        return if (push.isSuccess) {
            dao.deletePendingOps(pending.map { it.opId })
            saveConfig(cfg.copy(lastSyncMs = System.currentTimeMillis()))
            SaveOutcome.SAVED_AND_SYNCED
        } else {
            SaveOutcome.OFFLINE_PENDING
        }
    }

    suspend fun triggerServerBackup(): Result<String> {
        val cfg = currentConfig()
        if (cfg.serverUrl.isBlank() || cfg.authToken.isBlank()) {
            return Result.failure(IllegalStateException("Connect to the Local VPN Server as Admin to create a server backup."))
        }
        return api.triggerBackup(cfg.serverUrl, cfg.authToken)
    }

    suspend fun seedSampleData(adminUid: String, adminName: String): Result<SaveOutcome> {
        val cfg = currentConfig()
        val res = SampleDataSeeder.seedCollegeSampleData(
            dao = dao,
            adminUid = adminUid,
            adminName = adminName,
            enqueueForSync = cfg.serverUrl.isNotBlank(),
        )
        if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Seed failed"))
        if (cfg.serverUrl.isBlank()) return Result.success(SaveOutcome.SAVED_LOCAL)
        if (cfg.authToken.isBlank()) return Result.success(SaveOutcome.OFFLINE_PENDING)
        val pending = dao.getPendingOps()
        val push = api.pushOperations(cfg.serverUrl, cfg.authToken, pending)
        return if (push.isSuccess) {
            dao.deletePendingOps(pending.map { it.opId })
            saveConfig(cfg.copy(lastSyncMs = System.currentTimeMillis()))
            Result.success(SaveOutcome.SAVED_AND_SYNCED)
        } else {
            Result.success(SaveOutcome.OFFLINE_PENDING)
        }
    }

    // ---------------- RBAC-Filtered Reactive Queries ----------------

    fun observeUsers(profile: UserProfile): Flow<List<UserProfile>> =
        dao.observeUsers().map { list ->
            val models = list.map { it.toModel() }
            when (profile.parsedRole) {
                UserRole.ADMIN -> models
                UserRole.HOD -> if (profile.departmentId.isBlank()) emptyList() else models.filter { it.departmentId == profile.departmentId || it.uid == profile.uid }
                else -> listOf(profile)
            }
        }

    fun observeDepartments(institutionId: String): Flow<List<Department>> =
        dao.observeDepartments().map { list -> list.filter { it.institutionId == institutionId }.map { it.toModel() } }

    fun observeAcademicYears(institutionId: String): Flow<List<AcademicYear>> =
        dao.observeAcademicYears().map { list -> list.filter { it.institutionId == institutionId }.map { it.toModel() } }

    fun observeCourses(profile: UserProfile): Flow<List<Course>> =
        dao.observeCourses().map { list ->
            list.map { it.toModel() }.filter { c ->
                c.institutionId == profile.institutionId &&
                    (profile.parsedRole != UserRole.HOD || profile.departmentId.isBlank() || c.departmentId == profile.departmentId)
            }
        }

    fun observeBatches(profile: UserProfile): Flow<List<Batch>> =
        dao.observeBatches().map { list ->
            list.map { it.toModel() }.filter { b ->
                b.institutionId == profile.institutionId &&
                    (profile.parsedRole != UserRole.HOD || profile.departmentId.isBlank() || b.departmentId == profile.departmentId)
            }
        }

    fun observeSubjects(profile: UserProfile): Flow<List<Subject>> =
        dao.observeSubjects().map { list ->
            list.map { it.toModel() }.filter { s ->
                s.institutionId == profile.institutionId && when (profile.parsedRole) {
                    UserRole.ADMIN, UserRole.VIEWER -> true
                    UserRole.HOD -> profile.departmentId.isNotBlank() && s.departmentId == profile.departmentId
                    UserRole.TEACHER -> s.assignedTeacherUids.contains(profile.uid)
                }
            }
        }

    fun observeTeacherAssignments(profile: UserProfile): Flow<List<TeacherAssignment>> =
        dao.observeAssignments().map { list ->
            list.map { it.toModel() }.filter { a ->
                a.institutionId == profile.institutionId && when (profile.parsedRole) {
                    UserRole.ADMIN -> true
                    UserRole.HOD -> profile.departmentId.isNotBlank() && a.departmentId == profile.departmentId
                    UserRole.TEACHER -> a.teacherUid == profile.uid
                    UserRole.VIEWER -> false
                }
            }
        }

    fun observeStudents(profile: UserProfile): Flow<List<Student>> =
        dao.observeStudents().map { list ->
            list.map { it.toModel() }.filter { st ->
                st.institutionId == profile.institutionId && when (profile.parsedRole) {
                    UserRole.ADMIN, UserRole.VIEWER -> true
                    UserRole.HOD -> profile.departmentId.isNotBlank() && st.departmentId == profile.departmentId
                    UserRole.TEACHER -> st.assignedTeacherUids.contains(profile.uid)
                }
            }
        }

    fun observeExaminations(profile: UserProfile): Flow<List<Examination>> =
        dao.observeExaminations().map { list ->
            list.map { it.toModel() }.filter { ex ->
                ex.institutionId == profile.institutionId && when (profile.parsedRole) {
                    UserRole.ADMIN, UserRole.VIEWER -> true
                    UserRole.HOD -> profile.departmentId.isNotBlank() && ex.departmentId == profile.departmentId
                    UserRole.TEACHER -> ex.createdByUid == profile.uid || ex.authorizedTeacherUids.contains(profile.uid)
                }
            }
        }

    fun observeMarks(profile: UserProfile): Flow<List<Mark>> =
        dao.observeMarks().map { list ->
            list.map { it.toModel() }.filter { m ->
                m.institutionId == profile.institutionId && when (profile.parsedRole) {
                    UserRole.ADMIN, UserRole.VIEWER -> true
                    UserRole.HOD -> profile.departmentId.isNotBlank() && m.departmentId == profile.departmentId
                    UserRole.TEACHER -> m.enteredByUid == profile.uid || m.authorizedTeacherUids.contains(profile.uid)
                }
            }
        }

    fun observeAuditLogs(profile: UserProfile): Flow<List<MarkAuditLog>> =
        dao.observeAuditLogs().map { list ->
            list.map { it.toModel() }.filter { l ->
                l.institutionId == profile.institutionId && when (profile.parsedRole) {
                    UserRole.ADMIN -> true
                    UserRole.HOD -> profile.departmentId.isNotBlank() && l.departmentId == profile.departmentId
                    UserRole.TEACHER -> l.changedByUid == profile.uid
                    UserRole.VIEWER -> false
                }
            }
        }

    // ---------------- Local-First Mutations ----------------

    suspend fun updateMyLanguage(uid: String, language: String): Result<SaveOutcome> = try {
        val lang = if (language == "ml") "ml" else "en"
        saveConfig(currentConfig().copy(language = lang))
        val user = dao.getUserByUid(uid)?.toModel() ?: return Result.success(SaveOutcome.SAVED_LOCAL)
        val updated = user.copy(language = lang, updatedAtMs = System.currentTimeMillis())
        dao.upsertUser(updated.toEntity())
        Result.success(queueAndTryFlush("users", "UPDATE_SELF", updated.toSelfUpdateJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateMyContact(uid: String, name: String, phone: String): Result<SaveOutcome> = try {
        val user = dao.getUserByUid(uid)?.toModel() ?: return Result.failure(IllegalStateException("Account not found"))
        val updated = user.copy(name = name.trim().take(120), phone = phone.trim().take(24), updatedAtMs = System.currentTimeMillis())
        dao.upsertUser(updated.toEntity())
        Result.success(queueAndTryFlush("users", "UPDATE_SELF", updated.toSelfUpdateJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adminUpdateUserRoleStatus(
        targetUid: String,
        role: UserRole,
        status: UserStatus,
        departmentId: String,
        departmentName: String,
    ): Result<SaveOutcome> = try {
        val user = dao.getUserByUid(targetUid)?.toModel() ?: return Result.failure(IllegalStateException("User not found"))
        val updated = user.copy(
            role = role.name,
            status = status.name,
            departmentId = departmentId.take(128),
            departmentName = departmentName.take(120),
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertUser(updated.toEntity())
        Result.success(queueAndTryFlush("users", "ADMIN_UPDATE", updated.toAdminUpdateJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveDepartment(
        id: String?,
        institutionId: String,
        name: String,
        code: String,
        hodUid: String = "",
        hodName: String = "",
        active: Boolean = true,
    ): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val dept = Department(
            id = if (id.isNullOrBlank()) newId("dept") else id,
            institutionId = institutionId,
            name = name.trim().take(120),
            code = code.trim().uppercase().take(24),
            hodUid = hodUid.take(128),
            hodName = hodName.take(120),
            active = active,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertDepartment(dept.toEntity())
        Result.success(queueAndTryFlush("departments", "UPSERT", dept.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addAcademicYear(institutionId: String, label: String): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val year = AcademicYear(newId("ay"), institutionId, label.trim().take(32), true, now, now)
        dao.upsertAcademicYear(year.toEntity())
        Result.success(queueAndTryFlush("academic_years", "UPSERT", year.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addCourse(institutionId: String, department: Department, name: String, code: String, durationYears: Long): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val course = Course(
            id = newId("course"), institutionId = institutionId,
            departmentId = department.id, departmentName = department.name.take(120),
            name = name.trim().take(140), code = code.trim().uppercase().take(24),
            durationYears = durationYears.coerceIn(1L, 6L), active = true, createdAtMs = now, updatedAtMs = now,
        )
        dao.upsertCourse(course.toEntity())
        Result.success(queueAndTryFlush("courses", "UPSERT", course.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addBatch(institutionId: String, course: Course, academicYear: String, name: String, semester: String): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val batch = Batch(
            id = newId("batch"), institutionId = institutionId, departmentId = course.departmentId,
            courseId = course.id, courseName = course.name.take(140), academicYear = academicYear.trim().take(32),
            name = name.trim().take(100), semester = semester.trim().take(32), active = true, createdAtMs = now, updatedAtMs = now,
        )
        dao.upsertBatch(batch.toEntity())
        Result.success(queueAndTryFlush("batches", "UPSERT", batch.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addSubject(
        institutionId: String,
        course: Course,
        name: String,
        code: String,
        semester: String,
        assignedTeacherUids: List<String> = emptyList(),
    ): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val subj = Subject(
            id = newId("subj"), institutionId = institutionId, departmentId = course.departmentId,
            courseId = course.id, courseName = course.name.take(140), name = name.trim().take(140),
            code = code.trim().uppercase().take(24), semester = semester.trim().take(32),
            assignedTeacherUids = assignedTeacherUids.distinct().take(50), active = true, createdAtMs = now, updatedAtMs = now,
        )
        dao.upsertSubject(subj.toEntity())
        Result.success(queueAndTryFlush("subjects", "UPSERT", subj.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun assignTeacherToSubjectAndBatch(
        institutionId: String,
        teacher: UserProfile,
        course: Course,
        batch: Batch,
        subject: Subject,
        batchStudents: List<Student>,
    ): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val assign = TeacherAssignment(
            id = newId("ta"), institutionId = institutionId, departmentId = course.departmentId,
            teacherUid = teacher.uid, teacherName = teacher.name.take(120),
            courseId = course.id, courseName = course.name.take(140),
            batchId = batch.id, batchName = batch.name.take(100),
            subjectId = subject.id, subjectName = subject.name.take(140),
            academicYear = batch.academicYear.take(32), active = true, createdAtMs = now, updatedAtMs = now,
        )
        dao.upsertAssignment(assign.toEntity())
        val updatedSubj = subject.copy(
            assignedTeacherUids = (subject.assignedTeacherUids + teacher.uid).distinct().take(50),
            updatedAtMs = now,
        )
        dao.upsertSubject(updatedSubj.toEntity())
        var outcome = queueAndTryFlush("teacher_assignments", "UPSERT", assign.toJson().toString())
        queueAndTryFlush("subjects", "UPSERT", updatedSubj.toJson().toString())

        batchStudents.filter { it.batchId == batch.id }.forEach { st ->
            val updatedSt = st.copy(
                assignedTeacherUids = (st.assignedTeacherUids + teacher.uid).distinct().take(50),
                updatedAtMs = now,
            )
            dao.upsertStudent(updatedSt.toEntity())
            outcome = queueAndTryFlush("students", "UPSERT", updatedSt.toJson().toString())
        }
        Result.success(outcome)
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<SaveOutcome> = try {
        val now = System.currentTimeMillis()
        val st = Student(
            id = if (existingId.isNullOrBlank()) newId("st") else existingId,
            institutionId = institutionId, departmentId = department.id, departmentName = department.name.take(120),
            courseId = course.id, courseName = course.name.take(140),
            batchId = batch.id, batchName = batch.name.take(100), academicYear = batch.academicYear.take(32),
            studentCode = studentCode.trim().uppercase().take(40), name = name.trim().take(120),
            rollNumber = rollNumber.trim().take(20), assignedTeacherUids = assignedTeacherUids.distinct().take(50),
            active = active, createdAtMs = now, updatedAtMs = now,
        )
        dao.upsertStudent(st.toEntity())
        Result.success(queueAndTryFlush("students", "UPSERT", st.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<Pair<String, SaveOutcome>> = try {
        require(maxMarks > 0 && maxMarks <= 1000) { "Max marks must be between 1 and 1000" }
        require(passMarks >= 0 && passMarks <= maxMarks) { "Pass marks must be between 0 and max marks" }
        val now = System.currentTimeMillis()
        val examId = newId("ex")
        val exam = Examination(
            id = examId, institutionId = profile.institutionId, departmentId = course.departmentId,
            courseId = course.id, courseName = course.name.take(140),
            batchId = batch.id, batchName = batch.name.take(100),
            subjectId = subject.id, subjectName = subject.name.take(140),
            academicYear = batch.academicYear.take(32), name = name.trim().take(140),
            examType = examType.name, examDate = examDate.trim().take(20),
            maxMarks = maxMarks, passMarks = passMarks, allowNegative = allowNegative,
            status = ExamStatus.DRAFT.name, enteredCount = 0L, totalStudents = totalStudents.coerceAtLeast(0L),
            createdByUid = profile.uid, createdByName = profile.name.take(120),
            authorizedTeacherUids = (subject.assignedTeacherUids + profile.uid).distinct().take(50),
            createdAtMs = now, updatedAtMs = now,
        )
        dao.upsertExamination(exam.toEntity())
        val outcome = queueAndTryFlush("examinations", "UPSERT", exam.toJson().toString())
        Result.success(examId to outcome)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateExamStatus(examId: String, status: ExamStatus, totalStudents: Long? = null): Result<SaveOutcome> = try {
        val existing = dao.getExamination(examId)?.toModel() ?: return Result.failure(IllegalStateException("Exam not found"))
        val updated = existing.copy(
            status = status.name,
            totalStudents = totalStudents ?: existing.totalStudents,
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertExamination(updated.toEntity())
        Result.success(queueAndTryFlush("examinations", "UPSERT", updated.toJson().toString()))
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<SaveOutcome> = try {
        val isAdmin = profile.parsedRole == UserRole.ADMIN
        val isAuthorizedTeacher = profile.parsedRole == UserRole.TEACHER &&
            (exam.createdByUid == profile.uid || exam.authorizedTeacherUids.contains(profile.uid))
        if (!isAdmin && !isAuthorizedTeacher) {
            return Result.failure(SecurityException("Not authorized to enter marks for this examination."))
        }
        if (exam.parsedStatus == ExamStatus.LOCKED && !isAdmin) {
            return Result.failure(SecurityException("Examination is locked."))
        }
        val safeMarks = if (absent || incomplete) 0.0 else rawMarksObtained
        if (!absent && !incomplete) {
            require(safeMarks <= exam.maxMarks) { "Marks cannot exceed ${exam.maxMarks}" }
            if (!exam.allowNegative) require(safeMarks >= 0.0) { "Negative marks are not allowed" }
        }

        val now = System.currentTimeMillis()
        val markDocId = "${exam.id}_${student.id}"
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
        val authUids = (exam.authorizedTeacherUids + profile.uid).distinct().take(50)

        val mark = Mark(
            id = markDocId, institutionId = exam.institutionId, departmentId = exam.departmentId,
            courseId = exam.courseId, batchId = exam.batchId,
            subjectId = exam.subjectId, subjectName = exam.subjectName.take(140),
            academicYear = exam.academicYear.take(32), examId = exam.id, examName = exam.name.take(140),
            examDate = exam.examDate.take(20), examType = exam.examType,
            examLocked = exam.parsedStatus == ExamStatus.LOCKED,
            studentId = student.id, studentCode = student.studentCode.take(40), studentName = student.name.take(120),
            marksObtained = safeMarks, maxMarks = exam.maxMarks, passMarks = exam.passMarks,
            allowNegative = exam.allowNegative, percentage = pct, status = status.name,
            absent = absent, incomplete = incomplete, remarks = remarks.trim().take(240),
            enteredByUid = profile.uid, enteredByName = profile.name.take(120),
            authorizedTeacherUids = authUids,
            createdAtMs = existingMark?.createdAtMs ?: now, updatedAtMs = now,
        )
        dao.upsertMark(mark.toEntity())

        // Append immutable audit trail
        val audit = MarkAuditLog(
            id = newId("log"), institutionId = exam.institutionId, departmentId = exam.departmentId,
            examId = exam.id, examName = exam.name.take(140),
            subjectId = exam.subjectId, subjectName = exam.subjectName.take(140),
            studentId = student.id, studentCode = student.studentCode.take(40), studentName = student.name.take(120),
            previousMark = prevMarkStr, updatedMark = updatedMarkStr,
            previousStatus = existingMark?.status ?: "NONE", updatedStatus = status.name,
            changedByUid = profile.uid, changedByName = profile.name.take(120),
            createdAtMs = now,
        )
        dao.insertAuditLog(audit.toEntity())

        // Recompute exam completion count accurately from Room
        val enteredCount = dao.getMarksForExam(exam.id).size.toLong()
        val batchActive = dao.getStudentsByBatch(exam.batchId).count { it.active }.toLong()
        val updatedExam = exam.copy(
            enteredCount = enteredCount,
            totalStudents = maxOf(batchActive, enteredCount),
            status = if (exam.parsedStatus == ExamStatus.DRAFT) ExamStatus.IN_PROGRESS.name else exam.status,
            updatedAtMs = now,
        )
        dao.upsertExamination(updatedExam.toEntity())

        val payload = markSavePayload(exam.id, student.id, safeMarks, absent, incomplete, remarks.trim().take(240))
        Result.success(queueAndTryFlush("marks", "UPSERT", payload.toString()))
    } catch (e: Exception) {
        Result.failure(e)
    }
}
