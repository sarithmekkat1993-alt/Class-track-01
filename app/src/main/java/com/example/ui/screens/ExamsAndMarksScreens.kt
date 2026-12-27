package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.analytics.AnalyticsEngine
import com.example.data.model.Batch
import com.example.data.model.Course
import com.example.data.model.ExamStatus
import com.example.data.model.ExamType
import com.example.data.model.Examination
import com.example.data.model.Mark
import com.example.data.model.MarkStatus
import com.example.data.model.Student
import com.example.data.model.Subject
import com.example.data.model.SyncState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.DropdownSelector
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MarkStatusPill
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.performanceColor
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnEmeraldContainer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExamsListScreen(
    profile: UserProfile,
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    exams: List<Examination>,
    onCreateExam: (Course, Batch, Subject, String, ExamType, String, Double, Double, Boolean) -> Unit,
    onOpenExamMarks: (Examination) -> Unit,
) {
    val s = LocalAppStrings.current
    var showCreate by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf<ExamStatus?>(null) }

    val canCreate = profile.parsedRole == UserRole.ADMIN || profile.parsedRole == UserRole.TEACHER
    val filtered = remember(exams, search, filterStatus) {
        exams.filter {
            (filterStatus == null || it.parsedStatus == filterStatus) &&
                (search.isBlank() || it.name.contains(search, true) || it.subjectName.contains(search, true) || it.batchName.contains(search, true))
        }
    }

    Scaffold(
        floatingActionButton = {
            if (canCreate && courses.isNotEmpty() && batches.isNotEmpty() && subjects.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showCreate = true },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_exam_fab"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = s.createExam)
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding).background(MaterialTheme.colorScheme.background),
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(s.search) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("exam_search_input"),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(selected = filterStatus == null, onClick = { filterStatus = null }, label = { Text(s.all) })
                    FilterChip(selected = filterStatus == ExamStatus.IN_PROGRESS, onClick = { filterStatus = ExamStatus.IN_PROGRESS }, label = { Text("Active") })
                    FilterChip(selected = filterStatus == ExamStatus.SUBMITTED, onClick = { filterStatus = ExamStatus.SUBMITTED }, label = { Text("Submitted") })
                    FilterChip(selected = filterStatus == ExamStatus.LOCKED, onClick = { filterStatus = ExamStatus.LOCKED }, label = { Text("Locked") })
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = s.emptyNoData,
                        description = if (canCreate) "Create an examination for any assigned subject and batch to start entering marks." else "No examinations found for your scope.",
                        icon = Icons.Filled.Assignment,
                    )
                }
            } else {
                items(filtered, key = { it.id }) { exam ->
                    ExamRowCard(exam = exam, onClick = { onOpenExamMarks(exam) })
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showCreate) {
        CreateExamDialog(
            courses = courses,
            batches = batches,
            subjects = subjects,
            onDismiss = { showCreate = false },
            onCreate = { c, b, sub, name, type, date, max, pass, neg ->
                onCreateExam(c, b, sub, name, type, date, max, pass, neg)
                showCreate = false
            },
        )
    }
}

@Composable
private fun ExamRowCard(exam: Examination, onClick: () -> Unit) {
    val pct = (exam.completionFraction * 100f).toInt()
    val statusBg = when (exam.parsedStatus) {
        ExamStatus.SUBMITTED -> EmeraldContainer
        ExamStatus.LOCKED -> MaterialTheme.colorScheme.primaryContainer
        ExamStatus.IN_PROGRESS -> AmberContainer
        ExamStatus.DRAFT -> MaterialTheme.colorScheme.surfaceVariant
    }
    val statusFg = when (exam.parsedStatus) {
        ExamStatus.SUBMITTED -> OnEmeraldContainer
        ExamStatus.LOCKED -> MaterialTheme.colorScheme.onPrimaryContainer
        ExamStatus.IN_PROGRESS -> OnAmberContainer
        ExamStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("exam_card_${exam.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exam.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${exam.subjectName} • ${exam.parsedType.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(shape = RoundedCornerShape(50), color = statusBg) {
                    Text(exam.parsedStatus.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = statusFg, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${exam.batchName} • ${exam.examDate} • Max ${AnalyticsEngine.formatMark(exam.maxMarks)} (Pass ${AnalyticsEngine.formatMark(exam.passMarks)})",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { exam.completionFraction },
                    color = performanceColor(pct.toDouble()),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Text("${exam.enteredCount}/${exam.totalStudents} ($pct%)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
            }
        }
    }
}

@Composable
private fun CreateExamDialog(
    courses: List<Course>,
    batches: List<Batch>,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onCreate: (Course, Batch, Subject, String, ExamType, String, Double, Double, Boolean) -> Unit,
) {
    var selectedCourse by remember { mutableStateOf(courses.firstOrNull()) }
    val availBatches = remember(selectedCourse, batches) { batches.filter { it.courseId == selectedCourse?.id }.ifEmpty { batches } }
    val availSubjects = remember(selectedCourse, subjects) { subjects.filter { it.courseId == selectedCourse?.id }.ifEmpty { subjects } }
    var selectedBatch by remember(availBatches) { mutableStateOf(availBatches.firstOrNull()) }
    var selectedSubject by remember(availSubjects) { mutableStateOf(availSubjects.firstOrNull()) }
    var name by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ExamType.MONTHLY_TEST) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var examDate by remember { mutableStateOf(today) }
    var maxMarksText by remember { mutableStateOf("25") }
    var passMarksText by remember { mutableStateOf("10") }
    var allowNegative by remember { mutableStateOf(false) }

    val maxVal = maxMarksText.toDoubleOrNull() ?: 0.0
    val passVal = passMarksText.toDoubleOrNull() ?: -1.0
    val valid = selectedCourse != null && selectedBatch != null && selectedSubject != null &&
        name.trim().length >= 2 && maxVal in 1.0..1000.0 && passVal in 0.0..maxVal

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Examination") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                DropdownSelector("Course", courses, selectedCourse, { it.name }, { selectedCourse = it })
                DropdownSelector("Batch", availBatches, selectedBatch, { "${it.name} (${it.semester})" }, { selectedBatch = it })
                DropdownSelector("Subject", availSubjects, selectedSubject, { "${it.name} (${it.code})" }, { selectedSubject = it })
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Exam Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DropdownSelector("Exam Type", ExamType.entries, selectedType, { it.label }, { selectedType = it })
                OutlinedTextField(value = examDate, onValueChange = { examDate = it }, label = { Text("Date (yyyy-MM-dd)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxMarksText, onValueChange = { maxMarksText = it }, label = { Text("Max Marks") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = passMarksText, onValueChange = { passMarksText = it }, label = { Text("Pass Marks") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("10", "20", "25", "50", "100").forEach { preset ->
                        FilterChip(
                            selected = maxMarksText == preset,
                            onClick = {
                                maxMarksText = preset
                                passMarksText = (preset.toInt() * 4 / 10).toString()
                            },
                            label = { Text(preset) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowNegative, onCheckedChange = { allowNegative = it })
                    Text("Allow negative marks", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    onCreate(selectedCourse!!, selectedBatch!!, selectedSubject!!, name.trim(), selectedType, examDate.trim(), maxVal, passVal, allowNegative)
                },
                modifier = Modifier.testTag("confirm_create_exam_button"),
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun MarkEntryScreen(
    profile: UserProfile,
    exam: Examination,
    students: List<Student>,
    marks: List<Mark>,
    syncState: SyncState,
    onSaveMark: (Student, Double, Boolean, Boolean, String) -> Unit,
    onUpdateExamStatus: (ExamStatus, Long) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    var tableMode by remember { mutableStateOf(false) }

    val batchStudents = remember(students, exam.batchId) {
        students.filter { it.batchId == exam.batchId && it.active }.sortedBy { it.studentCode }
    }
    val marksByStudent = remember(marks, exam.id) {
        marks.filter { it.examId == exam.id }.associateBy { it.studentId }
    }
    val readOnly = profile.parsedRole == UserRole.VIEWER ||
        (profile.parsedRole == UserRole.HOD) ||
        (exam.parsedStatus == ExamStatus.LOCKED && profile.parsedRole != UserRole.ADMIN)

    val enteredCount = batchStudents.count { marksByStudent.containsKey(it.id) }
    val completionPct = if (batchStudents.isEmpty()) 0f else enteredCount.toFloat() / batchStudents.size.toFloat()

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Top Header
        Surface(color = NavyPrimary, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exam.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${exam.subjectName} • ${exam.batchName} • Max ${AnalyticsEngine.formatMark(exam.maxMarks)}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                    }
                    SyncStatusPill(syncState)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
                    LinearProgressIndicator(
                        progress = { completionPct },
                        color = EmeraldPositive,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("$enteredCount/${batchStudents.size} (${(completionPct * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color.White)
                }
            }
        }

        // Controls Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !tableMode,
                    onClick = { tableMode = false },
                    leadingIcon = { Icon(Icons.Filled.ViewAgenda, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(s.cardView) },
                )
                FilterChip(
                    selected = tableMode,
                    onClick = { tableMode = true },
                    leadingIcon = { Icon(Icons.Filled.TableRows, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(s.tableView) },
                )
            }
            if (!readOnly && profile.parsedRole in listOf(UserRole.ADMIN, UserRole.TEACHER)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (exam.parsedStatus != ExamStatus.SUBMITTED && exam.parsedStatus != ExamStatus.LOCKED) {
                        Button(
                            onClick = { onUpdateExamStatus(ExamStatus.SUBMITTED, batchStudents.size.toLong()) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPositive),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("submit_exam_button"),
                        ) {
                            Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.submitMarks, style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (profile.parsedRole == UserRole.ADMIN && exam.parsedStatus != ExamStatus.LOCKED) {
                        OutlinedButton(
                            onClick = { onUpdateExamStatus(ExamStatus.LOCKED, batchStudents.size.toLong()) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Filled.Lock, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.lockExam, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (batchStudents.isEmpty()) {
            BoxWithEmptyHint()
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (tableMode) 4.dp else 10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(batchStudents, key = { it.id }) { st ->
                    val existing = marksByStudent[st.id]
                    if (tableMode) {
                        TableMarkRow(
                            exam = exam,
                            student = st,
                            existingMark = existing,
                            readOnly = readOnly,
                            onAutoSave = { m, abs, inc, rem -> onSaveMark(st, m, abs, inc, rem) },
                        )
                    } else {
                        CardMarkEntryItem(
                            exam = exam,
                            student = st,
                            existingMark = existing,
                            readOnly = readOnly,
                            onAutoSave = { m, abs, inc, rem -> onSaveMark(st, m, abs, inc, rem) },
                        )
                    }
                }
                item { Spacer(Modifier.height(32.dp)) }
            }
        }
    }
}

@Composable
private fun BoxWithEmptyHint() {
    Column(modifier = Modifier.padding(16.dp)) {
        EmptyStateCard(
            title = "No active students in this batch",
            description = "Ask the College Admin to add students to this batch before entering marks.",
        )
    }
}

@Composable
private fun CardMarkEntryItem(
    exam: Examination,
    student: Student,
    existingMark: Mark?,
    readOnly: Boolean,
    onAutoSave: (Double, Boolean, Boolean, String) -> Unit,
) {
    var scoreText by remember(existingMark?.id, existingMark?.marksObtained) {
        mutableStateOf(
            if (existingMark == null || existingMark.absent || existingMark.incomplete) ""
            else AnalyticsEngine.formatMark(existingMark.marksObtained)
        )
    }
    var absent by remember(existingMark?.id, existingMark?.absent) { mutableStateOf(existingMark?.absent == true) }
    var incomplete by remember(existingMark?.id, existingMark?.incomplete) { mutableStateOf(existingMark?.incomplete == true) }
    var remarks by remember(existingMark?.id, existingMark?.remarks) { mutableStateOf(existingMark?.remarks ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var userEdited by remember { mutableStateOf(false) }

    val parsedScore = scoreText.toDoubleOrNull()
    val livePct = if (absent || incomplete || parsedScore == null) 0.0 else AnalyticsEngine.computeNormalizedPercentage(parsedScore, exam.maxMarks)
    val liveStatus = when {
        absent -> MarkStatus.ABSENT
        incomplete || parsedScore == null -> MarkStatus.INCOMPLETE
        parsedScore >= exam.passMarks -> MarkStatus.PASS
        else -> MarkStatus.FAIL
    }

    // Automatic debounced saving (saves every valid mark entry automatically!)
    LaunchedEffect(scoreText, absent, incomplete, remarks, userEdited) {
        if (!userEdited || readOnly) return@LaunchedEffect
        validationError = null
        if (!absent && !incomplete) {
            if (scoreText.isBlank()) return@LaunchedEffect
            val v = scoreText.toDoubleOrNull()
            if (v == null) { validationError = "Enter a valid number"; return@LaunchedEffect }
            if (v > exam.maxMarks) { validationError = "Cannot exceed ${AnalyticsEngine.formatMark(exam.maxMarks)}"; return@LaunchedEffect }
            if (!exam.allowNegative && v < 0.0) { validationError = "Negative marks disabled"; return@LaunchedEffect }
        }
        delay(650)
        onAutoSave(if (absent || incomplete) 0.0 else (scoreText.toDoubleOrNull() ?: 0.0), absent, incomplete, remarks)
        userEdited = false
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (validationError != null) CrimsonAlert else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(student.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("${student.studentCode} • Roll ${student.rollNumber}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MarkStatusPill(liveStatus)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = scoreText,
                    onValueChange = {
                        scoreText = it
                        absent = false
                        incomplete = false
                        userEdited = true
                    },
                    enabled = !readOnly && !absent && !incomplete,
                    label = { Text("Marks / ${AnalyticsEngine.formatMark(exam.maxMarks)}") },
                    isError = validationError != null,
                    supportingText = validationError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("mark_input_${student.studentCode}"),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        AnalyticsEngine.formatPct(livePct),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        color = if (liveStatus == MarkStatus.PASS) EmeraldPositive else if (liveStatus == MarkStatus.FAIL) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Pass ${AnalyticsEngine.formatMark(exam.passMarks)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = absent,
                    enabled = !readOnly,
                    onClick = { absent = !absent; if (absent) { incomplete = false; scoreText = "" }; userEdited = true },
                    label = { Text("Absent") },
                )
                FilterChip(
                    selected = incomplete,
                    enabled = !readOnly,
                    onClick = { incomplete = !incomplete; if (incomplete) { absent = false; scoreText = "" }; userEdited = true },
                    label = { Text("Incomplete") },
                )
                if (!readOnly) {
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it; userEdited = true },
                        placeholder = { Text("Remarks") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TableMarkRow(
    exam: Examination,
    student: Student,
    existingMark: Mark?,
    readOnly: Boolean,
    onAutoSave: (Double, Boolean, Boolean, String) -> Unit,
) {
    var scoreText by remember(existingMark?.id, existingMark?.marksObtained) {
        mutableStateOf(
            if (existingMark == null || existingMark.absent || existingMark.incomplete) ""
            else AnalyticsEngine.formatMark(existingMark.marksObtained)
        )
    }
    var userEdited by remember { mutableStateOf(false) }
    val parsed = scoreText.toDoubleOrNull()
    val valid = parsed != null && parsed <= exam.maxMarks && (exam.allowNegative || parsed >= 0.0)
    val pct = if (valid && parsed != null) AnalyticsEngine.computeNormalizedPercentage(parsed, exam.maxMarks) else 0.0
    val status = when {
        existingMark?.absent == true -> MarkStatus.ABSENT
        parsed == null -> MarkStatus.INCOMPLETE
        parsed >= exam.passMarks -> MarkStatus.PASS
        else -> MarkStatus.FAIL
    }

    LaunchedEffect(scoreText, userEdited) {
        if (!userEdited || readOnly || !valid || parsed == null) return@LaunchedEffect
        delay(650)
        onAutoSave(parsed, false, false, existingMark?.remarks ?: "")
        userEdited = false
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (scoreText.isNotBlank() && !valid) CrimsonAlert else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Column(modifier = Modifier.weight(1.3f)) {
                Text(student.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(student.studentCode, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedTextField(
                value = scoreText,
                onValueChange = { scoreText = it; userEdited = true },
                enabled = !readOnly,
                singleLine = true,
                placeholder = { Text("/${AnalyticsEngine.formatMark(exam.maxMarks)}") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(86.dp),
            )
            Text(
                if (parsed != null && valid) AnalyticsEngine.formatPct(pct) else "--",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                color = if (status == MarkStatus.PASS) EmeraldPositive else if (status == MarkStatus.FAIL) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(50.dp),
            )
            MarkStatusPill(status)
        }
    }
}
