package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceEntity
import com.example.data.model.PhoneGuardUiState
import com.example.data.model.StolenReportEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.SectionLabel
import com.example.ui.components.TopScreenHeader
import com.example.ui.components.TransparencyNoticeBanner
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters

@Composable
fun ReportStolenScreen(
    uiState: PhoneGuardUiState,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSubmitReportVerified: (
        device: DeviceEntity,
        incidentDateLabel: String,
        lastSeenArea: String,
        policeReportNumber: String,
        contactPhone: String,
        details: String,
        onSubmitted: (StolenReportEntity) -> Unit,
    ) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var targetDeviceId by remember(uiState.selectedDeviceId) {
        mutableStateOf(uiState.selectedDevice?.id ?: uiState.devices.firstOrNull()?.id ?: "")
    }
    val selectedDevice = uiState.devices.firstOrNull { it.id == targetDeviceId } ?: uiState.devices.firstOrNull()

    var incidentDate by remember { mutableStateOf("") }
    var lastSeenArea by remember(selectedDevice?.id, selectedDevice?.hasRealGpsFix) {
        mutableStateOf(
            if (selectedDevice?.hasRealGpsFix == true) {
                Formatters.coordinates(selectedDevice.latitude, selectedDevice.longitude)
            } else {
                ""
            }
        )
    }
    var policeReportNumber by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf(uiState.userProfile.emergencyContact) }
    var details by remember { mutableStateOf("") }
    var submittedReport by remember { mutableStateOf<StolenReportEntity?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CoralAlert,
        unfocusedBorderColor = NavyOutline,
        focusedLabelColor = CoralAlert,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = CoralAlert,
        focusedContainerColor = NavyCardElevated.copy(alpha = 0.4f),
        unfocusedContainerColor = NavyCard.copy(alpha = 0.5f),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        TopScreenHeader(
            title = "Report Stolen Phone",
            subtitle = "PIN-verified recovery & incident report",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (submittedReport != null) {
                val report = submittedReport!!
                GlassCard(
                    backgroundColor = EmeraldContainer.copy(alpha = 0.45f),
                    borderColor = EmeraldBright.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, tint = EmeraldBright, modifier = Modifier.size(26.dp))
                        Column {
                            Text("Case ${report.referenceCode} Filed", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("Device flagged as Stolen & lock request queued.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Next recommended steps:\n1. Contact your mobile carrier to suspend/block the SIM.\n2. Share this incident summary with local authorities.\n3. Change your Google and banking passwords.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(14.dp))
                    NavyOutlinedButton(
                        text = "Share Incident Summary",
                        icon = Icons.Filled.Share,
                        tint = EmeraldBright,
                        borderColor = EmeraldBright.copy(alpha = 0.5f),
                        onClick = {
                            shareIncidentSummary(context, report, onShowMessage)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("stolen_share_report"),
                    )
                }
            }

            // Warning Notice
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CoralContainer.copy(alpha = 0.72f))
                    .border(1.dp, CoralAlert.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Lock, null, tint = CoralAlert, modifier = Modifier.size(20.dp))
                Text(
                    text = "Submitting requires your 4-digit owner verification PIN to prevent unauthorized tampering.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }

            // Select device
            SectionLabel(text = "Select Affected Device")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 8.dp),
            ) {
                items(uiState.devices, key = { it.id }) { dev ->
                    val selected = dev.id == selectedDevice?.id
                    FilterChip(
                        selected = selected,
                        onClick = { targetDeviceId = dev.id },
                        label = { Text(dev.model) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoralContainer,
                            selectedLabelColor = CoralAlert,
                            containerColor = NavyCard,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = NavyOutline,
                            selectedBorderColor = CoralAlert,
                        ),
                        modifier = Modifier.testTag("stolen_device_${dev.id}"),
                    )
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = incidentDate,
                    onValueChange = { incidentDate = it },
                    label = { Text("Date & Approx. Time") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stolen_date_input"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = lastSeenArea,
                    onValueChange = { lastSeenArea = it },
                    label = { Text("Last Seen Street / Area") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stolen_area_input"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = policeReportNumber,
                    onValueChange = { policeReportNumber = it },
                    label = { Text("Police Report # (Optional)") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stolen_police_input"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("Recovery Contact Phone") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stolen_contact_input"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Incident Notes (case color, markings, etc.)") },
                    minLines = 3,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stolen_details_input"),
                )
                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (selectedDevice != null) {
                            onSubmitReportVerified(
                                selectedDevice,
                                incidentDate,
                                lastSeenArea,
                                policeReportNumber,
                                contactPhone,
                                details,
                            ) { report ->
                                submittedReport = report
                            }
                        }
                    },
                    enabled = selectedDevice != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralAlert,
                        contentColor = TextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("stolen_submit_button"),
                ) {
                    Icon(Icons.Filled.ReportProblem, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Verify PIN & Submit Report", fontWeight = FontWeight.Bold)
                }
            }

            // Emergency dial shortcut (zero-permission ACTION_DIAL — never calls automatically!)
            NavyOutlinedButton(
                text = "Open Dialer for Emergency Support (112)",
                icon = Icons.Filled.Call,
                tint = TextPrimary,
                onClick = {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))
                    val opened = runCatching { context.startActivity(intent) }.isSuccess
                    if (!opened) {
                        onShowMessage("No phone dialer app available on this device.")
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("stolen_dial_emergency"),
            )

            // Active Recovery Cases
            if (uiState.stolenReports.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                SectionLabel(text = "Filed Recovery Cases (${uiState.stolenReports.size})")
                uiState.stolenReports.forEach { report ->
                    GlassCard(
                        borderColor = CoralAlert.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(report.referenceCode, style = MaterialTheme.typography.titleSmall, color = CoralAlert)
                            Text(
                                Formatters.relativeTime(report.createdAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(report.deviceName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Last seen: ${report.lastSeenArea}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        if (report.policeReportNumber.isNotBlank()) {
                            Text("Police Ref: ${report.policeReportNumber}", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                        }
                        Spacer(Modifier.height(8.dp))
                        NavyOutlinedButton(
                            text = "Share Case Details",
                            icon = Icons.Filled.Share,
                            onClick = { shareIncidentSummary(context, report, onShowMessage) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            TransparencyNoticeBanner()
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun shareIncidentSummary(
    context: android.content.Context,
    report: StolenReportEntity,
    onShowMessage: (String) -> Unit,
) {
    val summary = buildString {
        appendLine("SAMFUND PHONE GUARD — STOLEN DEVICE REPORT")
        appendLine("Powered by SAMFUND GADGETS")
        appendLine("Case Reference: ${report.referenceCode}")
        appendLine("Device: ${report.deviceName}")
        appendLine("Incident Date: ${report.incidentDateLabel}")
        appendLine("Last Seen Area: ${report.lastSeenArea}")
        if (report.policeReportNumber.isNotBlank()) {
            appendLine("Police Report #: ${report.policeReportNumber}")
        }
        appendLine("Owner Contact: ${report.contactPhone}")
        if (report.details.isNotBlank()) {
            appendLine("Notes: ${report.details}")
        }
        appendLine("Generated: ${Formatters.fullTimestamp(report.createdAtMillis)}")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, summary)
    }
    val opened = runCatching {
        context.startActivity(Intent.createChooser(intent, "Share Stolen Device Report"))
    }.isSuccess
    if (!opened) {
        onShowMessage("Unable to open share sheet on this device.")
    }
}
