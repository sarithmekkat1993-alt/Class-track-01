package com.example.data.repository

import com.example.data.analytics.AnalyticsEngine
import com.example.data.model.DEFAULT_INSTITUTION_ID
import com.example.data.model.ExamStatus
import com.example.data.model.ExamType
import com.example.data.model.MarkStatus
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Optional one-tap Admin utility that writes clearly labeled sample data for
 * Dr. Ambedkar College, Pattambi into Cloud Firestore so admins can immediately
 * test dashboards, mark entry, charts, and PDF/CSV exports. Never invoked silently.
 */
object SampleDataSeeder {

    suspend fun seedCollegeSampleData(
        db: FirebaseFirestore,
        adminUid: String,
        adminName: String,
    ): Result<Unit> = try {
        val instId = DEFAULT_INSTITUTION_ID
        val ts = FieldValue.serverTimestamp()

        // 1. Academic Year
        db.collection("academic_years").document("ay_2026_27").set(
            mapOf(
                "institutionId" to instId, "label" to "2026-27", "active" to true,
                "createdAt" to ts, "updatedAt" to ts,
            )
        ).await()

        // 2. Departments
        val depts = listOf(
            Triple("dept_cs", "Computer Science", "CS"),
            Triple("dept_comm", "Commerce", "COM"),
            Triple("dept_eng", "English", "ENG"),
        )
        depts.forEach { (id, name, code) ->
            db.collection("departments").document(id).set(
                mapOf(
                    "institutionId" to instId, "name" to name, "code" to code,
                    "hodUid" to "", "hodName" to "Unassigned", "active" to true,
                    "createdAt" to ts, "updatedAt" to ts,
                )
            ).await()
        }

        // 3. Courses
        data class CourseSeed(val id: String, val deptId: String, val deptName: String, val name: String, val code: String)
        val courses = listOf(
            CourseSeed("course_bsc_cs", "dept_cs", "Computer Science", "BSc Computer Science", "BSCCS"),
            CourseSeed("course_bcom", "dept_comm", "Commerce", "BCom Finance", "BCOMF"),
            CourseSeed("course_ba_eng", "dept_eng", "English", "BA English Literature", "BAENG"),
        )
        courses.forEach { c ->
            db.collection("courses").document(c.id).set(
                mapOf(
                    "institutionId" to instId, "departmentId" to c.deptId, "departmentName" to c.deptName,
                    "name" to c.name, "code" to c.code, "durationYears" to 3L, "active" to true,
                    "createdAt" to ts, "updatedAt" to ts,
                )
            ).await()
        }

        // 4. Batches
        data class BatchSeed(val id: String, val deptId: String, val courseId: String, val courseName: String, val name: String, val sem: String)
        val batches = listOf(
            BatchSeed("batch_cs_s3", "dept_cs", "course_bsc_cs", "BSc Computer Science", "2025-28 Batch A", "Sem 3"),
            BatchSeed("batch_com_s3", "dept_comm", "course_bcom", "BCom Finance", "2025-28 Batch A", "Sem 3"),
            BatchSeed("batch_eng_s3", "dept_eng", "course_ba_eng", "BA English Literature", "2025-28 Batch A", "Sem 3"),
        )
        batches.forEach { b ->
            db.collection("batches").document(b.id).set(
                mapOf(
                    "institutionId" to instId, "departmentId" to b.deptId, "courseId" to b.courseId,
                    "courseName" to b.courseName, "academicYear" to "2026-27",
                    "name" to b.name, "semester" to b.sem, "active" to true,
                    "createdAt" to ts, "updatedAt" to ts,
                )
            ).await()
        }

        // 5. Subjects
        data class SubjSeed(val id: String, val deptId: String, val courseId: String, val courseName: String, val name: String, val code: String)
        val subjects = listOf(
            SubjSeed("subj_ds", "dept_cs", "course_bsc_cs", "BSc Computer Science", "Data Structures", "CS301"),
            SubjSeed("subj_dbms", "dept_cs", "course_bsc_cs", "BSc Computer Science", "Database Systems", "CS302"),
            SubjSeed("subj_acc", "dept_comm", "course_bcom", "BCom Finance", "Corporate Accounting", "CM301"),
            SubjSeed("subj_lit", "dept_eng", "course_ba_eng", "BA English Literature", "British Literature", "EN301"),
        )
        subjects.forEach { s ->
            db.collection("subjects").document(s.id).set(
                mapOf(
                    "institutionId" to instId, "departmentId" to s.deptId, "courseId" to s.courseId,
                    "courseName" to s.courseName, "name" to s.name, "code" to s.code,
                    "semester" to "Sem 3", "assignedTeacherUids" to listOf(adminUid), "active" to true,
                    "createdAt" to ts, "updatedAt" to ts,
                )
            ).await()
        }

        // 6. Students
        data class StudentSeed(val id: String, val deptId: String, val deptName: String, val courseId: String, val courseName: String, val batchId: String, val code: String, val name: String, val roll: String)
        val students = listOf(
            StudentSeed("st_01", "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "DAC25CS001", "Arun Menon", "1"),
            StudentSeed("st_02", "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "DAC25CS002", "Fathima Nasrin", "2"),
            StudentSeed("st_03", "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "DAC25CS003", "Vishnu Prasad", "3"),
            StudentSeed("st_04", "dept_cs", "Computer Science", "course_bsc_cs", "BSc Computer Science", "batch_cs_s3", "DAC25CS004", "Sneha Krishnan", "4"),
            StudentSeed("st_05", "dept_comm", "Commerce", "course_bcom", "BCom Finance", "batch_com_s3", "DAC25CM001", "Muhammed Rafi", "1"),
            StudentSeed("st_06", "dept_comm", "Commerce", "course_bcom", "BCom Finance", "batch_com_s3", "DAC25CM002", "Aswathy Raj", "2"),
            StudentSeed("st_07", "dept_eng", "English", "course_ba_eng", "BA English Literature", "batch_eng_s3", "DAC25EN001", "Nandana Nair", "1"),
            StudentSeed("st_08", "dept_eng", "English", "course_ba_eng", "BA English Literature", "batch_eng_s3", "DAC25EN002", "Joel Thomas", "2"),
        )
        students.forEach { st ->
            db.collection("students").document(st.id).set(
                mapOf(
                    "institutionId" to instId, "departmentId" to st.deptId, "departmentName" to st.deptName,
                    "courseId" to st.courseId, "courseName" to st.courseName,
                    "batchId" to st.batchId, "batchName" to "2025-28 Batch A", "academicYear" to "2026-27",
                    "studentCode" to st.code, "name" to st.name, "rollNumber" to st.roll,
                    "assignedTeacherUids" to listOf(adminUid), "active" to true,
                    "createdAt" to ts, "updatedAt" to ts,
                )
            ).await()
        }

        // 7. Examinations (varying max marks 20, 25, 50, 100 to showcase percentage normalization)
        data class ExamSeed(
            val id: String, val deptId: String, val courseId: String, val courseName: String,
            val batchId: String, val subjId: String, val subjName: String,
            val name: String, val type: ExamType, val date: String, val max: Double, val pass: Double,
            val scores: List<Pair<String, Double>>
        )
        val exams = listOf(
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
        val wb = db.batch()
        exams.forEach { ex ->
            wb.set(
                db.collection("examinations").document(ex.id),
                mapOf(
                    "institutionId" to instId, "departmentId" to ex.deptId, "courseId" to ex.courseId,
                    "courseName" to ex.courseName, "batchId" to ex.batchId, "batchName" to "2025-28 Batch A",
                    "subjectId" to ex.subjId, "subjectName" to ex.subjName, "academicYear" to "2026-27",
                    "name" to ex.name, "examType" to ex.type.name, "examDate" to ex.date,
                    "maxMarks" to ex.max, "passMarks" to ex.pass, "allowNegative" to false,
                    "status" to ExamStatus.SUBMITTED.name,
                    "enteredCount" to ex.scores.size.toLong(),
                    "totalStudents" to ex.scores.size.toLong(),
                    "createdByUid" to adminUid, "createdByName" to adminName.take(120),
                    "authorizedTeacherUids" to listOf(adminUid),
                    "createdAt" to ts, "updatedAt" to ts,
                )
            )
            ex.scores.forEach { (stId, score) ->
                val st = stMap[stId] ?: return@forEach
                val pct = AnalyticsEngine.computeNormalizedPercentage(score, ex.max)
                val status = if (score >= ex.pass) MarkStatus.PASS.name else MarkStatus.FAIL.name
                wb.set(
                    db.collection("marks").document("${ex.id}_$stId"),
                    mapOf(
                        "institutionId" to instId, "departmentId" to ex.deptId, "courseId" to ex.courseId,
                        "batchId" to ex.batchId, "subjectId" to ex.subjId, "subjectName" to ex.subjName,
                        "academicYear" to "2026-27", "examId" to ex.id, "examName" to ex.name,
                        "examDate" to ex.date, "examType" to ex.type.name, "examLocked" to false,
                        "studentId" to stId, "studentCode" to st.code, "studentName" to st.name,
                        "marksObtained" to score, "maxMarks" to ex.max, "passMarks" to ex.pass,
                        "allowNegative" to false, "percentage" to pct, "status" to status,
                        "absent" to false, "incomplete" to false, "remarks" to "Sample record",
                        "enteredByUid" to adminUid, "enteredByName" to adminName.take(120),
                        "authorizedTeacherUids" to listOf(adminUid),
                        "createdAt" to ts, "updatedAt" to ts,
                    )
                )
            }
        }
        wb.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
