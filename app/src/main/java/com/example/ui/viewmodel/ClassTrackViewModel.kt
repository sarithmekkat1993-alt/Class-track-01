package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.Department
import com.example.data.model.ExamStatus
import com.example.data.model.ExamType
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.ServerConfig
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.SyncState
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.data.repository.ClassTrackRepository
import com.example.data.repository.SaveOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ClassTrackViewModel(
    private val repository: ClassTrackRepository,
) : ViewModel() {

    private companion object {
        const val TAG = "ClassTrackVM"
        const val STOP_MS = 5000L
    }

    private val _syncState = MutableStateFlow(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _serverStatusMessage = MutableStateFlow<String?>(null)
    val serverStatusMessage: StateFlow<String?> = _serverStatusMessage.asStateFlow()

    private val _serverNeedsSetup = MutableStateFlow<Boolean?>(null)
    val serverNeedsSetup: StateFlow<Boolean?> = _serverNeedsSetup.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val config: StateFlow<ServerConfig> = repository.observeConfig()
        .catch { Log.w(TAG, "Config stream error", it); emit(ServerConfig()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ServerConfig())

    val pendingSyncCount: StateFlow<Int> = repository.observePendingCount()
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), 0)

    val hasAnyUsers: StateFlow<Boolean> = repository.observeHasAnyUsers()
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), false)

    val currentProfile: StateFlow<UserProfile?> = repository.observeActiveProfile()
        .catch { Log.w(TAG, "Profile stream error", it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val selectedLanguage: StateFlow<String> = config
        .map { if (it.language == "ml") "ml" else "en" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), "en")

    private val approvedProfile = currentProfile
        .map { it?.takeIf { p -> p.approvedMember } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val departments: StateFlow<List<Department>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeDepartments(p.institutionId) }
        .catch { Log.w(TAG, "departments error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val academicYears: StateFlow<List<AcademicYear>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeAcademicYears(p.institutionId) }
        .catch { Log.w(TAG, "academic_years error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val courses: StateFlow<List<Course>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeCourses(p) }
        .catch { Log.w(TAG, "courses error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val batches: StateFlow<List<Batch>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeBatches(p) }
        .catch { Log.w(TAG, "batches error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val subjects: StateFlow<List<Subject>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeSubjects(p) }
        .catch { Log.w(TAG, "subjects error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val users: StateFlow<List<UserProfile>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeUsers(p) }
        .catch { Log.w(TAG, "users error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val teacherAssignments: StateFlow<List<TeacherAssignment>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeTeacherAssignments(p) }
        .catch { Log.w(TAG, "assignments error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val students: StateFlow<List<Student>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeStudents(p) }
        .catch { Log.w(TAG, "students error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val examinations: StateFlow<List<Examination>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeExaminations(p) }
        .catch { Log.w(TAG, "exams error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val marks: StateFlow<List<Mark>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeMarks(p) }
        .catch { Log.w(TAG, "marks error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val auditLogs: StateFlow<List<MarkAuditLog>> = approvedProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeAuditLogs(p) }
        .catch { Log.w(TAG, "audit_logs error", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    // ---------------- UI Messages & Language ----------------

    fun clearBanner() { _bannerMessage.value = null }
    fun clearAuthError() { _authError.value = null }
    fun showMessage(msg: String) { _bannerMessage.value = msg }

    fun toggleLanguage(newLang: String) {
        val profile = currentProfile.value
        viewModelScope.launch {
            if (profile == null) {
                repository.updateDeviceLanguage(newLang)
            } else {
                repository.updateMyLanguage(profile.uid, newLang)
            }
        }
    }

    // ---------------- Server Config & Sync ----------------

    fun saveServerUrl(url: String) {
        viewModelScope.launch {
            val res = repository.saveServerUrl(url)
            res.fold(
                onSuccess = { saved ->
                    _serverNeedsSetup.value = null
                    _serverStatusMessage.value = if (saved.isBlank()) {
                        "Switched to On-Device Local Mode"
                    } else {
                        "Saved VPN Server: $saved"
                    }
                    _bannerMessage.value = _serverStatusMessage.value
                },
                onFailure = {
                    _serverStatusMessage.value = it.localizedMessage ?: "Invalid URL"
                    _bannerMessage.value = _serverStatusMessage.value
                }
            )
        }
    }

    fun testServerConnection(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) {
            saveServerUrl("")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _serverStatusMessage.value = "Checking $clean..."
            val res = repository.testServer(clean)
            _isBusy.value = false
            res.fold(
                onSuccess = { health ->
                    repository.saveServerUrl(clean)
                    _serverNeedsSetup.value = health.needsSetup
                    _serverStatusMessage.value = if (health.needsSetup) {
                        "Connected (${health.institution}) — Ready for first-time Admin setup"
                    } else {
                        "Connected (${health.institution}) — ${health.studentsCount} students, ${health.marksCount} marks"
                    }
                    _bannerMessage.value = _serverStatusMessage.value
                },
                onFailure = {
                    _serverNeedsSetup.value = null
                    _serverStatusMessage.value = "Unreachable: ${it.localizedMessage ?: "Check VPN connection & server IP"}"
                }
            )
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _isBusy.value = true
            _syncState.value = SyncState.SAVING
            val res = repository.syncNow()
            _isBusy.value = false
            res.fold(
                onSuccess = { report ->
                    _syncState.value = if (report.rejectedErrors.isEmpty()) SyncState.SAVED else SyncState.ERROR
                    _bannerMessage.value = when {
                        !report.approved -> "Account still awaiting Admin approval on server."
                        report.rejectedErrors.isNotEmpty() -> "Synced with warnings: ${report.rejectedErrors.first()}"
                        report.pushedCount > 0 -> "Synced ${report.pushedCount} queued changes & refreshed data."
                        else -> "Up to date with Local VPN Server."
                    }
                },
                onFailure = {
                    _syncState.value = SyncState.OFFLINE_PENDING
                    _bannerMessage.value = it.localizedMessage ?: "Server unreachable — changes kept safely offline."
                }
            )
        }
    }

    fun triggerBackup() {
        val profile = approvedProfile.value ?: return
        if (profile.parsedRole != UserRole.ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.triggerServerBackup()
            _isBusy.value = false
            res.fold(
                onSuccess = { file -> _bannerMessage.value = "Server backup created: $file" },
                onFailure = { _bannerMessage.value = it.localizedMessage ?: "Backup failed" }
            )
        }
    }

    // ---------------- Local & VPN Auth ----------------

    fun setupAdmin(name: String, email: String, phone: String, password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            val res = repository.setupFirstAdmin(name, email, phone, password)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _serverNeedsSetup.value = false
                    _syncState.value = SyncState.SAVED
                    _bannerMessage.value = "Super Admin account created."
                },
                onFailure = { _authError.value = it.localizedMessage ?: "Setup failed" }
            )
        }
    }

    fun registerTeacher(name: String, email: String, phone: String, password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            val res = repository.registerTeacher(name, email, phone, password)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _syncState.value = SyncState.SAVED
                    _bannerMessage.value = "Registration submitted. Awaiting Admin approval."
                },
                onFailure = { _authError.value = it.localizedMessage ?: "Registration failed" }
            )
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            val res = repository.login(email, password)
            _isBusy.value = false
            res.fold(
                onSuccess = { _syncState.value = SyncState.SAVED },
                onFailure = { _authError.value = it.localizedMessage ?: "Sign in failed" }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            _authError.value = null
            _syncState.value = SyncState.IDLE
        }
    }

    // ---------------- Profile & Sample Data ----------------

    fun updateMyContact(name: String, phone: String) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(repository.updateMyContact(profile.uid, name, phone), "Profile updated")
        }
    }

    fun seedSampleCollegeData() {
        val profile = approvedProfile.value ?: return
        if (profile.parsedRole != UserRole.ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            _syncState.value = SyncState.SAVING
            val res = repository.seedSampleData(profile.uid, profile.name)
            _isBusy.value = false
            finishMutation(res, "Sample data for Dr. Ambedkar College, Pattambi loaded.")
        }
    }

    // ---------------- Academic Structure CRUD ----------------

    fun addDepartment(name: String, code: String, hodUid: String = "", hodName: String = "") {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(repository.saveDepartment(null, profile.institutionId, name, code, hodUid, hodName), "Department added")
        }
    }

    fun assignHodToDepartment(dept: Department, user: UserProfile) {
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val res1 = repository.saveDepartment(dept.id, dept.institutionId, dept.name, dept.code, user.uid, user.name, dept.active)
            val res2 = repository.adminUpdateUserRoleStatus(user.uid, UserRole.HOD, UserStatus.APPROVED, dept.id, dept.name)
            if (res1.isSuccess && res2.isSuccess) {
                val out = res2.getOrNull() ?: SaveOutcome.SAVED_LOCAL
                applyOutcome(out, "${user.name} assigned as HOD of ${dept.name}")
            } else {
                _syncState.value = SyncState.ERROR
                _bannerMessage.value = "Failed to assign HOD"
            }
        }
    }

    fun addAcademicYear(label: String) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(repository.addAcademicYear(profile.institutionId, label), "Academic year added")
        }
    }

    fun addCourse(dept: Department, name: String, code: String, durationYears: Long) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(repository.addCourse(profile.institutionId, dept, name, code, durationYears), "Course added")
        }
    }

    fun addBatch(course: Course, year: String, name: String, semester: String) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(repository.addBatch(profile.institutionId, course, year, name, semester), "Batch added")
        }
    }

    fun addSubject(course: Course, name: String, code: String, semester: String) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(
                repository.addSubject(profile.institutionId, course, name, code, semester, listOf(profile.uid)),
                "Subject added",
            )
        }
    }

    fun addStudent(dept: Department, course: Course, batch: Batch, studentCode: String, name: String, rollNumber: String) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val batchTeachers = teacherAssignments.value.filter { it.batchId == batch.id }.map { it.teacherUid } + profile.uid
            finishMutation(
                repository.saveStudent(
                    existingId = null,
                    institutionId = profile.institutionId,
                    department = dept,
                    course = course,
                    batch = batch,
                    studentCode = studentCode,
                    name = name,
                    rollNumber = rollNumber,
                    assignedTeacherUids = batchTeachers.distinct(),
                ),
                "Student added",
            )
        }
    }

    fun toggleStudentActive(student: Student) {
        val dept = departments.value.firstOrNull { it.id == student.departmentId } ?: return
        val course = courses.value.firstOrNull { it.id == student.courseId } ?: return
        val batch = batches.value.firstOrNull { it.id == student.batchId } ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(
                repository.saveStudent(
                    existingId = student.id,
                    institutionId = student.institutionId,
                    department = dept,
                    course = course,
                    batch = batch,
                    studentCode = student.studentCode,
                    name = student.name,
                    rollNumber = student.rollNumber,
                    assignedTeacherUids = student.assignedTeacherUids,
                    active = !student.active,
                ),
                if (student.active) "Student deactivated" else "Student reactivated",
            )
        }
    }

    fun updateUserRoleAndStatus(target: UserProfile, role: UserRole, status: UserStatus, dept: Department?) {
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(
                repository.adminUpdateUserRoleStatus(
                    targetUid = target.uid,
                    role = role,
                    status = status,
                    departmentId = dept?.id ?: target.departmentId,
                    departmentName = dept?.name ?: target.departmentName,
                ),
                "${target.name}: ${role.name} (${status.name})",
            )
        }
    }

    fun assignTeacher(teacher: UserProfile, course: Course, batch: Batch, subject: Subject) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(
                repository.assignTeacherToSubjectAndBatch(
                    profile.institutionId, teacher, course, batch, subject, students.value
                ),
                "Assigned ${teacher.name} to ${subject.name}",
            )
        }
    }

    // ---------------- Examinations & Marks ----------------

    fun createExamination(
        course: Course,
        batch: Batch,
        subject: Subject,
        name: String,
        examType: ExamType,
        examDate: String,
        maxMarks: Double,
        passMarks: Double,
        allowNegative: Boolean,
        onCreated: (String) -> Unit = {},
    ) {
        val profile = approvedProfile.value ?: return
        val total = students.value.count { it.batchId == batch.id && it.active }.toLong()
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val res = repository.createExamination(
                profile = profile,
                course = course,
                batch = batch,
                subject = subject,
                name = name,
                examType = examType,
                examDate = examDate,
                maxMarks = maxMarks,
                passMarks = passMarks,
                allowNegative = allowNegative,
                totalStudents = total,
            )
            res.fold(
                onSuccess = { (examId, outcome) ->
                    applyOutcome(outcome, "Examination created")
                    onCreated(examId)
                },
                onFailure = {
                    _syncState.value = SyncState.ERROR
                    _bannerMessage.value = it.localizedMessage ?: "Could not create exam"
                }
            )
        }
    }

    fun updateExamStatus(examId: String, status: ExamStatus, totalStudents: Long? = null) {
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            finishMutation(repository.updateExamStatus(examId, status, totalStudents), "Exam status: ${status.name}")
        }
    }

    fun saveMark(
        exam: Examination,
        student: Student,
        marksObtained: Double,
        absent: Boolean,
        incomplete: Boolean,
        remarks: String,
    ) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val existing = marks.value.firstOrNull { it.examId == exam.id && it.studentId == student.id }
            val res = repository.saveMarkWithAudit(
                profile = profile,
                exam = exam,
                student = student,
                existingMark = existing,
                rawMarksObtained = marksObtained,
                absent = absent,
                incomplete = incomplete,
                remarks = remarks,
            )
            res.fold(
                onSuccess = { outcome ->
                    _syncState.value = if (outcome == SaveOutcome.OFFLINE_PENDING) SyncState.OFFLINE_PENDING else SyncState.SAVED
                },
                onFailure = {
                    _syncState.value = SyncState.ERROR
                    _bannerMessage.value = it.localizedMessage ?: "Failed to save mark"
                }
            )
        }
    }

    private fun finishMutation(res: Result<SaveOutcome>, successMsg: String) {
        res.fold(
            onSuccess = { applyOutcome(it, successMsg) },
            onFailure = {
                _syncState.value = SyncState.ERROR
                _bannerMessage.value = it.localizedMessage ?: "Operation failed"
            }
        )
    }

    private fun applyOutcome(outcome: SaveOutcome, successMsg: String) {
        when (outcome) {
            SaveOutcome.SAVED_LOCAL -> {
                _syncState.value = SyncState.SAVED
                _bannerMessage.value = successMsg
            }
            SaveOutcome.SAVED_AND_SYNCED -> {
                _syncState.value = SyncState.SAVED
                _bannerMessage.value = "$successMsg (Synced)"
            }
            SaveOutcome.OFFLINE_PENDING -> {
                _syncState.value = SyncState.OFFLINE_PENDING
                _bannerMessage.value = "$successMsg (Saved offline — queued for VPN sync)"
            }
        }
    }
}
