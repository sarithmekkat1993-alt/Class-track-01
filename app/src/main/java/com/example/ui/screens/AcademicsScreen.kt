package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicYear
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.Department
import com.example.data.model.MarkAuditLog
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.TeacherAssignment
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.ui.components.DropdownSelector
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.UserStatusPill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AcademicsTab { STUDENTS, STRUCTURE, USERS, AUDIT }

@Composable
fun AcademicsScreen(
    profile: UserProfile,
    initialTab: AcademicsTab = AcademicsTab.STUDENTS,
    departments: List<Department>,
    academicYears: List<AcademicYear>,
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    students: List<Student>,
    users: List<UserProfile>,
    assignments: List<TeacherAssignment>,
    auditLogs: List<MarkAuditLog>,
    onAddDepartment: (String, String) -> Unit,
    onAddAcademicYear: (String) -> Unit,
    onAddCourse: (Department, String, String, Long) -> Unit,
    onAddBatch: (Course, String, String, String) -> Unit,
    onAddSubject: (Course, String, String, String) -> Unit,
    onAddStudent: (Department, Course, Batch, String, String, String) -> Unit,
    onToggleStudentActive: (Student) -> Unit,
    onUpdateUserRole: (UserProfile, UserRole, UserStatus, Department?) -> Unit,
    onAssignHod: (Department, UserProfile) -> Unit,
    onAssignTeacher: (UserProfile, Course, Batch, Subject) -> Unit,
    onOpenStudentAnalytics: (Student) -> Unit,
) {
    val s = LocalAppStrings.current
    val isAdmin = profile.parsedRole == UserRole.ADMIN
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (isAdmin && (tab == AcademicsTab.STUDENTS || tab == AcademicsTab.STRUCTURE)) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("academics_add_fab"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = s.add)
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).background(MaterialTheme.colorScheme.background)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                FilterChip(selected = tab == AcademicsTab.STUDENTS, onClick = { tab = AcademicsTab.STUDENTS }, label = { Text("${s.students} (${students.size})") })
                FilterChip(selected = tab == AcademicsTab.STRUCTURE, onClick = { tab = AcademicsTab.STRUCTURE }, label = { Text(s.courses) })
                if (isAdmin || profile.parsedRole == UserRole.HOD) {
                    FilterChip(selected = tab == AcademicsTab.USERS, onClick = { tab = AcademicsTab.USERS }, label = { Text(s.usersAndApprovals) })
                    FilterChip(selected = tab == AcademicsTab.AUDIT, onClick = { tab = AcademicsTab.AUDIT }, label = { Text(s.auditLogs) })
                }
            }

            when (tab) {
                AcademicsTab.STUDENTS -> {
                    val filtered = remember(students, search) {
                        students.filter { search.isBlank() || it.name.contains(search, true) || it.studentCode.contains(search, true) || it.batchName.contains(search, true) }
                    }
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                        item {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                placeholder = { Text(s.search) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (filtered.isEmpty()) {
                            item { EmptyStateCard(s.emptyNoData, "No student records match your scope.", Icons.Filled.Person) }
                        } else {
                            items(filtered, key = { it.id }) { st ->
                                Surface(
                                    onClick = { onOpenStudentAnalytics(st) },
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(st.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text("${st.studentCode} • ${st.courseName} • ${st.batchName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (isAdmin) {
                                            TextButton(onClick = { onToggleStudentActive(st) }) {
                                                Text(if (st.active) "Deactivate" else "Activate", color = if (st.active) CrimsonAlert else EmeraldPositive, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                AcademicsTab.STRUCTURE -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                        item { StructureCard("${s.departments} (${departments.size})", departments.map { "${it.name} (${it.code}) • HOD: ${it.hodName.ifBlank { "Unassigned" }}" }) }
                        item { StructureCard("${s.academicYears} (${academicYears.size})", academicYears.map { it.label + if (it.active) " (Active)" else "" }) }
                        item { StructureCard("${s.courses} (${courses.size})", courses.map { "${it.name} (${it.code}) • ${it.departmentName}" }) }
                        item { StructureCard("${s.batches} (${batches.size})", batches.map { "${it.name} • ${it.courseName} • ${it.semester}" }) }
                        item { StructureCard("${s.subjects} (${subjects.size})", subjects.map { "${it.name} (${it.code}) • ${it.courseName}" }) }
                        item { StructureCard("${s.teacherAssignments} (${assignments.size})", assignments.map { "${it.teacherName} → ${it.subjectName} (${it.batchName})" }) }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                AcademicsTab.USERS -> {
                    var showAssignTeacher by remember { mutableStateOf(false) }
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                        if (isAdmin && courses.isNotEmpty() && batches.isNotEmpty() && subjects.isNotEmpty() && users.isNotEmpty()) {
                            item {
                                Button(onClick = { showAssignTeacher = true }, modifier = Modifier.fillMaxWidth().testTag("assign_teacher_button")) {
                                    Text("Assign Teacher to Subject & Batch")
                                }
                            }
                        }
                        items(users, key = { it.uid.ifBlank { it.id } }) { u ->
                            UserManagementCard(
                                user = u,
                                isAdmin = isAdmin,
                                departments = departments,
                                onApprove = { dept -> onUpdateUserRole(u, UserRole.TEACHER, UserStatus.APPROVED, dept) },
                                onReject = { onUpdateUserRole(u, u.parsedRole, UserStatus.REJECTED, null) },
                                onMakeHod = { dept -> onAssignHod(dept, u) },
                                onMakeViewer = { onUpdateUserRole(u, UserRole.VIEWER, UserStatus.APPROVED, null) },
                            )
                        }
                    }
                    if (showAssignTeacher) {
                        AssignTeacherDialog(
                            teachers = users.filter { it.approvedMember },
                            courses = courses,
                            batches = batches,
                            subjects = subjects,
                            onDismiss = { showAssignTeacher = false },
                            onAssign = { t, c, b, sub ->
                                onAssignTeacher(t, c, b, sub)
                                showAssignTeacher = false
                            },
                        )
                    }
                }

                AcademicsTab.AUDIT -> {
                    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                        if (auditLogs.isEmpty()) {
                            item { EmptyStateCard("No audit history yet", "Every mark creation or update appends an immutable audit record here.", Icons.Filled.History) }
                        } else {
                            items(auditLogs, key = { it.id }) { log ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${log.studentName} (${log.studentCode})", style = MaterialTheme.typography.titleSmall)
                                            Text("${log.subjectName} • ${log.examName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            val stamp = if (log.createdAtMs > 0L) fmt.format(Date(log.createdAtMs)) else "Local"
                                            Text("By ${log.changedByName} • $stamp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("${log.previousMark} → ${log.updatedMark}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = NavyPrimary)
                                            Text("${log.previousStatus} → ${log.updatedStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && isAdmin) {
        if (tab == AcademicsTab.STUDENTS) {
            AddStudentDialog(
                departments = departments,
                courses = courses,
                batches = batches,
                onDismiss = { showAddDialog = false },
                onAdd = { d, c, b, code, name, roll ->
                    onAddStudent(d, c, b, code, name, roll)
                    showAddDialog = false
                },
            )
        } else {
            AddStructureDialog(
                departments = departments,
                academicYears = academicYears,
                courses = courses,
                onDismiss = { showAddDialog = false },
                onAddDept = onAddDepartment,
                onAddYear = onAddAcademicYear,
                onAddCourse = onAddCourse,
                onAddBatch = onAddBatch,
                onAddSubject = onAddSubject,
            )
        }
    }
}

@Composable
private fun StructureCard(title: String, items: List<String>) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            if (items.isEmpty()) {
                Text("None added yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                items.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun UserManagementCard(
    user: UserProfile,
    isAdmin: Boolean,
    departments: List<Department>,
    onApprove: (Department?) -> Unit,
    onReject: () -> Unit,
    onMakeHod: (Department) -> Unit,
    onMakeViewer: () -> Unit,
) {
    var selectedDept by remember(departments) { mutableStateOf(departments.firstOrNull { it.id == user.departmentId } ?: departments.firstOrNull()) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(user.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("${user.email} • ${user.phone.ifBlank { "No phone" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                UserStatusPill(user.parsedStatus)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoleBadge(user.parsedRole)
                if (user.departmentName.isNotBlank()) Text(user.departmentName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isAdmin && user.parsedRole != UserRole.ADMIN) {
                if (departments.isNotEmpty()) {
                    DropdownSelector("Assign Dept", departments, selectedDept, { it.name }, { selectedDept = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    if (user.parsedStatus != UserStatus.APPROVED) {
                        Button(onClick = { onApprove(selectedDept) }, colors = ButtonDefaults.buttonColors(containerColor = EmeraldPositive)) {
                            Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve Teacher")
                        }
                    }
                    if (user.parsedStatus == UserStatus.PENDING) {
                        OutlinedButton(onClick = onReject) {
                            Icon(Icons.Filled.Close, null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reject", color = CrimsonAlert)
                        }
                    }
                    if (selectedDept != null) {
                        OutlinedButton(onClick = { onMakeHod(selectedDept!!) }) { Text("Set HOD") }
                    }
                    OutlinedButton(onClick = onMakeViewer) { Text("Set Viewer") }
                }
            }
        }
    }
}

@Composable
private fun AddStudentDialog(
    departments: List<Department>,
    courses: List<Course>,
    batches: List<Batch>,
    onDismiss: () -> Unit,
    onAdd: (Department, Course, Batch, String, String, String) -> Unit,
) {
    var dept by remember { mutableStateOf(departments.firstOrNull()) }
    val availCourses = remember(dept, courses) { courses.filter { it.departmentId == dept?.id }.ifEmpty { courses } }
    var course by remember(availCourses) { mutableStateOf(availCourses.firstOrNull()) }
    val availBatches = remember(course, batches) { batches.filter { it.courseId == course?.id }.ifEmpty { batches } }
    var batch by remember(availBatches) { mutableStateOf(availBatches.firstOrNull()) }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var roll by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Student") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (departments.isEmpty() || courses.isEmpty() || batches.isEmpty()) {
                    Text("Please add a Department, Course, and Batch first in the Courses tab.")
                } else {
                    DropdownSelector("Department", departments, dept, { it.name }, { dept = it })
                    DropdownSelector("Course", availCourses, course, { it.name }, { course = it })
                    DropdownSelector("Batch", availBatches, batch, { it.name }, { batch = it })
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Unique Student ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Student Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = roll, onValueChange = { roll = it }, label = { Text("Roll Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = dept != null && course != null && batch != null && code.trim().length >= 2 && name.trim().length >= 2 && roll.isNotBlank(),
                onClick = { onAdd(dept!!, course!!, batch!!, code, name, roll) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AddStructureDialog(
    departments: List<Department>,
    academicYears: List<AcademicYear>,
    courses: List<Course>,
    onDismiss: () -> Unit,
    onAddDept: (String, String) -> Unit,
    onAddYear: (String) -> Unit,
    onAddCourse: (Department, String, String, Long) -> Unit,
    onAddBatch: (Course, String, String, String) -> Unit,
    onAddSubject: (Course, String, String, String) -> Unit,
) {
    var mode by remember { mutableStateOf("DEPT") }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("Sem 1") }
    var selectedDept by remember { mutableStateOf(departments.firstOrNull()) }
    var selectedCourse by remember { mutableStateOf(courses.firstOrNull()) }
    var selectedYear by remember { mutableStateOf(academicYears.firstOrNull()?.label ?: "2026-27") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Academic Entity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("DEPT" to "Dept", "YEAR" to "Year", "COURSE" to "Course", "BATCH" to "Batch", "SUBJ" to "Subject").forEach { (k, lbl) ->
                        FilterChip(selected = mode == k, onClick = { mode = k; name = ""; code = "" }, label = { Text(lbl) })
                    }
                }
                when (mode) {
                    "DEPT" -> {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Department Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code (e.g. CS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    "YEAR" -> {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Academic Year (e.g. 2026-27)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    "COURSE" -> {
                        DropdownSelector("Department", departments, selectedDept, { it.name }, { selectedDept = it })
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Course Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Course Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    "BATCH" -> {
                        DropdownSelector("Course", courses, selectedCourse, { it.name }, { selectedCourse = it })
                        OutlinedTextField(value = selectedYear, onValueChange = { selectedYear = it }, label = { Text("Academic Year") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Batch Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = extra, onValueChange = { extra = it }, label = { Text("Semester") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    "SUBJ" -> {
                        DropdownSelector("Course", courses, selectedCourse, { it.name }, { selectedCourse = it })
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Subject Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Subject Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = extra, onValueChange = { extra = it }, label = { Text("Semester") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (mode) {
                        "DEPT" -> if (name.trim().length >= 2 && code.isNotBlank()) onAddDept(name, code)
                        "YEAR" -> if (name.trim().length >= 4) onAddYear(name)
                        "COURSE" -> selectedDept?.let { if (name.trim().length >= 2 && code.isNotBlank()) onAddCourse(it, name, code, 3L) }
                        "BATCH" -> selectedCourse?.let { if (name.trim().length >= 2) onAddBatch(it, selectedYear, name, extra) }
                        "SUBJ" -> selectedCourse?.let { if (name.trim().length >= 2 && code.isNotBlank()) onAddSubject(it, name, code, extra) }
                    }
                    onDismiss()
                }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AssignTeacherDialog(
    teachers: List<UserProfile>,
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onAssign: (UserProfile, Course, Batch, Subject) -> Unit,
) {
    var teacher by remember { mutableStateOf(teachers.firstOrNull()) }
    var course by remember { mutableStateOf(courses.firstOrNull()) }
    val availBatches = remember(course, batches) { batches.filter { it.courseId == course?.id }.ifEmpty { batches } }
    val availSubjects = remember(course, subjects) { subjects.filter { it.courseId == course?.id }.ifEmpty { subjects } }
    var batch by remember(availBatches) { mutableStateOf(availBatches.firstOrNull()) }
    var subject by remember(availSubjects) { mutableStateOf(availSubjects.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Teacher") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DropdownSelector("Teacher", teachers, teacher, { "${it.name} (${it.role})" }, { teacher = it })
                DropdownSelector("Course", courses, course, { it.name }, { course = it })
                DropdownSelector("Batch", availBatches, batch, { it.name }, { batch = it })
                DropdownSelector("Subject", availSubjects, subject, { it.name }, { subject = it })
            }
        },
        confirmButton = {
            Button(
                enabled = teacher != null && course != null && batch != null && subject != null,
                onClick = { onAssign(teacher!!, course!!, batch!!, subject!!) },
            ) { Text("Assign") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
