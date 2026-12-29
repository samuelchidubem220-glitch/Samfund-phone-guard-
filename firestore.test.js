import { describe, it, before, after, beforeEach } from "node:test";
import fs from "node:fs";
import { createRequire } from "node:module";
import assert from "node:assert/strict";

const require = createRequire(import.meta.url);
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "gen-lang-client-0815376297";
const DATABASE_ID = "ai-studio-android-phonegua-811a4dcb-2183-4054-9109-a98b66e611b7";
const RULES = fs.readFileSync("firestore.rules", "utf8");

let testEnv;

function nowDate(offsetMs = 0) {
  return new Date(Date.now() + offsetMs);
}

function makeDevicePayload({
  deviceId,
  ownerUid,
  pairedDeviceUid,
  pairingCode = "LOCAL",
  consent = true,
  hasRealGpsFix = false,
  latitude = 0,
  longitude = 0,
  accuracyMeters = 0,
  ts = new Date(Date.now() - 2000),
}) {
  return {
    deviceId,
    ownerUid,
    pairedDeviceUid,
    name: "Test Android Phone",
    model: "Pixel 9",
    manufacturer: "Google",
    androidVersion: "Android 15",
    imeiLastFour: "1234",
    status: "ONLINE",
    batteryPercent: 84,
    charging: false,
    networkType: "Wi-Fi",
    latitude,
    longitude,
    accuracyMeters,
    hasRealGpsFix,
    locationSourceLabel: hasRealGpsFix ? "Live GPS (FUSED)" : "Awaiting Live GPS",
    addressLabel: hasRealGpsFix ? "Live GPS Fix" : "No GPS fix yet",
    areaLabel: hasRealGpsFix ? "Device sensor ±10m" : "Waiting",
    locationSharingConsent: consent,
    pairingCode,
    locked: false,
    ringing: false,
    pingRequestNonce: "",
    lastRespondedNonce: "",
    lastSeenAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

describe("Phone Guard Firestore Security Rules", () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        rules: RULES,
        host: "127.0.0.1",
        port: 8085,
        databaseId: DATABASE_ID,
      },
    });
  });

  after(async () => {
    if (testEnv) await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  it("denies unauthenticated access to users, devices, and pairing_sessions", async () => {
    const unauthDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(unauthDb.collection("users").doc("alice").get());
    await assertFails(
      unauthDb.collection("users").doc("alice").collection("devices").get()
    );
    await assertFails(unauthDb.collection("pairing_sessions").doc("ABCDE12345").get());
    await assertFails(unauthDb.collection("pairing_sessions").get());
  });

  it("allows owner to create and update own profile, denies cross-user access and shadow fields", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    const bobDb = testEnv.authenticatedContext("bob").firestore();
    const past = nowDate(-2000);

    await assertSucceeds(
      aliceDb.collection("users").doc("alice").set({
        ownerUid: "alice",
        displayName: "Alice",
        email: "alice@example.com",
        createdAt: past,
        updatedAt: past,
      })
    );

    // Consented optional settings update succeeds for owner
    await assertSucceeds(
      aliceDb.collection("users").doc("alice").update({
        phoneNumber: "+15551234567",
        emergencyContact: "Mom",
        alertsEnabled: true,
        historyRecordingEnabled: true,
        lowBatteryAlertsEnabled: true,
        locationConsentAccepted: true,
        alarmSoundId: "emergency_siren",
        cloudSyncConsentEnabled: true,
        updatedAt: nowDate(-1000),
      })
    );

    // Shadow field rejected
    await assertFails(
      aliceDb.collection("users").doc("alice").update({
        role: "admin",
        updatedAt: nowDate(-1000),
      })
    );

    // Invalid settings type rejected
    await assertFails(
      aliceDb.collection("users").doc("alice").update({
        cloudSyncConsentEnabled: "yes",
        updatedAt: nowDate(-1000),
      })
    );

    // Cross-user read/write denied
    await assertFails(bobDb.collection("users").doc("alice").get());
    await assertFails(bobDb.collection("users").get());
    await assertFails(
      bobDb.collection("users").doc("alice").update({
        emergencyContact: "Attacker",
        updatedAt: nowDate(-1000),
      })
    );
  });

  it("allows owner to register their local device and blocks fake GPS at (0,0) with hasRealGpsFix=true", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    await assertSucceeds(
      aliceDb
        .collection("users")
        .doc("alice")
        .collection("devices")
        .doc("pg_dev_alice1")
        .set(
          makeDevicePayload({
            deviceId: "pg_dev_alice1",
            ownerUid: "alice",
            pairedDeviceUid: "alice",
            hasRealGpsFix: false,
          })
        )
    );

    // Reject (0,0) when claiming hasRealGpsFix=true
    await assertFails(
      aliceDb
        .collection("users")
        .doc("alice")
        .collection("devices")
        .doc("pg_dev_badgps")
        .set(
          makeDevicePayload({
            deviceId: "pg_dev_badgps",
            ownerUid: "alice",
            pairedDeviceUid: "alice",
            hasRealGpsFix: true,
            latitude: 0,
            longitude: 0,
          })
        )
    );
  });

  it("supports atomic cross-account QR pairing ONLY with explicit consent and unexpired PENDING session", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    const bobDb = testEnv.authenticatedContext("bob").firestore();
    const charlieDb = testEnv.authenticatedContext("charlie").firestore();
    const code = "ABCDEFGHJK";
    const past = nowDate(-2000);
    const future = nowDate(10 * 60 * 1000);

    // Controller (alice) creates pairing session
    await assertSucceeds(
      aliceDb.collection("pairing_sessions").doc(code).set({
        ownerUid: "alice",
        controllerDeviceId: "pg_dev_ctrl1",
        controllerLabel: "Alice Controller",
        status: "PENDING",
        pairedDeviceId: "",
        pairedDeviceUid: "",
        pairedDeviceName: "",
        expiresAt: future,
        createdAt: past,
        updatedAt: past,
      })
    );

    // Listing pairing sessions is denied to prevent enumeration
    await assertFails(bobDb.collection("pairing_sessions").get());

    // Exact code lookup succeeds for signed-in second phone
    await assertSucceeds(bobDb.collection("pairing_sessions").doc(code).get());

    // Pairing WITHOUT explicit consent MUST fail
    const badBatch = bobDb.batch();
    badBatch.update(bobDb.collection("pairing_sessions").doc(code), {
      status: "CLAIMED",
      pairedDeviceId: "pg_dev_bob1",
      pairedDeviceUid: "bob",
      pairedDeviceName: "Bob Phone",
      updatedAt: nowDate(-1000),
    });
    badBatch.set(
      bobDb.collection("users").doc("alice").collection("devices").doc("pg_dev_bob1"),
      makeDevicePayload({
        deviceId: "pg_dev_bob1",
        ownerUid: "alice",
        pairedDeviceUid: "bob",
        pairingCode: code,
        consent: false,
      })
    );
    await assertFails(badBatch.commit());

    // Pairing WITH explicit consent succeeds atomically
    const goodBatch = bobDb.batch();
    goodBatch.update(bobDb.collection("pairing_sessions").doc(code), {
      status: "CLAIMED",
      pairedDeviceId: "pg_dev_bob1",
      pairedDeviceUid: "bob",
      pairedDeviceName: "Bob Phone",
      updatedAt: nowDate(-1000),
    });
    goodBatch.set(
      bobDb.collection("users").doc("alice").collection("devices").doc("pg_dev_bob1"),
      makeDevicePayload({
        deviceId: "pg_dev_bob1",
        ownerUid: "alice",
        pairedDeviceUid: "bob",
        pairingCode: code,
        consent: true,
      })
    );
    await assertSucceeds(goodBatch.commit());

    // Unrelated user (charlie) cannot read Alice's paired device doc
    await assertFails(
      charlieDb.collection("users").doc("alice").collection("devices").doc("pg_dev_bob1").get()
    );

    // Controller (alice) can request ping, but CANNOT spoof GPS coordinates or consent onto bob's device
    const aliceDocRef = aliceDb
      .collection("users")
      .doc("alice")
      .collection("devices")
      .doc("pg_dev_bob1");
    await assertSucceeds(
      aliceDocRef.update({
        pingRequestNonce: "nonce123456",
        pingRequestedAt: nowDate(-500),
        updatedAt: nowDate(-500),
      })
    );
    await assertFails(
      aliceDocRef.update({
        latitude: 37.7749,
        longitude: -122.4194,
        hasRealGpsFix: true,
        updatedAt: nowDate(-400),
      })
    );

    // Second phone (bob) reads its own doc and publishes real GPS + responded nonce
    const bobDocRef = bobDb
      .collection("users")
      .doc("alice")
      .collection("devices")
      .doc("pg_dev_bob1");
    await assertSucceeds(bobDocRef.get());
    await assertSucceeds(
      bobDocRef.update({
        latitude: 6.5244,
        longitude: 3.3792,
        accuracyMeters: 12.5,
        hasRealGpsFix: true,
        batteryPercent: 79,
        lastRespondedNonce: "nonce123456",
        lastLocationUpdatedAt: nowDate(-300),
        lastSeenAt: nowDate(-300),
        updatedAt: nowDate(-300),
      })
    );

    // Second phone (bob) can write consented GPS history point
    await assertSucceeds(
      bobDocRef.collection("history").doc("pt_001").set({
        ownerUid: "alice",
        deviceId: "pg_dev_bob1",
        pairedDeviceUid: "bob",
        latitude: 6.5244,
        longitude: 3.3792,
        accuracyMeters: 12.5,
        batteryPercent: 79,
        source: "Live GPS (FUSED)",
        timestampMillis: Date.now() - 300,
        createdAt: nowDate(-300),
      })
    );

    // Second phone (bob) CANNOT tamper with pingRequestNonce
    await assertFails(
      bobDocRef.update({
        pingRequestNonce: "spoofed",
        updatedAt: nowDate(-200),
      })
    );

    // Second phone (bob) can revoke consent and clear coordinates
    await assertSucceeds(
      bobDocRef.update({
        locationSharingConsent: false,
        consentUpdatedAt: nowDate(-100),
        hasRealGpsFix: false,
        latitude: 0,
        longitude: 0,
        accuracyMeters: 0,
        status: "OFFLINE",
        locationSourceLabel: "Consent Revoked",
        addressLabel: "Location sharing stopped",
        areaLabel: "Consent revoked",
        updatedAt: nowDate(-100),
      })
    );

    // After consent revoked, bob CANNOT write history points or new GPS fixes
    await assertFails(
      bobDocRef.collection("history").doc("pt_002").set({
        ownerUid: "alice",
        deviceId: "pg_dev_bob1",
        pairedDeviceUid: "bob",
        latitude: 6.5244,
        longitude: 3.3792,
        accuracyMeters: 12.5,
        batteryPercent: 78,
        source: "Live GPS (FUSED)",
        timestampMillis: Date.now(),
        createdAt: nowDate(-50),
      })
    );
  });

  it("rejects expired pairing sessions", async () => {
    const aliceDb = testEnv.authenticatedContext("alice").firestore();
    const past = nowDate(-60000);
    await assertFails(
      aliceDb.collection("pairing_sessions").doc("EXPIREDCODE").set({
        ownerUid: "alice",
        controllerDeviceId: "pg_dev_ctrl1",
        controllerLabel: "Alice",
        status: "PENDING",
        pairedDeviceId: "",
        pairedDeviceUid: "",
        pairedDeviceName: "",
        expiresAt: past,
        createdAt: past,
        updatedAt: past,
      })
    );
  });
});
