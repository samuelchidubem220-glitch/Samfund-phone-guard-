package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfileDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val displayName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val emergencyContact: String = "",
    val alertsEnabled: Boolean? = null,
    val historyRecordingEnabled: Boolean? = null,
    val lowBatteryAlertsEnabled: Boolean? = null,
    val locationConsentAccepted: Boolean? = null,
    val alarmSoundId: String = "",
    val cloudSyncConsentEnabled: Boolean? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudDevice(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val ownerUid: String = "",
    val pairedDeviceUid: String = "",
    val name: String = "",
    val model: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val imeiLastFour: String = "",
    val status: String = DeviceStatus.ONLINE.name,
    val batteryPercent: Long = -1L,
    val charging: Boolean = false,
    val networkType: String = "Pending",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val hasRealGpsFix: Boolean = false,
    val locationSourceLabel: String = "Awaiting Live GPS",
    val addressLabel: String = "No GPS fix recorded yet",
    val areaLabel: String = "Awaiting first check-in",
    val locationSharingConsent: Boolean = false,
    @ServerTimestamp val consentUpdatedAt: Timestamp? = null,
    val pairingCode: String = "",
    val locked: Boolean = false,
    val ringing: Boolean = false,
    val pingRequestNonce: String = "",
    @ServerTimestamp val pingRequestedAt: Timestamp? = null,
    val lastRespondedNonce: String = "",
    val ringCommandNonce: String = "",
    val ringCommandAction: String = "",
    val ringCommandStatus: String = "",
    val ringCommandMessage: String = "",
    val lastRingRespondedNonce: String = "",
    @ServerTimestamp val lastLocationUpdatedAt: Timestamp? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDeviceEntity(localDeviceId: String): DeviceEntity {
        val parsedStatus = runCatching { DeviceStatus.valueOf(status) }.getOrDefault(DeviceStatus.ONLINE)
        val effectiveLastSeenMillis = when {
            hasRealGpsFix && lastLocationUpdatedAt != null -> lastLocationUpdatedAt.toDate().time
            lastSeenAt != null -> lastSeenAt.toDate().time
            else -> 0L
        }
        val effectiveAddress = when {
            hasRealGpsFix -> addressLabel.ifBlank { "Live GPS Fix" }
            !locationSharingConsent -> "Location sharing consent revoked"
            else -> addressLabel.ifBlank { "Awaiting first live GPS fix" }
        }
        val resolvedId = deviceId.ifBlank { id }
        return DeviceEntity(
            id = resolvedId,
            name = name.ifBlank { model.ifBlank { "Android Device" } },
            model = model.ifBlank { "Android Phone" },
            manufacturer = manufacturer.ifBlank { "Android" },
            androidVersion = androidVersion.ifBlank { "Android" },
            imeiLastFour = imeiLastFour.ifBlank { "----" },
            status = if (!locationSharingConsent && resolvedId != localDeviceId) DeviceStatus.OFFLINE else parsedStatus,
            batteryPercent = batteryPercent.toInt().coerceIn(-1, 100),
            isCharging = charging,
            networkType = networkType.ifBlank { "Pending" },
            signalStrengthDbm = 0,
            latitude = if (hasRealGpsFix) latitude else 0.0,
            longitude = if (hasRealGpsFix) longitude else 0.0,
            accuracyMeters = if (hasRealGpsFix) accuracyMeters.toFloat() else 0f,
            addressLabel = effectiveAddress,
            areaLabel = areaLabel.ifBlank {
                if (hasRealGpsFix) "Device sensor" else "Waiting for phone check-in"
            },
            lastSeenMillis = effectiveLastSeenMillis,
            isCurrentDevice = resolvedId == localDeviceId,
            isLocked = locked,
            isRinging = ringing,
            consentVerified = locationSharingConsent,
            pairingCode = pairingCode.ifBlank { "LOCAL" },
            hasRealGpsFix = hasRealGpsFix,
            locationSourceLabel = locationSourceLabel.ifBlank {
                if (hasRealGpsFix) "Live GPS" else "Awaiting Live GPS"
            },
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PairingSessionDoc(
    @DocumentId val code: String = "",
    val ownerUid: String = "",
    val controllerDeviceId: String = "",
    val controllerLabel: String = "",
    val status: String = "PENDING",
    val pairedDeviceId: String = "",
    val pairedDeviceUid: String = "",
    val pairedDeviceName: String = "",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudLocationPointDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val deviceId: String = "",
    val pairedDeviceUid: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val batteryPercent: Long = -1L,
    val source: String = "",
    val timestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class CloudAuthSnapshot(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
) {
    val isSignedIn: Boolean get() = uid.isNotBlank()
}
