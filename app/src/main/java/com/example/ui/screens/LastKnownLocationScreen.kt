package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceStatus
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.InteractiveTacticalMap
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.PrimaryEmeraldButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TopScreenHeader
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters
import com.example.ui.util.LocationIntents

@Composable
fun LastKnownLocationScreen(
    uiState: PhoneGuardUiState,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    onNavigateReportStolen: () -> Unit,
    onNavigateHistory: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val device = uiState.selectedDevice?.takeIf { it.hasRealGpsFix }
        ?: uiState.devices.firstOrNull { it.hasRealGpsFix }

    Column(modifier = Modifier.fillMaxSize()) {
        TopScreenHeader(
            title = "Last Known Location",
            subtitle = "Saved snapshot when phone goes offline",
            onBack = onBack,
        )

        if (device == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.LocationOff, null, tint = AmberWarning, modifier = Modifier.size(44.dp))
                    Text(
                        text = "No Real GPS Location Saved Yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Open Locate My Phone and tap Ping Device to capture and store this Android device's real GPS position locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Honest Offline Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AmberContainer.copy(alpha = 0.72f))
                    .border(1.dp, AmberWarning.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Filled.LocationOff, null, tint = AmberWarning, modifier = Modifier.size(22.dp))
                Column {
                    Text(
                        text = if (device.status == DeviceStatus.OFFLINE) {
                            "${device.name} is Offline — Saved Real GPS Snapshot"
                        } else {
                            "Saved Real GPS Snapshot (${device.name})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "SAMFUND PHONE GUARD cannot track a device while it is completely switched off or without internet. This screen preserves the exact last check-in saved locally on-device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            // Snapshot Map
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp),
            ) {
                InteractiveTacticalMap(
                    focusLatitude = device.latitude,
                    focusLongitude = device.longitude,
                    accuracyMeters = device.accuracyMeters,
                    hasCoordinates = LocationIntents.hasValidCoordinates(device),
                    showControls = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Coordinates & Snapshot Details Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(device.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    StatusPill(status = device.status)
                }
                Spacer(Modifier.height(10.dp))
                Text(device.addressLabel, style = MaterialTheme.typography.titleMedium, color = EmeraldBright)
                Text(device.areaLabel, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NavyDeep)
                        .border(1.dp, NavyOutline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "SAVED REAL GPS COORDINATES",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldBright,
                            )
                            Text(
                                text = Formatters.coordinates(device.latitude, device.longitude),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                        }
                        Text(
                            text = if (device.accuracyMeters > 0f) "±${device.accuracyMeters.toInt()}m" else "N/A",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                SnapshotRow(
                    icon = Icons.Filled.Schedule,
                    label = "Recorded Time",
                    value = if (device.lastSeenMillis > 0L) {
                        "${Formatters.relativeTime(device.lastSeenMillis)} (${Formatters.fullTimestampWithSeconds(device.lastSeenMillis)})"
                    } else {
                        "Not recorded yet"
                    },
                )
                Spacer(Modifier.height(10.dp))
                SnapshotRow(
                    icon = Icons.Filled.BatteryAlert,
                    label = "Battery at Check-In",
                    value = if (device.batteryPercent >= 0) "${device.batteryPercent}% remaining" else "Unavailable",
                )
                Spacer(Modifier.height(10.dp))
                SnapshotRow(
                    icon = Icons.Filled.SignalWifiOff,
                    label = "Last Network State",
                    value = device.networkType,
                )
            }

            // Why a phone can't be tracked when off
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, null, tint = SkyInfo, modifier = Modifier.size(18.dp))
                    Text("When Location Stops Updating", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "• Powered off or drained battery stops GPS & mobile data.\n• Airplane mode or removed SIM blocks network check-ins.\n• As soon as the phone powers back on and connects, new location updates can resume with owner permission.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryEmeraldButton(
                    text = "Open in Maps",
                    icon = Icons.Filled.Map,
                    onClick = {
                        LocationIntents.openInGoogleMaps(
                            context = context,
                            device = device,
                            labelOverride = "Last known: ${device.name}",
                            onError = onShowMessage,
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("last_known_open_maps"),
                )
                NavyOutlinedButton(
                    text = "Copy Coords",
                    icon = Icons.Filled.ContentCopy,
                    onClick = {
                        LocationIntents.copyDeviceCoordinates(
                            context = context,
                            device = device,
                            onMessage = onShowMessage,
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("last_known_copy"),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NavyOutlinedButton(
                    text = "View History",
                    onClick = onNavigateHistory,
                    modifier = Modifier.weight(1f),
                )
                NavyOutlinedButton(
                    text = "Report Stolen",
                    icon = Icons.Filled.ReportProblem,
                    tint = CoralAlert,
                    borderColor = CoralAlert.copy(alpha = 0.55f),
                    onClick = onNavigateReportStolen,
                    modifier = Modifier.weight(1f).testTag("last_known_report_stolen"),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SnapshotRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
    }
}
