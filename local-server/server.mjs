import http from "node:http";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = parseInt(process.env.PORT || "8080", 10);
const HOST = process.env.HOST || "0.0.0.0";
const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, "data"));
const DB_FILE = path.join(DATA_DIR, "classtrack-db.json");
const SECRET_FILE = path.join(DATA_DIR, "server-secret.key");
const BACKUP_DIR = path.join(DATA_DIR, "backups");

const DEFAULT_INST_ID = "dac_pattambi";
const MAX_BODY_BYTES = 5 * 1024 * 1024;
const TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000;

function ensureDirs() {
  if (!fs.existsSync(DATA_DIR)) fs.mkdirSync(DATA_DIR, { recursive: true });
  if (!fs.existsSync(BACKUP_DIR)) fs.mkdirSync(BACKUP_DIR, { recursive: true });
}

function loadOrCreateSecret() {
  ensureDirs();
  if (fs.existsSync(SECRET_FILE)) {
    return fs.readFileSync(SECRET_FILE, "utf8").trim();
  }
  const secret = crypto.randomBytes(32).toString("hex");
  fs.writeFileSync(SECRET_FILE, secret, { mode: 0o600 });
  return secret;
}

function emptyDb() {
  return {
    institutions: {
      [DEFAULT_INST_ID]: {
        id: DEFAULT_INST_ID,
        name: "Dr. Ambedkar College, Pattambi",
        code: "DAC-PTB",
        location: "Pattambi, Palakkad, Kerala, India",
        ownerUid: "",
        active: true,
        createdAtMs: Date.now(),
        updatedAtMs: Date.now(),
      },
    },
    users: {},
    departments: {},
    academic_years: {},
    courses: {},
    batches: {},
    subjects: {},
    teacher_assignments: {},
    students: {},
    examinations: {},
    marks: {},
    mark_audit_logs: {},
  };
}

function loadDb() {
  ensureDirs();
  if (!fs.existsSync(DB_FILE)) return emptyDb();
  try {
    const raw = JSON.parse(fs.readFileSync(DB_FILE, "utf8"));
    return { ...emptyDb(), ...raw };
  } catch {
    return emptyDb();
  }
}

function persistDb(db) {
  ensureDirs();
  const tmp = `${DB_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(db, null, 2), "utf8");
  fs.renameSync(tmp, DB_FILE);
}

function hashPassword(password) {
  const salt = crypto.randomBytes(16).toString("hex");
  const hash = crypto.scryptSync(password, salt, 64).toString("hex");
  return `${salt}:${hash}`;
}

function verifyPassword(password, stored) {
  if (!stored || !stored.includes(":")) return false;
  const [salt, keyHex] = stored.split(":");
  const derived = crypto.scryptSync(password, salt, 64);
  const expected = Buffer.from(keyHex, "hex");
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

function signToken(payload, secret) {
  const body = Buffer.from(JSON.stringify({ ...payload, exp: Date.now() + TOKEN_TTL_MS })).toString("base64url");
  const sig = crypto.createHmac("sha256", secret).update(body).digest("base64url");
  return `${body}.${sig}`;
}

function verifyToken(token, secret) {
  if (!token || !token.includes(".")) return null;
  const [body, sig] = token.split(".");
  const expected = crypto.createHmac("sha256", secret).update(body).digest("base64url");
  const sigBuf = Buffer.from(sig);
  const expBuf = Buffer.from(expected);
  if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) return null;
  try {
    const data = JSON.parse(Buffer.from(body, "base64url").toString("utf8"));
    if (!data.exp || data.exp < Date.now()) return null;
    return data;
  } catch {
    return null;
  }
}

function publicUser(u) {
  if (!u) return null;
  const { passwordHash: _removed, ...safe } = u;
  return safe;
}

function sanitizeId(raw) {
  const s = String(raw || "").trim();
  if (!s || s.length > 160 || !/^[a-zA-Z0-9_\-]+$/.test(s)) return null;
  return s;
}

function sendJson(res, status, data) {
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
  });
  res.end(JSON.stringify(data));
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(new Error("Payload too large"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        const text = Buffer.concat(chunks).toString("utf8").trim();
        resolve(text ? JSON.parse(text) : {});
      } catch {
        reject(new Error("Invalid JSON body"));
      }
    });
    req.on("error", reject);
  });
}

function computeMarkStatus(marksObtained, passMarks, absent, incomplete) {
  if (absent) return "ABSENT";
  if (incomplete) return "INCOMPLETE";
  return marksObtained >= passMarks ? "PASS" : "FAIL";
}

function formatMark(val) {
  return Number.isInteger(val) ? String(val) : Number(val).toFixed(1);
}

function filterSnapshotForUser(db, user) {
  const instId = user.institutionId || DEFAULT_INST_ID;
  const role = user.role;
  const uid = user.uid;
  const deptId = user.departmentId || "";

  const values = (col) => Object.values(db[col] || {});
  const byInst = (col) => values(col).filter((r) => r.institutionId === instId);

  if (role === "ADMIN") {
    return {
      institutions: values("institutions"),
      users: values("users").map(publicUser),
      departments: byInst("departments"),
      academic_years: byInst("academic_years"),
      courses: byInst("courses"),
      batches: byInst("batches"),
      subjects: byInst("subjects"),
      teacher_assignments: byInst("teacher_assignments"),
      students: byInst("students"),
      examinations: byInst("examinations"),
      marks: byInst("marks"),
      mark_audit_logs: byInst("mark_audit_logs"),
    };
  }

  if (role === "HOD") {
    return {
      institutions: values("institutions").filter((i) => i.id === instId),
      users: values("users").filter((u) => u.departmentId === deptId || u.uid === uid).map(publicUser),
      departments: byInst("departments"),
      academic_years: byInst("academic_years"),
      courses: byInst("courses").filter((c) => c.departmentId === deptId),
      batches: byInst("batches").filter((b) => b.departmentId === deptId),
      subjects: byInst("subjects").filter((s) => s.departmentId === deptId),
      teacher_assignments: byInst("teacher_assignments").filter((a) => a.departmentId === deptId),
      students: byInst("students").filter((s) => s.departmentId === deptId),
      examinations: byInst("examinations").filter((e) => e.departmentId === deptId),
      marks: byInst("marks").filter((m) => m.departmentId === deptId),
      mark_audit_logs: byInst("mark_audit_logs").filter((l) => l.departmentId === deptId),
    };
  }

  if (role === "TEACHER") {
    return {
      institutions: values("institutions").filter((i) => i.id === instId),
      users: [publicUser(user)],
      departments: byInst("departments"),
      academic_years: byInst("academic_years"),
      courses: byInst("courses"),
      batches: byInst("batches"),
      subjects: byInst("subjects").filter((s) => (s.assignedTeacherUids || []).includes(uid)),
      teacher_assignments: byInst("teacher_assignments").filter((a) => a.teacherUid === uid),
      students: byInst("students").filter((s) => (s.assignedTeacherUids || []).includes(uid)),
      examinations: byInst("examinations").filter(
        (e) => e.createdByUid === uid || (e.authorizedTeacherUids || []).includes(uid)
      ),
      marks: byInst("marks").filter(
        (m) => m.enteredByUid === uid || (m.authorizedTeacherUids || []).includes(uid)
      ),
      mark_audit_logs: byInst("mark_audit_logs").filter((l) => l.changedByUid === uid),
    };
  }

  // VIEWER: read-only, no PII user list, no audit logs
  return {
    institutions: values("institutions").filter((i) => i.id === instId),
    users: [publicUser(user)],
    departments: byInst("departments"),
    academic_years: byInst("academic_years"),
    courses: byInst("courses"),
    batches: byInst("batches"),
    subjects: byInst("subjects"),
    teacher_assignments: [],
    students: byInst("students"),
    examinations: byInst("examinations"),
    marks: byInst("marks"),
    mark_audit_logs: [],
  };
}

export function createClassTrackServer() {
  const SECRET = loadOrCreateSecret();
  const db = loadDb();

  function getAuthUser(req) {
    const auth = req.headers.authorization || "";
    if (!auth.startsWith("Bearer ")) return null;
    const token = auth.slice(7).trim();
    const payload = verifyToken(token, SECRET);
    if (!payload || !payload.uid) return null;
    return db.users[payload.uid] || null;
  }

  function applyMarkSave(user, payload) {
    const examId = sanitizeId(payload.examId);
    const studentId = sanitizeId(payload.studentId);
    if (!examId || !studentId) return { status: 400, error: "Invalid examId or studentId" };
    const exam = db.examinations[examId];
    const student = db.students[studentId];
    if (!exam || !student) return { status: 404, error: "Examination or student not found" };

    const isAdmin = user.role === "ADMIN" && user.status === "APPROVED";
    const isTeacher =
      user.role === "TEACHER" &&
      user.status === "APPROVED" &&
      (exam.createdByUid === user.uid || (exam.authorizedTeacherUids || []).includes(user.uid));

    if (!isAdmin && !isTeacher) return { status: 403, error: "Not authorized to enter marks for this exam" };
    if (exam.status === "LOCKED" && !isAdmin) return { status: 403, error: "Examination is locked" };

    const absent = Boolean(payload.absent);
    const incomplete = Boolean(payload.incomplete);
    const rawMarks = absent || incomplete ? 0 : Number(payload.marksObtained);
    if (!Number.isFinite(rawMarks)) return { status: 400, error: "Invalid marks value" };
    if (!absent && !incomplete) {
      if (rawMarks > exam.maxMarks) return { status: 400, error: `Marks cannot exceed ${exam.maxMarks}` };
      if (!exam.allowNegative && rawMarks < 0) return { status: 400, error: "Negative marks are not allowed" };
    }

    const markId = `${examId}_${studentId}`;
    const existing = db.marks[markId];
    const prevMarkStr = existing
      ? existing.absent ? "ABSENT" : existing.incomplete ? "INCOMPLETE" : formatMark(existing.marksObtained)
      : "NONE";
    const updatedMarkStr = absent ? "ABSENT" : incomplete ? "INCOMPLETE" : formatMark(rawMarks);
    const status = computeMarkStatus(rawMarks, exam.passMarks, absent, incomplete);
    const pct = absent || incomplete || exam.maxMarks <= 0
      ? 0
      : Math.max(-100, Math.min(100, (rawMarks / exam.maxMarks) * 100));
    const now = Date.now();
    const authUids = Array.from(new Set([...(exam.authorizedTeacherUids || []), user.uid])).slice(0, 50);

    db.marks[markId] = {
      id: markId,
      institutionId: exam.institutionId,
      departmentId: exam.departmentId,
      courseId: exam.courseId,
      batchId: exam.batchId,
      subjectId: exam.subjectId,
      subjectName: exam.subjectName,
      academicYear: exam.academicYear,
      examId: exam.id,
      examName: exam.name,
      examDate: exam.examDate,
      examType: exam.examType,
      examLocked: exam.status === "LOCKED",
      studentId: student.id,
      studentCode: student.studentCode,
      studentName: student.name,
      marksObtained: rawMarks,
      maxMarks: exam.maxMarks,
      passMarks: exam.passMarks,
      allowNegative: exam.allowNegative,
      percentage: pct,
      status,
      absent,
      incomplete,
      remarks: String(payload.remarks || "").slice(0, 240),
      enteredByUid: user.uid,
      enteredByName: user.name,
      authorizedTeacherUids: authUids,
      createdAtMs: existing ? existing.createdAtMs : now,
      updatedAtMs: now,
    };

    // Append-only immutable audit log
    const logId = `log_${crypto.randomBytes(10).toString("hex")}`;
    db.mark_audit_logs[logId] = {
      id: logId,
      institutionId: exam.institutionId,
      departmentId: exam.departmentId,
      examId: exam.id,
      examName: exam.name,
      subjectId: exam.subjectId,
      subjectName: exam.subjectName,
      studentId: student.id,
      studentCode: student.studentCode,
      studentName: student.name,
      previousMark: prevMarkStr,
      updatedMark: updatedMarkStr,
      previousStatus: existing ? existing.status : "NONE",
      updatedStatus: status,
      changedByUid: user.uid,
      changedByName: user.name,
      createdAtMs: now,
    };

    const enteredCount = Object.values(db.marks).filter((m) => m.examId === exam.id).length;
    const totalStudents = Object.values(db.students).filter((s) => s.batchId === exam.batchId && s.active).length;
    exam.enteredCount = enteredCount;
    exam.totalStudents = Math.max(totalStudents, enteredCount);
    if (exam.status === "DRAFT") exam.status = "IN_PROGRESS";
    exam.updatedAtMs = now;

    return { status: 200, mark: db.marks[markId], auditLog: db.mark_audit_logs[logId], exam };
  }

  const server = http.createServer(async (req, res) => {
    if (req.method === "OPTIONS") {
      sendJson(res, 204, {});
      return;
    }

    const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
    const route = url.pathname;

    try {
      // Health check (public within Local VPN / LAN)
      if (req.method === "GET" && route === "/api/health") {
        sendJson(res, 200, {
          ok: true,
          app: "CLASS TRACK Local Server",
          version: "1.0.0",
          institution: db.institutions[DEFAULT_INST_ID]?.name || "Dr. Ambedkar College, Pattambi",
          needsSetup: Object.keys(db.users).length === 0,
          counts: {
            users: Object.keys(db.users).length,
            students: Object.keys(db.students).length,
            examinations: Object.keys(db.examinations).length,
            marks: Object.keys(db.marks).length,
          },
        });
        return;
      }

      // First-time Admin setup (ONLY allowed when 0 users exist)
      if (req.method === "POST" && route === "/api/auth/setup") {
        if (Object.keys(db.users).length > 0) {
          sendJson(res, 409, { error: "Admin already configured. Please sign in instead." });
          return;
        }
        const body = await readJsonBody(req);
        const name = String(body.name || "").trim();
        const email = String(body.email || "").trim().toLowerCase();
        const phone = String(body.phone || "").trim();
        const password = String(body.password || "");
        if (name.length < 2 || !email.includes("@") || password.length < 6) {
          sendJson(res, 400, { error: "Provide valid name, email, and password (min 6 chars)." });
          return;
        }
        const uid = `usr_admin_${crypto.randomBytes(6).toString("hex")}`;
        const now = Date.now();
        db.users[uid] = {
          uid,
          name,
          email,
          phone,
          role: "ADMIN",
          status: "APPROVED",
          institutionId: DEFAULT_INST_ID,
          departmentId: "",
          departmentName: "",
          language: body.language === "ml" ? "ml" : "en",
          passwordHash: hashPassword(password),
          createdAtMs: now,
          updatedAtMs: now,
        };
        db.institutions[DEFAULT_INST_ID].ownerUid = uid;
        persistDb(db);
        const token = signToken({ uid, role: "ADMIN" }, SECRET);
        sendJson(res, 201, { token, user: publicUser(db.users[uid]) });
        return;
      }

      // Teacher self-registration (ALWAYS starts as TEACHER + PENDING)
      if (req.method === "POST" && route === "/api/auth/register") {
        const body = await readJsonBody(req);
        const name = String(body.name || "").trim();
        const email = String(body.email || "").trim().toLowerCase();
        const phone = String(body.phone || "").trim();
        const password = String(body.password || "");
        if (name.length < 2 || !email.includes("@") || password.length < 6) {
          sendJson(res, 400, { error: "Valid name, email, and password (min 6 chars) are required." });
          return;
        }
        const dup = Object.values(db.users).find((u) => u.email === email);
        if (dup) {
          sendJson(res, 409, { error: "An account with this email already exists." });
          return;
        }
        const uid = `usr_${crypto.randomBytes(8).toString("hex")}`;
        const now = Date.now();
        db.users[uid] = {
          uid,
          name,
          email,
          phone,
          role: "TEACHER",
          status: "PENDING",
          institutionId: DEFAULT_INST_ID,
          departmentId: "",
          departmentName: "",
          language: body.language === "ml" ? "ml" : "en",
          passwordHash: hashPassword(password),
          createdAtMs: now,
          updatedAtMs: now,
        };
        persistDb(db);
        const token = signToken({ uid, role: "TEACHER" }, SECRET);
        sendJson(res, 201, { token, user: publicUser(db.users[uid]) });
        return;
      }

      // Login
      if (req.method === "POST" && route === "/api/auth/login") {
        const body = await readJsonBody(req);
        const email = String(body.email || "").trim().toLowerCase();
        const password = String(body.password || "");
        const user = Object.values(db.users).find((u) => u.email === email);
        if (!user || !verifyPassword(password, user.passwordHash)) {
          sendJson(res, 401, { error: "Invalid email or password." });
          return;
        }
        const token = signToken({ uid: user.uid, role: user.role }, SECRET);
        sendJson(res, 200, { token, user: publicUser(user) });
        return;
      }

      // All endpoints below require Bearer auth
      const authUser = getAuthUser(req);
      if (!authUser) {
        sendJson(res, 401, { error: "Authentication required." });
        return;
      }

      if (req.method === "GET" && route === "/api/auth/me") {
        sendJson(res, 200, { user: publicUser(authUser) });
        return;
      }

      if (req.method === "GET" && route === "/api/sync/snapshot") {
        if (authUser.status !== "APPROVED") {
          sendJson(res, 200, { user: publicUser(authUser), approved: false, data: null });
          return;
        }
        sendJson(res, 200, {
          user: publicUser(authUser),
          approved: true,
          syncedAtMs: Date.now(),
          data: filterSnapshotForUser(db, authUser),
        });
        return;
      }

      if (req.method === "POST" && route === "/api/marks/save") {
        const body = await readJsonBody(req);
        const result = applyMarkSave(authUser, body);
        if (result.status !== 200) {
          sendJson(res, result.status, { error: result.error });
          return;
        }
        persistDb(db);
        sendJson(res, 200, result);
        return;
      }

      // Generic RBAC-enforced push sync for offline-queued actions
      if (req.method === "POST" && route === "/api/sync/push") {
        if (authUser.status !== "APPROVED") {
          sendJson(res, 403, { error: "Account awaiting Admin approval." });
          return;
        }
        const body = await readJsonBody(req);
        const ops = Array.isArray(body.operations) ? body.operations : [];
        const isAdmin = authUser.role === "ADMIN";
        const isTeacher = authUser.role === "TEACHER";
        const applied = [];
        const rejected = [];

        for (const op of ops) {
          const { entity, action, record } = op || {};
          if (!record || typeof record !== "object") {
            rejected.push({ entity, error: "Invalid record" });
            continue;
          }
          if (entity === "mark_audit_logs" && action !== "CREATE") {
            rejected.push({ entity, error: "Audit logs are immutable" });
            continue;
          }
          if (entity === "marks") {
            const resMark = applyMarkSave(authUser, record);
            if (resMark.status === 200) applied.push({ entity, id: resMark.mark.id });
            else rejected.push({ entity, error: resMark.error });
            continue;
          }
          if (entity === "users" && record.uid === authUser.uid && action === "UPDATE_SELF") {
            db.users[authUser.uid].name = String(record.name || authUser.name).slice(0, 120);
            db.users[authUser.uid].phone = String(record.phone || authUser.phone).slice(0, 24);
            db.users[authUser.uid].language = record.language === "ml" ? "ml" : "en";
            db.users[authUser.uid].updatedAtMs = Date.now();
            applied.push({ entity, id: authUser.uid });
            continue;
          }
          if (entity === "users" && isAdmin) {
            const target = db.users[record.uid];
            if (!target) { rejected.push({ entity, error: "User not found" }); continue; }
            target.role = ["ADMIN", "HOD", "TEACHER", "VIEWER"].includes(record.role) ? record.role : target.role;
            target.status = ["PENDING", "APPROVED", "REJECTED", "INACTIVE"].includes(record.status) ? record.status : target.status;
            target.departmentId = String(record.departmentId ?? target.departmentId);
            target.departmentName = String(record.departmentName ?? target.departmentName);
            target.updatedAtMs = Date.now();
            applied.push({ entity, id: target.uid });
            continue;
          }
          if (entity === "examinations" && (isAdmin || isTeacher)) {
            const id = sanitizeId(record.id);
            if (!id) { rejected.push({ entity, error: "Invalid exam ID" }); continue; }
            const existing = db.examinations[id];
            if (existing && !isAdmin) {
              const allowed = existing.createdByUid === authUser.uid || (existing.authorizedTeacherUids || []).includes(authUser.uid);
              if (!allowed || existing.status === "LOCKED") {
                rejected.push({ entity, error: "Not authorized to modify exam" });
                continue;
              }
            }
            const now = Date.now();
            db.examinations[id] = {
              ...record,
              id,
              institutionId: record.institutionId || DEFAULT_INST_ID,
              createdByUid: existing ? existing.createdByUid : authUser.uid,
              createdAtMs: existing ? existing.createdAtMs : (record.createdAtMs || now),
              updatedAtMs: now,
            };
            applied.push({ entity, id });
            continue;
          }
          const adminCollections = new Set([
            "departments",
            "academic_years",
            "courses",
            "batches",
            "subjects",
            "teacher_assignments",
            "students",
          ]);
          if (adminCollections.has(entity) && isAdmin) {
            const id = sanitizeId(record.id);
            if (!id) { rejected.push({ entity, error: "Invalid document ID" }); continue; }
            const existing = db[entity][id];
            const now = Date.now();
            db[entity][id] = {
              ...record,
              id,
              institutionId: record.institutionId || DEFAULT_INST_ID,
              createdAtMs: existing ? existing.createdAtMs : (record.createdAtMs || now),
              updatedAtMs: now,
            };
            applied.push({ entity, id });
            continue;
          }
          rejected.push({ entity, error: "Forbidden for current role" });
        }

        if (applied.length > 0) persistDb(db);
        sendJson(res, 200, { applied, rejected, syncedAtMs: Date.now() });
        return;
      }

      if (req.method === "POST" && route === "/api/admin/backup") {
        if (authUser.role !== "ADMIN" || authUser.status !== "APPROVED") {
          sendJson(res, 403, { error: "Admin role required for backups." });
          return;
        }
        const stamp = new Date().toISOString().replace(/[:.]/g, "-");
        const backupFile = path.join(BACKUP_DIR, `classtrack-backup-${stamp}.json`);
        fs.writeFileSync(backupFile, JSON.stringify(db, null, 2), "utf8");
        sendJson(res, 200, { ok: true, backupFile: path.basename(backupFile), createdAtMs: Date.now() });
        return;
      }

      sendJson(res, 404, { error: `Route not found: ${route}` });
    } catch (err) {
      sendJson(res, 500, { error: err?.message || "Internal server error" });
    }
  });

  return { server, db };
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const { server } = createClassTrackServer();
  server.listen(PORT, HOST, () => {
    console.log(`CLASS TRACK Local Server listening on http://${HOST}:${PORT}`);
    console.log(`Data directory: ${DATA_DIR}`);
  });
}
