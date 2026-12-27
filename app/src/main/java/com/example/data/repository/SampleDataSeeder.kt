package com.example.data.repository

import com.example.data.analytics.AnalyticsEngine
import com.example.data.local.ClassTrackDao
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
import com.example.data.model.MarkStatus
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.network.LocalLanApiClient.Companion.markSavePayload
import com.example.data.network.LocalLanApiClient.Companion.toJson
import kotlinx.coroutines.CancellationException

/**
 * Optional one-tap Admin utility that writes clearly labeled sample data for
 * Dr. Ambedkar College, Pattambi into the local Room SQLite database (and queues
 * sync ops when a Local VPN server URL is configured). Never invoked silently.
 */
object SampleDataSeeder {

    suspend fun seedCollegeSampleData(
        dao: ClassTrackDao,
        adminUid: String,
        adminName: String,
        enqueueForSync: Boolean,
    ): Result<Unit> = try {
        val instId = DEFAULT_INSTITUTION_ID
        val now = System.currentTimeMillis()

        suspend fun queueIfNeeded(entity: String, action: String, json: String) {
            if (enqueueForSync) {
                dao.enqueueOp(
                    PendingSyncOpEntity(
                        entity = entity,
                        action = action,
                        payloadJson = json,
                        createdAtMs = now,
                    )
                )
            }
        }

        // 1. Academic Year
        val ay = AcademicYear(id = "ay_2026_27", institutionId = instId, label = "2026-27", active = true, createdAtMs = now, updatedAtMs = now)
        dao.upsertAcademicYear(ay.toEntity())
        queueIfNeeded("academic_years", "UPSERT", ay.toJson().toString())

        // 2. Departments
        val depts = listOf(
            Department("dept_cs", instId, "Computer Science", "CS", "", "Unassigned", true, now, now),
            Department("dept_comm", instId, "Commerce", "COM", "", "Unassigned", true, now, now),
            Department("dept_eng", instId, "English", "ENG", "", "Unassigned", true, now, now),
        )
        dao.upsertDepartments(depts.map { it.toEntity() })
        depts.forEach { queueIfNeeded("departments", "UPSERT", it.toJson().toString()) }

        // 3. Courses
        val courses = listOf(
            Course("course_bsc_cs", instId, "dept_cs", "Computer Science", "BSc Computer Science", "BSCCS", 3L, true, now, now),
            Course("course_bcom", instId, "dept_comm", "Commerce", "BCom Finance", "BCOMF", 3L, true, now, now),
            Course("course_ba_eng", instId, "dept_eng", "English", "BA English Literature", "BAENG", 3L, true, now, now),
        )
        dao.upsertCourses(courses.map { it.toEntity() })
        courses.forEach { queueIfNeeded("courses", "UPSERT", it.toJson().toString()) }

        // 4. Batches
        val batches = listOf(
            Batch("batch_cs_s3", instId, "dept_cs", "course_bsc_cs", "BSc Computer Science", "2026-27", "2025-28 Batch A", "Sem 3", true, now, now),
            Batch("batch_com_s3", instId, "dept_comm", "course_bcom", "BCom Finance", "2026-27", "2025-28 Batch A", "Sem 3", true, now, now),
            Batch("batch_eng_s3", instId, "dept_eng", "course_ba_eng", "BA English Literature", "2026-27", "2025-28 Batch A", "Sem 3", true, now, now),
        )
        dao.upsertBatches(batches.map { it.toEntity() })
        batches.forEach { queueIfNeeded("batches", "UPSERT", it.toJson().toString()) }

        // 5. Subjects
        val subjects = listOf(
            Subject("subj_ds", instId, "dept_cs", "course_bsc_cs", "BSc Computer Science", "Data Structures", "CS301", "Sem 3", listOf(adminUid), true, now, now),
            Subject("subj_dbms", instId, "dept_cs", "course_bsc_cs", "BSc Computer Science", "Database Systems", "CS302", "Sem 3", listOf(adminUid), true, now, now),
            Subject("subj_acc", instId, "dept_comm", "course_bcom", "BCom Finance", "Corporate Accounting", "CM301", "Sem 3", listOf(adminUid), true, now, now),
            Subject("subj_lit", instId, "dept_eng", "course_ba_eng", "BA English Literature", "British Literature", "EN301", "Sem 3", listOf(adminUid), true, now, now),
        )
        dao.upsertSubjects(subjects.map { it.toEntity() })
        subjects.forEach { queueIfNeeded("subjects", "UPSERT", it.toJson().toString()) }

        // 6. Students
        val students = listOf(
            Student("st_01", instId, "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "2025-28 Batch A", "2026-27", "DAC25CS001", "Arun Menon", "1", listOf(adminUid), true, now, now),
            Student("st_02", instId, "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "2025-28 Batch A", "2026-27", "DAC25CS002", "Fathima Nasrin", "2", listOf(adminUid), true, now, now),
            Student("st_03", instId, "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "2025-28 Batch A", "2026-27", "DAC25CS003", "Vishnu Prasad", "3", listOf(adminUid), true, now, now),
            Student("st_04", instId, "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "2025-28 Batch A", "2026-27", "DAC25CS004", "Sneha Krishnan", "4", listOf(adminUid), true, now, now),
            Student("st_05", instId, "dept_comm", "Commerce", "course_bcom", "BCom Finance", "batch_com_s3", "2025-28 Batch A", "2026-27", "DAC25CM001", "Muhammed Rafi", "1", listOf(adminUid), true, now, now),
            Student("st_06", instId, "dept_comm", "Commerce", "course_bcom", "BCom Finance", "batch_com_s3", "2025-28 Batch A", "2026-27", "DAC25CM002", "Aswathy Raj", "2", listOf(adminUid), true, now, now),
            Student("st_07", instId, "dept_eng", "English", "course_ba_eng", "BA English Literature", "batch_eng_s3", "2025-28 Batch A", "2026-27", "DAC25EN001", "Nandana Nair", "1", listOf(adminUid), true, now, now),
            Student("st_08", instId, "dept_eng", "English", "course_ba_eng", "BA English Literature", "batch_eng_s3", "2025-28 Batch A", "2026-27", "DAC25EN002", "Joel Thomas", "2", listOf(adminUid), true, now, now),
        )
        dao.upsertStudents(students.map { it.toEntity() })
        students.forEach { queueIfNeeded("students", "UPSERT", it.toJson().toString()) }

        // 7. Examinations (varying max marks 20, 25, 50, 100)
        data class ExamSeed(
            val id: String, val deptId: String, val courseId: String, val courseName: String,
            val batchId: String, val subjId: String, val subjName: String,
            val name: String, val type: ExamType, val date: String, val max: Double, val pass: Double,
            val scores: List<Pair<String, Double>>,
        )
        val examSeeds = listOf(
            ExamSeed("ex_ds_oct", "dept_cs", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "subj_ds", "Data Structures",
                "October Monthly Test", ExamType.MONTHLY_TEST, "2026-10-18", 25.0, 10.0,
                listOf("st_01" to 21.5, "st_02" to 23.0, "st_03" to 8.5, "st_04" to 19.0)),
            ExamSeed("ex_ds_nov", "dept_cs", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "subj_ds", "Data Structures",
                "Internal Exam 1", ExamType.INTERNAL_EXAM, "2026-11-22", 50.0, 20.0,
                listOf("st_01" to 45.0, "st_02" to 47.5, "st_03" to 18.0, "st_04" to 40.0)),
            ExamSeed("ex_db_dec", "dept_cs", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "subj_dbms", "Database Systems",
                "Model Exam", ExamType.MODEL_EXAM, "2026-12-12", 100.0, 40.0,
                listOf("st_01" to 88.0, "st_02" to 92.0, "st_03" to 42.0, "st_04" to 79.0)),
            ExamSeed("ex_com_dec", "dept_comm", "course_bcom", "BCom Finance", "batch_com_s3", "subj_acc", "Corporate Accounting",
                "November Monthly Test", ExamType.MONTHLY_TEST, "2026-11-25", 20.0, 8.0,
                listOf("st_05" to 16.5, "st_06" to 13.0)),
            ExamSeed("ex_eng_dec", "dept_eng", "course_ba_eng", "BA English Literature", "batch_eng_s3", "subj_lit", "British Literature",
                "December Internal Exam", ExamType.INTERNAL_EXAM, "2026-12-10", 50.0, 20.0,
                listOf("st_07" to 44.0, "st_08" to 29.5)),
        )

        val stMap = students.associateBy { it.id }
        val examEntities = mutableListOf<Examination>()
        val markEntities = mutableListOf<Mark>()

        examSeeds.forEach { ex ->
            val exam = Examination(
                id = ex.id, institutionId = instId, departmentId = ex.deptId,
                courseId = ex.courseId, courseName = ex.courseName,
                batchId = ex.batchId, batchName = "2025-28 Batch A",
                subjectId = ex.subjId, subjectName = ex.subjName, academicYear = "2026-27",
                name = ex.name, examType = ex.type.name, examDate = ex.date,
                maxMarks = ex.max, passMarks = ex.pass, allowNegative = false,
                status = ExamStatus.SUBMITTED.name,
                enteredCount = ex.scores.size.toLong(), totalStudents = ex.scores.size.toLong(),
                createdByUid = adminUid, createdByName = adminName.take(120),
                authorizedTeacherUids = listOf(adminUid),
                createdAtMs = now, updatedAtMs = now,
            )
            examEntities += exam
            queueIfNeeded("examinations", "UPSERT", exam.toJson().toString())

            ex.scores.forEach { (stId, score) ->
                val st = stMap[stId] ?: return@forEach
                val pct = AnalyticsEngine.computeNormalizedPercentage(score, ex.max)
                val status = if (score >= ex.pass) MarkStatus.PASS.name else MarkStatus.FAIL.name
                val mark = Mark(
                    id = "${ex.id}_$stId", institutionId = instId, departmentId = ex.deptId,
                    courseId = ex.courseId, batchId = ex.batchId,
                    subjectId = ex.subjId, subjectName = ex.subjName, academicYear = "2026-27",
                    examId = ex.id, examName = ex.name, examDate = ex.date, examType = ex.type.name,
                    examLocked = false, studentId = stId, studentCode = st.studentCode, studentName = st.name,
                    marksObtained = score, maxMarks = ex.max, passMarks = ex.pass, allowNegative = false,
                    percentage = pct, status = status, absent = false, incomplete = false,
                    remarks = "Sample record", enteredByUid = adminUid, enteredByName = adminName.take(120),
                    authorizedTeacherUids = listOf(adminUid),
                    createdAtMs = now, updatedAtMs = now,
                )
                markEntities += mark
                queueIfNeeded(
                    "marks",
                    "UPSERT",
                    markSavePayload(ex.id, stId, score, false, false, "Sample record").toString(),
                )
            }
        }
        dao.upsertExaminations(examEntities.map { it.toEntity() })
        dao.upsertMarks(markEntities.map { it.toEntity() })
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
