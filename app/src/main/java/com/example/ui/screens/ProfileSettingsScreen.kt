package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.DeviceEntity
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.GlassCard
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.PhoneGuardLogoMark
import com.example.ui.components.PrimaryEmeraldButton
import com.example.ui.components.SectionLabel
import com.example.ui.components.TopScreenHeader
import com.example.ui.components.TransparencyNoticeBanner
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters

@Composable
fun ProfileSettingsScreen(
    uiState: PhoneGuardUiState,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    onUpdateProfile: (name: String, phone: String, emergencyContact: String) -> Unit,
    onUpdatePin: (currentPin: String, newPin: String, onResult: (Boolean, String) -> Unit) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onToggleHistoryRecording: (Boolean) -> Unit,
    onToggleLowBatteryAlerts: (Boolean) -> Unit,
    onRemoveDeviceVerified: (DeviceEntity) -> Unit,
    onClearHistoryVerified: () -> Unit,
    onOpenAlarmSoundSettings: () -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    onGoogleSignIn: (() -> Unit)? = null,
    onClearCloudError: () -> Unit = {},
    onSetCloudSyncConsent: (Boolean) -> Unit = {},
    onSyncCloudNow: () -> Unit = {},
    onDisconnectGoogle: () -> Unit = {},
    onRevokeRemoteSharing: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var showEditProfile by remember { mutableStateOf(false) }
    var showChangePin by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        TopScreenHeader(
            title = "Profile & Settings",
            subtitle = "Security, permissions & privacy",
        )

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Owner Profile Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        border = BorderStroke(2.dp, EmeraldBright.copy(alpha = 0.65f)),
                        modifier = Modifier.size(64.dp),
                    ) {
                        BundledAssetImage(
                            resId = R.drawable.img_owner_avatar,
                            contentDescription = "Account owner portrait",
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            uiState.userProfile.fullName.ifBlank { "SAMFUND PHONE GUARD Owner" },
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Text(
                            uiState.userProfile.email.ifBlank { "Local device account" },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        if (uiState.userProfile.phoneNumber.isNotBlank()) {
                            Text(uiState.userProfile.phoneNumber, style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                        }
                    }
                    IconButton(
                        onClick = { showEditProfile = true },
                        modifier = Modifier.testTag("profile_edit_button"),
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit profile", tint = EmeraldBright)
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = NavyOutlineSubtle)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Emergency Contact", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Text(
                        uiState.userProfile.emergencyContact.ifBlank { "Not set" },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                    )
                }
            }

            // Encrypted Cloud Multi-Device Sync Card
            SectionLabel(text = "Google Account & Cloud Sync")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (uiState.isCloudSignedIn) Icons.Filled.CloudDone else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (uiState.isCloudSignedIn) EmeraldBright else AmberWarning,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = if (uiState.isCloudSignedIn) "Google Sync Connected" else "Google Sync Disconnected",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (uiState.isCloudSignedIn) EmeraldBright else AmberWarning,
                            )
                            Text(
                                text = if (uiState.isCloudSignedIn) {
                                    uiState.cloudUserEmail.ifBlank { "Firebase Google session active" }
                                } else {
                                    "Sign in with Google to sync devices, settings & location history."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    if (!uiState.isCloudSignedIn && onGoogleSignIn != null) {
                        if (uiState.isCloudBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = EmeraldBright,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            TextButton(
                                onClick = onGoogleSignIn,
                                modifier = Modifier.testTag("settings_google_sign_in"),
                            ) {
                                Text("Sign In", color = EmeraldBright)
                            }
                        }
                    }
                }

                if (uiState.cloudError != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CoralContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, null, tint = CoralAlert, modifier = Modifier.size(16.dp))
                        Text(
                            text = uiState.cloudError,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert,
                            modifier = Modifier.weight(1f).testTag("settings_cloud_error"),
                        )
                        TextButton(onClick = onClearCloudError) {
                            Text("OK", color = CoralAlert)
                        }
                    }
                }

                HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                SettingToggleRow(
                    title = "Cloud Sync Consent",
                    subtitle = "Sync registered devices, preferences, and real GPS history to encrypted Firebase Firestore. PIN hashes and local custom audio stay on-device.",
                    checked = uiState.userProfile.cloudSyncConsentEnabled,
                    onCheckedChange = onSetCloudSyncConsent,
                    tag = "toggle_cloud_sync_consent",
                )

                if (uiState.isCloudSignedIn) {
                    HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Last Cloud Sync", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Text(
                            text = if (uiState.lastCloudSyncMillis > 0L) {
                                Formatters.fullTimestampWithSeconds(uiState.lastCloudSyncMillis)
                            } else {
                                "Not synced yet"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.lastCloudSyncMillis > 0L) EmeraldBright else TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PrimaryEmeraldButton(
                            text = if (uiState.isCloudBusy) "Syncing..." else "Sync Now",
                            icon = Icons.Filled.Sync,
                            onClick = onSyncCloudNow,
                            enabled = !uiState.isCloudBusy && uiState.userProfile.cloudSyncConsentEnabled,
                            modifier = Modifier.weight(1f).testTag("settings_sync_now"),
                        )
                        NavyOutlinedButton(
                            text = "Disconnect",
                            onClick = onDisconnectGoogle,
                            tint = TextSecondary,
                            borderColor = NavyOutline,
                            modifier = Modifier.weight(1f).testTag("settings_disconnect_google"),
                        )
                    }
                }

                if (uiState.localDeviceId.isNotBlank()) {
                    HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("This Device ID", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Text(
                            text = uiState.localDeviceId,
                            style = MaterialTheme.typography.labelSmall,
                            color = SkyInfo,
                        )
                    }
                }
                if (uiState.remoteSharingConsentEnabled && !uiState.remotePairingControllerLabel.isNullOrBlank()) {
                    HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        text = "Sharing live GPS (with consent) with ${uiState.remotePairingControllerLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldBright,
                    )
                    if (onRevokeRemoteSharing != null) {
                        Spacer(Modifier.height(8.dp))
                        NavyOutlinedButton(
                            text = "Revoke Consent & Stop Sharing",
                            tint = CoralAlert,
                            borderColor = CoralAlert.copy(alpha = 0.55f),
                            onClick = onRevokeRemoteSharing,
                            modifier = Modifier.fillMaxWidth().testTag("settings_revoke_consent"),
                        )
                    }
                }
            }

            // Permissions Center
            SectionLabel(text = "Permissions Center")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                PermissionRow(
                    icon = Icons.Filled.MyLocation,
                    title = "Foreground Location",
                    status = when {
                        uiState.permissions.fineLocationGranted -> "Precise GPS Enabled"
                        uiState.permissions.anyLocationGranted -> "Approximate Enabled"
                        else -> "Not Granted"
                    },
                    granted = uiState.permissions.anyLocationGranted,
                    onAction = {
                        if (uiState.permissions.fineLocationGranted) {
                            onShowMessage("Precise foreground location is already enabled.")
                        } else {
                            onRequestLocationPermission()
                        }
                    },
                    tag = "settings_location_perm",
                )
                HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                PermissionRow(
                    icon = Icons.Filled.Notifications,
                    title = "Security Notifications",
                    status = if (uiState.permissions.notificationsGranted) "Allowed" else "Blocked",
                    granted = uiState.permissions.notificationsGranted,
                    onAction = {
                        if (uiState.permissions.notificationsGranted) {
                            onShowMessage("Security notifications are already enabled.")
                        } else {
                            onRequestNotificationPermission()
                        }
                    },
                    tag = "settings_notif_perm",
                )
                Spacer(Modifier.height(10.dp))
                NavyOutlinedButton(
                    text = "Open Android App Settings",
                    icon = Icons.Filled.Settings,
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        val opened = runCatching { context.startActivity(intent) }.isSuccess
                        if (!opened) {
                            onShowMessage("Unable to open system settings on this device.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("settings_open_system_settings"),
                )
            }

            // Security & Privacy Controls
            SectionLabel(text = "Security & Privacy")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { showChangePin = true },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().testTag("settings_change_pin"),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Key, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Owner Verification PIN", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                if (uiState.userProfile.hasCustomPin) "Private 4-digit PIN active" else "Not configured yet — tap to set",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.userProfile.hasCustomPin) TextSecondary else AmberWarning,
                            )
                        }
                        Text(
                            if (uiState.userProfile.hasCustomPin) "Change" else "Set PIN",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldBright,
                        )
                    }
                }
                HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                Surface(
                    onClick = onOpenAlarmSoundSettings,
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().testTag("settings_alarm_sound"),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Alarm Sound Settings", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                "Selected: ${uiState.alarmSound.effectiveLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldBright,
                            )
                        }
                        Text(
                            "Change",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldBright,
                        )
                    }
                }
                HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                SettingToggleRow(
                    title = "Record Location History",
                    subtitle = "Save foreground check-ins locally on this device",
                    checked = uiState.userProfile.historyRecordingEnabled,
                    onCheckedChange = onToggleHistoryRecording,
                    tag = "toggle_history_recording",
                )
                HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 8.dp))
                SettingToggleRow(
                    title = "Security Alert Feed",
                    subtitle = "Log lock requests and offline state changes",
                    checked = uiState.userProfile.alertsEnabled,
                    onCheckedChange = onToggleAlerts,
                    tag = "toggle_alerts_enabled",
                )
                HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 8.dp))
                SettingToggleRow(
                    title = "Low Battery Snapshots",
                    subtitle = "Flag devices before battery shuts down",
                    checked = uiState.userProfile.lowBatteryAlertsEnabled,
                    onCheckedChange = onToggleLowBatteryAlerts,
                    tag = "toggle_low_battery_alerts",
                )
            }

            // Connected Devices Management (PIN-gated removal)
            if (uiState.devices.isNotEmpty()) {
                SectionLabel(text = "Paired Devices (${uiState.devices.size})")
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    uiState.devices.forEachIndexed { idx, device ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, null, tint = SkyInfo, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    "${device.model} · IMEI ••••${device.imeiLastFour}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            if (!device.isCurrentDevice) {
                                IconButton(
                                    onClick = { onRemoveDeviceVerified(device) },
                                    modifier = Modifier.testTag("remove_device_${device.id}"),
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove device", tint = CoralAlert)
                                }
                            } else {
                                Text("This phone", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                            }
                        }
                        if (idx < uiState.devices.lastIndex) {
                            HorizontalDivider(color = NavyOutlineSubtle, modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                }
            }

            // Data & Account Controls
            SectionLabel(text = "Data & Account")
            NavyOutlinedButton(
                text = "Clear Location History",
                icon = Icons.Filled.DeleteOutline,
                tint = AmberWarning,
                borderColor = AmberWarning.copy(alpha = 0.5f),
                onClick = onClearHistoryVerified,
                modifier = Modifier.fillMaxWidth().testTag("settings_clear_history"),
            )

            NavyOutlinedButton(
                text = "Sign Out",
                icon = Icons.AutoMirrored.Filled.ExitToApp,
                tint = CoralAlert,
                borderColor = CoralAlert.copy(alpha = 0.5f),
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("settings_sign_out"),
            )

            NavyOutlinedButton(
                text = "Delete Account & All Data",
                icon = Icons.Filled.DeleteOutline,
                tint = CoralAlert,
                borderColor = CoralAlert.copy(alpha = 0.7f),
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth().testTag("settings_delete_account"),
            )

            TransparencyNoticeBanner()

            // Official Brand & About Section
            SectionLabel(text = "About")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = EmeraldBright.copy(alpha = 0.28f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PhoneGuardLogoMark(size = 54.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SAMFUND PHONE GUARD",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Owned & Operated by SAMFUND GADGETS",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Consent-based Android device protection, real-time foreground GPS check-ins, and owner-verified recovery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            Surface(
                onClick = { showPrivacyDialog = true },
                color = NavyCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NavyOutlineSubtle),
                modifier = Modifier.fillMaxWidth().testTag("settings_privacy_policy"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.PrivacyTip, contentDescription = null, tint = EmeraldBright, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Privacy Policy & Location Disclosure", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Foreground GPS only · No ads · Delete data anytime", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Text("View", style = MaterialTheme.typography.labelMedium, color = EmeraldBright)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Shield, null, tint = EmeraldBright, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (uiState.isRunningOnEmulator) {
                        "SAMFUND PHONE GUARD v${BuildConfig.VERSION_NAME} · SAMFUND GADGETS · Emulator"
                    } else {
                        "SAMFUND PHONE GUARD v${BuildConfig.VERSION_NAME} · SAMFUND GADGETS · Live Device"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
        }
    }

    if (showEditProfile) {
        EditProfileDialog(
            initialName = uiState.userProfile.fullName,
            initialPhone = uiState.userProfile.phoneNumber,
            initialEmergency = uiState.userProfile.emergencyContact,
            onDismiss = { showEditProfile = false },
            onSave = { name, phone, emergency ->
                onUpdateProfile(name, phone, emergency)
                showEditProfile = false
            },
        )
    }

    if (showChangePin) {
        ChangePinDialog(
            hasCustomPin = uiState.userProfile.hasCustomPin,
            onDismiss = { showChangePin = false },
            onSubmit = onUpdatePin,
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = NavyCard,
            title = { Text("Delete Account & Data?", color = CoralAlert) },
            text = {
                Text(
                    "This permanently deletes your SAMFUND PHONE GUARD profile, paired device records, saved GPS history, stolen reports, and alerts from this device and encrypted cloud sync. You will verify your 4-digit PIN next.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button"),
                ) {
                    Text("Continue", color = CoralAlert)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = NavyCard,
            title = { Text("Privacy & Location Disclosure", color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Owner: SAMFUND GADGETS\nApp: SAMFUND PHONE GUARD (v${BuildConfig.VERSION_NAME})",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright,
                    )
                    Text(
                        "Location Data: This app requests foreground location permission (precise or approximate) only when you tap Ping Device or explicitly consent to share location with a paired phone. It does not collect background location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Text(
                        "Device & Account Info: When signed in with Google for multi-device sync, your Google email, display name, device model, battery percentage, network type, and consented GPS check-ins are stored in encrypted Firebase Firestore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Text(
                        "No Ads or Third-Party Selling: SAMFUND PHONE GUARD contains no advertising SDKs and never sells personal or location data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Text(
                        "Your Controls: You may revoke paired sharing consent, clear location history, or permanently delete your account and all stored data from Profile & Settings at any time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Close", color = EmeraldBright)
                }
            },
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    status: String,
    granted: Boolean,
    onAction: () -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (granted) EmeraldContainer else Color(0xFF3A290D)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (granted) EmeraldBright else AmberWarning, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) EmeraldBright else AmberWarning,
            )
        }
        TextButton(onClick = onAction, modifier = Modifier.testTag(tag)) {
            Text(if (granted) "OK" else "Grant", color = if (granted) TextSecondary else AmberWarning)
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextOnEmerald,
                checkedTrackColor = EmeraldPrimary,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = NavyDeep,
                uncheckedBorderColor = NavyOutline,
            ),
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun EditProfileDialog(
    initialName: String,
    initialPhone: String,
    initialEmergency: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var emergency by remember { mutableStateOf(initialEmergency) }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EmeraldBright,
        unfocusedBorderColor = NavyOutline,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = EmeraldBright,
        unfocusedLabelColor = TextSecondary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("Edit Profile", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, colors = colors)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, colors = colors)
                OutlinedTextField(value = emergency, onValueChange = { emergency = it }, label = { Text("Emergency Contact") }, colors = colors)
            }
        },
        confirmButton = {
            PrimaryEmeraldButton(
                text = "Save",
                onClick = { onSave(name, phone, emergency) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}

@Composable
private fun ChangePinDialog(
    hasCustomPin: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, (Boolean, String) -> Unit) -> Unit,
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EmeraldBright,
        unfocusedBorderColor = NavyOutline,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = EmeraldBright,
        unfocusedLabelColor = TextSecondary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = {
            Text(
                if (hasCustomPin) "Change Security PIN" else "Create Private 4-Digit PIN",
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!hasCustomPin) {
                    Text(
                        "Choose a private 4-digit owner PIN to protect sensitive actions like lock requests and stolen reports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldBright,
                    )
                } else {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) currentPin = it },
                        label = { Text("Current 4-Digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        colors = colors,
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) newPin = it },
                    label = { Text(if (hasCustomPin) "New 4-Digit PIN" else "Private 4-Digit PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = colors,
                )
                if (message != null) {
                    Text(
                        text = message ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) CoralAlert else EmeraldBright,
                    )
                }
            }
        },
        confirmButton = {
            PrimaryEmeraldButton(
                text = if (hasCustomPin) "Update PIN" else "Save PIN",
                onClick = {
                    onSubmit(if (hasCustomPin) currentPin else "", newPin) { ok, feedback ->
                        isError = !ok
                        message = feedback
                        if (ok) onDismiss()
                    }
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}
