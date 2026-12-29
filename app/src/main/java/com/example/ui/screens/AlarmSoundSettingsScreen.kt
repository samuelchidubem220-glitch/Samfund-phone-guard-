package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.AlarmPreviewPlayer
import com.example.alarm.AlarmSoundOption
import com.example.alarm.PreviewPlaybackState
import com.example.data.model.PhoneGuardUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.PhoneGuardLogoMark
import com.example.ui.components.PrimaryEmeraldButton
import com.example.ui.components.SectionLabel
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
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AlarmSoundSettingsScreen(
    uiState: PhoneGuardUiState,
    onBack: () -> Unit,
    onSaveSelection: (soundId: String, customUri: String, customDisplayName: String) -> Unit,
    onStartFullAlarm: () -> Unit,
    onStopAllAlarm: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewState by AlarmPreviewPlayer.state.collectAsStateWithLifecycle()

    // Draft selection initialized from the persistently saved AlarmSoundPreference
    var selectedSoundId by remember(uiState.alarmSound.soundId) {
        mutableStateOf(uiState.alarmSound.soundId)
    }
    var draftCustomUri by remember(uiState.alarmSound.customUri) {
        mutableStateOf(uiState.alarmSound.customUri)
    }
    var draftCustomName by remember(uiState.alarmSound.customDisplayName) {
        mutableStateOf(uiState.alarmSound.customDisplayName)
    }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Storage Access Framework audio picker (Google Play compliant)
    val customAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Persist read access so Make Phone Ring can still play the file after app restart.
        val persisted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }.isSuccess
        val displayName = resolveAudioDisplayName(context, uri)
        draftCustomUri = uri.toString()
        draftCustomName = displayName
        selectedSoundId = AlarmSoundOption.CUSTOM.id
        localValidationError = null
        onShowMessage(
            if (persisted) {
                "Selected \"$displayName\". Tap Save Selection to apply."
            } else {
                "Selected \"$displayName\". Note: some file providers may expire permission after reboot — tap Save Selection and test Preview."
            }
        )
    }

    // Stop preview cleanly when the screen pauses, stops, or leaves composition.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                AlarmPreviewPlayer.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            AlarmPreviewPlayer.stop()
        }
    }

    val isDirty = selectedSoundId != uiState.alarmSound.soundId ||
        draftCustomUri != uiState.alarmSound.customUri ||
        draftCustomName != uiState.alarmSound.customDisplayName

    val isPreviewPlaying = previewState is PreviewPlaybackState.Playing
    val isAnyAudioActive = isPreviewPlaying || uiState.isAlarmActuallyPlaying

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        TopScreenHeader(
            title = "Alarm Sound Settings",
            subtitle = "Choose the exact tone for Make Phone Ring",
            onBack = {
                AlarmPreviewPlayer.stop()
                onBack()
            },
        )

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Current Saved Selection Summary
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("alarm_saved_summary_card"),
                borderColor = EmeraldBright.copy(alpha = 0.35f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PhoneGuardLogoMark(size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SAVED ALARM SOUND",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                        )
                        Text(
                            text = uiState.alarmSound.effectiveLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("alarm_saved_sound_label"),
                        )
                        Text(
                            text = "Used directly by Make Phone Ring — never random",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Saved alarm sound",
                        tint = EmeraldBright,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Honest Browser Preview / Emulator Warning
            if (uiState.isRunningOnEmulator) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AmberContainer.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                        .border(1.dp, AmberWarning.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("alarm_settings_preview_banner"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = "Emulator notice", tint = AmberWarning, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                    Text(
                        text = "Running in browser preview / Android emulator. Physical speaker volume and custom file playback must be verified on your installed Android APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            // Active Preview / Alarm Error Banner
            val errorText = localValidationError
                ?: (previewState as? PreviewPlaybackState.Failed)?.reason
                ?: uiState.ringError
            if (errorText != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CoralContainer.copy(alpha = 0.82f), RoundedCornerShape(14.dp))
                        .border(1.dp, CoralAlert.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("alarm_settings_error_banner"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = "Audio error", tint = CoralAlert, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio Notice", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text(errorText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    IconButton(
                        onClick = {
                            localValidationError = null
                            AlarmPreviewPlayer.clearError()
                        },
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss audio error", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            } else if (previewState is PreviewPlaybackState.Playing) {
                val playing = previewState as PreviewPlaybackState.Playing
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (playing.isEmulator) AmberContainer.copy(alpha = 0.85f) else EmeraldContainer.copy(alpha = 0.85f),
                            RoundedCornerShape(14.dp),
                        )
                        .border(
                            1.dp,
                            if (playing.isEmulator) AmberWarning.copy(alpha = 0.5f) else EmeraldBright.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("alarm_preview_active_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = if (playing.isEmulator) AmberWarning else EmeraldBright,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (playing.isEmulator) {
                            "Previewing \"${playing.label}\" in emulator mode (auto-stops in 10s)."
                        } else {
                            "Previewing \"${playing.label}\" on device alarm stream (auto-stops in 10s)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Built-in Alarm Sounds List
            SectionLabel(text = "Built-In Alarm Sounds")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AlarmSoundOption.BUILT_IN.forEach { option ->
                    val selected = selectedSoundId == option.id
                    val previewingThis = previewState is PreviewPlaybackState.Playing &&
                        (previewState as PreviewPlaybackState.Playing).soundId == option.id
                    AlarmOptionRow(
                        title = option.displayName,
                        subtitle = option.subtitle,
                        selected = selected,
                        previewing = previewingThis,
                        onSelect = {
                            selectedSoundId = option.id
                            localValidationError = null
                        },
                        onPreviewToggle = {
                            if (uiState.isAlarmActuallyPlaying) onStopAllAlarm()
                            localValidationError = null
                            AlarmPreviewPlayer.togglePreview(
                                context = context,
                                option = option,
                            )
                        },
                        rowTag = "alarm_option_${option.id}",
                        previewTag = "alarm_preview_${option.id}",
                    )
                }
            }

            // Custom Sound Option (Zero-permission SAF Picker)
            SectionLabel(text = "Custom Sound")
            val customSelected = selectedSoundId == AlarmSoundOption.CUSTOM.id
            val previewingCustom = previewState is PreviewPlaybackState.Playing &&
                (previewState as PreviewPlaybackState.Playing).soundId == AlarmSoundOption.CUSTOM.id
            Surface(
                onClick = {
                    selectedSoundId = AlarmSoundOption.CUSTOM.id
                    localValidationError = null
                },
                shape = RoundedCornerShape(18.dp),
                color = if (customSelected) NavyCardElevated else NavyCard,
                border = BorderStroke(
                    width = if (customSelected) 1.5.dp else 1.dp,
                    color = if (customSelected) EmeraldBright else NavyOutlineSubtle,
                ),
                modifier = Modifier.fillMaxWidth().testTag("alarm_option_custom"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadioButton(
                            selected = customSelected,
                            onClick = {
                                selectedSoundId = AlarmSoundOption.CUSTOM.id
                                localValidationError = null
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = EmeraldBright,
                                unselectedColor = TextMuted,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (customSelected) EmeraldContainer else NavyDeep),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                tint = if (customSelected) EmeraldBright else SkyInfo,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AlarmSoundOption.CUSTOM.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (draftCustomUri.isNotBlank()) {
                                    draftCustomName.ifBlank { "Selected audio file" }
                                } else {
                                    "Pick an MP3, WAV, M4A, or OGG file from your phone"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (draftCustomUri.isNotBlank()) EmeraldBright else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = {
                                if (uiState.isAlarmActuallyPlaying) onStopAllAlarm()
                                localValidationError = null
                                AlarmPreviewPlayer.togglePreview(
                                    context = context,
                                    option = AlarmSoundOption.CUSTOM,
                                    customUri = draftCustomUri,
                                    customDisplayName = draftCustomName,
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("alarm_preview_custom"),
                        ) {
                            Icon(
                                imageVector = if (previewingCustom) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (previewingCustom) "Stop preview" else "Preview custom sound",
                                tint = if (previewingCustom) CoralAlert else EmeraldBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (previewingCustom) "Stop" else "Preview",
                                color = if (previewingCustom) CoralAlert else EmeraldBright,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    NavyOutlinedButton(
                        text = if (draftCustomUri.isNotBlank()) "Change Audio File" else "Select Audio File From Phone",
                        icon = Icons.Filled.FolderOpen,
                        onClick = {
                            AlarmPreviewPlayer.stop()
                            val launched = runCatching {
                                customAudioPicker.launch(arrayOf("audio/*"))
                            }.isSuccess
                            if (!launched) {
                                localValidationError = "No file picker available on this device to choose an audio file."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("alarm_pick_custom_file_button"),
                    )
                }
            }

            // Primary Action Buttons: Save Selection & Stop Alarm
            PrimaryEmeraldButton(
                text = if (isDirty) "Save Selection" else "Selection Saved",
                icon = if (isDirty) Icons.Filled.Save else Icons.Filled.CheckCircle,
                onClick = {
                    if (selectedSoundId == AlarmSoundOption.CUSTOM.id && draftCustomUri.isBlank()) {
                        localValidationError = "Please select an audio file from your phone before saving Custom Sound."
                        return@PrimaryEmeraldButton
                    }
                    AlarmPreviewPlayer.stop()
                    localValidationError = null
                    onSaveSelection(selectedSoundId, draftCustomUri, draftCustomName)
                },
                modifier = Modifier.fillMaxWidth().testTag("alarm_save_selection_button"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NavyOutlinedButton(
                    text = if (uiState.isAlarmActuallyPlaying) "Alarm Ringing" else "Test Saved Alarm",
                    icon = if (uiState.isAlarmActuallyPlaying) Icons.Filled.NotificationsActive else Icons.AutoMirrored.Filled.VolumeUp,
                    onClick = {
                        AlarmPreviewPlayer.stop()
                        onStartFullAlarm()
                    },
                    modifier = Modifier.weight(1f).testTag("alarm_test_full_button"),
                )
                NavyOutlinedButton(
                    text = "Stop Alarm",
                    icon = Icons.Filled.Stop,
                    tint = if (isAnyAudioActive) CoralAlert else TextSecondary,
                    borderColor = if (isAnyAudioActive) CoralAlert else NavyOutline,
                    onClick = {
                        AlarmPreviewPlayer.stop()
                        onStopAllAlarm()
                    },
                    modifier = Modifier.weight(1f).testTag("alarm_stop_button"),
                )
            }
        }
    }
}

@Composable
private fun AlarmOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    previewing: Boolean,
    onSelect: () -> Unit,
    onPreviewToggle: () -> Unit,
    rowTag: String,
    previewTag: String,
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) NavyCardElevated else NavyCard,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) EmeraldBright else NavyOutlineSubtle,
        ),
        modifier = Modifier.fillMaxWidth().testTag(rowTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RadioButton(
                selected = selected,
                onClick = onSelect,
                colors = RadioButtonDefaults.colors(
                    selectedColor = EmeraldBright,
                    unselectedColor = TextMuted,
                ),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) EmeraldBright else TextPrimary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = onPreviewToggle,
                shape = RoundedCornerShape(50),
                color = if (previewing) CoralContainer else EmeraldContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (previewing) CoralAlert.copy(alpha = 0.6f) else EmeraldPrimary.copy(alpha = 0.6f),
                ),
                modifier = Modifier.testTag(previewTag),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (previewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = if (previewing) "Stop preview of $title" else "Preview $title",
                        tint = if (previewing) CoralAlert else EmeraldBright,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (previewing) "Stop" else "Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (previewing) CoralAlert else EmeraldBright,
                    )
                }
            }
        }
    }
}

private fun resolveAudioDisplayName(context: android.content.Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()
    return queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "Custom Audio File"
}
