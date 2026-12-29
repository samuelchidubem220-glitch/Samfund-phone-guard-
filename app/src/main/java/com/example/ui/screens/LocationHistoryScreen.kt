package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.InteractiveTacticalMap
import com.example.ui.components.TopScreenHeader
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters

@Composable
fun LocationHistoryScreen(
    uiState: PhoneGuardUiState,
    onSelectDeviceFilter: (String?) -> Unit,
    onSelectPoint: (Long?) -> Unit,
    onClearHistoryVerified: () -> Unit,
) {
    val activeFilterId = uiState.historyDeviceFilterId
    val filteredPoints = uiState.locationHistory.filter {
        activeFilterId == null || it.deviceId == activeFilterId
    }
    val focusedPoint = filteredPoints.firstOrNull { it.id == uiState.selectedHistoryPointId }
        ?: filteredPoints.firstOrNull()

    Column(modifier = Modifier.fillMaxSize()) {
        TopScreenHeader(
            title = "Location History",
            subtitle = "${filteredPoints.size} recorded check-ins",
            trailing = {
                if (uiState.locationHistory.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistoryVerified,
                        modifier = Modifier.testTag("history_clear_button"),
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = "Clear location history (PIN required)",
                            tint = CoralAlert,
                        )
                    }
                }
            },
        )

        // Device Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                val allSelected = activeFilterId == null
                FilterChip(
                    selected = allSelected,
                    onClick = {
                        onSelectDeviceFilter(null)
                        onSelectPoint(null)
                    },
                    label = { Text("All Devices") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = EmeraldBright,
                        containerColor = NavyCard,
                        labelColor = TextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = allSelected,
                        borderColor = NavyOutline,
                        selectedBorderColor = EmeraldPrimary,
                    ),
                    modifier = Modifier.testTag("history_filter_all"),
                )
            }
            items(uiState.devices.size) { index ->
                val dev = uiState.devices[index]
                val selected = activeFilterId == dev.id
                FilterChip(
                    selected = selected,
                    onClick = {
                        onSelectDeviceFilter(dev.id)
                        onSelectPoint(null)
                    },
                    label = { Text(dev.model, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    modifier = Modifier.testTag("history_filter_${dev.id}"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filteredPoints.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.History, null, tint = TextMuted, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("No Location Check-Ins", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Check-ins appear here when you refresh a device's foreground location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        } else {
            // Interactive Route Map
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
                    .padding(horizontal = 16.dp),
            ) {
                InteractiveTacticalMap(
                    focusLatitude = focusedPoint?.latitude ?: 0.0,
                    focusLongitude = focusedPoint?.longitude ?: 0.0,
                    historyPoints = filteredPoints,
                    selectedHistoryPointId = focusedPoint?.id,
                    accuracyMeters = focusedPoint?.accuracyMeters ?: 0f,
                    hasCoordinates = focusedPoint != null,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.height(10.dp))

            // Chronological Timeline List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(filteredPoints, key = { _, pt -> pt.id }) { index, pt ->
                    val isSelected = pt.id == focusedPoint?.id
                    val deviceName = uiState.devices.firstOrNull { it.id == pt.deviceId }?.model ?: "Device"

                    Surface(
                        onClick = { onSelectPoint(pt.id) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) NavyCardElevated else NavyCard,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) EmeraldPrimary else NavyOutlineSubtle,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("history_item_${pt.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Numbered Route Dot
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) EmeraldPrimary else EmeraldContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) NavyCard else EmeraldBright,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = pt.addressLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = Formatters.shortTime(pt.timestampMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldBright,
                                    )
                                }
                                Text(
                                    text = "$deviceName · ${pt.neighborhood}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Filled.MyLocation, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                                        Text(
                                            if (pt.accuracyMeters > 0f) "±${pt.accuracyMeters.toInt()}m" else "N/A",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Filled.BatteryStd, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                                        Text(
                                            if (pt.batteryPercent >= 0) "${pt.batteryPercent}%" else "--%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    }
                                    Text(
                                        text = pt.source,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    GlassCard(
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    ) {
                        Text(
                            text = if (uiState.isCloudSignedIn && uiState.userProfile.cloudSyncConsentEnabled) {
                                "Location history is stored locally and synced to encrypted Firebase Firestore because Cloud Sync consent is enabled."
                            } else {
                                "Location history is stored locally on this device. Enable Cloud Sync consent in Profile & Settings after signing in with Google to back up check-ins."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            }
        }
    }
}
