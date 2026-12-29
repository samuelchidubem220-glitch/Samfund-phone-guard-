package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertSeverity
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.SeverityPill
import com.example.ui.components.TopScreenHeader
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.SkyContainer
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters

@Composable
fun AlertsScreen(
    uiState: PhoneGuardUiState,
    onSetFilter: (AlertSeverity?) -> Unit,
    onMarkRead: (Long) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeleteAlert: (Long) -> Unit,
    onOpenDeviceLocation: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
) {
    val activeFilter = uiState.alertFilter
    val filteredAlerts = uiState.alerts.filter {
        activeFilter == null || it.severity == activeFilter
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopScreenHeader(
            title = "Security Alerts",
            subtitle = "${uiState.unreadAlertCount} unread notifications",
            trailing = {
                if (uiState.unreadAlertCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.testTag("alerts_mark_all_read"),
                    ) {
                        Icon(
                            Icons.Filled.DoneAll,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Read All", color = EmeraldBright, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
        )

        // Notification Permission Banner (Android 13+)
        if (!uiState.permissions.notificationsGranted) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AmberContainer.copy(alpha = 0.72f))
                    .border(1.dp, AmberWarning.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.NotificationsOff, null, tint = AmberWarning, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Notifications Disabled", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        "Enable to receive offline and stolen-status alerts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                TextButton(
                    onClick = onRequestNotificationPermission,
                    modifier = Modifier.testTag("enable_notifications_button"),
                ) {
                    Text("Allow", color = AmberWarning, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // Severity filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = activeFilter == null,
                    onClick = { onSetFilter(null) },
                    label = { Text("All (${uiState.alerts.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = EmeraldBright,
                        containerColor = NavyCard,
                        labelColor = TextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = activeFilter == null,
                        borderColor = NavyOutline,
                        selectedBorderColor = EmeraldPrimary,
                    ),
                    modifier = Modifier.testTag("alerts_filter_all"),
                )
            }
            items(AlertSeverity.entries) { severity ->
                val selected = activeFilter == severity
                FilterChip(
                    selected = selected,
                    onClick = { onSetFilter(severity) },
                    label = { Text(severity.label) },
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
                    modifier = Modifier.testTag("alerts_filter_${severity.name.lowercase()}"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filteredAlerts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.NotificationsActive, null, tint = TextMuted, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("No Alerts in This View", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "You're all caught up on device security activity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filteredAlerts, key = { it.id }) { alert ->
                    val (icon, tint, container) = when (alert.severity) {
                        AlertSeverity.CRITICAL -> Triple(Icons.Filled.ReportProblem, CoralAlert, CoralContainer)
                        AlertSeverity.WARNING -> Triple(Icons.Filled.Warning, AmberWarning, AmberContainer)
                        AlertSeverity.INFO -> Triple(Icons.Filled.Info, SkyInfo, SkyContainer)
                    }
                    Surface(
                        onClick = {
                            onMarkRead(alert.id)
                            if (alert.deviceId != null) {
                                onOpenDeviceLocation(alert.deviceId)
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = if (!alert.isRead) NavyCardElevated else NavyCard.copy(alpha = 0.8f),
                        border = BorderStroke(
                            width = if (!alert.isRead) 1.2.dp else 1.dp,
                            color = if (!alert.isRead) tint.copy(alpha = 0.45f) else NavyOutlineSubtle,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("alert_card_${alert.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(container),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SeverityPill(severity = alert.severity)
                                    if (!alert.isRead) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldBright)
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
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
                                    text = alert.deviceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldBright,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = alert.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteAlert(alert.id) },
                                modifier = Modifier.testTag("alert_dismiss_${alert.id}"),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Dismiss alert",
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}
