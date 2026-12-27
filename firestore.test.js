const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const INST_ID = "dac_pattambi";
const DEPT_CS = "dept_cs";
const DEPT_COMM = "dept_comm";
const ADMIN_UID = "admin_uid_1";
const HOD_CS_UID = "hod_cs_uid_1";
const TEACHER_CS_UID = "teacher_cs_uid_1";
const TEACHER_OTHER_UID = "teacher_other_uid_2";
const PENDING_UID = "pending_teacher_uid_3";
const VIEWER_UID = "viewer_uid_1";

const pastTs = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

async function seedUsers() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const base = {
      institutionId: INST_ID,
      phone: "9876543210",
      language: "en",
      createdAt: pastTs(60000),
      updatedAt: pastTs(30000),
    };
    await db.collection("users").doc(ADMIN_UID).set({
      ...base, uid: ADMIN_UID, name: "Dr. Admin", email: "sarithmekkat1993@gmail.com", role: "ADMIN", status: "APPROVED", departmentId: "", departmentName: "",
    });
    await db.collection("users").doc(HOD_CS_UID).set({
      ...base, uid: HOD_CS_UID, name: "Prof. HOD CS", email: "hodcs@dac.edu.in", role: "HOD", status: "APPROVED", departmentId: DEPT_CS, departmentName: "Computer Science",
    });
    await db.collection("users").doc(TEACHER_CS_UID).set({
      ...base, uid: TEACHER_CS_UID, name: "Anitha Nair", email: "anitha@dac.edu.in", role: "TEACHER", status: "APPROVED", departmentId: DEPT_CS, departmentName: "Computer Science",
    });
    await db.collection("users").doc(TEACHER_OTHER_UID).set({
      ...base, uid: TEACHER_OTHER_UID, name: "Ramesh K", email: "ramesh@dac.edu.in", role: "TEACHER", status: "APPROVED", departmentId: DEPT_COMM, departmentName: "Commerce",
    });
    await db.collection("users").doc(PENDING_UID).set({
      ...base, uid: PENDING_UID, name: "Pending Teacher", email: "pending@dac.edu.in", role: "TEACHER", status: "PENDING", departmentId: "", departmentName: "",
    });
    await db.collection("users").doc(VIEWER_UID).set({
      ...base, uid: VIEWER_UID, name: "Academic Viewer", email: "viewer@dac.edu.in", role: "VIEWER", status: "APPROVED", departmentId: "", departmentName: "",
    });
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
    await seedUsers();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("students").where("institutionId", "==", INST_ID).get());
  await assertFails(unauth.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("marks").doc("e1_s1").set({ examId: "e1" }));
});

test("Self-registration blocks privilege escalation and allows PENDING teacher signup", async () => {
  const newUid = "new_teacher_99";
  const db = testEnv.authenticatedContext(newUid, { email: "new@dac.edu.in", email_verified: true }).firestore();

  // Forbidden: claiming ADMIN / APPROVED on self-create
  await assertFails(db.collection("users").doc(newUid).set({
    uid: newUid, name: "Hacker", email: "new@dac.edu.in", phone: "9000000000",
    role: "ADMIN", status: "APPROVED", institutionId: INST_ID,
    departmentId: "", departmentName: "", language: "en",
    createdAt: pastTs(), updatedAt: pastTs(),
  }));

  // Allowed: TEACHER + PENDING
  await assertSucceeds(db.collection("users").doc(newUid).set({
    uid: newUid, name: "New Teacher", email: "new@dac.edu.in", phone: "9000000000",
    role: "TEACHER", status: "PENDING", institutionId: INST_ID,
    departmentId: "", departmentName: "", language: "en",
    createdAt: pastTs(), updatedAt: pastTs(),
  }));

  // Forbidden: user trying to self-approve or escalate role
  await assertFails(db.collection("users").doc(newUid).update({
    status: "APPROVED", role: "ADMIN", updatedAt: pastTs(1000),
  }));

  // Allowed: user updating own language preference
  await assertSucceeds(db.collection("users").doc(newUid).update({
    language: "ml", updatedAt: pastTs(1000),
  }));
});

test("PII isolation on users collection and unverified email spoof guard", async () => {
  // Spoofed unverified admin email must NOT get admin access
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: "sarithmekkat1993@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(spoofDb.collection("users").doc(TEACHER_CS_UID).get());

  // Teacher cannot read another teacher's profile (PII)
  const teacherDb = testEnv.authenticatedContext(TEACHER_CS_UID).firestore();
  await assertFails(teacherDb.collection("users").doc(TEACHER_OTHER_UID).get());

  // HOD can read users in own dept only
  const hodDb = testEnv.authenticatedContext(HOD_CS_UID).firestore();
  await assertSucceeds(hodDb.collection("users").doc(TEACHER_CS_UID).get());
  await assertFails(hodDb.collection("users").doc(TEACHER_OTHER_UID).get());
  await assertSucceeds(hodDb.collection("users").where("departmentId", "==", DEPT_CS).get());
  await assertFails(hodDb.collection("users").where("departmentId", "==", DEPT_COMM).get());
});

test("Role-scoped reads for students and examinations align with Kotlin queries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("students").doc("s1").set({
      institutionId: INST_ID, departmentId: DEPT_CS, departmentName: "Computer Science",
      courseId: "c1", courseName: "BSc CS", batchId: "b1", batchName: "2024-27 A",
      academicYear: "2026-27", studentCode: "DAC24CS001", name: "Arun Menon", rollNumber: "1",
      assignedTeacherUids: [TEACHER_CS_UID], active: true, createdAt: pastTs(), updatedAt: pastTs(),
    });
    await db.collection("students").doc("s2").set({
      institutionId: INST_ID, departmentId: DEPT_COMM, departmentName: "Commerce",
      courseId: "c2", courseName: "BCom", batchId: "b2", batchName: "2024-27 B",
      academicYear: "2026-27", studentCode: "DAC24CM001", name: "Maya Nair", rollNumber: "1",
      assignedTeacherUids: [TEACHER_OTHER_UID], active: true, createdAt: pastTs(), updatedAt: pastTs(),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(adminDb.collection("students").where("institutionId", "==", INST_ID).get());

  const hodDb = testEnv.authenticatedContext(HOD_CS_UID).firestore();
  await assertSucceeds(hodDb.collection("students").where("institutionId", "==", INST_ID).where("departmentId", "==", DEPT_CS).get());
  await assertFails(hodDb.collection("students").where("institutionId", "==", INST_ID).get());

  const teacherDb = testEnv.authenticatedContext(TEACHER_CS_UID).firestore();
  await assertSucceeds(teacherDb.collection("students").where("institutionId", "==", INST_ID).where("assignedTeacherUids", "array-contains", TEACHER_CS_UID).get());
  await assertFails(teacherDb.collection("students").doc("s2").get());

  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  await assertSucceeds(viewerDb.collection("students").where("institutionId", "==", INST_ID).get());
  await assertFails(viewerDb.collection("students").doc("s3").set({ name: "Nope" }));
});

test("Mark validation enforces maxMarks, non-negative, authorized teacher, and immutable audit logs", async () => {
  const teacherDb = testEnv.authenticatedContext(TEACHER_CS_UID).firestore();
  const otherDb = testEnv.authenticatedContext(TEACHER_OTHER_UID).firestore();

  const validMark = {
    institutionId: INST_ID, departmentId: DEPT_CS, courseId: "c1", batchId: "b1",
    subjectId: "sub1", subjectName: "Data Structures", academicYear: "2026-27",
    examId: "ex1", examName: "Monthly Test 1", examDate: "2026-12-20", examType: "MONTHLY_TEST",
    examLocked: false, studentId: "s1", studentCode: "DAC24CS001", studentName: "Arun Menon",
    marksObtained: 22.5, maxMarks: 25, passMarks: 10, allowNegative: false,
    percentage: 90.0, status: "PASS", absent: false, incomplete: false, remarks: "",
    enteredByUid: TEACHER_CS_UID, enteredByName: "Anitha Nair",
    authorizedTeacherUids: [TEACHER_CS_UID],
    createdAt: pastTs(5000), updatedAt: pastTs(5000),
  };

  // Valid mark succeeds
  await assertSucceeds(teacherDb.collection("marks").doc("ex1_s1").set(validMark));

  // Exceeding max marks fails
  await assertFails(teacherDb.collection("marks").doc("ex1_s2").set({ ...validMark, studentId: "s2", marksObtained: 30 }));

  // Negative mark when allowNegative == false fails
  await assertFails(teacherDb.collection("marks").doc("ex1_s3").set({ ...validMark, studentId: "s3", marksObtained: -2 }));

  // Extra @DocumentId "id" key fails
  await assertFails(teacherDb.collection("marks").doc("ex1_s4").set({ ...validMark, id: "ex1_s4", studentId: "s4" }));

  // Future timestamp fails
  await assertFails(teacherDb.collection("marks").doc("ex1_s5").set({ ...validMark, studentId: "s5", createdAt: new Date(Date.now() + 60000) }));

  // Unauthorized teacher cannot edit another teacher's mark
  await assertFails(otherDb.collection("marks").doc("ex1_s1").update({ marksObtained: 10, updatedAt: pastTs(1000) }));

  // Authorized teacher can update allowed fields
  await assertSucceeds(teacherDb.collection("marks").doc("ex1_s1").update({
    marksObtained: 24, percentage: 96.0, status: "PASS", updatedAt: pastTs(1000),
  }));

  // Audit log create succeeds, update/delete strictly forbidden even for Admin
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(teacherDb.collection("mark_audit_logs").doc("log1").set({
    institutionId: INST_ID, departmentId: DEPT_CS, examId: "ex1", examName: "Monthly Test 1",
    subjectId: "sub1", subjectName: "Data Structures", studentId: "s1", studentCode: "DAC24CS001",
    studentName: "Arun Menon", previousMark: "22.5", updatedMark: "24.0",
    previousStatus: "PASS", updatedStatus: "PASS",
    changedByUid: TEACHER_CS_UID, changedByName: "Anitha Nair", createdAt: pastTs(1000),
  }));
  await assertFails(adminDb.collection("mark_audit_logs").doc("log1").update({ updatedMark: "0" }));
  await assertFails(adminDb.collection("mark_audit_logs").doc("log1").delete());
});
