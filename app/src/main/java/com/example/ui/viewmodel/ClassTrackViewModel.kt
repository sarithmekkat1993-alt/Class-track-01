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
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.SyncState
import com.example.data.model.TeacherAssignment
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.data.repository.ClassTrackRepository
import com.example.data.repository.SampleDataSeeder
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ClassTrackViewModel(
    private val repository: ClassTrackRepository,
    val currentUserId: String,
    val currentEmail: String,
    val currentDisplayName: String,
) : ViewModel() {

    private companion object {
        const val TAG = "ClassTrackVM"
        const val STOP_MS = 5000L
    }

    private val _syncState = MutableStateFlow(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _selectedLanguage = MutableStateFlow("en")
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile != null) {
                _selectedLanguage.value = if (profile.language == "ml") "ml" else "en"
            }
            UiState.Success(profile)
        }
        .unwrapFirestoreErrors("profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), UiState.Loading)

    private val approvedProfile = profileState
        .map { state ->
            (state as? UiState.Success)?.data?.takeIf { it.approvedMember }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val departments: StateFlow<List<Department>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeDepartments(p.institutionId)
        }
        .catch { handleStreamError("departments", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val academicYears: StateFlow<List<AcademicYear>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeAcademicYears(p.institutionId)
        }
        .catch { handleStreamError("academic_years", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val courses: StateFlow<List<Course>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeCourses(p)
        }
        .catch { handleStreamError("courses", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val batches: StateFlow<List<Batch>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeBatches(p)
        }
        .catch { handleStreamError("batches", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val subjects: StateFlow<List<Subject>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeSubjects(p)
        }
        .catch { handleStreamError("subjects", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val users: StateFlow<List<UserProfile>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeUsers(p)
        }
        .catch { handleStreamError("users", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val teacherAssignments: StateFlow<List<TeacherAssignment>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeTeacherAssignments(p)
        }
        .catch { handleStreamError("teacher_assignments", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val students: StateFlow<List<Student>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeStudents(p)
        }
        .catch { handleStreamError("students", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val examinations: StateFlow<List<Examination>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeExaminations(p)
        }
        .catch { handleStreamError("examinations", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val marks: StateFlow<List<Mark>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeMarks(p)
        }
        .catch { handleStreamError("marks", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val auditLogs: StateFlow<List<MarkAuditLog>> = approvedProfile
        .flatMapLatest { p ->
            if (p == null) flowOf(emptyList()) else repository.observeAuditLogs(p)
        }
        .catch { handleStreamError("audit_logs", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showMessage(msg: String) {
        _bannerMessage.value = msg
    }

    fun toggleLanguage(newLang: String) {
        _selectedLanguage.value = if (newLang == "ml") "ml" else "en"
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.updateMyLanguage(profile.uid.ifBlank { currentUserId }, newLang)
        }
    }

    fun completeOnboarding(name: String, phone: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _syncState.value = SyncState.SAVING
            val res = repository.createOrBootstrapProfile(
                uid = currentUserId,
                name = name,
                email = currentEmail,
                phone = phone,
                language = _selectedLanguage.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _syncState.value = SyncState.SAVED
                    _bannerMessage.value = "Registration saved securely"
                },
                onFailure = {
                    _syncState.value = SyncState.ERROR
                    _bannerMessage.value = it.localizedMessage ?: "Failed to save registration"
                }
            )
        }
    }

    fun updateMyContact(name: String, phone: String) {
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val res = repository.updateMyContact(currentUserId, name, phone)
            _syncState.value = if (res.isSuccess) SyncState.SAVED else SyncState.ERROR
            _bannerMessage.value = if (res.isSuccess) "Profile updated" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun seedSampleCollegeData() {
        val profile = approvedProfile.value ?: return
        if (profile.parsedRole != UserRole.ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            _syncState.value = SyncState.SAVING
            val res = SampleDataSeeder.seedCollegeSampleData(
                db = repository.db,
                adminUid = currentUserId,
                adminName = profile.name.ifBlank { currentDisplayName },
            )
            _isBusy.value = false
            _syncState.value = if (res.isSuccess) SyncState.SAVED else SyncState.ERROR
            _bannerMessage.value = if (res.isSuccess) {
                "Sample data for Dr. Ambedkar College, Pattambi loaded."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to seed sample data"
            }
        }
    }

    fun addDepartment(name: String, code: String, hodUid: String = "", hodName: String = "") {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val res = repository.saveDepartment(null, profile.institutionId, name, code, hodUid, hodName)
            finishMutation(res, "Department added")
        }
    }

    fun assignHodToDepartment(dept: Department, user: UserProfile) {
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val res1 = repository.saveDepartment(dept.id, dept.institutionId, dept.name, dept.code, user.uid, user.name, dept.active)
            val res2 = repository.adminUpdateUserRoleStatus(user.uid, UserRole.HOD, UserStatus.APPROVED, dept.id, dept.name)
            _syncState.value = if (res1.isSuccess && res2.isSuccess) SyncState.SAVED else SyncState.ERROR
            _bannerMessage.value = if (res1.isSuccess && res2.isSuccess) "${user.name} assigned as HOD of ${dept.name}" else "Failed to assign HOD"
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
                repository.addSubject(profile.institutionId, course, name, code, semester, listOf(currentUserId)),
                "Subject added"
            )
        }
    }

    fun addStudent(dept: Department, course: Course, batch: Batch, studentCode: String, name: String, rollNumber: String) {
        val profile = approvedProfile.value ?: return
        viewModelScope.launch {
            _syncState.value = SyncState.SAVING
            val batchTeachers = teacherAssignments.value.filter { it.batchId == batch.id }.map { it.teacherUid } + currentUserId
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
                "Student added"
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
                if (student.active) "Student deactivated" else "Student reactivated"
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
                "${target.name}: ${role.name} (${status.name})"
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
                "Assigned ${teacher.name} to ${subject.name}"
            )
        }
    }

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
                onSuccess = { examId ->
                    _syncState.value = SyncState.SAVED
                    _bannerMessage.value = "Examination created"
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
            val examMarks = marks.value.filter { it.examId == exam.id }
            val existing = examMarks.firstOrNull { it.studentId == student.id }
            val batchCount = students.value.count { it.batchId == exam.batchId && it.active }.toLong()
            val newEntered = if (existing == null) (examMarks.size + 1).toLong() else examMarks.size.toLong()
            val res = repository.saveMarkWithAudit(
                profile = profile,
                exam = exam,
                student = student,
                existingMark = existing,
                rawMarksObtained = marksObtained,
                absent = absent,
                incomplete = incomplete,
                remarks = remarks,
                newEnteredCount = newEntered,
                totalStudents = batchCount.coerceAtLeast(newEntered),
            )
            res.fold(
                onSuccess = { _syncState.value = SyncState.SAVED },
                onFailure = {
                    val isOffline = it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.UNAVAILABLE
                    _syncState.value = if (isOffline) SyncState.OFFLINE_PENDING else SyncState.ERROR
                    _bannerMessage.value = it.localizedMessage ?: "Failed to save mark"
                }
            )
        }
    }

    private fun finishMutation(res: Result<*>, successMsg: String) {
        res.fold(
            onSuccess = {
                _syncState.value = SyncState.SAVED
                _bannerMessage.value = successMsg
            },
            onFailure = {
                _syncState.value = SyncState.ERROR
                _bannerMessage.value = it.localizedMessage ?: "Operation failed"
            }
        )
    }

    private fun <T> Flow<UiState<T>>.unwrapFirestoreErrors(label: String): Flow<UiState<T>> =
        this.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing $label", root)
            emit(UiState.Error(root.message ?: "Failed to observe $label"))
        }

    private fun handleStreamError(label: String, error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        Log.w(TAG, "Stream error on $label: ${(fsError ?: error).message}")
    }
}
