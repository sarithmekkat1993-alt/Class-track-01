package com.example.data.network

import com.example.data.local.PendingSyncOpEntity
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.DEFAULT_INSTITUTION_ID
import com.example.data.model.Department
import com.example.data.model.Examination
import com.example.data.model.Institution
import com.example.data.model.Mark
import com.example.data.model.MarkAuditLog
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ServerHealth(
    val ok: Boolean,
    val app: String,
    val version: String,
    val institution: String,
    val needsSetup: Boolean,
    val usersCount: Int,
    val studentsCount: Int,
    val examsCount: Int,
    val marksCount: Int,
)

data class AuthSession(
    val token: String,
    val user: UserProfile,
)

data class SnapshotPayload(
    val institutions: List<Institution>,
    val users: List<UserProfile>,
    val departments: List<Department>,
    val academicYears: List<AcademicYear>,
    val courses: List<Course>,
    val batches: List<Batch>,
    val subjects: List<Subject>,
    val teacherAssignments: List<TeacherAssignment>,
    val students: List<Student>,
    val examinations: List<Examination>,
    val marks: List<Mark>,
    val auditLogs: List<MarkAuditLog>,
)

data class SyncSnapshotResult(
    val user: UserProfile,
    val approved: Boolean,
    val syncedAtMs: Long,
    val data: SnapshotPayload?,
)

data class PushResult(
    val appliedCount: Int,
    val rejectedErrors: List<String>,
    val syncedAtMs: Long,
)

class LocalApiException(
    val statusCode: Int,
    message: String,
) : IOException(message)

/**
 * HTTP/JSON client for the self-hosted CLASS TRACK Local VPN / LAN Server.
 * Uses OkHttp with short timeouts so offline fallback to Room SQLite stays snappy.
 */
class LocalLanApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "Server URL must start with http:// or https://"
        }
        return trimmed
    }

    private suspend fun executeJson(
        serverUrl: String,
        path: String,
        method: String,
        body: JSONObject? = null,
        token: String? = null,
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val url = "${normalizeUrl(serverUrl)}$path"
            val builder = Request.Builder().url(url)
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            if (method == "POST") {
                val payload = (body ?: JSONObject()).toString().toRequestBody(jsonMediaType)
                builder.post(payload)
            } else {
                builder.get()
            }
            client.newCall(builder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val json = if (text.isBlank()) JSONObject() else JSONObject(text)
                if (!resp.isSuccessful) {
                    val err = json.optString("error").ifBlank { "Server error (${resp.code})" }
                    return@withContext Result.failure(LocalApiException(resp.code, err))
                }
                Result.success(json)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkHealth(serverUrl: String): Result<ServerHealth> =
        executeJson(serverUrl, "/api/health", "GET").map { json ->
            val counts = json.optJSONObject("counts") ?: JSONObject()
            ServerHealth(
                ok = json.optBoolean("ok", false),
                app = json.optString("app", "CLASS TRACK Local Server"),
                version = json.optString("version", "1.0.0"),
                institution = json.optString("institution", "Dr. Ambedkar College, Pattambi"),
                needsSetup = json.optBoolean("needsSetup", false),
                usersCount = counts.optInt("users", 0),
                studentsCount = counts.optInt("students", 0),
                examsCount = counts.optInt("examinations", 0),
                marksCount = counts.optInt("marks", 0),
            )
        }

    suspend fun setupAdmin(
        serverUrl: String,
        name: String,
        email: String,
        phone: String,
        password: String,
        language: String,
    ): Result<AuthSession> {
        val body = JSONObject()
            .put("name", name.trim())
            .put("email", email.trim().lowercase())
            .put("phone", phone.trim())
            .put("password", password)
            .put("language", language)
        return executeJson(serverUrl, "/api/auth/setup", "POST", body).map { parseAuth(it) }
    }

    suspend fun registerTeacher(
        serverUrl: String,
        name: String,
        email: String,
        phone: String,
        password: String,
        language: String,
    ): Result<AuthSession> {
        val body = JSONObject()
            .put("name", name.trim())
            .put("email", email.trim().lowercase())
            .put("phone", phone.trim())
            .put("password", password)
            .put("language", language)
        return executeJson(serverUrl, "/api/auth/register", "POST", body).map { parseAuth(it) }
    }

    suspend fun login(
        serverUrl: String,
        email: String,
        password: String,
    ): Result<AuthSession> {
        val body = JSONObject()
            .put("email", email.trim().lowercase())
            .put("password", password)
        return executeJson(serverUrl, "/api/auth/login", "POST", body).map { parseAuth(it) }
    }

    suspend fun pullSnapshot(
        serverUrl: String,
        token: String,
    ): Result<SyncSnapshotResult> =
        executeJson(serverUrl, "/api/sync/snapshot", "GET", token = token).map { json ->
            val user = json.optJSONObject("user")?.toUserProfile() ?: UserProfile()
            val approved = json.optBoolean("approved", false)
            val syncedAtMs = json.optLong("syncedAtMs", System.currentTimeMillis())
            val dataObj = json.optJSONObject("data")
            val payload = dataObj?.let { parseSnapshot(it) }
            SyncSnapshotResult(user = user, approved = approved, syncedAtMs = syncedAtMs, data = payload)
        }

    suspend fun pushOperations(
        serverUrl: String,
        token: String,
        ops: List<PendingSyncOpEntity>,
    ): Result<PushResult> {
        val arr = JSONArray()
        ops.forEach { op ->
            val obj = JSONObject()
                .put("entity", op.entity)
                .put("action", op.action)
                .put("record", JSONObject(op.payloadJson))
            arr.put(obj)
        }
        val body = JSONObject().put("operations", arr)
        return executeJson(serverUrl, "/api/sync/push", "POST", body = body, token = token).map { json ->
            val applied = json.optJSONArray("applied") ?: JSONArray()
            val rejected = json.optJSONArray("rejected") ?: JSONArray()
            val errors = mutableListOf<String>()
            for (i in 0 until rejected.length()) {
                val r = rejected.optJSONObject(i)
                if (r != null) errors += "${r.optString("entity")}: ${r.optString("error")}"
            }
            PushResult(
                appliedCount = applied.length(),
                rejectedErrors = errors,
                syncedAtMs = json.optLong("syncedAtMs", System.currentTimeMillis()),
            )
        }
    }

    suspend fun triggerBackup(
        serverUrl: String,
        token: String,
    ): Result<String> =
        executeJson(serverUrl, "/api/admin/backup", "POST", body = JSONObject(), token = token).map { json ->
            json.optString("backupFile", "backup.json")
        }

    private fun parseAuth(json: JSONObject): AuthSession =
        AuthSession(
            token = json.optString("token"),
            user = json.getJSONObject("user").toUserProfile(),
        )

    private fun parseSnapshot(d: JSONObject): SnapshotPayload = SnapshotPayload(
        institutions = d.optJSONArray("institutions").mapObjects { it.toInstitution() },
        users = d.optJSONArray("users").mapObjects { it.toUserProfile() },
        departments = d.optJSONArray("departments").mapObjects { it.toDepartment() },
        academicYears = d.optJSONArray("academic_years").mapObjects { it.toAcademicYear() },
        courses = d.optJSONArray("courses").mapObjects { it.toCourse() },
        batches = d.optJSONArray("batches").mapObjects { it.toBatch() },
        subjects = d.optJSONArray("subjects").mapObjects { it.toSubject() },
        teacherAssignments = d.optJSONArray("teacher_assignments").mapObjects { it.toTeacherAssignment() },
        students = d.optJSONArray("students").mapObjects { it.toStudent() },
        examinations = d.optJSONArray("examinations").mapObjects { it.toExamination() },
        marks = d.optJSONArray("marks").mapObjects { it.toMark() },
        auditLogs = d.optJSONArray("mark_audit_logs").mapObjects { it.toAuditLog() },
    )

    companion object {
        private fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
            if (this == null) return emptyList()
            val out = ArrayList<T>(length())
            for (i in 0 until length()) {
                optJSONObject(i)?.let { out.add(transform(it)) }
            }
            return out
        }

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            val out = ArrayList<String>(length())
            for (i in 0 until length()) {
                val v = optString(i)
                if (v.isNotBlank()) out.add(v)
            }
            return out
        }

        private fun List<String>.toJsonArray(): JSONArray {
            val arr = JSONArray()
            distinct().forEach { arr.put(it) }
            return arr
        }

        fun JSONObject.toInstitution() = Institution(
            id = optString("id", DEFAULT_INSTITUTION_ID),
            name = optString("name", "Dr. Ambedkar College, Pattambi"),
            code = optString("code", "DAC-PTB"),
            location = optString("location", "Pattambi, Palakkad, Kerala, India"),
            ownerUid = optString("ownerUid"),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toUserProfile(): UserProfile {
            val uid = optString("uid").ifBlank { optString("id") }
            return UserProfile(
                id = uid,
                uid = uid,
                name = optString("name"),
                email = optString("email"),
                phone = optString("phone"),
                role = optString("role", "TEACHER"),
                status = optString("status", "PENDING"),
                institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
                departmentId = optString("departmentId"),
                departmentName = optString("departmentName"),
                language = optString("language", "en"),
                passwordHash = "",
                createdAtMs = optLong("createdAtMs", 0L),
                updatedAtMs = optLong("updatedAtMs", 0L),
            )
        }

        fun JSONObject.toDepartment() = Department(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            name = optString("name"),
            code = optString("code"),
            hodUid = optString("hodUid"),
            hodName = optString("hodName"),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toAcademicYear() = AcademicYear(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            label = optString("label"),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toCourse() = Course(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            departmentName = optString("departmentName"),
            name = optString("name"),
            code = optString("code"),
            durationYears = optLong("durationYears", 3L),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toBatch() = Batch(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            courseId = optString("courseId"),
            courseName = optString("courseName"),
            academicYear = optString("academicYear"),
            name = optString("name"),
            semester = optString("semester"),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toSubject() = Subject(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            courseId = optString("courseId"),
            courseName = optString("courseName"),
            name = optString("name"),
            code = optString("code"),
            semester = optString("semester"),
            assignedTeacherUids = optJSONArray("assignedTeacherUids").toStringList(),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toTeacherAssignment() = TeacherAssignment(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            teacherUid = optString("teacherUid"),
            teacherName = optString("teacherName"),
            courseId = optString("courseId"),
            courseName = optString("courseName"),
            batchId = optString("batchId"),
            batchName = optString("batchName"),
            subjectId = optString("subjectId"),
            subjectName = optString("subjectName"),
            academicYear = optString("academicYear"),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toStudent() = Student(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            departmentName = optString("departmentName"),
            courseId = optString("courseId"),
            courseName = optString("courseName"),
            batchId = optString("batchId"),
            batchName = optString("batchName"),
            academicYear = optString("academicYear"),
            studentCode = optString("studentCode"),
            name = optString("name"),
            rollNumber = optString("rollNumber"),
            assignedTeacherUids = optJSONArray("assignedTeacherUids").toStringList(),
            active = optBoolean("active", true),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toExamination() = Examination(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            courseId = optString("courseId"),
            courseName = optString("courseName"),
            batchId = optString("batchId"),
            batchName = optString("batchName"),
            subjectId = optString("subjectId"),
            subjectName = optString("subjectName"),
            academicYear = optString("academicYear"),
            name = optString("name"),
            examType = optString("examType", "MONTHLY_TEST"),
            examDate = optString("examDate"),
            maxMarks = optDouble("maxMarks", 25.0),
            passMarks = optDouble("passMarks", 10.0),
            allowNegative = optBoolean("allowNegative", false),
            status = optString("status", "DRAFT"),
            enteredCount = optLong("enteredCount", 0L),
            totalStudents = optLong("totalStudents", 0L),
            createdByUid = optString("createdByUid"),
            createdByName = optString("createdByName"),
            authorizedTeacherUids = optJSONArray("authorizedTeacherUids").toStringList(),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toMark() = Mark(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            courseId = optString("courseId"),
            batchId = optString("batchId"),
            subjectId = optString("subjectId"),
            subjectName = optString("subjectName"),
            academicYear = optString("academicYear"),
            examId = optString("examId"),
            examName = optString("examName"),
            examDate = optString("examDate"),
            examType = optString("examType", "MONTHLY_TEST"),
            examLocked = optBoolean("examLocked", false),
            studentId = optString("studentId"),
            studentCode = optString("studentCode"),
            studentName = optString("studentName"),
            marksObtained = optDouble("marksObtained", 0.0),
            maxMarks = optDouble("maxMarks", 25.0),
            passMarks = optDouble("passMarks", 10.0),
            allowNegative = optBoolean("allowNegative", false),
            percentage = optDouble("percentage", 0.0),
            status = optString("status", "INCOMPLETE"),
            absent = optBoolean("absent", false),
            incomplete = optBoolean("incomplete", false),
            remarks = optString("remarks"),
            enteredByUid = optString("enteredByUid"),
            enteredByName = optString("enteredByName"),
            authorizedTeacherUids = optJSONArray("authorizedTeacherUids").toStringList(),
            createdAtMs = optLong("createdAtMs", 0L),
            updatedAtMs = optLong("updatedAtMs", 0L),
        )

        fun JSONObject.toAuditLog() = MarkAuditLog(
            id = optString("id"),
            institutionId = optString("institutionId", DEFAULT_INSTITUTION_ID),
            departmentId = optString("departmentId"),
            examId = optString("examId"),
            examName = optString("examName"),
            subjectId = optString("subjectId"),
            subjectName = optString("subjectName"),
            studentId = optString("studentId"),
            studentCode = optString("studentCode"),
            studentName = optString("studentName"),
            previousMark = optString("previousMark"),
            updatedMark = optString("updatedMark"),
            previousStatus = optString("previousStatus"),
            updatedStatus = optString("updatedStatus"),
            changedByUid = optString("changedByUid"),
            changedByName = optString("changedByName"),
            createdAtMs = optLong("createdAtMs", 0L),
        )

        // Serializers for push sync payloads
        fun Department.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("name", name).put("code", code)
            .put("hodUid", hodUid).put("hodName", hodName).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun AcademicYear.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("label", label).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun Course.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("departmentId", departmentId)
            .put("departmentName", departmentName).put("name", name).put("code", code)
            .put("durationYears", durationYears).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun Batch.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("departmentId", departmentId)
            .put("courseId", courseId).put("courseName", courseName).put("academicYear", academicYear)
            .put("name", name).put("semester", semester).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun Subject.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("departmentId", departmentId)
            .put("courseId", courseId).put("courseName", courseName).put("name", name)
            .put("code", code).put("semester", semester)
            .put("assignedTeacherUids", assignedTeacherUids.toJsonArray()).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun TeacherAssignment.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("departmentId", departmentId)
            .put("teacherUid", teacherUid).put("teacherName", teacherName)
            .put("courseId", courseId).put("courseName", courseName)
            .put("batchId", batchId).put("batchName", batchName)
            .put("subjectId", subjectId).put("subjectName", subjectName)
            .put("academicYear", academicYear).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun Student.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("departmentId", departmentId)
            .put("departmentName", departmentName).put("courseId", courseId).put("courseName", courseName)
            .put("batchId", batchId).put("batchName", batchName).put("academicYear", academicYear)
            .put("studentCode", studentCode).put("name", name).put("rollNumber", rollNumber)
            .put("assignedTeacherUids", assignedTeacherUids.toJsonArray()).put("active", active)
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun Examination.toJson(): JSONObject = JSONObject()
            .put("id", id).put("institutionId", institutionId).put("departmentId", departmentId)
            .put("courseId", courseId).put("courseName", courseName).put("batchId", batchId)
            .put("batchName", batchName).put("subjectId", subjectId).put("subjectName", subjectName)
            .put("academicYear", academicYear).put("name", name).put("examType", examType)
            .put("examDate", examDate).put("maxMarks", maxMarks).put("passMarks", passMarks)
            .put("allowNegative", allowNegative).put("status", status)
            .put("enteredCount", enteredCount).put("totalStudents", totalStudents)
            .put("createdByUid", createdByUid).put("createdByName", createdByName)
            .put("authorizedTeacherUids", authorizedTeacherUids.toJsonArray())
            .put("createdAtMs", createdAtMs).put("updatedAtMs", updatedAtMs)

        fun UserProfile.toAdminUpdateJson(): JSONObject = JSONObject()
            .put("uid", uid).put("role", role).put("status", status)
            .put("departmentId", departmentId).put("departmentName", departmentName)

        fun UserProfile.toSelfUpdateJson(): JSONObject = JSONObject()
            .put("uid", uid).put("name", name).put("phone", phone).put("language", language)

        fun markSavePayload(
            examId: String,
            studentId: String,
            marksObtained: Double,
            absent: Boolean,
            incomplete: Boolean,
            remarks: String,
        ): JSONObject = JSONObject()
            .put("examId", examId)
            .put("studentId", studentId)
            .put("marksObtained", marksObtained)
            .put("absent", absent)
            .put("incomplete", incomplete)
            .put("remarks", remarks)
    }
}
