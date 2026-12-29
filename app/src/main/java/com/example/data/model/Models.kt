package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.alarm.AlarmSoundPreference

enum class DeviceStatus(val label: String) {
    ONLINE("Online & Protected"),
    OFFLINE("Offline · Last Known"),
    STOLEN("Reported Stolen"),
    LOW_BATTERY("Low Battery"),
}

enum class AlertSeverity(val label: String) {
    CRITICAL("Critical"),
    WARNING("Warning"),
    INFO("Info"),
}

enum class DeviceActionType(val label: String) {
    LOCK_DEVICE("Remote Lock Request"),
    RING_DEVICE("Play Alert Sound"),
    SHARE_LOCATION("Share Location"),
    REPORT_STOLEN("Report Stolen"),
    REMOVE_DEVICE("Remove Device"),
    CLEAR_HISTORY("Clear Location History"),
    MARK_RECOVERED("Mark Device Recovered"),
    DELETE_ACCOUNT("Delete Account & Data"),
}

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val model: String,
    val manufacturer: String,
    val androidVersion: String,
    val imeiLastFour: String,
    val status: DeviceStatus,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkType: String,
    val signalStrengthDbm: Int,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val addressLabel: String,
    val areaLabel: String,
    val lastSeenMillis: Long,
    val isCurrentDevice: Boolean,
    val isLocked: Boolean,
    val isRinging: Boolean,
    val consentVerified: Boolean,
    val pairingCode: String,
    val hasRealGpsFix: Boolean = false,
    val locationSourceLabel: String = "Awaiting Live GPS",
)

@Entity(tableName = "location_history")
data class LocationPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val batteryPercent: Int,
    val addressLabel: String,
    val neighborhood: String,
    val source: String,
    val timestampMillis: Long,
)

@Entity(tableName = "security_alerts")
data class SecurityAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String?,
    val deviceName: String,
    val title: String,
    val description: String,
    val severity: AlertSeverity,
    val isRead: Boolean,
    val timestampMillis: Long,
)

@Entity(tableName = "stolen_reports")
data class StolenReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val deviceName: String,
    val referenceCode: String,
    val incidentDateLabel: String,
    val lastSeenArea: String,
    val policeReportNumber: String,
    val contactPhone: String,
    val details: String,
    val createdAtMillis: Long,
    val statusLabel: String,
)

data class UserProfile(
    val fullName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val emergencyContact: String = "",
    val isLoggedIn: Boolean = false,
    val onboardingComplete: Boolean = false,
    val hasCustomPin: Boolean = false,
    val locationConsentAccepted: Boolean = false,
    val alertsEnabled: Boolean = true,
    val historyRecordingEnabled: Boolean = true,
    val lowBatteryAlertsEnabled: Boolean = true,
    val ownerVerifiedSession: Boolean = false,
    val cloudSyncConsentEnabled: Boolean = false,
)

data class PermissionStatus(
    val fineLocationGranted: Boolean = false,
    val coarseLocationGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
) {
    val anyLocationGranted: Boolean get() = fineLocationGranted || coarseLocationGranted
}

data class PendingOwnerAction(
    val actionType: DeviceActionType,
    val deviceId: String? = null,
    val title: String,
    val subtitle: String,
)

data class PhoneGuardUiState(
    val isLoading: Boolean = true,
    val userProfile: UserProfile = UserProfile(),
    val devices: List<DeviceEntity> = emptyList(),
    val selectedDeviceId: String = "",
    val locationHistory: List<LocationPointEntity> = emptyList(),
    val alerts: List<SecurityAlertEntity> = emptyList(),
    val stolenReports: List<StolenReportEntity> = emptyList(),
    val permissions: PermissionStatus = PermissionStatus(),
    val isRefreshingLocation: Boolean = false,
    val locationError: String? = null,
    val lastStatusMessage: String? = null,
    val pendingOwnerAction: PendingOwnerAction? = null,
    val ownerPinError: String? = null,
    val alertFilter: AlertSeverity? = null,
    val historyDeviceFilterId: String? = null,
    val selectedHistoryPointId: Long? = null,
    val activeAuthError: String? = null,
    val lastGeneratedPairingCode: String? = null,
    val localDeviceId: String = "",
    val isCloudSignedIn: Boolean = false,
    val cloudUserEmail: String = "",
    val cloudUserName: String = "",
    val isCloudBusy: Boolean = false,
    val cloudError: String? = null,
    val activePairingCode: String? = null,
    val activePairingExpiresAtMillis: Long = 0L,
    val activePairingStatus: String = "",
    val activePairingClaimedName: String = "",
    val lookedUpPairingCode: String? = null,
    val lookedUpControllerLabel: String? = null,
    val remotePairingControllerLabel: String? = null,
    val remotePairingCode: String? = null,
    val remoteSharingConsentEnabled: Boolean = false,
    val isAwaitingRemotePing: Boolean = false,
    val isRunningOnEmulator: Boolean = false,
    val isAlarmActuallyPlaying: Boolean = false,
    val isAlarmInPreviewMode: Boolean = false,
    val alarmStatusMessage: String? = null,
    val ringError: String? = null,
    val isAwaitingRemoteRing: Boolean = false,
    val alarmSound: AlarmSoundPreference = AlarmSoundPreference(),
    val lastCloudSyncMillis: Long = 0L,
) {
    val selectedDevice: DeviceEntity?
        get() = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()

    val unreadAlertCount: Int
        get() = alerts.count { !it.isRead }

    val securityScore: Int
        get() {
            var score = 40
            if (permissions.anyLocationGranted) score += 20
            if (permissions.notificationsGranted) score += 10
            if (userProfile.hasCustomPin) score += 15
            if (userProfile.locationConsentAccepted) score += 10
            if (devices.none { it.status == DeviceStatus.STOLEN }) score += 5
            return score.coerceIn(0, 100)
        }
}
