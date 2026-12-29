"use strict";

const { test, before, after } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { createApp } = require("../server");

let tempDir;
let server;
let db;
let baseUrl;

async function req(pathname, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(`${baseUrl}${pathname}`, {
    method: options.method || "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    json = null;
  }
  return { status: res.status, headers: res.headers, text, json };
}

before(async () => {
  tempDir = fs.mkdtempSync(path.join(os.tmpdir(), "samfund-guard-test-"));
  const app = createApp({ dataDir: tempDir });
  server = app.server;
  db = app.db;
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  baseUrl = `http://127.0.0.1:${port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
  db.close();
  fs.rmSync(tempDir, { recursive: true, force: true });
});

test("health endpoint returns SAMFUND PHONE GUARD metadata and security headers", async () => {
  const res = await req("/api/health");
  assert.equal(res.status, 200);
  assert.equal(res.json.ok, true);
  assert.equal(res.json.app, "SAMFUND PHONE GUARD");
  assert.equal(res.json.owner, "SAMFUND GADGETS");
  assert.ok(res.headers.get("content-security-policy"));
  assert.equal(res.headers.get("x-content-type-options"), "nosniff");
});

test("PWA manifest, service worker, and company logo icons are served validly", async () => {
  const manifestRes = await req("/manifest.webmanifest");
  assert.equal(manifestRes.status, 200);
  assert.equal(manifestRes.json.name, "SAMFUND PHONE GUARD");
  assert.equal(manifestRes.json.display, "standalone");
  assert.ok(manifestRes.json.icons.length >= 3);

  for (const icon of manifestRes.json.icons) {
    const iconRes = await req(icon.src);
    assert.equal(iconRes.status, 200, `Missing icon ${icon.src}`);
  }

  const swRes = await req("/sw.js");
  assert.equal(swRes.status, 200);
  assert.ok(swRes.text.includes("samfund-guard-shell"));

  const htmlRes = await req("/");
  assert.equal(htmlRes.status, 200);
  assert.ok(htmlRes.text.includes("SAMFUND PHONE GUARD"));
  assert.ok(htmlRes.text.includes("/manifest.webmanifest"));
});

test("static file server blocks path traversal and dotfiles", async () => {
  const traversal = await req("/../server.js");
  assert.ok(traversal.status === 403 || traversal.status === 404);
  const dotfile = await req("/.env");
  assert.equal(dotfile.status, 404);
});

test("protected routes reject unauthenticated callers", async () => {
  assert.equal((await req("/api/devices")).status, 401);
  assert.equal((await req("/api/alerts")).status, 401);
  assert.equal((await req("/api/location-history")).status, 401);
});

test("full account lifecycle, Owner PIN enforcement (no 2468), real GPS, pairing consent, stolen report, and isolation", async () => {
  // 1. Reject registration with weak password or invalid PIN
  const weak = await req("/api/auth/register", {
    method: "POST",
    body: { fullName: "Sam Owner", email: "sam@example.com", password: "short", ownerPin: "5831" },
  });
  assert.equal(weak.status, 400);

  // 2. Register real owner account with custom PIN 5831
  const reg = await req("/api/auth/register", {
    method: "POST",
    body: {
      fullName: "Samuel Owner",
      email: "samuel@samfundgadgets.com",
      phoneNumber: "+2348001234567",
      password: "StrongPassword!123",
      ownerPin: "5831",
    },
  });
  assert.equal(reg.status, 201);
  assert.ok(reg.json.token);
  const ownerAuth = { Authorization: `Bearer ${reg.json.token}` };

  // Confirm zero sample devices exist after registration
  const initDevices = await req("/api/devices", { headers: ownerAuth });
  assert.equal(initDevices.status, 200);
  assert.equal(initDevices.json.devices.length, 0);

  // 3. Verify legacy default PIN 2468 is rejected and custom PIN 5831 works
  assert.equal(
    (await req("/api/security/verify-pin", { method: "POST", headers: ownerAuth, body: { ownerPin: "2468" } })).status,
    403
  );
  assert.equal(
    (await req("/api/security/verify-pin", { method: "POST", headers: ownerAuth, body: { ownerPin: "5831" } })).status,
    200
  );

  // 4. Device registration requires explicit consent
  const noConsent = await req("/api/devices/register", {
    method: "POST",
    headers: ownerAuth,
    body: { name: "My TECNO Phone", model: "Chrome on Android", consentConfirmed: false },
  });
  assert.equal(noConsent.status, 400);

  const devRes = await req("/api/devices/register", {
    method: "POST",
    headers: ownerAuth,
    body: {
      name: "Samuel's TECNO Phone",
      manufacturer: "TECNO",
      model: "Chrome on Android",
      platform: "Web PWA",
      osVersion: "Android",
      imeiLastFour: "4821",
      consentConfirmed: true,
    },
  });
  assert.equal(devRes.status, 201);
  const deviceId = devRes.json.device.id;
  assert.equal(devRes.json.device.status, "AWAITING_FIX");
  assert.equal(devRes.json.device.hasRealGpsFix, false);
  assert.equal(devRes.json.device.latitude, null);

  // 5. Reject fake (0, 0) coordinates
  const zeroCoords = await req(`/api/devices/${deviceId}/location`, {
    method: "POST",
    headers: ownerAuth,
    body: { latitude: 0, longitude: 0, accuracyMeters: 10 },
  });
  assert.equal(zeroCoords.status, 400);

  // 6. Accept valid browser GPS fix and store history + low battery alert
  const fixRes = await req(`/api/devices/${deviceId}/location`, {
    method: "POST",
    headers: ownerAuth,
    body: {
      latitude: 6.524379,
      longitude: 3.379206,
      accuracyMeters: 12.4,
      batteryPercent: 18,
      isCharging: false,
      networkType: "Online (4G)",
    },
  });
  assert.equal(fixRes.status, 200);
  assert.equal(fixRes.json.device.status, "ONLINE");
  assert.equal(fixRes.json.device.hasRealGpsFix, true);
  assert.equal(fixRes.json.device.latitude, 6.524379);
  assert.equal(fixRes.json.device.batteryPercent, 18);

  const hist = await req("/api/location-history", { headers: ownerAuth });
  assert.equal(hist.status, 200);
  assert.equal(hist.json.history.length, 1);

  const alerts = await req("/api/alerts", { headers: ownerAuth });
  assert.ok(alerts.json.alerts.some((a) => a.title.includes("Low Battery")));

  // 7. Single-use pairing code requires explicit consent on second device
  const codeRes = await req("/api/devices/pairing-code", {
    method: "POST",
    headers: ownerAuth,
    body: { controllerLabel: "Samuel's Web Console" },
  });
  assert.equal(codeRes.status, 201);
  const code = codeRes.json.code;
  assert.ok(/^SF-[A-Z0-9]{4}-[A-Z0-9]{4}$/.test(code));

  // Register a second user to verify isolation AND pairing consent
  const user2 = await req("/api/auth/register", {
    method: "POST",
    body: {
      fullName: "Second User",
      email: "second@example.com",
      password: "OtherPassword!456",
      ownerPin: "9042",
    },
  });
  const auth2 = { Authorization: `Bearer ${user2.json.token}` };

  // User 2 cannot read or delete User 1's device
  assert.equal(
    (await req(`/api/devices/${deviceId}`, { method: "DELETE", headers: auth2, body: { ownerPin: "9042" } })).status,
    404
  );

  // Pairing without consent fails
  const pairNoConsent = await req("/api/devices/pair", {
    method: "POST",
    headers: auth2,
    body: { code, name: "Second Phone", consentConfirmed: false },
  });
  assert.equal(pairNoConsent.status, 400);

  // Pairing with explicit consent succeeds once, then code cannot be reused
  const pairOk = await req("/api/devices/pair", {
    method: "POST",
    headers: auth2,
    body: { code, name: "Backup Android", consentConfirmed: true },
  });
  assert.equal(pairOk.status, 201);
  assert.equal(pairOk.json.device.role, "SHARED_REPORTER");
  assert.equal(pairOk.json.device.remoteLockSupported, false);
  assert.equal(pairOk.json.device.backgroundGpsSupported, false);
  const pairedId = pairOk.json.device.id;

  const pairReuse = await req("/api/devices/pair", {
    method: "POST",
    headers: auth2,
    body: { code, name: "Replay Phone", consentConfirmed: true },
  });
  assert.equal(pairReuse.status, 404);

  // Paired reporter sees device with SHARED_REPORTER role and can upload real GPS
  const reporterDevices = await req("/api/devices", { headers: auth2 });
  assert.ok(reporterDevices.json.devices.some((d) => d.id === pairedId && d.role === "SHARED_REPORTER"));

  const staleTs = await req(`/api/devices/${pairedId}/location`, {
    method: "POST",
    headers: auth2,
    body: { latitude: 6.45, longitude: 3.4, accuracyMeters: 15, capturedAt: Date.now() - 10 * 60_000 },
  });
  assert.equal(staleTs.status, 400);

  const pairedFix = await req(`/api/devices/${pairedId}/location`, {
    method: "POST",
    headers: auth2,
    body: { latitude: 6.451234, longitude: 3.401234, accuracyMeters: 15, capturedAt: Date.now() },
  });
  assert.equal(pairedFix.status, 200);
  const ownerListAfterPairFix = await req("/api/devices", { headers: ownerAuth });
  const visibleOnController = ownerListAfterPairFix.json.devices.find((d) => d.id === pairedId);
  assert.ok(visibleOnController);
  assert.equal(visibleOnController.latitude, 6.451234);

  // Paired reporter cannot lock/delete controller device, but CAN revoke own consent
  assert.equal(
    (await req(`/api/devices/${pairedId}`, { method: "PATCH", headers: auth2, body: { isLocked: true, ownerPin: "9042" } })).status,
    403
  );
  assert.equal(
    (await req(`/api/devices/${pairedId}`, { method: "PATCH", headers: auth2, body: { consentVerified: false } })).status,
    200
  );
  assert.equal(
    (await req(`/api/devices/${pairedId}/location`, {
      method: "POST",
      headers: auth2,
      body: { latitude: 6.452, longitude: 3.402, accuracyMeters: 15, capturedAt: Date.now() },
    })).status,
    403
  );

  // 8. Lock request and stolen report require exact Owner PIN
  assert.equal(
    (await req(`/api/devices/${deviceId}`, { method: "PATCH", headers: ownerAuth, body: { isLocked: true, ownerPin: "2468" } })).status,
    403
  );
  const lockOk = await req(`/api/devices/${deviceId}`, {
    method: "PATCH",
    headers: ownerAuth,
    body: { isLocked: true, ownerPin: "5831" },
  });
  assert.equal(lockOk.status, 200);
  assert.equal(lockOk.json.device.isLocked, true);

  const stolen = await req("/api/stolen-reports", {
    method: "POST",
    headers: ownerAuth,
    body: { deviceId, contactPhone: "+2348001234567", details: "Test recovery case", ownerPin: "5831" },
  });
  assert.equal(stolen.status, 201);
  assert.ok(stolen.json.report.referenceCode.startsWith("SFG-CASE-"));

  // 9. Logout revokes token
  assert.equal((await req("/api/auth/logout", { method: "POST", headers: ownerAuth })).status, 200);
  assert.equal((await req("/api/auth/me", { headers: ownerAuth })).status, 401);
});

test("zero demo/fake data or unsafe DOM sinks exist in web source", () => {
  const appJs = fs.readFileSync(path.join(__dirname, "../public/app.js"), "utf8");
  assert.ok(!appJs.includes("innerHTML"));
  assert.ok(!/\blocalStorage\s*[.[]/.test(appJs));
  assert.ok(!/\bsessionStorage\s*[.[]/.test(appJs));
  assert.ok(!appJs.includes("2468"));
  assert.ok(!appJs.includes("SampleData"));
  assert.ok(!appJs.includes("37.7897"));

  const serverJs = fs.readFileSync(path.join(__dirname, "../server.js"), "utf8");
  assert.ok(!serverJs.includes("2468"));
  assert.ok(!serverJs.includes("SampleData"));
  assert.ok(!serverJs.includes("Access-Control-Allow-Origin: *"));
});
