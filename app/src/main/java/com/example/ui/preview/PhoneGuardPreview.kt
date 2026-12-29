package com.example.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.example.data.model.DeviceActionType
import com.example.data.model.DeviceStatus
import com.example.data.model.PendingOwnerAction
import com.example.data.model.PhoneGuardUiState
import com.example.data.model.UserProfile
import com.example.ui.navigation.PhoneGuardAppShell
import com.example.ui.navigation.Routes
import com.example.ui.theme.PhoneGuardTheme

/**
 * Clean in-memory preview of SAMFUND PHONE GUARD by SAMFUND GADGETS.
 * Uses no sample devices, no fake GPS coordinates, and no default PIN.
 */
@Preview(name = "SAMFUND PHONE GUARD Preview", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun PhoneGuardInteractivePreview() {
    var state by remember {
        mutableStateOf(
            PhoneGuardUiState(
                isLoading = false,
                userProfile = UserProfile(
                    isLoggedIn = false,
                    onboardingComplete = false,
                    hasCustomPin = false,
                ),
            )
        )
    }
    var storedPin by remember { mutableStateOf<String?>(null) }
    var pendingCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requestPin(
        type: DeviceActionType,
        deviceId: String?,
        title: String,
        subtitle: String,
        onAuthorized: () -> Unit,
    ) {
        pendingCallback = onAuthorized
        state = state.copy(
            pendingOwnerAction = PendingOwnerAction(type, deviceId, title, subtitle),
            ownerPinError = null,
        )
    }

    PhoneGuardTheme {
        PhoneGuardAppShell(
            uiState = state,
            initialRoute = Routes.AUTH,
            onCompleteOnboarding = {
                state = state.copy(userProfile = state.userProfile.copy(onboardingComplete = true))
            },
            onClearAuthError = { state = state.copy(activeAuthError = null) },
            onLogin = { email, password, onSuccess ->
                if (!email.contains("@") || password.length < 6) {
                    state = state.copy(activeAuthError = "Enter a valid email and password (6+ characters).")
                } else {
                    state = state.copy(
                        activeAuthError = null,
                        userProfile = state.userProfile.copy(email = email, isLoggedIn = true, onboardingComplete = true),
                    )
                    onSuccess()
                }
            },
            onRegisterAccount = { name, email, phone, password, pin, onSuccess ->
                when {
                    name.trim().length < 2 -> state = state.copy(activeAuthError = "Enter your full name.")
                    !email.contains("@") -> state = state.copy(activeAuthError = "Enter a valid email address.")
                    password.length < 6 -> state = state.copy(activeAuthError = "Password must be at least 6 characters.")
                    pin.length != 4 || pin.any { !it.isDigit() } -> state = state.copy(activeAuthError = "PIN must be 4 digits.")
                    else -> {
                        storedPin = pin
                        state = state.copy(
                            activeAuthError = null,
                            userProfile = state.userProfile.copy(
                                fullName = name.trim(),
                                email = email.trim(),
                                phoneNumber = phone.trim(),
                                hasCustomPin = true,
                                isLoggedIn = true,
                                onboardingComplete = true,
                            ),
                        )
                        onSuccess()
                    }
                }
            },
            onSelectDevice = { id -> state = state.copy(selectedDeviceId = id) },
            onRequestLocationPermission = {
                state = state.copy(lastStatusMessage = "Run on an Android device to grant GPS permission.")
            },
            onRequestNotificationPermission = {
                state = state.copy(lastStatusMessage = "Run on an Android device to grant notification permission.")
            },
            onShowMessage = { msg -> state = state.copy(lastStatusMessage = msg) },
            onClearStatusMessage = { state = state.copy(lastStatusMessage = null) },
            onRefreshLocation = { device ->
                state = state.copy(
                    locationError = "Preview mode cannot access hardware GPS. Run SAMFUND PHONE GUARD on an Android device to ping ${device.name}.",
                )
            },
            onClearLocationError = { state = state.copy(locationError = null) },
            onToggleRing = { device ->
                state = state.copy(
                    devices = state.devices.map { if (it.id == device.id) it.copy(isRinging = !it.isRinging) else it },
                )
            },
            onToggleLockVerified = { device ->
                requestPin(
                    type = DeviceActionType.LOCK_DEVICE,
                    deviceId = device.id,
                    title = if (device.isLocked) "Clear Lock Request" else "Verify Remote Lock",
                    subtitle = "Confirm ownership to update lock status for ${device.name}.",
                ) {
                    state = state.copy(
                        devices = state.devices.map { if (it.id == device.id) it.copy(isLocked = !it.isLocked) else it },
                    )
                }
            },
            onMarkRecoveredVerified = { device ->
                requestPin(
                    type = DeviceActionType.MARK_RECOVERED,
                    deviceId = device.id,
                    title = "Mark Device Recovered",
                    subtitle = "Confirm ${device.name} is back in your possession.",
                ) {
                    state = state.copy(
                        devices = state.devices.map {
                            if (it.id == device.id) it.copy(status = DeviceStatus.ONLINE, isLocked = false) else it
                        },
                    )
                }
            },
            onClearPairingCodeBanner = { state = state.copy(lastGeneratedPairingCode = null) },
            onRegisterDevice = { _, _, _, _, _, _, _ ->
                state = state.copy(lastStatusMessage = "Sign in with Google on an Android phone to pair devices securely.")
            },
            onSubmitStolenReportVerified = { _, _, _, _, _, _, _ -> },
            onSetHistoryDeviceFilter = { filter -> state = state.copy(historyDeviceFilterId = filter) },
            onSelectHistoryPoint = { id -> state = state.copy(selectedHistoryPointId = id) },
            onClearHistoryVerified = {
                requestPin(
                    type = DeviceActionType.CLEAR_HISTORY,
                    deviceId = null,
                    title = "Clear Location History",
                    subtitle = "Confirm your private owner PIN to clear saved check-ins.",
                ) {
                    state = state.copy(locationHistory = emptyList())
                }
            },
            onSetAlertFilter = { filter -> state = state.copy(alertFilter = filter) },
            onMarkAlertRead = { id ->
                state = state.copy(alerts = state.alerts.map { if (it.id == id) it.copy(isRead = true) else it })
            },
            onMarkAllAlertsRead = {
                state = state.copy(alerts = state.alerts.map { it.copy(isRead = true) })
            },
            onDeleteAlert = { id ->
                state = state.copy(alerts = state.alerts.filterNot { it.id == id })
            },
            onUpdateProfile = { name, phone, emergency ->
                state = state.copy(
                    userProfile = state.userProfile.copy(
                        fullName = name.trim(),
                        phoneNumber = phone.trim(),
                        emergencyContact = emergency.trim(),
                    ),
                )
            },
            onUpdatePin = { oldPin, newPin, onResult ->
                val current = storedPin
                when {
                    current != null && oldPin != current -> onResult(false, "Current PIN is incorrect.")
                    newPin.length != 4 || newPin.any { !it.isDigit() } -> onResult(false, "PIN must be 4 digits.")
                    else -> {
                        storedPin = newPin
                        state = state.copy(userProfile = state.userProfile.copy(hasCustomPin = true))
                        onResult(true, "Owner PIN saved.")
                    }
                }
            },
            onToggleAlerts = { state = state.copy(userProfile = state.userProfile.copy(alertsEnabled = it)) },
            onToggleHistoryRecording = { state = state.copy(userProfile = state.userProfile.copy(historyRecordingEnabled = it)) },
            onToggleLowBatteryAlerts = { state = state.copy(userProfile = state.userProfile.copy(lowBatteryAlertsEnabled = it)) },
            onRemoveDeviceVerified = { device ->
                requestPin(
                    type = DeviceActionType.REMOVE_DEVICE,
                    deviceId = device.id,
                    title = "Remove Device",
                    subtitle = "Confirm your private owner PIN to disconnect ${device.name}.",
                ) {
                    state = state.copy(devices = state.devices.filterNot { it.id == device.id })
                }
            },
            onSignOut = { onSignedOut ->
                state = state.copy(userProfile = state.userProfile.copy(isLoggedIn = false))
                onSignedOut()
            },
            onDismissOwnerVerification = {
                pendingCallback = null
                state = state.copy(pendingOwnerAction = null, ownerPinError = null)
            },
            onSubmitOwnerPin = { entered ->
                if (storedPin != null && entered == storedPin) {
                    val cb = pendingCallback
                    pendingCallback = null
                    state = state.copy(pendingOwnerAction = null, ownerPinError = null)
                    cb?.invoke()
                } else {
                    state = state.copy(ownerPinError = "Incorrect security PIN. Try again.")
                }
            },
            onCreateOwnerPin = { newPin ->
                if (newPin.length == 4 && newPin.all { it.isDigit() }) {
                    storedPin = newPin
                    val cb = pendingCallback
                    pendingCallback = null
                    state = state.copy(
                        userProfile = state.userProfile.copy(hasCustomPin = true),
                        pendingOwnerAction = null,
                        ownerPinError = null,
                    )
                    cb?.invoke()
                } else {
                    state = state.copy(ownerPinError = "PIN must be 4 digits.")
                }
            },
        )
    }
}
