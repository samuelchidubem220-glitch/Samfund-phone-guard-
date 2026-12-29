package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.InteractiveTacticalMap
import com.example.ui.components.LocationPermissionBanner
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.PrimaryEmeraldButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TopScreenHeader
import com.example.ui.components.TransparencyNoticeBanner
import com.example.ui.theme.AmberContainer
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
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters
import com.example.ui.util.LocationIntents

@Composable
fun LocatePhoneScreen(
    uiState: PhoneGuardUiState,
    onSelectDevice: (String) -> Unit,
    onRefreshLocation: (DeviceEntity) -> Unit,
    onClearLocationError: () -> Unit = {},
    onToggleRing: (DeviceEntity) -> Unit,
    onClearRingFeedback: () -> Unit = {},
    onOpenAlarmSettings: () -> Unit = {},
    onToggleLockVerified: (DeviceEntity) -> Unit,
    onMarkRecoveredVerified: (DeviceEntity) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenLastKnown: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReportStolen: () -> Unit,
) {
    val context = LocalContext.current
    val device = uiState.selectedDevice

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
    ) {
        TopScreenHeader(
            title = "Locate My Phone",
            subtitle = "Interactive map & consent check-ins",
            trailing = {
                if (device != null) {
                    StatusPill(status = device.status)
                }
            },
        )

        // Device Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(uiState.devices, key = { it.id }) { item ->
                val selected = item.id == device?.id
                FilterChip(
                    selected = selected,
                    onClick = { onSelectDevice(item.id) },
                    label = {
                        Text(
                            text = item.model,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = EmeraldBright,
                        containerColor = NavyCard,
                        labelColor = TextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = NavyOutline,
                        selectedBorderColor = EmeraldPrimary,
                    ),
                    modifier = Modifier.testTag("locate_chip_${item.id}"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (device == null) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("No registered devices yet.", color = TextSecondary)
            }
            return@Column
        }

        val hasValidCoords = LocationIntents.hasValidCoordinates(device)

        // Interactive Dark-Navy Tactical Map
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .padding(horizontal = 16.dp),
        ) {
            InteractiveTacticalMap(
                focusLatitude = if (hasValidCoords) device.latitude else 0.0,
                focusLongitude = if (hasValidCoords) device.longitude else 0.0,
                devices = if (hasValidCoords) uiState.devices.filter { LocationIntents.hasValidCoordinates(it) } else emptyList(),
                selectedDeviceId = device.id,
                accuracyMeters = device.accuracyMeters,
                hasCoordinates = hasValidCoords,
                modifier = Modifier.fillMaxSize(),
            )

            // Bottom-left Refresh status pill on map
            Surface(
                onClick = { onRefreshLocation(device) },
                shape = RoundedCornerShape(50),
                color = NavyDeep.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .testTag("locate_refresh_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (uiState.isRefreshingLocation || (!device.isCurrentDevice && uiState.isAwaitingRemotePing)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = EmeraldBright,
                        )
                    } else {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh location",
                            tint = EmeraldBright,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = when {
                            uiState.isRefreshingLocation -> "Updating..."
                            !device.isCurrentDevice && uiState.isAwaitingRemotePing -> "Waiting for phone..."
                            !device.isCurrentDevice -> "Request GPS"
                            else -> "Ping Device"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.isRunningOnEmulator) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AmberContainer.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                        .border(1.dp, AmberWarning.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                        .testTag("locate_preview_mode_banner"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Preview environment warning",
                        tint = AmberWarning,
                        modifier = Modifier.padding(top = 2.dp).size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Browser Preview / Android Emulator",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Preview testing does not verify real phone speaker audio, live GPS hardware, or remote alarms. Install the signed APK on a physical Android phone to confirm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            if (!uiState.permissions.anyLocationGranted) {
                LocationPermissionBanner(
                    anyGranted = false,
                    fineGranted = false,
                    onRequestPermission = onRequestLocationPermission,
                )
            }

            // Clear inline error when GPS, internet, or permission fails
            val locationError = uiState.locationError
            if (locationError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CoralContainer.copy(alpha = 0.82f), RoundedCornerShape(16.dp))
                        .border(1.dp, CoralAlert.copy(alpha = 0.48f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("locate_error_banner"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Location error",
                        tint = CoralAlert,
                        modifier = Modifier.padding(top = 2.dp).size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Location Update Unavailable",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = locationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        if (locationError.contains("permission", ignoreCase = true)) {
                            TextButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    val opened = runCatching { context.startActivity(intent) }.isSuccess
                                    if (!opened) {
                                        onShowMessage("Unable to open App Settings.")
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("locate_open_app_settings"),
                            ) {
                                Icon(Icons.Filled.Settings, null, tint = EmeraldBright, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open App Settings", color = EmeraldBright, style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (locationError.contains("GPS", ignoreCase = true) || locationError.contains("Location Services", ignoreCase = true)) {
                            TextButton(
                                onClick = {
                                    val opened = runCatching {
                                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                    }.isSuccess
                                    if (!opened) {
                                        onShowMessage("Unable to open device Location settings.")
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("locate_open_gps_settings"),
                            ) {
                                Icon(Icons.Filled.Settings, null, tint = EmeraldBright, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open Location Settings", color = EmeraldBright, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    IconButton(
                        onClick = onClearLocationError,
                        modifier = Modifier.testTag("locate_error_dismiss"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Device Details & Telemetry Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .background(
                                color = if (device.hasRealGpsFix) EmeraldContainer else AmberContainer,
                                shape = RoundedCornerShape(50),
                            )
                            .border(
                                width = 1.dp,
                                color = if (device.hasRealGpsFix) EmeraldBright.copy(alpha = 0.4f) else AmberWarning.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(50),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("locate_source_badge"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (device.hasRealGpsFix) Icons.Filled.GpsFixed else Icons.Filled.LocationOff,
                            contentDescription = null,
                            tint = if (device.hasRealGpsFix) EmeraldBright else AmberWarning,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = if (device.hasRealGpsFix) "LIVE GPS" else "AWAITING GPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (device.hasRealGpsFix) EmeraldBright else AmberWarning,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "ID: ${device.id} · ${if (device.isCurrentDevice) "This phone" else if (device.consentVerified) "Paired remote · Consented" else "Consent revoked"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (device.consentVerified || device.isCurrentDevice) SkyInfo else AmberWarning,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = device.addressLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (device.hasRealGpsFix) EmeraldBright else AmberWarning,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (device.hasRealGpsFix) {
                        "GPS: ${Formatters.coordinates(device.latitude, device.longitude)}"
                    } else {
                        "GPS: Not acquired yet"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    modifier = Modifier.testTag("locate_coordinates_text"),
                )
                Text(
                    text = if (device.hasRealGpsFix && device.lastSeenMillis > 0L) {
                        "Updated ${Formatters.relativeTime(device.lastSeenMillis)} · ${Formatters.fullTimestampWithSeconds(device.lastSeenMillis)}"
                    } else {
                        "Tap Ping Device above to fetch live coordinates"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.testTag("locate_timestamp_text"),
                )

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LocateMetricBox(
                        icon = Icons.Filled.BatteryStd,
                        label = if (device.isCharging) "Charging" else "Battery",
                        value = if (device.batteryPercent >= 0) "${device.batteryPercent}%" else "--",
                        tint = if (device.batteryPercent in 0..20) AmberWarning else EmeraldBright,
                        modifier = Modifier.weight(1f),
                    )
                    LocateMetricBox(
                        icon = Icons.Filled.SignalCellularAlt,
                        label = "Network",
                        value = device.networkType,
                        tint = if (!device.hasRealGpsFix && device.signalStrengthDbm == 0) AmberWarning else SkyInfo,
                        modifier = Modifier.weight(1f),
                    )
                    LocateMetricBox(
                        icon = Icons.Filled.MyLocation,
                        label = "Accuracy",
                        value = if (device.accuracyMeters > 0f && hasValidCoords) "±${device.accuracyMeters.toInt()}m" else "N/A",
                        tint = if (device.hasRealGpsFix) EmeraldBright else AmberWarning,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(14.dp))

                val isLocalActive = device.isCurrentDevice && uiState.isAlarmActuallyPlaying
                val isRemoteActive = !device.isCurrentDevice && device.isRinging
                val isRingActive = isLocalActive || isRemoteActive
                val isPendingRemote = !device.isCurrentDevice && uiState.isAwaitingRemoteRing

                // Primary Recovery Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryEmeraldButton(
                        text = when {
                            isPendingRemote -> "Waiting..."
                            isRingActive -> "Stop Alarm"
                            else -> "Make Phone Ring"
                        },
                        icon = if (isRingActive) Icons.Filled.NotificationsActive else Icons.AutoMirrored.Filled.VolumeUp,
                        onClick = { onToggleRing(device) },
                        modifier = Modifier.weight(1f).testTag("locate_ring_button"),
                    )
                    NavyOutlinedButton(
                        text = if (device.isLocked) "Unlock Req" else "Lock (PIN)",
                        icon = if (device.isLocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        tint = if (device.isLocked) AmberWarning else TextPrimary,
                        borderColor = if (device.isLocked) AmberWarning else NavyOutline,
                        onClick = { onToggleLockVerified(device) },
                        modifier = Modifier.weight(1f).testTag("locate_lock_button"),
                    )
                }

                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = onOpenAlarmSettings,
                    shape = RoundedCornerShape(12.dp),
                    color = NavyDeep.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, NavyOutline),
                    modifier = Modifier.fillMaxWidth().testTag("locate_alarm_sound_settings_row"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Alarm Sound: ${uiState.alarmSound.effectiveLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                        )
                    }
                }

                // Honest Alarm Playback / Error Status Banner
                val ringError = uiState.ringError
                val alarmStatus = uiState.alarmStatusMessage
                if (ringError != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CoralContainer.copy(alpha = 0.82f), RoundedCornerShape(12.dp))
                            .border(1.dp, CoralAlert.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("locate_ring_error_banner"),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = "Alarm error", tint = CoralAlert, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Alarm Unavailable", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text(ringError, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        IconButton(
                            onClick = onClearRingFeedback,
                            modifier = Modifier.testTag("locate_ring_error_dismiss"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss alarm error", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                } else if (alarmStatus != null) {
                    val isWarningState = uiState.isAlarmInPreviewMode || uiState.isAwaitingRemoteRing || (!uiState.isAlarmActuallyPlaying && !isRemoteActive)
                    val bgColor = if (isWarningState) AmberContainer.copy(alpha = 0.82f) else EmeraldContainer.copy(alpha = 0.85f)
                    val borderColor = if (isWarningState) AmberWarning.copy(alpha = 0.5f) else EmeraldBright.copy(alpha = 0.5f)
                    val accentColor = if (isWarningState) AmberWarning else EmeraldBright
                    val heading = when {
                        uiState.isAwaitingRemoteRing -> "Awaiting Target Phone Confirmation"
                        uiState.isAlarmInPreviewMode -> "Emulator Preview Mode — Not Real Hardware"
                        uiState.isAlarmActuallyPlaying || isRemoteActive -> "Alarm Active on Android Device"
                        else -> "Alarm Status"
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgColor, RoundedCornerShape(12.dp))
                            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("locate_ring_status_banner"),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (isWarningState) Icons.Filled.Warning else Icons.Filled.NotificationsActive,
                            contentDescription = heading,
                            tint = accentColor,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(heading, style = MaterialTheme.typography.labelLarge, color = accentColor)
                            Text(alarmStatus, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        IconButton(
                            onClick = onClearRingFeedback,
                            modifier = Modifier.testTag("locate_ring_status_dismiss"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss alarm status", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Secondary Action Row: Open External Map & Share Location (zero-permission Intents!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NavyOutlinedButton(
                        text = "Open Maps",
                        icon = Icons.Filled.Map,
                        onClick = {
                            LocationIntents.openInGoogleMaps(
                                context = context,
                                device = device,
                                onError = onShowMessage,
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("locate_open_maps_button"),
                    )
                    NavyOutlinedButton(
                        text = "Share Coords",
                        icon = Icons.Filled.Share,
                        onClick = {
                            LocationIntents.shareDeviceCoordinates(
                                context = context,
                                device = device,
                                onError = onShowMessage,
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("locate_share_button"),
                    )
                }
            }

            // Navigation Shortcut Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = onOpenLastKnown,
                    shape = RoundedCornerShape(16.dp),
                    color = NavyCard,
                    border = BorderStroke(1.dp, NavyOutline),
                    modifier = Modifier.weight(1f).testTag("locate_to_last_known"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.LocationOff, null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text("Last Known", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    }
                }
                Surface(
                    onClick = onOpenHistory,
                    shape = RoundedCornerShape(16.dp),
                    color = NavyCard,
                    border = BorderStroke(1.dp, NavyOutline),
                    modifier = Modifier.weight(1f).testTag("locate_to_history"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.History, null, tint = SkyInfo, modifier = Modifier.size(18.dp))
                        Text("Route History", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    }
                }
            }

            if (device.status == DeviceStatus.STOLEN) {
                PrimaryEmeraldButton(
                    text = "Mark Device Recovered (PIN)",
                    icon = Icons.Filled.LockOpen,
                    onClick = { onMarkRecoveredVerified(device) },
                    modifier = Modifier.fillMaxWidth().testTag("locate_mark_recovered"),
                )
            } else {
                NavyOutlinedButton(
                    text = "Report This Phone Stolen",
                    icon = Icons.Filled.ReportProblem,
                    tint = CoralAlert,
                    borderColor = CoralAlert.copy(alpha = 0.55f),
                    onClick = onOpenReportStolen,
                    modifier = Modifier.fillMaxWidth().testTag("locate_report_stolen"),
                )
            }

            TransparencyNoticeBanner()
        }
    }
}

@Composable
private fun LocateMetricBox(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(NavyDeep.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}
