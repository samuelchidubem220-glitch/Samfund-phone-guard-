package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.GlassCard
import com.example.ui.components.LiveModeBadge
import com.example.ui.components.LocationPermissionBanner
import com.example.ui.components.PhoneGuardLogoMark
import com.example.ui.components.SectionLabel
import com.example.ui.components.SeverityPill
import com.example.ui.components.StatusPill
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
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.SkyContainer
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters

@Composable
fun DashboardScreen(
    uiState: PhoneGuardUiState,
    onSelectDevice: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onNavigateLocate: () -> Unit,
    onNavigateLastKnown: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateRegisterDevice: () -> Unit,
    onNavigateReportStolen: () -> Unit,
    onNavigateAlerts: () -> Unit,
    onNavigateProfile: () -> Unit,
    onGoogleSignIn: (() -> Unit)? = null,
    onClearCloudError: () -> Unit = {},
) {
    val selected = uiState.selectedDevice
    val score = uiState.securityScore
    val scoreColor = when {
        score >= 80 -> EmeraldBright
        score >= 60 -> AmberWarning
        else -> CoralAlert
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("dashboard_lazy_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PhoneGuardLogoMark(size = 40.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SAMFUND PHONE GUARD",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = uiState.userProfile.fullName
                                .substringBefore(" ")
                                .takeIf { it.isNotBlank() }
                                ?.let { "Hello, $it" } ?: "Welcome Back",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                LiveModeBadge(isEmulator = uiState.isRunningOnEmulator)
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onNavigateProfile,
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier.size(48.dp).testTag("dashboard_avatar_button"),
                ) {
                    BundledAssetImage(
                        resId = R.drawable.img_owner_avatar,
                        contentDescription = "Open user profile",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Security Score Hero Card with bundled banner image
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, NavyOutline, RoundedCornerShape(24.dp))
            ) {
                BundledAssetImage(
                    resId = R.drawable.img_security_hero,
                    contentDescription = "",
                    modifier = Modifier
                        .matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    NavyDeep.copy(alpha = 0.94f),
                                    NavyDeep.copy(alpha = 0.78f),
                                    NavyDeep.copy(alpha = 0.55f),
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PROTECTION STATUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                uiState.devices.any { it.status == DeviceStatus.STOLEN } -> "Recovery Mode Active"
                                score >= 80 -> "Strong Protection"
                                else -> "Action Recommended"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${uiState.devices.size} connected devices · ${uiState.unreadAlertCount} unread alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            onClick = onNavigateLocate,
                            shape = RoundedCornerShape(50),
                            color = EmeraldPrimary,
                            modifier = Modifier.testTag("hero_locate_cta"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Filled.MyLocation,
                                    contentDescription = null,
                                    tint = NavyDeep,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Locate Device",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyDeep,
                                )
                            }
                        }
                    }

                    // Circular Security Score Ring
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(92.dp)) {
                        CircularProgressIndicator(
                            progress = { score / 100f },
                            modifier = Modifier.fillMaxSize(),
                            color = scoreColor,
                            trackColor = NavyOutline.copy(alpha = 0.65f),
                            strokeWidth = 8.dp,
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$score",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "SCORE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Foreground Location Permission Readiness Card
        item {
            LocationPermissionBanner(
                anyGranted = uiState.permissions.anyLocationGranted,
                fineGranted = uiState.permissions.fineLocationGranted,
                onRequestPermission = onRequestLocationPermission,
            )
        }

        // Honest Firebase Google Sign-In Status / Error Banner
        if (!uiState.isCloudSignedIn || uiState.cloudError != null) {
            item {
                val hasError = uiState.cloudError != null
                GlassCard(
                    backgroundColor = if (hasError) CoralContainer.copy(alpha = 0.85f) else NavyCardElevated.copy(alpha = 0.72f),
                    borderColor = if (hasError) CoralAlert.copy(alpha = 0.65f) else AmberWarning.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_cloud_auth_banner"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (hasError) Icons.Filled.Warning else Icons.Filled.CloudOff,
                            contentDescription = if (hasError) "Google Sign-In error" else "Google Sign-In disconnected",
                            tint = if (hasError) CoralAlert else AmberWarning,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    hasError -> "Google Sign-In Error"
                                    uiState.isCloudBusy -> "Signing in with Google..."
                                    else -> "Google Sync Not Signed In"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (hasError) CoralAlert else AmberWarning,
                            )
                            Text(
                                text = uiState.cloudError
                                    ?: "You are viewing local data only. Sign in with Google to enable Firebase Cloud Sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasError) CoralAlert else TextSecondary,
                            )
                        }
                    }
                    if (!uiState.isCloudSignedIn && onGoogleSignIn != null || hasError) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!uiState.isCloudSignedIn && onGoogleSignIn != null) {
                                Surface(
                                    onClick = { if (!uiState.isCloudBusy) onGoogleSignIn() },
                                    shape = RoundedCornerShape(10.dp),
                                    color = EmeraldPrimary,
                                    modifier = Modifier.testTag("dashboard_google_sign_in_button"),
                                ) {
                                    Text(
                                        text = if (uiState.isCloudBusy) "Signing In..." else "Sign In with Google",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyDeep,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            if (hasError) {
                                Surface(
                                    onClick = onClearCloudError,
                                    shape = RoundedCornerShape(10.dp),
                                    color = NavyCard,
                                    border = BorderStroke(1.dp, NavyOutline),
                                    modifier = Modifier.testTag("dashboard_dismiss_cloud_error"),
                                ) {
                                    Text(
                                        text = "Dismiss",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Device Selector Strip
        item {
            SectionLabel(
                text = "Your Devices (${uiState.devices.size})",
                actionLabel = "+ Connect",
                onAction = onNavigateRegisterDevice,
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.devices, key = { it.id }) { device ->
                    DevicePreviewCard(
                        device = device,
                        selected = device.id == selected?.id,
                        onClick = { onSelectDevice(device.id) },
                    )
                }
                item {
                    Surface(
                        onClick = onNavigateRegisterDevice,
                        shape = RoundedCornerShape(20.dp),
                        color = NavyCard.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, NavyOutline),
                        modifier = Modifier
                            .width(150.dp)
                            .height(136.dp)
                            .testTag("dashboard_add_device_card"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.AddCircleOutline,
                                contentDescription = "Connect new device",
                                tint = EmeraldBright,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Register\nDevice",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                        }
                    }
                }
            }
        }

        // Selected Device Live Telemetry Summary
        if (selected != null) {
            item {
                GlassCard(
                    onClick = if (selected.status == DeviceStatus.OFFLINE) onNavigateLastKnown else onNavigateLocate,
                    modifier = Modifier.fillMaxWidth().testTag("selected_device_summary_card"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selected.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${selected.model} · ${selected.androidVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Text(
                                text = "ID: ${selected.id} · ${if (selected.isCurrentDevice) "THIS PHONE" else if (selected.consentVerified) "PAIRED · CONSENTED" else "CONSENT REVOKED"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected.consentVerified || selected.isCurrentDevice) SkyInfo else AmberWarning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusPill(status = selected.status)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (selected.hasRealGpsFix) {
                            "${selected.addressLabel} · ${Formatters.coordinates(selected.latitude, selected.longitude)}"
                        } else {
                            "Awaiting first live GPS fix"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected.hasRealGpsFix) EmeraldBright else TextPrimary,
                    )
                    Text(
                        text = if (selected.hasRealGpsFix && selected.lastSeenMillis > 0L) {
                            "GPS updated ${Formatters.relativeTime(selected.lastSeenMillis)} · ${Formatters.fullTimestampWithSeconds(selected.lastSeenMillis)}"
                        } else {
                            "Open Locate Phone and tap Ping Device"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TelemetryChip(
                            icon = if (selected.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                            label = if (selected.batteryPercent >= 0) "${selected.batteryPercent}%" else "--%",
                            tint = if (selected.batteryPercent in 0..20) AmberWarning else EmeraldBright,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryChip(
                            icon = Icons.Filled.Wifi,
                            label = selected.networkType,
                            tint = if (selected.networkType == "Disconnected") AmberWarning else SkyInfo,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryChip(
                            icon = if (selected.isLocked) Icons.Filled.Lock else Icons.Filled.Shield,
                            label = if (selected.isLocked) "Lock Queued" else "Verified",
                            tint = if (selected.isLocked) CoralAlert else EmeraldBright,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Quick Actions Grid (all 10 requested screens reachable cleanly!)
        item {
            SectionLabel(text = "Security Tools")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        title = "Locate Phone",
                        subtitle = "Map & live ping",
                        icon = Icons.Filled.MyLocation,
                        accent = EmeraldBright,
                        container = EmeraldContainer,
                        onClick = onNavigateLocate,
                        modifier = Modifier.weight(1f).testTag("qa_locate"),
                    )
                    QuickActionTile(
                        title = "Last Known",
                        subtitle = "Offline snapshot",
                        icon = Icons.Filled.LocationOff,
                        accent = AmberWarning,
                        container = AmberContainer,
                        onClick = onNavigateLastKnown,
                        modifier = Modifier.weight(1f).testTag("qa_last_known"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        title = "History",
                        subtitle = "Check-in route",
                        icon = Icons.Filled.History,
                        accent = SkyInfo,
                        container = SkyContainer,
                        onClick = onNavigateHistory,
                        modifier = Modifier.weight(1f).testTag("qa_history"),
                    )
                    QuickActionTile(
                        title = "Add Device",
                        subtitle = "Pair with consent",
                        icon = Icons.Filled.PhoneAndroid,
                        accent = EmeraldBright,
                        container = NavyCardElevated,
                        onClick = onNavigateRegisterDevice,
                        modifier = Modifier.weight(1f).testTag("qa_register_device"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        title = "Report Stolen",
                        subtitle = "PIN-gated case",
                        icon = Icons.Filled.ReportProblem,
                        accent = CoralAlert,
                        container = CoralContainer,
                        onClick = onNavigateReportStolen,
                        modifier = Modifier.weight(1f).testTag("qa_report_stolen"),
                    )
                    QuickActionTile(
                        title = "Alerts (${uiState.unreadAlertCount})",
                        subtitle = "Security log",
                        icon = Icons.Filled.NotificationsActive,
                        accent = AmberWarning,
                        container = NavyCardElevated,
                        onClick = onNavigateAlerts,
                        modifier = Modifier.weight(1f).testTag("qa_alerts"),
                    )
                }
            }
        }

        // Recent Alerts Preview
        if (uiState.alerts.isNotEmpty()) {
            item {
                SectionLabel(
                    text = "Recent Alerts",
                    actionLabel = "View All",
                    onAction = onNavigateAlerts,
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.alerts.take(2).forEach { alert ->
                        GlassCard(
                            onClick = onNavigateAlerts,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                SeverityPill(severity = alert.severity)
                                Text(
                                    text = Formatters.relativeTime(alert.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = alert.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Honest Transparency Disclaimer
        item {
            TransparencyNoticeBanner()
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DevicePreviewCard(
    device: DeviceEntity,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) NavyCardElevated else NavyCard,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) EmeraldPrimary else NavyOutlineSubtle,
        ),
        modifier = Modifier
            .width(196.dp)
            .height(136.dp)
            .testTag("device_chip_${device.id}"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) EmeraldContainer else NavyDeep),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PhoneAndroid,
                        contentDescription = null,
                        tint = if (selected) EmeraldBright else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = if (device.batteryPercent >= 0) "${device.batteryPercent}%" else "--",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (device.batteryPercent in 0..20) AmberWarning else TextSecondary,
                )
            }
            Column {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (device.lastSeenMillis > 0L) Formatters.relativeTime(device.lastSeenMillis) else "Not yet located",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                )
                Text(
                    text = "${if (device.isCurrentDevice) "This phone" else "Paired"} · ${device.id.takeLast(6)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SkyInfo,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                StatusPill(status = device.status)
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(NavyDeep.copy(alpha = 0.72f))
            .border(1.dp, NavyOutlineSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    container: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, NavyOutlineSubtle),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
