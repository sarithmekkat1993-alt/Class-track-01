import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "classtrack-srv-"));
process.env.DATA_DIR = tmpDir;

const { createClassTrackServer } = await import("./server.mjs");

let server;
let baseUrl;

async function req(method, route, body, token) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(`${baseUrl}${route}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  return { status: res.status, json: await res.json() };
}

before(async () => {
  const created = createClassTrackServer();
  server = created.server;
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  baseUrl = `http://127.0.0.1:${addr.port}`;
});

after(async () => {
  if (server) await new Promise((resolve) => server.close(resolve));
  fs.rmSync(tmpDir, { recursive: true, force: true });
});

test("Full Local VPN lifecycle: admin setup, RBAC, mark validation, audit log, and backup", async () => {
  const health = await req("GET", "/api/health");
  assert.equal(health.status, 200);
  assert.equal(health.json.needsSetup, true);

  // 1. Bootstrap Super Admin
  const setup = await req("POST", "/api/auth/setup", {
    name: "College Admin",
    email: "admin@dac.local",
    phone: "9999999999",
    password: "StrongPassword123",
  });
  assert.equal(setup.status, 201);
  const adminToken = setup.json.token;

  // Second setup must fail
  const setup2 = await req("POST", "/api/auth/setup", {
    name: "Attacker",
    email: "hacker@dac.local",
    password: "password123",
  });
  assert.equal(setup2.status, 409);

  // 2. Teacher self-registers -> MUST start PENDING
  const reg = await req("POST", "/api/auth/register", {
    name: "Anitha Nair",
    email: "anitha@dac.local",
    phone: "8888888888",
    password: "TeacherPassword1",
    role: "ADMIN", // Attempted escalation must be ignored
  });
  assert.equal(reg.status, 201);
  assert.equal(reg.json.user.role, "TEACHER");
  assert.equal(reg.json.user.status, "PENDING");
  const teacherToken = reg.json.token;
  const teacherUid = reg.json.user.uid;

  // Pending teacher cannot push data
  const deniedPush = await req("POST", "/api/sync/push", { operations: [] }, teacherToken);
  assert.equal(deniedPush.status, 403);

  // 3. Admin creates dept, student, exam, and approves teacher
  const push = await req("POST", "/api/sync/push", {
    operations: [
      { entity: "departments", action: "UPSERT", record: { id: "dept_cs", name: "Computer Science", code: "CS", hodUid: "", hodName: "", active: true } },
      { entity: "users", action: "UPDATE", record: { uid: teacherUid, role: "TEACHER", status: "APPROVED", departmentId: "dept_cs", departmentName: "Computer Science" } },
      { entity: "students", action: "UPSERT", record: { id: "st_1", departmentId: "dept_cs", departmentName: "Computer Science", courseId: "c1", courseName: "BSc CS", batchId: "b1", batchName: "2025-28 A", academicYear: "2026-27", studentCode: "DAC001", name: "Arun Menon", rollNumber: "1", assignedTeacherUids: [teacherUid], active: true } },
      { entity: "examinations", action: "UPSERT", record: { id: "ex_1", departmentId: "dept_cs", courseId: "c1", courseName: "BSc CS", batchId: "b1", batchName: "2025-28 A", subjectId: "sub_1", subjectName: "Data Structures", academicYear: "2026-27", name: "Monthly Test 1", examType: "MONTHLY_TEST", examDate: "2026-12-20", maxMarks: 25, passMarks: 10, allowNegative: false, status: "DRAFT", enteredCount: 0, totalStudents: 1, authorizedTeacherUids: [teacherUid] } },
    ],
  }, adminToken);
  assert.equal(push.status, 200);
  assert.equal(push.json.applied.length, 4);

  // 4. Teacher saves valid mark -> audit log auto-appended
  const validMark = await req("POST", "/api/marks/save", {
    examId: "ex_1",
    studentId: "st_1",
    marksObtained: 22.5,
    absent: false,
    incomplete: false,
    remarks: "Good work",
  }, teacherToken);
  assert.equal(validMark.status, 200);
  assert.equal(validMark.json.mark.percentage, 90);
  assert.equal(validMark.json.mark.status, "PASS");
  assert.equal(validMark.json.auditLog.updatedMark, "22.5");

  // 5. Reject mark > maxMarks and negative marks
  const overMax = await req("POST", "/api/marks/save", { examId: "ex_1", studentId: "st_1", marksObtained: 30 }, teacherToken);
  assert.equal(overMax.status, 400);
  const negMark = await req("POST", "/api/marks/save", { examId: "ex_1", studentId: "st_1", marksObtained: -5 }, teacherToken);
  assert.equal(negMark.status, 400);

  // 6. Snapshot contains immutable audit log
  const snap = await req("GET", "/api/sync/snapshot", null, adminToken);
  assert.equal(snap.status, 200);
  assert.equal(snap.json.data.mark_audit_logs.length, 1);

  // 7. Teacher cannot trigger backup; Admin can
  const teacherBackup = await req("POST", "/api/admin/backup", {}, teacherToken);
  assert.equal(teacherBackup.status, 403);
  const adminBackup = await req("POST", "/api/admin/backup", {}, adminToken);
  assert.equal(adminBackup.status, 200);
});
