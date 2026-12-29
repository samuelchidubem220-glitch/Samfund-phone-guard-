"use strict";

const http = require("node:http");
const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const { DatabaseSync } = require("node:sqlite");

const DEFAULT_PORT = Number(process.env.PORT) || 8080;
const PUBLIC_DIR = path.resolve(__dirname, "public");
const SESSION_SECRET = process.env.SESSION_SECRET || crypto.randomBytes(32).toString("hex");
const SESSION_TTL_MS = 24 * 60 * 60 * 1000;
const PAIRING_TTL_MS = 10 * 60 * 1000;
const MAX_BODY_BYTES = 64 * 1024;
const ONLINE_WINDOW_MS = 5 * 60 * 1000;

const MIME_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".webmanifest": "application/manifest+json; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".svg": "image/svg+xml",
  ".ico": "image/x-icon",
  ".woff2": "font/woff2",
};

function createDatabase(dataDir) {
  fs.mkdirSync(dataDir, { recursive: true });
  const dbPath = path.join(dataDir, "samfund_guard.sqlite");
  const db = new DatabaseSync(dbPath);
  db.exec("PRAGMA journal_mode = WAL;");
  db.exec("PRAGMA foreign_keys = ON;");
  db.exec(`
    CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY,
      full_name TEXT NOT NULL,
      email TEXT NOT NULL UNIQUE,
      phone_number TEXT NOT NULL DEFAULT '',
      emergency_contact_name TEXT NOT NULL DEFAULT '',
      emergency_contact_phone TEXT NOT NULL DEFAULT '',
      password_salt TEXT NOT NULL,
      password_hash TEXT NOT NULL,
      pin_salt TEXT,
      pin_hash TEXT,
      alerts_enabled INTEGER NOT NULL DEFAULT 1,
      history_enabled INTEGER NOT NULL DEFAULT 1,
      low_battery_alerts INTEGER NOT NULL DEFAULT 1,
      created_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY,
      user_id TEXT NOT NULL,
      created_at INTEGER NOT NULL,
      expires_at INTEGER NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
    );

    CREATE TABLE IF NOT EXISTS devices (
      id TEXT PRIMARY KEY,
      user_id TEXT NOT NULL,
      name TEXT NOT NULL,
      manufacturer TEXT NOT NULL DEFAULT '',
      model TEXT NOT NULL DEFAULT '',
      platform TEXT NOT NULL DEFAULT 'Web Browser',
      os_version TEXT NOT NULL DEFAULT '',
      imei_last_four TEXT NOT NULL DEFAULT '',
      status TEXT NOT NULL DEFAULT 'AWAITING_FIX',
      battery_percent INTEGER,
      is_charging INTEGER NOT NULL DEFAULT 0,
      network_type TEXT NOT NULL DEFAULT 'Unknown',
      latitude REAL,
      longitude REAL,
      accuracy_meters REAL,
      has_real_gps_fix INTEGER NOT NULL DEFAULT 0,
      location_source TEXT NOT NULL DEFAULT '',
      last_seen_at INTEGER,
      is_locked INTEGER NOT NULL DEFAULT 0,
      consent_verified INTEGER NOT NULL DEFAULT 0,
      paired_via_code TEXT,
      paired_reporter_user_id TEXT,
      gps_captured_at INTEGER,
      created_at INTEGER NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
    );

    CREATE TABLE IF NOT EXISTS pairing_sessions (
      code TEXT PRIMARY KEY,
      controller_user_id TEXT NOT NULL,
      controller_label TEXT NOT NULL,
      status TEXT NOT NULL DEFAULT 'OPEN',
      claimed_device_id TEXT,
      claimed_device_name TEXT,
      expires_at INTEGER NOT NULL,
      created_at INTEGER NOT NULL,
      FOREIGN KEY (controller_user_id) REFERENCES users(id) ON DELETE CASCADE
    );

    CREATE TABLE IF NOT EXISTS location_history (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id TEXT NOT NULL,
      device_id TEXT NOT NULL,
      device_name TEXT NOT NULL,
      latitude REAL NOT NULL,
      longitude REAL NOT NULL,
      accuracy_meters REAL NOT NULL,
      source TEXT NOT NULL,
      network_type TEXT NOT NULL DEFAULT 'Unknown',
      battery_percent INTEGER,
      recorded_at INTEGER NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
      FOREIGN KEY (device_id) REFERENCES devices(id) ON DELETE CASCADE
    );

    CREATE TABLE IF NOT EXISTS alerts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id TEXT NOT NULL,
      device_id TEXT,
      severity TEXT NOT NULL,
      title TEXT NOT NULL,
      description TEXT NOT NULL,
      is_read INTEGER NOT NULL DEFAULT 0,
      created_at INTEGER NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
    );

    CREATE TABLE IF NOT EXISTS stolen_reports (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id TEXT NOT NULL,
      device_id TEXT NOT NULL,
      device_name TEXT NOT NULL,
      reference_code TEXT NOT NULL UNIQUE,
      incident_date_label TEXT NOT NULL,
      last_seen_area TEXT NOT NULL,
      police_report_number TEXT NOT NULL DEFAULT '',
      contact_phone TEXT NOT NULL,
      details TEXT NOT NULL DEFAULT '',
      status_label TEXT NOT NULL DEFAULT 'Active Recovery Case',
      created_at INTEGER NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
      FOREIGN KEY (device_id) REFERENCES devices(id) ON DELETE CASCADE
    );
  `);
  // Safe additive column migrations for existing databases
  const cols = db.prepare("PRAGMA table_info(devices)").all().map((c) => c.name);
  if (!cols.includes("paired_reporter_user_id")) {
    db.exec("ALTER TABLE devices ADD COLUMN paired_reporter_user_id TEXT;");
  }
  if (!cols.includes("gps_captured_at")) {
    db.exec("ALTER TABLE devices ADD COLUMN gps_captured_at INTEGER;");
  }
  return db;
}

function hashSecret(secret, saltHex) {
  return crypto.scryptSync(String(secret), saltHex, 64).toString("hex");
}

function verifySecret(secret, saltHex, expectedHex) {
  if (!saltHex || !expectedHex) return false;
  const derived = Buffer.from(hashSecret(secret, saltHex), "hex");
  const expected = Buffer.from(expectedHex, "hex");
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

function hashSessionToken(rawToken) {
  return crypto.createHmac("sha256", SESSION_SECRET).update(String(rawToken)).digest("hex");
}

function generatePairingCode() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = crypto.randomBytes(8);
  let code = "";
  for (let i = 0; i < 8; i++) {
    code += alphabet[bytes[i] % alphabet.length];
  }
  return `SF-${code.slice(0, 4)}-${code.slice(4)}`;
}

function cleanText(value, maxLen = 120) {
  if (typeof value !== "string") return "";
  return value.trim().slice(0, maxLen);
}

function isValidEmail(email) {
  return typeof email === "string" && email.length <= 160 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
}

function isValidPin(pin) {
  return typeof pin === "string" && /^\d{4}$/.test(pin);
}

function isValidRealCoords(lat, lng, accuracy) {
  if (typeof lat !== "number" || typeof lng !== "number" || typeof accuracy !== "number") return false;
  if (!Number.isFinite(lat) || !Number.isFinite(lng) || !Number.isFinite(accuracy)) return false;
  if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return false;
  if (lat === 0 && lng === 0) return false;
  if (accuracy <= 0 || accuracy > 50000) return false;
  return true;
}

function computeVerifiedStatus(row, now = Date.now()) {
  if (row.status === "STOLEN") return "STOLEN";
  if (!row.consent_verified) return "CONSENT_REVOKED";
  if (!row.last_seen_at) return "AWAITING_FIX";
  return now - row.last_seen_at <= ONLINE_WINDOW_MS ? "ONLINE" : "OFFLINE";
}

function serializeUser(row) {
  return {
    id: row.id,
    fullName: row.full_name,
    email: row.email,
    phoneNumber: row.phone_number,
    emergencyContactName: row.emergency_contact_name,
    emergencyContactPhone: row.emergency_contact_phone,
    hasCustomPin: Boolean(row.pin_salt && row.pin_hash),
    alertsEnabled: Boolean(row.alerts_enabled),
    historyEnabled: Boolean(row.history_enabled),
    lowBatteryAlerts: Boolean(row.low_battery_alerts),
    createdAt: row.created_at,
  };
}

function serializeDevice(row, now = Date.now(), viewerUserId = null) {
  const hasFix = Boolean(row.has_real_gps_fix) && row.latitude !== null && row.longitude !== null;
  const role = viewerUserId && row.user_id !== viewerUserId && row.paired_reporter_user_id === viewerUserId
    ? "SHARED_REPORTER"
    : "OWNER";
  return {
    id: row.id,
    role,
    name: row.name,
    manufacturer: row.manufacturer,
    model: row.model,
    platform: row.platform,
    osVersion: row.os_version,
    imeiLastFour: row.imei_last_four,
    status: computeVerifiedStatus(row, now),
    batteryPercent: typeof row.battery_percent === "number" ? row.battery_percent : null,
    isCharging: Boolean(row.is_charging),
    networkType: row.network_type,
    latitude: hasFix ? row.latitude : null,
    longitude: hasFix ? row.longitude : null,
    accuracyMeters: hasFix ? row.accuracy_meters : null,
    hasRealGpsFix: hasFix,
    locationSource: row.location_source,
    gpsCapturedAt: hasFix ? (row.gps_captured_at || row.last_seen_at) : null,
    lastSeenAt: row.last_seen_at,
    isLocked: Boolean(row.is_locked),
    remoteLockSupported: false,
    backgroundGpsSupported: false,
    consentVerified: Boolean(row.consent_verified),
    pairedViaCode: row.paired_via_code || null,
    createdAt: row.created_at,
  };
}

function setSecurityHeaders(req, res) {
  res.setHeader(
    "Content-Security-Policy",
    [
      "default-src 'self'",
      "script-src 'self'",
      "style-src 'self' 'unsafe-inline'",
      "img-src 'self' data: https:",
      "frame-src https://maps.google.com https://www.google.com",
      "connect-src 'self'",
      "manifest-src 'self'",
      "worker-src 'self'",
      "object-src 'none'",
      "base-uri 'self'",
      "form-action 'self'",
      "frame-ancestors 'none'",
    ].join("; ")
  );
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
  res.setHeader("Permissions-Policy", "geolocation=(self), camera=(), microphone=()");
  res.setHeader("X-Frame-Options", "DENY");
  const proto = req.headers["x-forwarded-proto"];
  if (proto === "https" || req.socket.encrypted) {
    res.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
  }
}

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "Content-Length": Buffer.byteLength(body),
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(Object.assign(new Error("Payload too large."), { status: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (total === 0) {
        resolve({});
        return;
      }
      try {
        const parsed = JSON.parse(Buffer.concat(chunks).toString("utf8"));
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
          reject(Object.assign(new Error("Invalid JSON body."), { status: 400 }));
          return;
        }
        resolve(parsed);
      } catch {
        reject(Object.assign(new Error("Malformed JSON body."), { status: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function createRateLimiter(maxHits, windowMs) {
  const buckets = new Map();
  return function check(key) {
    const now = Date.now();
    const record = buckets.get(key);
    if (!record || now > record.resetAt) {
      buckets.set(key, { count: 1, resetAt: now + windowMs });
      return true;
    }
    record.count += 1;
    return record.count <= maxHits;
  };
}

function sameOriginAllowed(req) {
  const origin = req.headers.origin;
  if (!origin) return true;
  const configuredOrigin = process.env.APP_ORIGIN;
  if (configuredOrigin && origin === configuredOrigin) return true;
  const host = req.headers["x-forwarded-host"] || req.headers.host;
  if (!host) return false;
  try {
    return new URL(origin).host === host;
  } catch {
    return false;
  }
}

function createApp(options = {}) {
  const dataDir = options.dataDir || process.env.DATA_DIR || path.resolve(__dirname, "data");
  const db = createDatabase(dataDir);
  const authLimiter = createRateLimiter(25, 15 * 60 * 1000);
  const pinLimiter = createRateLimiter(12, 10 * 60 * 1000);

  function addAlert(userId, deviceId, severity, title, description) {
    db.prepare(
      "INSERT INTO alerts (user_id, device_id, severity, title, description, is_read, created_at) VALUES (?, ?, ?, ?, ?, 0, ?)"
    ).run(userId, deviceId || null, severity, title, description, Date.now());
  }

  function authenticate(req) {
    const authHeader = req.headers.authorization || "";
    if (!authHeader.startsWith("Bearer ")) return null;
    const rawToken = authHeader.slice(7).trim();
    if (rawToken.length < 32) return null;
    const tokenHash = hashSessionToken(rawToken);
    const now = Date.now();
    const row = db
      .prepare(
        `SELECT u.*, s.token_hash
         FROM sessions s
         JOIN users u ON u.id = s.user_id
         WHERE s.token_hash = ? AND s.expires_at > ?`
      )
      .get(tokenHash, now);
    if (!row) return null;
    return { user: row, tokenHash };
  }

  function createSession(userId) {
    const rawToken = crypto.randomBytes(32).toString("base64url");
    const tokenHash = hashSessionToken(rawToken);
    const now = Date.now();
    db.prepare("DELETE FROM sessions WHERE expires_at <= ?").run(now);
    db.prepare("INSERT INTO sessions (token_hash, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)").run(
      tokenHash,
      userId,
      now,
      now + SESSION_TTL_MS
    );
    return rawToken;
  }

  function verifyOwnerPinForUser(userRow, rawPin) {
    if (!userRow.pin_salt || !userRow.pin_hash) {
      return { ok: false, status: 403, error: "Create a private 4-digit Owner PIN in Security Settings first." };
    }
    if (!isValidPin(rawPin)) {
      return { ok: false, status: 400, error: "Enter your exact 4-digit Owner PIN." };
    }
    if (!verifySecret(rawPin, userRow.pin_salt, userRow.pin_hash)) {
      return { ok: false, status: 403, error: "Incorrect Owner Verification PIN." };
    }
    return { ok: true };
  }

  function serveStatic(req, res, pathname) {
    const target = pathname === "/" ? "index.html" : pathname.replace(/^\/+/, "");
    if (target.split("/").some((segment) => segment.startsWith("."))) {
      sendJson(res, 404, { error: "Not found." });
      return;
    }
    const resolved = path.resolve(PUBLIC_DIR, target);
    if (resolved !== path.join(PUBLIC_DIR, "index.html") && !resolved.startsWith(PUBLIC_DIR + path.sep)) {
      sendJson(res, 403, { error: "Forbidden." });
      return;
    }
    let filePath = resolved;
    if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
      if (path.extname(pathname)) {
        sendJson(res, 404, { error: "Asset not found." });
        return;
      }
      filePath = path.join(PUBLIC_DIR, "index.html");
    }
    const ext = path.extname(filePath).toLowerCase();
    const contentType = MIME_TYPES[ext] || "application/octet-stream";
    const data = fs.readFileSync(filePath);
    const cacheHeader = ext === ".html" || target === "sw.js" ? "no-cache" : "public, max-age=3600";
    res.writeHead(200, {
      "Content-Type": contentType,
      "Cache-Control": cacheHeader,
      "Content-Length": data.length,
    });
    res.end(data);
  }

  async function handleRequest(req, res) {
    setSecurityHeaders(req, res);
    const parsedUrl = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
    const pathname = parsedUrl.pathname;
    const method = req.method || "GET";
    const clientIp = String(req.headers["x-forwarded-for"] || req.socket.remoteAddress || "local").split(",")[0].trim();

    if (pathname.startsWith("/api/")) {
      if (["POST", "PUT", "PATCH", "DELETE"].includes(method) && !sameOriginAllowed(req)) {
        sendJson(res, 403, { error: "Cross-origin state-changing request rejected." });
        return;
      }
      if (method === "OPTIONS") {
        res.writeHead(204);
        res.end();
        return;
      }

      try {
        if (pathname === "/api/health" && method === "GET") {
          sendJson(res, 200, {
            ok: true,
            app: "SAMFUND PHONE GUARD",
            owner: "SAMFUND GADGETS",
            version: "1.0.0",
            database: "sqlite",
            httpsRequiredForGps: true,
          });
          return;
        }

        if (pathname === "/api/auth/register" && method === "POST") {
          if (!authLimiter(`reg:${clientIp}`)) {
            sendJson(res, 429, { error: "Too many registration attempts. Try again shortly." });
            return;
          }
          const body = await readJsonBody(req);
          const fullName = cleanText(body.fullName, 80);
          const email = cleanText(body.email, 160).toLowerCase();
          const phoneNumber = cleanText(body.phoneNumber, 40);
          const password = typeof body.password === "string" ? body.password : "";
          const ownerPin = typeof body.ownerPin === "string" ? body.ownerPin : "";

          if (fullName.length < 2) {
            sendJson(res, 400, { error: "Please enter your full name." });
            return;
          }
          if (!isValidEmail(email)) {
            sendJson(res, 400, { error: "Please enter a valid email address." });
            return;
          }
          if (password.length < 8) {
            sendJson(res, 400, { error: "Password must be at least 8 characters long." });
            return;
          }
          if (!isValidPin(ownerPin)) {
            sendJson(res, 400, { error: "Choose a private 4-digit Owner Verification PIN." });
            return;
          }
          const existing = db.prepare("SELECT id FROM users WHERE email = ?").get(email);
          if (existing) {
            sendJson(res, 409, { error: "An account with this email already exists." });
            return;
          }

          const userId = `usr_${crypto.randomBytes(12).toString("hex")}`;
          const pwSalt = crypto.randomBytes(16).toString("hex");
          const pwHash = hashSecret(password, pwSalt);
          const pinSalt = crypto.randomBytes(16).toString("hex");
          const pinHash = hashSecret(ownerPin, pinSalt);
          const now = Date.now();

          db.prepare(
            `INSERT INTO users
             (id, full_name, email, phone_number, password_salt, password_hash, pin_salt, pin_hash, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
          ).run(userId, fullName, email, phoneNumber, pwSalt, pwHash, pinSalt, pinHash, now);

          addAlert(
            userId,
            null,
            "INFO",
            "Account Created",
            "Welcome to SAMFUND PHONE GUARD. Register your browser or device to capture your first real GPS fix."
          );

          const token = createSession(userId);
          const userRow = db.prepare("SELECT * FROM users WHERE id = ?").get(userId);
          sendJson(res, 201, { token, user: serializeUser(userRow) });
          return;
        }

        if (pathname === "/api/auth/login" && method === "POST") {
          if (!authLimiter(`login:${clientIp}`)) {
            sendJson(res, 429, { error: "Too many login attempts. Wait before trying again." });
            return;
          }
          const body = await readJsonBody(req);
          const email = cleanText(body.email, 160).toLowerCase();
          const password = typeof body.password === "string" ? body.password : "";
          const userRow = db.prepare("SELECT * FROM users WHERE email = ?").get(email);
          if (!userRow || !verifySecret(password, userRow.password_salt, userRow.password_hash)) {
            sendJson(res, 401, { error: "Invalid email or password." });
            return;
          }
          const token = createSession(userRow.id);
          sendJson(res, 200, { token, user: serializeUser(userRow) });
          return;
        }

        // Everything below requires valid Bearer authentication
        const auth = authenticate(req);
        if (!auth) {
          sendJson(res, 401, { error: "Authentication required. Please sign in." });
          return;
        }
        const user = auth.user;

        if (pathname === "/api/auth/logout" && method === "POST") {
          db.prepare("DELETE FROM sessions WHERE token_hash = ?").run(auth.tokenHash);
          sendJson(res, 200, { ok: true });
          return;
        }

        if (pathname === "/api/auth/me" && method === "GET") {
          sendJson(res, 200, { user: serializeUser(user) });
          return;
        }

        if (pathname === "/api/profile" && method === "PUT") {
          const body = await readJsonBody(req);
          const fullName = cleanText(body.fullName, 80);
          if (fullName.length < 2) {
            sendJson(res, 400, { error: "Full name must be at least 2 characters." });
            return;
          }
          db.prepare(
            `UPDATE users
             SET full_name = ?, phone_number = ?, emergency_contact_name = ?, emergency_contact_phone = ?,
                 alerts_enabled = ?, history_enabled = ?, low_battery_alerts = ?
             WHERE id = ?`
          ).run(
            fullName,
            cleanText(body.phoneNumber, 40),
            cleanText(body.emergencyContactName, 80),
            cleanText(body.emergencyContactPhone, 40),
            body.alertsEnabled === false ? 0 : 1,
            body.historyEnabled === false ? 0 : 1,
            body.lowBatteryAlerts === false ? 0 : 1,
            user.id
          );
          const updated = db.prepare("SELECT * FROM users WHERE id = ?").get(user.id);
          sendJson(res, 200, { user: serializeUser(updated) });
          return;
        }

        if (pathname === "/api/security/pin" && method === "PUT") {
          if (!pinLimiter(`pin:${user.id}:${clientIp}`)) {
            sendJson(res, 429, { error: "Too many PIN attempts. Please wait a few minutes." });
            return;
          }
          const body = await readJsonBody(req);
          const newPin = typeof body.newPin === "string" ? body.newPin : "";
          if (!isValidPin(newPin)) {
            sendJson(res, 400, { error: "New Owner PIN must be exactly 4 digits." });
            return;
          }
          if (user.pin_salt && user.pin_hash) {
            const check = verifyOwnerPinForUser(user, typeof body.currentPin === "string" ? body.currentPin : "");
            if (!check.ok) {
              sendJson(res, check.status, { error: check.error });
              return;
            }
          }
          const pinSalt = crypto.randomBytes(16).toString("hex");
          const pinHash = hashSecret(newPin, pinSalt);
          db.prepare("UPDATE users SET pin_salt = ?, pin_hash = ? WHERE id = ?").run(pinSalt, pinHash, user.id);
          addAlert(user.id, null, "WARNING", "Owner PIN Updated", "Your private 4-digit Owner Verification PIN was changed.");
          sendJson(res, 200, { ok: true, hasCustomPin: true });
          return;
        }

        if (pathname === "/api/security/verify-pin" && method === "POST") {
          if (!pinLimiter(`vpin:${user.id}:${clientIp}`)) {
            sendJson(res, 429, { error: "Too many PIN attempts. Please wait a few minutes." });
            return;
          }
          const body = await readJsonBody(req);
          const check = verifyOwnerPinForUser(user, typeof body.ownerPin === "string" ? body.ownerPin : "");
          if (!check.ok) {
            sendJson(res, check.status, { error: check.error });
            return;
          }
          sendJson(res, 200, { verified: true });
          return;
        }

        if (pathname === "/api/devices" && method === "GET") {
          const rows = db
            .prepare("SELECT * FROM devices WHERE user_id = ? OR paired_reporter_user_id = ? ORDER BY created_at DESC")
            .all(user.id, user.id);
          const now = Date.now();
          sendJson(res, 200, { devices: rows.map((r) => serializeDevice(r, now, user.id)) });
          return;
        }

        if (pathname === "/api/devices/register" && method === "POST") {
          const body = await readJsonBody(req);
          const name = cleanText(body.name, 60);
          const manufacturer = cleanText(body.manufacturer, 40) || "Unknown";
          const model = cleanText(body.model, 60) || "Browser Device";
          const platform = cleanText(body.platform, 40) || "Web Browser";
          const osVersion = cleanText(body.osVersion, 40) || "Unknown OS";
          const imeiLastFour = typeof body.imeiLastFour === "string" ? body.imeiLastFour.replace(/\D/g, "").slice(-4) : "";
          const consentConfirmed = body.consentConfirmed === true;

          if (name.length < 2) {
            sendJson(res, 400, { error: "Enter a clear device nickname (at least 2 characters)." });
            return;
          }
          if (!consentConfirmed) {
            sendJson(res, 400, { error: "Explicit owner consent is required before registering a device." });
            return;
          }

          const deviceId = `SFG-${crypto.randomBytes(5).toString("hex").toUpperCase()}`;
          const now = Date.now();
          db.prepare(
            `INSERT INTO devices
             (id, user_id, name, manufacturer, model, platform, os_version, imei_last_four,
              status, battery_percent, network_type, has_real_gps_fix, consent_verified, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'AWAITING_FIX', NULL, 'Unknown', 0, 1, ?)`
          ).run(deviceId, user.id, name, manufacturer, model, platform, osVersion, imeiLastFour, now);

          addAlert(
            user.id,
            deviceId,
            "INFO",
            "Device Registered",
            `${name} (${deviceId}) was registered with owner consent. Capture a live GPS fix to verify location.`
          );

          const row = db.prepare("SELECT * FROM devices WHERE id = ? AND user_id = ?").get(deviceId, user.id);
          sendJson(res, 201, { device: serializeDevice(row, now, user.id) });
          return;
        }

        if (pathname === "/api/devices/pairing-code" && method === "POST") {
          const body = await readJsonBody(req);
          const controllerLabel = cleanText(body.controllerLabel, 60) || `${user.full_name}'s Controller`;
          const code = generatePairingCode();
          const now = Date.now();
          const expiresAt = now + PAIRING_TTL_MS;
          db.prepare("DELETE FROM pairing_sessions WHERE controller_user_id = ? AND status = 'OPEN'").run(user.id);
          db.prepare(
            `INSERT INTO pairing_sessions (code, controller_user_id, controller_label, status, expires_at, created_at)
             VALUES (?, ?, ?, 'OPEN', ?, ?)`
          ).run(code, user.id, controllerLabel, expiresAt, now);

          sendJson(res, 201, {
            code,
            controllerLabel,
            expiresAt,
          });
          return;
        }

        if (pathname === "/api/devices/pairing-code" && method === "GET") {
          const now = Date.now();
          const active = db
            .prepare(
              `SELECT * FROM pairing_sessions
               WHERE controller_user_id = ? AND expires_at > ?
               ORDER BY created_at DESC LIMIT 1`
            )
            .get(user.id, now);
          if (!active) {
            sendJson(res, 200, { active: null });
            return;
          }
          sendJson(res, 200, {
            active: {
              code: active.code,
              controllerLabel: active.controller_label,
              status: active.status,
              claimedDeviceId: active.claimed_device_id,
              claimedDeviceName: active.claimed_device_name,
              expiresAt: active.expires_at,
            },
          });
          return;
        }

        if (pathname === "/api/devices/pair" && method === "POST") {
          const body = await readJsonBody(req);
          const code = cleanText(body.code, 20).toUpperCase();
          const name = cleanText(body.name, 60);
          const manufacturer = cleanText(body.manufacturer, 40) || "Android";
          const model = cleanText(body.model, 60) || "Paired Phone";
          const osVersion = cleanText(body.osVersion, 40) || "Unknown OS";
          const imeiLastFour = typeof body.imeiLastFour === "string" ? body.imeiLastFour.replace(/\D/g, "").slice(-4) : "";
          const consentConfirmed = body.consentConfirmed === true;

          if (!consentConfirmed) {
            sendJson(res, 400, { error: "Explicit consent is required on the paired device before linking." });
            return;
          }
          if (name.length < 2) {
            sendJson(res, 400, { error: "Enter a name for the device being paired." });
            return;
          }
          const now = Date.now();
          const session = db
            .prepare("SELECT * FROM pairing_sessions WHERE code = ? AND status = 'OPEN' AND expires_at > ?")
            .get(code, now);
          if (!session) {
            sendJson(res, 404, { error: "Pairing code is invalid, already used, or expired." });
            return;
          }

          const deviceId = `SFG-${crypto.randomBytes(5).toString("hex").toUpperCase()}`;
          db.exec("BEGIN");
          try {
            const update = db
              .prepare(
                `UPDATE pairing_sessions
                 SET status = 'CLAIMED', claimed_device_id = ?, claimed_device_name = ?
                 WHERE code = ? AND status = 'OPEN'`
              )
              .run(deviceId, name, code);
            if (update.changes !== 1) {
              db.exec("ROLLBACK");
              sendJson(res, 409, { error: "Pairing code was already claimed." });
              return;
            }
            db.prepare(
              `INSERT INTO devices
               (id, user_id, name, manufacturer, model, platform, os_version, imei_last_four,
                status, battery_percent, network_type, has_real_gps_fix, consent_verified, paired_via_code, paired_reporter_user_id, created_at)
               VALUES (?, ?, ?, ?, ?, 'Paired Device', ?, ?, 'AWAITING_FIX', NULL, 'Unknown', 0, 1, ?, ?, ?)`
            ).run(deviceId, session.controller_user_id, name, manufacturer, model, osVersion, imeiLastFour, code, user.id, now);
            addAlert(
              session.controller_user_id,
              deviceId,
              "INFO",
              "Paired Device Connected",
              `${name} granted explicit consent using pairing code ${code}.`
            );
            db.exec("COMMIT");
          } catch (err) {
            db.exec("ROLLBACK");
            throw err;
          }

          const created = db.prepare("SELECT * FROM devices WHERE id = ?").get(deviceId);
          sendJson(res, 201, { device: serializeDevice(created, now, user.id), controllerLabel: session.controller_label });
          return;
        }

        const deviceMatch = pathname.match(/^\/api\/devices\/([A-Za-z0-9_-]+)$/);
        if (deviceMatch && method === "PATCH") {
          const deviceId = deviceMatch[1];
          const existing = db
            .prepare("SELECT * FROM devices WHERE id = ? AND (user_id = ? OR paired_reporter_user_id = ?)")
            .get(deviceId, user.id, user.id);
          if (!existing) {
            sendJson(res, 404, { error: "Device not found." });
            return;
          }
          const isOwner = existing.user_id === user.id;
          const body = await readJsonBody(req);

          // Paired reporter can ONLY revoke their own consent (never lock or modify owner settings)
          if (!isOwner) {
            if (body.consentVerified === false) {
              db.prepare("UPDATE devices SET consent_verified = 0 WHERE id = ?").run(deviceId);
              addAlert(
                existing.user_id,
                deviceId,
                "WARNING",
                "Paired Device Revoked Consent",
                `${existing.name} stopped sharing GPS updates from the paired device.`
              );
              const updated = db.prepare("SELECT * FROM devices WHERE id = ?").get(deviceId);
              sendJson(res, 200, { device: serializeDevice(updated, Date.now(), user.id) });
              return;
            }
            sendJson(res, 403, { error: "Only the controller owner can modify this device." });
            return;
          }

          if (typeof body.isLocked === "boolean" || body.status === "ONLINE") {
            const check = verifyOwnerPinForUser(user, typeof body.ownerPin === "string" ? body.ownerPin : "");
            if (!check.ok) {
              sendJson(res, check.status, { error: check.error });
              return;
            }
          }
          const nextName = cleanText(body.name, 60) || existing.name;
          const nextLocked = typeof body.isLocked === "boolean" ? (body.isLocked ? 1 : 0) : existing.is_locked;
          const nextConsent = typeof body.consentVerified === "boolean" ? (body.consentVerified ? 1 : 0) : existing.consent_verified;
          const nextStatus =
            body.status === "ONLINE" && existing.status === "STOLEN" ? "AWAITING_FIX" : existing.status;

          db.prepare(
            "UPDATE devices SET name = ?, is_locked = ?, consent_verified = ?, status = ? WHERE id = ? AND user_id = ?"
          ).run(nextName, nextLocked, nextConsent, nextStatus, deviceId, user.id);

          if (typeof body.isLocked === "boolean" && nextLocked !== existing.is_locked) {
            addAlert(
              user.id,
              deviceId,
              "WARNING",
              nextLocked ? "Lock Request Flagged (In-App)" : "Lock Request Flag Cleared",
              `${nextName} lock flag was updated after Owner PIN check. Note: web browsers cannot physically lock a phone screen.`
            );
          }
          if (typeof body.consentVerified === "boolean" && !nextConsent) {
            addAlert(
              user.id,
              deviceId,
              "WARNING",
              "Location Consent Revoked",
              `Location sharing consent was revoked for ${nextName}.`
            );
          }
          const updated = db.prepare("SELECT * FROM devices WHERE id = ? AND user_id = ?").get(deviceId, user.id);
          sendJson(res, 200, { device: serializeDevice(updated, Date.now(), user.id) });
          return;
        }

        if (deviceMatch && method === "DELETE") {
          const deviceId = deviceMatch[1];
          const existing = db.prepare("SELECT * FROM devices WHERE id = ? AND user_id = ?").get(deviceId, user.id);
          if (!existing) {
            sendJson(res, 404, { error: "Device not found." });
            return;
          }
          const body = await readJsonBody(req);
          const check = verifyOwnerPinForUser(user, typeof body.ownerPin === "string" ? body.ownerPin : "");
          if (!check.ok) {
            sendJson(res, check.status, { error: check.error });
            return;
          }
          db.prepare("DELETE FROM devices WHERE id = ? AND user_id = ?").run(deviceId, user.id);
          addAlert(user.id, null, "WARNING", "Device Removed", `${existing.name} (${deviceId}) was removed after Owner PIN check.`);
          sendJson(res, 200, { ok: true });
          return;
        }

        const locMatch = pathname.match(/^\/api\/devices\/([A-Za-z0-9_-]+)\/location$/);
        if (locMatch && method === "POST") {
          const deviceId = locMatch[1];
          const existing = db
            .prepare("SELECT * FROM devices WHERE id = ? AND (user_id = ? OR paired_reporter_user_id = ?)")
            .get(deviceId, user.id, user.id);
          if (!existing) {
            sendJson(res, 404, { error: "Device not found." });
            return;
          }
          if (!existing.consent_verified) {
            sendJson(res, 403, { error: "Location sharing consent has been revoked for this device." });
            return;
          }
          const body = await readJsonBody(req);
          if (!isValidRealCoords(body.latitude, body.longitude, body.accuracyMeters)) {
            sendJson(res, 400, {
              error: "Invalid GPS fix. Only verified non-zero latitude, longitude, and positive accuracy are accepted.",
            });
            return;
          }
          const now = Date.now();
          let capturedAt = now;
          if (body.capturedAt !== undefined) {
            if (
              typeof body.capturedAt !== "number" ||
              !Number.isFinite(body.capturedAt) ||
              body.capturedAt > now + 60_000 ||
              body.capturedAt < now - 5 * 60_000
            ) {
              sendJson(res, 400, { error: "GPS timestamp is stale or invalid. Request a fresh location fix." });
              return;
            }
            capturedAt = Math.round(body.capturedAt);
          }

          const batteryPercent =
            typeof body.batteryPercent === "number" && Number.isFinite(body.batteryPercent) && body.batteryPercent >= 0 && body.batteryPercent <= 100
              ? Math.round(body.batteryPercent)
              : null;
          const isCharging = body.isCharging === true ? 1 : 0;
          const networkType = cleanText(body.networkType, 40) || "Browser Network";
          const source = cleanText(body.source, 40) || "Browser Geolocation API";

          db.prepare(
            `UPDATE devices
             SET latitude = ?, longitude = ?, accuracy_meters = ?, has_real_gps_fix = 1,
                 location_source = ?, network_type = ?, battery_percent = ?, is_charging = ?,
                 gps_captured_at = ?, last_seen_at = ?
             WHERE id = ?`
          ).run(
            body.latitude,
            body.longitude,
            body.accuracyMeters,
            source,
            networkType,
            batteryPercent,
            isCharging,
            capturedAt,
            now,
            deviceId
          );

          const controllerRow = db.prepare("SELECT history_enabled, low_battery_alerts FROM users WHERE id = ?").get(existing.user_id);
          if (controllerRow && controllerRow.history_enabled) {
            db.prepare(
              `INSERT INTO location_history
               (user_id, device_id, device_name, latitude, longitude, accuracy_meters, source, network_type, battery_percent, recorded_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
            ).run(
              existing.user_id,
              deviceId,
              existing.name,
              body.latitude,
              body.longitude,
              body.accuracyMeters,
              source,
              networkType,
              batteryPercent,
              capturedAt
            );
          }

          if (controllerRow && controllerRow.low_battery_alerts && batteryPercent !== null && batteryPercent <= 20 && !isCharging) {
            addAlert(
              existing.user_id,
              deviceId,
              "WARNING",
              "Low Battery Check-In",
              `${existing.name} reported ${batteryPercent}% battery during its latest verified GPS check-in.`
            );
          }

          const updated = db.prepare("SELECT * FROM devices WHERE id = ?").get(deviceId);
          sendJson(res, 200, { device: serializeDevice(updated, now, user.id) });
          return;
        }

        if (pathname === "/api/location-history" && method === "GET") {
          const deviceIdFilter = cleanText(parsedUrl.searchParams.get("deviceId") || "", 40);
          const rows = deviceIdFilter
            ? db
                .prepare(
                  `SELECT id, device_id AS deviceId, device_name AS deviceName, latitude, longitude,
                          accuracy_meters AS accuracyMeters, source, network_type AS networkType,
                          battery_percent AS batteryPercent, recorded_at AS recordedAt
                   FROM location_history WHERE user_id = ? AND device_id = ? ORDER BY recorded_at DESC LIMIT 200`
                )
                .all(user.id, deviceIdFilter)
            : db
                .prepare(
                  `SELECT id, device_id AS deviceId, device_name AS deviceName, latitude, longitude,
                          accuracy_meters AS accuracyMeters, source, network_type AS networkType,
                          battery_percent AS batteryPercent, recorded_at AS recordedAt
                   FROM location_history WHERE user_id = ? ORDER BY recorded_at DESC LIMIT 200`
                )
                .all(user.id);
          sendJson(res, 200, { history: rows });
          return;
        }

        if (pathname === "/api/location-history" && method === "DELETE") {
          const body = await readJsonBody(req);
          const check = verifyOwnerPinForUser(user, typeof body.ownerPin === "string" ? body.ownerPin : "");
          if (!check.ok) {
            sendJson(res, check.status, { error: check.error });
            return;
          }
          db.prepare("DELETE FROM location_history WHERE user_id = ?").run(user.id);
          addAlert(user.id, null, "WARNING", "Location History Cleared", "Saved GPS history was cleared after Owner PIN verification.");
          sendJson(res, 200, { ok: true });
          return;
        }

        if (pathname === "/api/alerts" && method === "GET") {
          const rows = db
            .prepare(
              `SELECT id, device_id AS deviceId, severity, title, description, is_read AS isRead, created_at AS createdAt
               FROM alerts WHERE user_id = ? ORDER BY created_at DESC LIMIT 150`
            )
            .all(user.id)
            .map((r) => ({ ...r, isRead: Boolean(r.isRead) }));
          sendJson(res, 200, { alerts: rows });
          return;
        }

        if (pathname === "/api/alerts/read-all" && method === "POST") {
          db.prepare("UPDATE alerts SET is_read = 1 WHERE user_id = ?").run(user.id);
          sendJson(res, 200, { ok: true });
          return;
        }

        const alertReadMatch = pathname.match(/^\/api\/alerts\/(\d+)\/read$/);
        if (alertReadMatch && method === "POST") {
          db.prepare("UPDATE alerts SET is_read = 1 WHERE id = ? AND user_id = ?").run(Number(alertReadMatch[1]), user.id);
          sendJson(res, 200, { ok: true });
          return;
        }

        const alertDeleteMatch = pathname.match(/^\/api\/alerts\/(\d+)$/);
        if (alertDeleteMatch && method === "DELETE") {
          db.prepare("DELETE FROM alerts WHERE id = ? AND user_id = ?").run(Number(alertDeleteMatch[1]), user.id);
          sendJson(res, 200, { ok: true });
          return;
        }

        if (pathname === "/api/stolen-reports" && method === "GET") {
          const rows = db
            .prepare(
              `SELECT id, device_id AS deviceId, device_name AS deviceName, reference_code AS referenceCode,
                      incident_date_label AS incidentDateLabel, last_seen_area AS lastSeenArea,
                      police_report_number AS policeReportNumber, contact_phone AS contactPhone,
                      details, status_label AS statusLabel, created_at AS createdAt
               FROM stolen_reports WHERE user_id = ? ORDER BY created_at DESC`
            )
            .all(user.id);
          sendJson(res, 200, { reports: rows });
          return;
        }

        if (pathname === "/api/stolen-reports" && method === "POST") {
          const body = await readJsonBody(req);
          const check = verifyOwnerPinForUser(user, typeof body.ownerPin === "string" ? body.ownerPin : "");
          if (!check.ok) {
            sendJson(res, check.status, { error: check.error });
            return;
          }
          const deviceId = cleanText(body.deviceId, 40);
          const device = db.prepare("SELECT * FROM devices WHERE id = ? AND user_id = ?").get(deviceId, user.id);
          if (!device) {
            sendJson(res, 404, { error: "Selected device not found." });
            return;
          }
          const contactPhone = cleanText(body.contactPhone, 40) || user.emergency_contact_phone || user.phone_number;
          if (contactPhone.length < 5) {
            sendJson(res, 400, { error: "Provide an emergency contact phone number." });
            return;
          }
          const referenceCode = `SFG-CASE-${crypto.randomInt(100000, 999999)}`;
          const now = Date.now();
          const lastSeenArea = cleanText(body.lastSeenArea, 180) || "Not recorded yet";
          const incidentDateLabel = cleanText(body.incidentDateLabel, 60) || new Date(now).toISOString().slice(0, 10);
          const policeReportNumber = cleanText(body.policeReportNumber, 60);
          const details = cleanText(body.details, 600);

          db.prepare(
            `INSERT INTO stolen_reports
             (user_id, device_id, device_name, reference_code, incident_date_label, last_seen_area, police_report_number, contact_phone, details, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
          ).run(user.id, device.id, device.name, referenceCode, incidentDateLabel, lastSeenArea, policeReportNumber, contactPhone, details, now);

          db.prepare("UPDATE devices SET status = 'STOLEN', is_locked = 1 WHERE id = ? AND user_id = ?").run(
            device.id,
            user.id
          );
          addAlert(
            user.id,
            device.id,
            "CRITICAL",
            `Stolen Report Filed (${referenceCode})`,
            `${device.name} was flagged as Stolen and a lock request was queued after Owner PIN verification.`
          );

          const report = db.prepare("SELECT * FROM stolen_reports WHERE reference_code = ?").get(referenceCode);
          sendJson(res, 201, {
            report: {
              id: report.id,
              deviceId: report.device_id,
              deviceName: report.device_name,
              referenceCode: report.reference_code,
              incidentDateLabel: report.incident_date_label,
              lastSeenArea: report.last_seen_area,
              policeReportNumber: report.police_report_number,
              contactPhone: report.contact_phone,
              details: report.details,
              statusLabel: report.status_label,
              createdAt: report.created_at,
            },
          });
          return;
        }

        sendJson(res, 404, { error: "API route not found." });
        return;
      } catch (err) {
        const status = Number(err.status) || 500;
        const message = status >= 500 ? "An unexpected server error occurred." : err.message;
        sendJson(res, status, { error: message });
        return;
      }
    }

    if (method !== "GET" && method !== "HEAD") {
      sendJson(res, 405, { error: "Method not allowed." });
      return;
    }
    serveStatic(req, res, pathname);
  }

  const server = http.createServer((req, res) => {
    handleRequest(req, res).catch(() => {
      if (!res.headersSent) {
        sendJson(res, 500, { error: "Server error." });
      }
    });
  });

  return { server, db };
}

if (require.main === module) {
  const { server } = createApp();
  server.listen(DEFAULT_PORT, "0.0.0.0", () => {
    console.log(`SAMFUND PHONE GUARD web server running on http://0.0.0.0:${DEFAULT_PORT}`);
  });
}

module.exports = { createApp };
