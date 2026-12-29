package com.example.data.repository

import com.example.alarm.AlarmSoundPreference
import com.example.data.local.PhoneGuardDao
import com.example.data.local.PreferencesManager
import com.example.data.location.LocationDataSource
import com.example.data.location.LocationFetchResult
import com.example.data.model.AlertSeverity
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.LocationPointEntity
import com.example.data.model.PermissionStatus
import com.example.data.model.SecurityAlertEntity
import com.example.data.model.StolenReportEntity
import com.example.data.model.UserProfile
import com.example.ui.util.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID

sealed interface PingLocationOutcome {
    data class Success(val device: DeviceEntity, val message: String) : PingLocationOutcome
    data class PermissionRequired(val message: String) : PingLocationOutcome
    data class GpsDisabled(val message: String) : PingLocationOutcome
    data class NoInternet(val message: String) : PingLocationOutcome
    data class Unavailable(val message: String) : PingLocationOutcome
    data class RemoteDevicePending(val message: String) : PingLocationOutcome
}

class PhoneGuardRepository(
    private val dao: PhoneGuardDao,
    private val prefs: PreferencesManager,
    private val locationHelper: LocationDataSource,
) {
    val devices: Flow<List<DeviceEntity>> = dao.observeDevices()
    val locationHistory: Flow<List<LocationPointEntity>> = dao.observeAllLocationHistory()
    val alerts: Flow<List<SecurityAlertEntity>> = dao.observeAlerts()
    val stolenReports: Flow<List<StolenReportEntity>> = dao.observeStolenReports()
    val userProfile: Flow<UserProfile> = prefs.userProfileFlow
    val selectedDeviceId: Flow<String> = prefs.selectedDeviceIdFlow
    val alarmSoundPreference: Flow<AlarmSoundPreference> = prefs.alarmSoundPreferenceFlow
    val lastCloudSyncMillis: Flow<Long> = prefs.lastCloudSyncMillisFlow

    suspend fun ensureSeeded() {
        ensureLiveModeInitialized()
    }

    suspend fun ensureLiveModeInitialized() {

        val currentList = dao.observeDevices().first()
        val existingCurrent = currentList.firstOrNull { it.isCurrentDevice }
        val hw = locationHelper.readDeviceHardwareSnapshot()
        val savedRealFix = prefs.lastKnownRealLocationFlow.first()

        if (existingCurrent == null) {
            val status = if (hw.batteryPercent in 0..15 && !hw.isCharging) {
                DeviceStatus.LOW_BATTERY
            } else {
                DeviceStatus.ONLINE
            }
            val realDevice = if (savedRealFix != null) {
                DeviceEntity(
                    id = CURRENT_DEVICE_ID,
                    name = hw.name,
                    model = hw.model,
                    manufacturer = hw.manufacturer,
                    androidVersion = hw.androidVersion,
                    imeiLastFour = "----",
                    status = status,
                    batteryPercent = hw.batteryPercent,
                    isCharging = hw.isCharging,
                    networkType = hw.networkLabel,
                    signalStrengthDbm = 0,
                    latitude = savedRealFix.latitude,
                    longitude = savedRealFix.longitude,
                    accuracyMeters = savedRealFix.accuracyMeters,
                    addressLabel = "Saved Device GPS (${savedRealFix.provider})",
                    areaLabel = if (savedRealFix.accuracyMeters > 0f) {
                        "Device sensor · ±${savedRealFix.accuracyMeters.toInt()}m"
                    } else {
                        "Device sensor · ${savedRealFix.provider}"
                    },
                    lastSeenMillis = savedRealFix.timestampMillis,
                    isCurrentDevice = true,
                    isLocked = false,
                    isRinging = false,
                    consentVerified = true,
                    pairingCode = "LOCAL",
                    hasRealGpsFix = true,
                    locationSourceLabel = "Last Known GPS (${savedRealFix.provider})",
                )
            } else {
                DeviceEntity(
                    id = CURRENT_DEVICE_ID,
                    name = hw.name,
                    model = hw.model,
                    manufacturer = hw.manufacturer,
                    androidVersion = hw.androidVersion,
                    imeiLastFour = "----",
                    status = status,
                    batteryPercent = hw.batteryPercent,
                    isCharging = hw.isCharging,
                    networkType = hw.networkLabel,
                    signalStrengthDbm = 0,
                    latitude = 0.0,
                    longitude = 0.0,
                    accuracyMeters = 0f,
                    addressLabel = "No GPS fix recorded yet",
                    areaLabel = "Tap Ping Device to capture live location",
                    lastSeenMillis = 0L,
                    isCurrentDevice = true,
                    isLocked = false,
                    isRinging = false,
                    consentVerified = true,
                    pairingCode = "LOCAL",
                    hasRealGpsFix = false,
                    locationSourceLabel = "Awaiting Live GPS",
                )
            }
            dao.insertDevice(realDevice)
            prefs.setSelectedDeviceId(realDevice.id)
        } else {
            val refreshed = existingCurrent.copy(
                name = hw.name,
                model = hw.model,
                manufacturer = hw.manufacturer,
                androidVersion = hw.androidVersion,
                batteryPercent = hw.batteryPercent,
                isCharging = hw.isCharging,
                networkType = hw.networkLabel,
            )
            dao.updateDevice(refreshed)
            val selectedId = prefs.selectedDeviceIdFlow.first()
            if (selectedId.isBlank()) {
                prefs.setSelectedDeviceId(refreshed.id)
            }
        }
    }

    companion object {
        const val CURRENT_DEVICE_ID = "dev_this_device"
    }

    fun checkPermissions(): PermissionStatus = locationHelper.checkPermissions()

    suspend fun setOnboardingComplete(complete: Boolean) = prefs.setOnboardingComplete(complete)

    suspend fun registerAccount(
        fullName: String,
        email: String,
        phoneNumber: String,
        password: String,
        pin: String,
    ) {
        prefs.registerAccount(fullName, email, phoneNumber, password, pin)
        ensureLiveModeInitialized()
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = CURRENT_DEVICE_ID,
                deviceName = "Account Security",
                title = "SAMFUND PHONE GUARD Account Created",
                description = "Your device-owner security PIN is active. Enable foreground location permission and tap Ping Device to record live GPS coordinates.",
                severity = AlertSeverity.INFO,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun login(email: String, password: String): Boolean {
        val ok = prefs.verifyLogin(email, password)
        if (ok) {
            ensureLiveModeInitialized()
        }
        return ok
    }

    suspend fun hasRegisteredLocalAccount(): Boolean = prefs.hasRegisteredLocalAccount()

    suspend fun hasOwnerPin(): Boolean = prefs.hasOwnerPin()

    suspend fun signOut() = prefs.signOut()

    suspend fun verifyOwnerPin(pin: String): Boolean = prefs.verifyOwnerPin(pin)

    suspend fun updateOwnerPin(newPin: String) {
        prefs.updateOwnerPin(newPin)
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = null,
                deviceName = "Owner Verification",
                title = "Security PIN Updated",
                description = "Your 4-digit SAMFUND PHONE GUARD owner verification PIN was changed successfully.",
                severity = AlertSeverity.INFO,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateProfile(fullName: String, phoneNumber: String, emergencyContact: String) =
        prefs.updateProfile(fullName, phoneNumber, emergencyContact)

    suspend fun setLocationConsent(accepted: Boolean) = prefs.setLocationConsent(accepted)
    suspend fun setAlertsEnabled(enabled: Boolean) = prefs.setAlertsEnabled(enabled)
    suspend fun setHistoryRecordingEnabled(enabled: Boolean) = prefs.setHistoryRecordingEnabled(enabled)
    suspend fun setLowBatteryAlertsEnabled(enabled: Boolean) = prefs.setLowBatteryAlertsEnabled(enabled)
    suspend fun setSelectedDeviceId(deviceId: String) = prefs.setSelectedDeviceId(deviceId)
    suspend fun setCloudSyncConsent(enabled: Boolean) = prefs.setCloudSyncConsent(enabled)
    suspend fun setLastCloudSyncMillis(millis: Long) = prefs.setLastCloudSyncMillis(millis)
    suspend fun setGoogleAutoSignInAllowed(allowed: Boolean) = prefs.setGoogleAutoSignInAllowed(allowed)
    suspend fun saveAlarmSoundPreference(soundId: String, customUri: String, customDisplayName: String) =
        prefs.saveAlarmSoundPreference(soundId, customUri, customDisplayName)

    suspend fun registerDevice(
        name: String,
        model: String,
        manufacturer: String,
        androidVersion: String,
        imeiLastFour: String,
        consentConfirmed: Boolean,
    ): DeviceEntity {
        val codeSuffix = (1000..9999).random()
        val pairingCode = "PG-${('A'..'Z').random()}${codeSuffix % 99}${(10..99).random()}"
        val now = System.currentTimeMillis()
        val newDevice = DeviceEntity(
            id = "dev_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            model = model.trim(),
            manufacturer = manufacturer.trim().ifEmpty { "Android" },
            androidVersion = androidVersion.trim().ifEmpty { "Android" },
            imeiLastFour = imeiLastFour.filter { it.isDigit() }.takeLast(4).ifEmpty { "----" },
            status = DeviceStatus.ONLINE,
            batteryPercent = -1,
            isCharging = false,
            networkType = "Pending",
            signalStrengthDbm = 0,
            latitude = 0.0,
            longitude = 0.0,
            accuracyMeters = 0f,
            addressLabel = "Awaiting first check-in",
            areaLabel = "No GPS fix recorded yet",
            lastSeenMillis = 0L,
            isCurrentDevice = false,
            isLocked = false,
            isRinging = false,
            consentVerified = consentConfirmed,
            pairingCode = pairingCode,
            hasRealGpsFix = false,
            locationSourceLabel = "Awaiting Check-In",
        )
        dao.insertDevice(newDevice)
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = newDevice.id,
                deviceName = newDevice.name,
                title = "New Device Connected",
                description = "${newDevice.model} paired with pairing code $pairingCode after owner consent verification. No GPS coordinates have been reported yet.",
                severity = AlertSeverity.INFO,
                isRead = false,
                timestampMillis = now,
            )
        )
        prefs.setSelectedDeviceId(newDevice.id)
        return newDevice
    }

    suspend fun refreshDeviceLocation(
        device: DeviceEntity,
        recordHistory: Boolean,
    ): PingLocationOutcome {
        if (!device.isCurrentDevice) {
            return if (device.status == DeviceStatus.OFFLINE) {
                PingLocationOutcome.RemoteDevicePending(
                    "${device.name} is offline or remote. Sign in with Google to request live GPS from a paired phone."
                )
            } else {
                PingLocationOutcome.RemoteDevicePending(
                    "${device.name} is a separate paired device. Sign in with Google to send a consented remote GPS request."
                )
            }
        }

        return when (val result = locationHelper.fetchCurrentForegroundLocation()) {
            is LocationFetchResult.Success -> {
                val fix = result.fix
                val hw = locationHelper.readDeviceHardwareSnapshot()
                val sourceLabel = if (fix.isLastKnownFallback) {
                    "Last Known GPS (${fix.provider})"
                } else {
                    "Live GPS (${fix.provider})"
                }
                val addressLabel = if (fix.isLastKnownFallback) {
                    "Last Known Device GPS"
                } else {
                    "Live GPS Fix (Fused Location)"
                }
                val updated = device.copy(
                    model = hw.model.ifBlank { device.model },
                    manufacturer = hw.manufacturer.ifBlank { device.manufacturer },
                    androidVersion = hw.androidVersion.ifBlank { device.androidVersion },
                    batteryPercent = if (hw.batteryPercent >= 0) hw.batteryPercent else device.batteryPercent,
                    isCharging = hw.isCharging,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    accuracyMeters = fix.accuracyMeters,
                    addressLabel = addressLabel,
                    areaLabel = if (fix.accuracyMeters > 0f) {
                        "Device sensor · ±${fix.accuracyMeters.toInt()}m"
                    } else {
                        "Device sensor · ${fix.provider}"
                    },
                    networkType = fix.networkLabel,
                    lastSeenMillis = fix.timestampMillis,
                    status = when {
                        device.status == DeviceStatus.STOLEN -> DeviceStatus.STOLEN
                        hw.batteryPercent in 0..15 && !hw.isCharging -> DeviceStatus.LOW_BATTERY
                        else -> DeviceStatus.ONLINE
                    },
                    hasRealGpsFix = true,
                    locationSourceLabel = sourceLabel,
                )
                dao.updateDevice(updated)
                prefs.saveLastKnownRealLocation(fix)
                if (recordHistory) {
                    dao.insertLocationPoint(
                        LocationPointEntity(
                            deviceId = updated.id,
                            latitude = fix.latitude,
                            longitude = fix.longitude,
                            accuracyMeters = fix.accuracyMeters,
                            batteryPercent = updated.batteryPercent,
                            addressLabel = Formatters.coordinates(fix.latitude, fix.longitude),
                            neighborhood = if (fix.isLastKnownFallback) "Last Known Device GPS" else "Live Foreground GPS",
                            source = sourceLabel,
                            timestampMillis = fix.timestampMillis,
                        )
                    )
                }
                val prefix = if (fix.isLastKnownFallback) "Last known GPS loaded" else "Live GPS updated"
                val acc = if (fix.accuracyMeters > 0f) " (±${fix.accuracyMeters.toInt()}m)" else ""
                PingLocationOutcome.Success(
                    device = updated,
                    message = "$prefix$acc at ${Formatters.fullTimestampWithSeconds(fix.timestampMillis)}.",
                )
            }

            LocationFetchResult.PermissionDenied -> {
                PingLocationOutcome.PermissionRequired(
                    "Location permission is required to read live GPS coordinates from this phone."
                )
            }

            LocationFetchResult.GpsDisabled -> {
                PingLocationOutcome.GpsDisabled(
                    "GPS / Location Services are turned off. Enable Location in device settings and tap Ping Device again."
                )
            }

            LocationFetchResult.NoInternet -> {
                PingLocationOutcome.NoInternet(
                    "No internet connection detected. Connect to Wi-Fi or mobile data and try again."
                )
            }

            LocationFetchResult.GpsAndInternetUnavailable -> {
                PingLocationOutcome.GpsDisabled(
                    "Both GPS/Location and internet are unavailable. Turn on Location and connect to a network to ping this device."
                )
            }

            is LocationFetchResult.LocationUnavailable -> {
                PingLocationOutcome.Unavailable(result.reason)
            }

            is LocationFetchResult.Error -> {
                PingLocationOutcome.Unavailable(result.message)
            }
        }
    }

    suspend fun toggleLock(device: DeviceEntity) {
        val updated = device.copy(isLocked = !device.isLocked)
        dao.updateDevice(updated)
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = device.id,
                deviceName = device.name,
                title = if (updated.isLocked) "Remote Lock Requested" else "Lock Request Cleared",
                description = if (updated.isLocked) {
                    "Queued owner-verified lock screen message. Applies immediately once the phone is online."
                } else {
                    "Device lock request cleared after owner verification."
                },
                severity = if (updated.isLocked) AlertSeverity.WARNING else AlertSeverity.INFO,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateDeviceRinging(deviceId: String, isRinging: Boolean) {
        val device = dao.observeDevices().first().firstOrNull { it.id == deviceId } ?: return
        if (device.isRinging != isRinging) {
            dao.updateDevice(device.copy(isRinging = isRinging))
        }
    }

    suspend fun recordAlarmEvent(
        deviceId: String?,
        deviceName: String,
        title: String,
        description: String,
        severity: AlertSeverity,
    ) {
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = deviceId,
                deviceName = deviceName,
                title = title,
                description = description,
                severity = severity,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun toggleRing(device: DeviceEntity) {
        val updated = device.copy(isRinging = !device.isRinging)
        dao.updateDevice(updated)
        recordAlarmEvent(
            deviceId = device.id,
            deviceName = device.name,
            title = if (updated.isRinging) "Alarm Playback Requested" else "Alarm Stopped",
            description = if (updated.isRinging) {
                "Sent start command to the native Android alarm foreground service."
            } else {
                "Alarm playback stopped by verified owner."
            },
            severity = AlertSeverity.INFO,
        )
    }

    suspend fun submitStolenReport(
        device: DeviceEntity,
        incidentDateLabel: String,
        lastSeenArea: String,
        policeReportNumber: String,
        contactPhone: String,
        details: String,
    ): StolenReportEntity {
        val now = System.currentTimeMillis()
        val refCode = "CASE-${(100000..999999).random()}"
        val report = StolenReportEntity(
            deviceId = device.id,
            deviceName = device.name,
            referenceCode = refCode,
            incidentDateLabel = incidentDateLabel.ifBlank { "Today" },
            lastSeenArea = lastSeenArea.ifBlank { device.addressLabel },
            policeReportNumber = policeReportNumber.trim(),
            contactPhone = contactPhone.trim(),
            details = details.trim(),
            createdAtMillis = now,
            statusLabel = "Active Recovery Case",
        )
        dao.insertStolenReport(report)
        dao.updateDevice(device.copy(status = DeviceStatus.STOLEN, isLocked = true))
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = device.id,
                deviceName = device.name,
                title = "Device Reported Stolen ($refCode)",
                description = "Lock request enabled and recovery report prepared. Tracking updates only resume if the phone is powered on and online.",
                severity = AlertSeverity.CRITICAL,
                isRead = false,
                timestampMillis = now,
            )
        )
        return report
    }

    suspend fun markDeviceRecovered(device: DeviceEntity) {
        dao.updateDevice(device.copy(status = DeviceStatus.ONLINE, isLocked = false, isRinging = false))
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = device.id,
                deviceName = device.name,
                title = "Device Marked Recovered",
                description = "${device.name} was restored to protected status by verified owner.",
                severity = AlertSeverity.INFO,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun removeDevice(deviceId: String) {
        dao.clearLocationHistoryForDevice(deviceId)
        dao.deleteDeviceById(deviceId)
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = null,
                deviceName = "Device Registry",
                title = "Device Disconnected",
                description = "A paired device and its saved history were removed after owner verification.",
                severity = AlertSeverity.WARNING,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearLocationHistory() {
        dao.clearAllLocationHistory()
        dao.insertAlert(
            SecurityAlertEntity(
                deviceId = null,
                deviceName = "Privacy Controls",
                title = "Location History Cleared",
                description = "All saved check-in records were permanently removed from this device.",
                severity = AlertSeverity.INFO,
                isRead = false,
                timestampMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteAllAccountData() {
        dao.clearAllLocationHistory()
        dao.deleteAllDevices()
        dao.deleteAllAlerts()
        dao.deleteAllStolenReports()
        prefs.clearAllAccountData()
    }

    suspend fun markAlertRead(alertId: Long) = dao.markAlertRead(alertId)
    suspend fun markAllAlertsRead() = dao.markAllAlertsRead()
    suspend fun deleteAlert(alertId: Long) = dao.deleteAlert(alertId)
}
