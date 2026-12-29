package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.location.DeviceHardwareSnapshot
import com.example.data.location.DeviceLocationFix
import com.example.data.model.DeviceStatus
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class CloudMultiDeviceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: error("Sign in with Google to use encrypted multi-device sync.")

    suspend fun upsertUserProfile(displayName: String, email: String): Result<Unit> = runCatchingFirestore(
        operationType = OperationType.WRITE,
        path = "users/${auth.currentUser?.uid.orEmpty()}",
    ) {
        val uid = requireUid()
        val ref = db.collection("users").document(uid)
        val existing = ref.get().await()
        if (!existing.exists()) {
            val payload = mapOf(
                "ownerUid" to uid,
                "displayName" to displayName.take(100),
                "email" to email.take(160),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
        } else {
            val payload = mapOf(
                "displayName" to displayName.take(100),
                "email" to email.take(160),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.update(payload).await()
        }
    }

    fun observeUserProfile(ownerUid: String): Flow<CloudUserProfileDoc?> =
        db.collection("users").document(ownerUid)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        CloudUserProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                } else {
                    null
                }
            }

    /**
     * Syncs consented owner profile & app settings to /users/{ownerUid}.
     * Never writes local PIN hashes, password hashes, or local content:// URIs.
     */
    suspend fun updateUserSettings(
        ownerUid: String,
        displayName: String,
        email: String,
        phoneNumber: String,
        emergencyContact: String,
        alertsEnabled: Boolean,
        historyRecordingEnabled: Boolean,
        lowBatteryAlertsEnabled: Boolean,
        locationConsentAccepted: Boolean,
        alarmSoundId: String,
        cloudSyncConsentEnabled: Boolean,
    ): Result<Unit> = runCatchingFirestore(
        operationType = OperationType.WRITE,
        path = "users/$ownerUid",
    ) {
        val uid = requireUid()
        check(uid == ownerUid) { "Signed-in user changed; refusing cross-user settings write." }
        val ref = db.collection("users").document(ownerUid)
        val existing = ref.get().await()
        val settingsMap = mapOf<String, Any>(
            "displayName" to displayName.take(100),
            "email" to email.take(160),
            "phoneNumber" to phoneNumber.take(40),
            "emergencyContact" to emergencyContact.take(80),
            "alertsEnabled" to alertsEnabled,
            "historyRecordingEnabled" to historyRecordingEnabled,
            "lowBatteryAlertsEnabled" to lowBatteryAlertsEnabled,
            "locationConsentAccepted" to locationConsentAccepted,
            "alarmSoundId" to alarmSoundId.take(40),
            "cloudSyncConsentEnabled" to cloudSyncConsentEnabled,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (!existing.exists()) {
            val createPayload = HashMap<String, Any>(settingsMap)
            createPayload["ownerUid"] = ownerUid
            createPayload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(createPayload).await()
        } else {
            ref.update(settingsMap).await()
        }
    }

    /**
     * Registers or refreshes this physical phone inside /users/{ownerUid}/devices/{localDeviceId}
     * using real hardware telemetry only (never fake GPS coordinates).
     */
    suspend fun registerOrRefreshLocalDevice(
        localDeviceId: String,
        hw: DeviceHardwareSnapshot,
        latestFix: DeviceLocationFix?,
        locationConsentGranted: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in with Google first."))
        val path = "users/$uid/devices/$localDeviceId"
        return runCatchingFirestore(OperationType.WRITE, path) {
            val ref = db.collection("users").document(uid)
                .collection("devices").document(localDeviceId)
            val snap = ref.get().await()
            val status = if (hw.batteryPercent in 0..15 && !hw.isCharging) {
                DeviceStatus.LOW_BATTERY.name
            } else {
                DeviceStatus.ONLINE.name
            }
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "deviceId" to localDeviceId,
                    "ownerUid" to uid,
                    "pairedDeviceUid" to uid,
                    "name" to hw.name.take(80),
                    "model" to hw.model.take(80),
                    "manufacturer" to hw.manufacturer.take(60),
                    "androidVersion" to hw.androidVersion.take(40),
                    "imeiLastFour" to "",
                    "status" to status,
                    "batteryPercent" to hw.batteryPercent.toLong(),
                    "charging" to hw.isCharging,
                    "networkType" to hw.networkLabel.take(40),
                    "latitude" to (latestFix?.latitude ?: 0.0),
                    "longitude" to (latestFix?.longitude ?: 0.0),
                    "accuracyMeters" to ((latestFix?.accuracyMeters ?: 0f).toDouble()),
                    "hasRealGpsFix" to (latestFix != null),
                    "locationSourceLabel" to (latestFix?.let { "Live GPS (${it.provider})" } ?: "Awaiting Live GPS"),
                    "addressLabel" to (latestFix?.let { "Live GPS Fix (${it.provider})" } ?: "No GPS fix recorded yet"),
                    "areaLabel" to (latestFix?.let {
                        if (it.accuracyMeters > 0f) "Device sensor · ±${it.accuracyMeters.toInt()}m" else "Device sensor · ${it.provider}"
                    } ?: "Tap Ping Device to capture live location"),
                    "locationSharingConsent" to locationConsentGranted,
                    "pairingCode" to "LOCAL",
                    "locked" to false,
                    "ringing" to false,
                    "pingRequestNonce" to "",
                    "lastRespondedNonce" to "",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (locationConsentGranted) {
                    payload["consentUpdatedAt"] = FieldValue.serverTimestamp()
                }
                if (latestFix != null) {
                    payload["lastLocationUpdatedAt"] = FieldValue.serverTimestamp()
                }
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "model" to hw.model.take(80),
                    "manufacturer" to hw.manufacturer.take(60),
                    "androidVersion" to hw.androidVersion.take(40),
                    "batteryPercent" to hw.batteryPercent.toLong(),
                    "charging" to hw.isCharging,
                    "networkType" to hw.networkLabel.take(40),
                    "status" to (snap.getString("status")?.takeIf { it == DeviceStatus.STOLEN.name } ?: status),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (latestFix != null && locationConsentGranted) {
                    updates["latitude"] = latestFix.latitude
                    updates["longitude"] = latestFix.longitude
                    updates["accuracyMeters"] = latestFix.accuracyMeters.toDouble()
                    updates["hasRealGpsFix"] = true
                    updates["locationSourceLabel"] = "Live GPS (${latestFix.provider})"
                    updates["addressLabel"] = if (latestFix.isLastKnownFallback) "Last Known Device GPS" else "Live GPS Fix (Fused Location)"
                    updates["areaLabel"] = if (latestFix.accuracyMeters > 0f) {
                        "Device sensor · ±${latestFix.accuracyMeters.toInt()}m"
                    } else {
                        "Device sensor · ${latestFix.provider}"
                    }
                    updates["locationSharingConsent"] = true
                    updates["lastLocationUpdatedAt"] = FieldValue.serverTimestamp()
                }
                ref.update(updates).await()
            }
        }
    }

    fun observeOwnedDevices(ownerUid: String): Flow<List<CloudDevice>> =
        db.collection("users").document(ownerUid).collection("devices")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudDevice::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }

    fun observePairedDeviceDoc(ownerUid: String, deviceDocId: String): Flow<CloudDevice?> =
        db.collection("users").document(ownerUid).collection("devices").document(deviceDocId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        CloudDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                } else {
                    null
                }
            }

    fun observeDeviceHistory(ownerUid: String, deviceId: String): Flow<List<CloudLocationPointDoc>> =
        db.collection("users").document(ownerUid)
            .collection("devices").document(deviceId)
            .collection("history")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudLocationPointDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.timestampMillis }
            }

    /**
     * Uploads a real hardware GPS check-in point to Firestore using a deterministic ID
     * so retries and manual re-syncs never create duplicate records.
     */
    suspend fun uploadLocalHistoryPoint(
        ownerUid: String,
        deviceId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        batteryPercent: Int,
        source: String,
        timestampMillis: Long,
    ): Result<Unit> {
        if (latitude == 0.0 && longitude == 0.0) {
            return Result.failure(IllegalArgumentException("Refusing to sync empty GPS coordinates (0,0)."))
        }
        if (timestampMillis <= 0L) {
            return Result.failure(IllegalArgumentException("Refusing to sync history point with invalid timestamp."))
        }
        val pointId = "pt_${timestampMillis}"
        val path = "users/$ownerUid/devices/$deviceId/history/$pointId"
        return runCatchingFirestore(OperationType.WRITE, path) {
            val uid = requireUid()
            val payload = mapOf(
                "ownerUid" to ownerUid,
                "deviceId" to deviceId,
                "pairedDeviceUid" to uid,
                "latitude" to latitude,
                "longitude" to longitude,
                "accuracyMeters" to accuracyMeters.toDouble().coerceIn(0.0, 100000.0),
                "batteryPercent" to batteryPercent.toLong().coerceIn(-1L, 100L),
                "source" to source.ifBlank { "Live GPS" }.take(100),
                "timestampMillis" to timestampMillis,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            val docRef = db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .collection("history").document(pointId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(payload).await()
            }
        }
    }

    suspend fun clearDeviceHistory(ownerUid: String, deviceId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "users/$ownerUid/devices/$deviceId/history") {
            requireUid()
            val historyRef = db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .collection("history")
            val snap = historyRef.get().await()
            for (doc in snap.documents) {
                doc.reference.delete().await()
            }
        }

    /** Creates a time-bounded (10 min) pairing session document for QR code / manual code pairing. */
    suspend fun createPairingSession(
        controllerDeviceId: String,
        controllerLabel: String,
    ): Result<PairingSessionDoc> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in with Google to generate a pairing code."))
        val code = QrCodeHelper.generatePairingCode()
        val path = "pairing_sessions/$code"
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + PAIRING_TTL_MILLIS))
        return runCatchingFirestore(OperationType.CREATE, path) {
            val payload = mapOf(
                "ownerUid" to uid,
                "controllerDeviceId" to controllerDeviceId,
                "controllerLabel" to controllerLabel.trim().ifBlank { "Controller Phone" }.take(80),
                "status" to "PENDING",
                "pairedDeviceId" to "",
                "pairedDeviceUid" to "",
                "pairedDeviceName" to "",
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("pairing_sessions").document(code).set(payload).await()
            PairingSessionDoc(
                code = code,
                ownerUid = uid,
                controllerDeviceId = controllerDeviceId,
                controllerLabel = controllerLabel.trim().ifBlank { "Controller Phone" }.take(80),
                status = "PENDING",
                expiresAt = expiresAt,
            )
        }
    }

    fun observePairingSession(code: String): Flow<PairingSessionDoc?> {
        val clean = QrCodeHelper.normalizeCode(code)
        return db.collection("pairing_sessions").document(clean)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        PairingSessionDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                } else {
                    null
                }
            }
    }

    suspend fun cancelPairingSession(code: String): Result<Unit> {
        val clean = QrCodeHelper.normalizeCode(code)
        if (clean.length < 8) return Result.success(Unit)
        return runCatchingFirestore(OperationType.UPDATE, "pairing_sessions/$clean") {
            requireUid()
            db.collection("pairing_sessions").document(clean).update(
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
    }

    suspend fun lookupPairingSession(rawInput: String): Result<PairingSessionDoc> {
        val clean = QrCodeHelper.normalizeCode(rawInput)
        if (clean.length < 8) {
            return Result.failure(IllegalArgumentException("Enter a valid pairing code (10 characters) or scan the QR code."))
        }
        return runCatchingFirestore(OperationType.GET, "pairing_sessions/$clean") {
            requireUid()
            val snap = db.collection("pairing_sessions").document(clean).get().await()
            if (!snap.exists()) {
                throw IllegalStateException("Pairing code not found. Double-check the code shown on the controller phone.")
            }
            val session = snap.toObject(
                PairingSessionDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: throw IllegalStateException("Unable to read pairing session.")
            val expired = session.expiresAt != null && session.expiresAt.toDate().time <= System.currentTimeMillis()
            if (expired) {
                throw IllegalStateException("This pairing code has expired. Generate a new code on the controller phone.")
            }
            if (session.status != "PENDING") {
                throw IllegalStateException("This pairing code has already been used or cancelled.")
            }
            session
        }
    }

    /**
     * Atomically claims a PENDING pairing session and creates the consented device document
     * inside the controller's /users/{ownerUid}/devices/{localDeviceId}.
     * Refuses to execute unless [explicitConsentGranted] is true.
     */
    suspend fun claimPairingSessionWithConsent(
        session: PairingSessionDoc,
        localDeviceId: String,
        deviceNickname: String,
        imeiLastFour: String,
        hw: DeviceHardwareSnapshot,
        initialFix: DeviceLocationFix?,
        explicitConsentGranted: Boolean,
    ): Result<Unit> {
        if (!explicitConsentGranted) {
            return Result.failure(IllegalStateException("Explicit location sharing consent is required before connecting."))
        }
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in with Google before connecting this phone."))
        val cleanCode = QrCodeHelper.normalizeCode(session.code)
        val ownerUid = session.ownerUid
        val deviceName = deviceNickname.trim().ifBlank { hw.name }.take(80)
        val path = "users/$ownerUid/devices/$localDeviceId"
        return runCatchingFirestore(OperationType.WRITE, path) {
            val sessionRef = db.collection("pairing_sessions").document(cleanCode)
            val deviceRef = db.collection("users").document(ownerUid)
                .collection("devices").document(localDeviceId)

            val status = if (hw.batteryPercent in 0..15 && !hw.isCharging) {
                DeviceStatus.LOW_BATTERY.name
            } else {
                DeviceStatus.ONLINE.name
            }

            val devicePayload = mutableMapOf<String, Any>(
                "deviceId" to localDeviceId,
                "ownerUid" to ownerUid,
                "pairedDeviceUid" to uid,
                "name" to deviceName,
                "model" to hw.model.take(80),
                "manufacturer" to hw.manufacturer.take(60),
                "androidVersion" to hw.androidVersion.take(40),
                "imeiLastFour" to imeiLastFour.filter { it.isDigit() }.takeLast(4),
                "status" to status,
                "batteryPercent" to hw.batteryPercent.toLong(),
                "charging" to hw.isCharging,
                "networkType" to hw.networkLabel.take(40),
                "latitude" to (initialFix?.latitude ?: 0.0),
                "longitude" to (initialFix?.longitude ?: 0.0),
                "accuracyMeters" to ((initialFix?.accuracyMeters ?: 0f).toDouble()),
                "hasRealGpsFix" to (initialFix != null),
                "locationSourceLabel" to (initialFix?.let { "Live GPS (${it.provider})" } ?: "Connected · Awaiting GPS Request"),
                "addressLabel" to (initialFix?.let { "Live GPS Fix (${it.provider})" } ?: "Paired with consent · No GPS fix yet"),
                "areaLabel" to (initialFix?.let {
                    if (it.accuracyMeters > 0f) "Device sensor · ±${it.accuracyMeters.toInt()}m" else "Device sensor · ${it.provider}"
                } ?: "Waiting for controller GPS ping"),
                "locationSharingConsent" to true,
                "consentUpdatedAt" to FieldValue.serverTimestamp(),
                "pairingCode" to cleanCode,
                "locked" to false,
                "ringing" to false,
                "pingRequestNonce" to "",
                "lastRespondedNonce" to "",
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (initialFix != null) {
                devicePayload["lastLocationUpdatedAt"] = FieldValue.serverTimestamp()
            }

            val batch = db.batch()
            batch.update(
                sessionRef,
                mapOf(
                    "status" to "CLAIMED",
                    "pairedDeviceId" to localDeviceId,
                    "pairedDeviceUid" to uid,
                    "pairedDeviceName" to deviceName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(deviceRef, devicePayload)
            batch.commit().await()
        }
    }

    /** Controller action: writes a new pingRequestNonce to request fresh real GPS from a paired phone. */
    suspend fun requestRemoteDeviceLocation(ownerUid: String, deviceId: String): Result<String> {
        val nonce = UUID.randomUUID().toString().replace("-", "").take(16)
        return runCatchingFirestore(OperationType.UPDATE, "users/$ownerUid/devices/$deviceId") {
            requireUid()
            db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(
                    mapOf(
                        "pingRequestNonce" to nonce,
                        "pingRequestedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            nonce
        }
    }

    /** Controller action: updates lock/ring/status flags on a cloud device. */
    suspend fun updateControllerControlFlags(
        ownerUid: String,
        deviceId: String,
        locked: Boolean? = null,
        ringing: Boolean? = null,
        status: DeviceStatus? = null,
    ): Result<Unit> {
        return runCatchingFirestore(OperationType.UPDATE, "users/$ownerUid/devices/$deviceId") {
            requireUid()
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (locked != null) updates["locked"] = locked
            if (ringing != null) updates["ringing"] = ringing
            if (status != null) updates["status"] = status.name
            db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(updates).await()
        }
    }

    /** Controller action: delivers a signed-session nonce remote alarm command (START/STOP). */
    suspend fun requestRemoteRingCommand(
        ownerUid: String,
        deviceId: String,
        action: String,
    ): Result<String> {
        require(action == "START" || action == "STOP") { "Invalid ring command action." }
        val nonce = UUID.randomUUID().toString().replace("-", "").take(16)
        return runCatchingFirestore(OperationType.UPDATE, "users/$ownerUid/devices/$deviceId") {
            requireUid()
            db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(
                    mapOf(
                        "ringCommandNonce" to nonce,
                        "ringCommandAction" to action,
                        "ringCommandStatus" to "PENDING",
                        "ringCommandMessage" to "Command sent — waiting for paired phone to confirm audio playback.",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            nonce
        }
    }

    /** Target phone action: acknowledges the exact outcome reported by FindPhoneAlarmService. */
    suspend fun publishRingCommandResult(
        ownerUid: String,
        deviceId: String,
        respondedNonce: String,
        ringing: Boolean,
        status: String,
        message: String,
    ): Result<Unit> {
        val safeStatus = when (status) {
            "PLAYING", "EMULATOR_PREVIEW", "STOPPED", "FAILED" -> status
            else -> "FAILED"
        }
        return runCatchingFirestore(OperationType.UPDATE, "users/$ownerUid/devices/$deviceId") {
            requireUid()
            db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(
                    mapOf(
                        "ringing" to ringing,
                        "ringCommandStatus" to safeStatus,
                        "ringCommandMessage" to message.take(160),
                        "lastRingRespondedNonce" to respondedNonce.take(64),
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        }
    }

    /** Second-phone action: publishes real hardware GPS + battery + responded nonce to controller doc. */
    suspend fun publishLocationResponse(
        ownerUid: String,
        deviceId: String,
        hw: DeviceHardwareSnapshot,
        fix: DeviceLocationFix?,
        respondedNonce: String,
        failureReason: String? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in with Google."))
        val path = "users/$ownerUid/devices/$deviceId"
        return runCatchingFirestore(OperationType.UPDATE, path) {
            val status = if (hw.batteryPercent in 0..15 && !hw.isCharging) {
                DeviceStatus.LOW_BATTERY.name
            } else {
                DeviceStatus.ONLINE.name
            }
            val updates = mutableMapOf<String, Any>(
                "model" to hw.model.take(80),
                "manufacturer" to hw.manufacturer.take(60),
                "androidVersion" to hw.androidVersion.take(40),
                "batteryPercent" to hw.batteryPercent.toLong(),
                "charging" to hw.isCharging,
                "networkType" to hw.networkLabel.take(40),
                "status" to status,
                "lastRespondedNonce" to respondedNonce.take(64),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (fix != null) {
                updates["latitude"] = fix.latitude
                updates["longitude"] = fix.longitude
                updates["accuracyMeters"] = fix.accuracyMeters.toDouble()
                updates["hasRealGpsFix"] = true
                updates["locationSourceLabel"] = if (fix.isLastKnownFallback) {
                    "Last Known GPS (${fix.provider})"
                } else {
                    "Live GPS (${fix.provider})"
                }
                updates["addressLabel"] = if (fix.isLastKnownFallback) {
                    "Last Known Device GPS"
                } else {
                    "Live GPS Fix (Fused Location)"
                }
                updates["areaLabel"] = if (fix.accuracyMeters > 0f) {
                    "Device sensor · ±${fix.accuracyMeters.toInt()}m"
                } else {
                    "Device sensor · ${fix.provider}"
                }
                updates["locationSharingConsent"] = true
                updates["lastLocationUpdatedAt"] = FieldValue.serverTimestamp()
            } else if (!failureReason.isNullOrBlank()) {
                updates["locationSourceLabel"] = failureReason.take(120)
            }

            val deviceRef = db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
            deviceRef.update(updates).await()

            if (fix != null) {
                val pointId = "pt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val pointPayload = mapOf(
                    "ownerUid" to ownerUid,
                    "deviceId" to deviceId,
                    "pairedDeviceUid" to uid,
                    "latitude" to fix.latitude,
                    "longitude" to fix.longitude,
                    "accuracyMeters" to fix.accuracyMeters.toDouble(),
                    "batteryPercent" to hw.batteryPercent.toLong(),
                    "source" to (if (fix.isLastKnownFallback) "Last Known GPS (${fix.provider})" else "Live GPS (${fix.provider})"),
                    "timestampMillis" to fix.timestampMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                deviceRef.collection("history").document(pointId).set(pointPayload).await()
            }
        }
    }

    /** Second-phone action: revokes consent and clears stored GPS coordinates on the controller's doc. */
    suspend fun revokeConsentOnCloud(ownerUid: String, deviceId: String): Result<Unit> {
        return runCatchingFirestore(OperationType.UPDATE, "users/$ownerUid/devices/$deviceId") {
            requireUid()
            db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(
                    mapOf(
                        "locationSharingConsent" to false,
                        "consentUpdatedAt" to FieldValue.serverTimestamp(),
                        "hasRealGpsFix" to false,
                        "latitude" to 0.0,
                        "longitude" to 0.0,
                        "accuracyMeters" to 0.0,
                        "status" to DeviceStatus.OFFLINE.name,
                        "locationSourceLabel" to "Consent Revoked",
                        "addressLabel" to "Location sharing stopped by device owner",
                        "areaLabel" to "Consent revoked",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        }
    }

    suspend fun deleteCloudDevice(ownerUid: String, deviceId: String): Result<Unit> {
        return runCatchingFirestore(OperationType.DELETE, "users/$ownerUid/devices/$deviceId") {
            requireUid()
            db.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .delete().await()
        }
    }

    suspend fun deleteAccountCloudData(ownerUid: String): Result<Unit> {
        return runCatchingFirestore(OperationType.DELETE, "users/$ownerUid") {
            requireUid()
            val userRef = db.collection("users").document(ownerUid)
            val devicesSnapshot = userRef.collection("devices").get().await()
            for (deviceDoc in devicesSnapshot.documents) {
                val historySnapshot = deviceDoc.reference.collection("history").get().await()
                for (historyDoc in historySnapshot.documents) {
                    historyDoc.reference.delete().await()
                }
                deviceDoc.reference.delete().await()
            }
            userRef.delete().await()
        }
    }

    private suspend inline fun <T> runCatchingFirestore(
        operationType: OperationType,
        path: String,
        crossinline block: suspend () -> T,
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operationType, path)
            Result.failure(e)
        }
    }

    companion object {
        const val PAIRING_TTL_MILLIS = 10 * 60 * 1000L // 10 minutes
    }
}
