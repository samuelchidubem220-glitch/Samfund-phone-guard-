package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.cloud.QrCodeHelper
import com.example.data.cloud.QrScanResult
import com.example.ui.components.GlassCard
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.PrimaryEmeraldButton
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
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.Formatters
import kotlinx.coroutines.launch

@Composable
fun RegisterDeviceScreen(
    generatedPairingCode: String?,
    onBack: () -> Unit,
    onRegisterDevice: (
        name: String,
        model: String,
        manufacturer: String,
        androidVersion: String,
        imeiLastFour: String,
        consentConfirmed: Boolean,
    ) -> Unit,
    onDone: () -> Unit,
    localDeviceId: String = "",
    isCloudSignedIn: Boolean = false,
    cloudUserEmail: String = "",
    isCloudBusy: Boolean = false,
    cloudError: String? = null,
    activePairingCode: String? = null,
    activePairingExpiresAtMillis: Long = 0L,
    activePairingStatus: String = "",
    activePairingClaimedName: String = "",
    lookedUpPairingCode: String? = null,
    lookedUpControllerLabel: String? = null,
    remotePairingControllerLabel: String? = null,
    remotePairingCode: String? = null,
    remoteSharingConsentEnabled: Boolean = false,
    locationPermissionGranted: Boolean = false,
    onGoogleSignIn: () -> Unit = {},
    onCreateCloudPairing: (controllerLabel: String) -> Unit = {},
    onCancelCloudPairing: () -> Unit = {},
    onLookupPairingCode: (rawCode: String) -> Unit = {},
    onClearLookedUpPairing: () -> Unit = {},
    onConnectThisPhoneWithConsent: (nickname: String, imeiLastFour: String, consent: Boolean) -> Unit = { _, _, _ -> },
    onSendManualUpdateToController: () -> Unit = {},
    onRevokeRemoteSharing: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSecondPhoneMode by remember { mutableStateOf(false) }

    // Controller form state
    var controllerLabel by remember { mutableStateOf("") }

    // Second-phone connect state
    var enteredPairingCode by remember { mutableStateOf("") }
    var secondPhoneNickname by remember { mutableStateOf("") }
    var secondPhoneImei by remember { mutableStateOf("") }
    var secondPhoneConsent by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EmeraldBright,
        unfocusedBorderColor = NavyOutline,
        focusedLabelColor = EmeraldBright,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = EmeraldBright,
        focusedContainerColor = NavyCardElevated.copy(alpha = 0.4f),
        unfocusedContainerColor = NavyCard.copy(alpha = 0.5f),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        TopScreenHeader(
            title = "Pair & Connect Devices",
            subtitle = "Encrypted QR pairing & explicit consent",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Mode selector: Controller Phone vs Second Phone
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NavyCard)
                    .border(1.dp, NavyOutline, RoundedCornerShape(14.dp))
                    .padding(4.dp),
            ) {
                PairingModeTab(
                    label = "Pair Phone",
                    selected = !isSecondPhoneMode,
                    onClick = {
                        isSecondPhoneMode = false
                        scanError = null
                    },
                    modifier = Modifier.weight(1f).testTag("pair_tab_controller"),
                )
                PairingModeTab(
                    label = "Connect This Phone",
                    selected = isSecondPhoneMode,
                    onClick = {
                        isSecondPhoneMode = true
                        scanError = null
                    },
                    modifier = Modifier.weight(1f).testTag("pair_tab_second_phone"),
                )
            }

                // Unique Device ID Badge
                if (localDeviceId.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NavyCardElevated.copy(alpha = 0.65f))
                            .border(1.dp, NavyOutline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.DeviceHub, null, tint = SkyInfo, modifier = Modifier.size(16.dp))
                            Text("This Phone ID", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Text(
                            text = localDeviceId,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("this_phone_unique_id"),
                        )
                    }
                }

                // Google Sign-In Gate for live multi-device encrypted sync
                if (!isCloudSignedIn) {
                    GlassCard(
                        backgroundColor = NavyCardElevated.copy(alpha = 0.72f),
                        borderColor = EmeraldBright.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Security, null, tint = EmeraldBright, modifier = Modifier.size(22.dp))
                            Text(
                                text = "Google Sign-In Required for Live Sync",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Multi-device pairing uses Firebase Authentication and TLS-encrypted Cloud Firestore so only authorized devices can pair and exchange GPS updates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        PrimaryEmeraldButton(
                            text = if (isCloudBusy) "Signing In..." else "Continue with Google",
                            icon = Icons.Filled.CloudDone,
                            onClick = { if (!isCloudBusy) onGoogleSignIn() },
                            modifier = Modifier.fillMaxWidth().testTag("pair_google_sign_in_button"),
                        )
                    }
                }

                AnimatedVisibility(visible = cloudError != null || scanError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CoralContainer)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, null, tint = CoralAlert, modifier = Modifier.size(18.dp))
                        Text(
                            text = scanError ?: cloudError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert,
                        )
                    }
                }
            if (!isSecondPhoneMode) {
                // ---------------- CONTROLLER PHONE TAB ----------------
                if (activePairingCode != null) {
                    val isClaimed = activePairingStatus == "CLAIMED"
                    GlassCard(
                        backgroundColor = if (isClaimed) EmeraldContainer.copy(alpha = 0.55f) else NavyCardElevated,
                        borderColor = EmeraldBright.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(if (isClaimed) EmeraldPrimary else EmeraldContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isClaimed) {
                                    Icon(Icons.Filled.CheckCircle, "Paired", tint = TextOnEmerald, modifier = Modifier.size(30.dp))
                                } else {
                                    Icon(Icons.Filled.QrCode2, "QR Ready", tint = EmeraldBright, modifier = Modifier.size(28.dp))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (isClaimed) "Second Phone Connected!" else "Scan QR or Enter Code",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isClaimed) {
                                    "${activePairingClaimedName.ifBlank { "Your Android phone" }} granted explicit consent and is now linked to your account."
                                } else {
                                    "On the second Android phone, open SAMFUND PHONE GUARD → Add Device → Connect This Phone."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            if (!isClaimed) {
                                Spacer(Modifier.height(14.dp))
                                RealQrCodeCard(code = activePairingCode)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = QrCodeHelper.formatForDisplay(activePairingCode),
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = EmeraldBright,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("active_pairing_code_text"),
                                )
                                if (activePairingExpiresAtMillis > 0L) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Single-use · Expires at ${Formatters.fullTimestampWithSeconds(activePairingExpiresAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = EmeraldBright,
                                    )
                                    Text(
                                        text = "Waiting for consent on second phone...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SkyInfo,
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                NavyOutlinedButton(
                                    text = "Cancel Pairing Code",
                                    onClick = onCancelCloudPairing,
                                    tint = CoralAlert,
                                    borderColor = CoralAlert.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().testTag("cancel_pairing_button"),
                                )
                            } else {
                                Spacer(Modifier.height(16.dp))
                                PrimaryEmeraldButton(
                                    text = "View Connected Devices",
                                    onClick = onDone,
                                    modifier = Modifier.fillMaxWidth().testTag("pairing_done_button"),
                                )
                            }
                        }
                    }
                } else {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, null, tint = EmeraldBright)
                            Text(
                                text = "Pair a Second Android Phone",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Generate a single-use encrypted QR code (valid for 10 minutes). No fake devices or sample GPS coordinates are ever created.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = controllerLabel,
                            onValueChange = { controllerLabel = it },
                            label = { Text("Controller Phone Label (Optional)") },
                            placeholder = { Text("e.g. Primary Pixel", color = TextMuted) },
                            supportingText = {
                                Text("Shown on the second phone when asking for consent.", color = TextMuted)
                            },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("controller_label_input"),
                        )
                        Spacer(Modifier.height(14.dp))
                        PrimaryEmeraldButton(
                            text = if (isCloudBusy) "Generating QR..." else "Generate Pairing QR Code",
                            icon = Icons.Filled.QrCode2,
                            onClick = {
                                if (!isCloudBusy) {
                                    onCreateCloudPairing(controllerLabel)
                                }
                            },
                            enabled = isCloudSignedIn && !isCloudBusy,
                            modifier = Modifier.fillMaxWidth().testTag("generate_cloud_qr_button"),
                        )
                        if (isCloudSignedIn && cloudUserEmail.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Signed in as $cloudUserEmail",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                // ---------------- SECOND PHONE (CONSENT & JOIN) TAB ----------------
                if (remoteSharingConsentEnabled && !remotePairingControllerLabel.isNullOrBlank()) {
                    GlassCard(
                        backgroundColor = EmeraldContainer.copy(alpha = 0.45f),
                        borderColor = EmeraldBright.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.VerifiedUser, null, tint = EmeraldBright, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Actively Sharing with Consent",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Linked to $remotePairingControllerLabel" +
                                        (remotePairingCode?.takeIf { it.isNotBlank() }?.let { " · Code ${QrCodeHelper.formatForDisplay(it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Location is shared ONLY when SAMFUND PHONE GUARD is open/active with foreground location permission enabled. You can stop sharing anytime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        PrimaryEmeraldButton(
                            text = if (isCloudBusy) "Sending..." else "Send Latest GPS & Battery Now",
                            icon = Icons.Filled.MyLocation,
                            onClick = {
                                if (!locationPermissionGranted) {
                                    onRequestLocationPermission()
                                } else {
                                    onSendManualUpdateToController()
                                }
                            },
                            enabled = !isCloudBusy,
                            modifier = Modifier.fillMaxWidth().testTag("send_manual_gps_button"),
                        )
                        Spacer(Modifier.height(8.dp))
                        NavyOutlinedButton(
                            text = "Revoke Consent & Stop Sharing",
                            icon = Icons.Filled.LinkOff,
                            tint = CoralAlert,
                            borderColor = CoralAlert.copy(alpha = 0.6f),
                            onClick = onRevokeRemoteSharing,
                            modifier = Modifier.fillMaxWidth().testTag("revoke_consent_button"),
                        )
                    }
                } else if (lookedUpPairingCode != null) {
                    // Explicit Consent Verification Card
                    GlassCard(
                        backgroundColor = NavyCardElevated,
                        borderColor = EmeraldBright.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Pairing Request Found",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldBright,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Controller: ${lookedUpControllerLabel.orEmpty()} (Code ${QrCodeHelper.formatForDisplay(lookedUpPairingCode)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = secondPhoneNickname,
                            onValueChange = { secondPhoneNickname = it },
                            label = { Text("Nickname for This Phone (Optional)") },
                            placeholder = { Text("e.g. Work Samsung", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("second_phone_nickname_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = secondPhoneImei,
                            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) secondPhoneImei = it },
                            label = { Text("Last 4 Digits of IMEI (Optional)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("second_phone_imei_input"),
                        )
                        Spacer(Modifier.height(12.dp))
                        if (!locationPermissionGranted) {
                            NavyOutlinedButton(
                                text = "Grant Foreground Location Permission",
                                icon = Icons.Filled.MyLocation,
                                tint = AmberWarning,
                                borderColor = AmberWarning.copy(alpha = 0.6f),
                                onClick = onRequestLocationPermission,
                                modifier = Modifier.fillMaxWidth().testTag("second_phone_perm_button"),
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NavyDeep.copy(alpha = 0.65f))
                                .clickable { secondPhoneConsent = !secondPhoneConsent }
                                .padding(10.dp),
                        ) {
                            Checkbox(
                                checked = secondPhoneConsent,
                                onCheckedChange = { secondPhoneConsent = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = EmeraldPrimary,
                                    uncheckedColor = NavyOutline,
                                    checkmarkColor = TextOnEmerald,
                                ),
                                modifier = Modifier.testTag("second_phone_consent_checkbox"),
                            )
                            Text(
                                text = "I explicitly consent to share this phone's real GPS location, battery level, and connection status with ${lookedUpControllerLabel.orEmpty()} while SAMFUND PHONE GUARD is open with location permission enabled. I can revoke consent anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        PrimaryEmeraldButton(
                            text = if (isCloudBusy) "Connecting..." else "Consent & Connect This Phone",
                            icon = Icons.Filled.VerifiedUser,
                            onClick = {
                                onConnectThisPhoneWithConsent(
                                    secondPhoneNickname,
                                    secondPhoneImei,
                                    secondPhoneConsent,
                                )
                            },
                            enabled = secondPhoneConsent && !isCloudBusy,
                            modifier = Modifier.fillMaxWidth().testTag("confirm_consent_connect_button"),
                        )
                        Spacer(Modifier.height(8.dp))
                        NavyOutlinedButton(
                            text = "Cancel",
                            onClick = {
                                secondPhoneConsent = false
                                onClearLookedUpPairing()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Connect This Phone to Controller",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Scan the QR code displayed on your controller phone, or enter its 10-character pairing code manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        PrimaryEmeraldButton(
                            text = "Scan Pairing QR Code",
                            icon = Icons.Filled.QrCodeScanner,
                            onClick = {
                                scanError = null
                                scope.launch {
                                    when (val res = QrCodeHelper.scanPairingQrCode(context)) {
                                        is QrScanResult.Success -> {
                                            enteredPairingCode = QrCodeHelper.formatForDisplay(res.code)
                                            onLookupPairingCode(res.code)
                                        }
                                        QrScanResult.Cancelled -> Unit
                                        is QrScanResult.Error -> {
                                            scanError = res.message
                                            onShowMessage(res.message)
                                        }
                                    }
                                }
                            },
                            enabled = isCloudSignedIn && !isCloudBusy,
                            modifier = Modifier.fillMaxWidth().testTag("scan_qr_button"),
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = enteredPairingCode,
                            onValueChange = {
                                enteredPairingCode = it.uppercase()
                                scanError = null
                            },
                            label = { Text("Or Enter Pairing Code") },
                            placeholder = { Text("e.g. ABCDE-FGHIJ", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("manual_pairing_code_input"),
                        )
                        Spacer(Modifier.height(12.dp))
                        NavyOutlinedButton(
                            text = if (isCloudBusy) "Checking Code..." else "Verify Pairing Code",
                            onClick = {
                                scanError = null
                                onLookupPairingCode(enteredPairingCode)
                            },
                            enabled = isCloudSignedIn && !isCloudBusy && enteredPairingCode.trim().length >= 8,
                            modifier = Modifier.fillMaxWidth().testTag("verify_pairing_code_button"),
                        )
                    }
                }
            }

            TransparencyNoticeBanner(compact = false)
            Text(
                text = "Field test required: multi-device GPS requests have not yet been verified on two separate physical Android phones. Test on two real phones after signing in with Google.",
                style = MaterialTheme.typography.labelSmall,
                color = AmberWarning,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PairingModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) EmeraldPrimary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) TextOnEmerald else TextSecondary,
        )
    }
}

@Composable
private fun RealQrCodeCard(code: String) {
    val payload = remember(code) { QrCodeHelper.buildQrPayload(code) }
    val bitmap = remember(payload) { QrCodeHelper.generateQrBitmap(payload, sizePx = 512) }
    Box(
        modifier = Modifier
            .size(192.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(3.dp, EmeraldBright, RoundedCornerShape(20.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Scannable pairing QR code for $code",
                modifier = Modifier.fillMaxSize().testTag("pairing_qr_image"),
            )
        } else {
            // Safe fallback matrix only if bitmap allocation fails
            val seed = code.hashCode()
            Canvas(modifier = Modifier.fillMaxSize()) {
                val grid = 9
                val cell = size.width / grid
                for (r in 0 until grid) {
                    for (c in 0 until grid) {
                        val isCorner = (r < 3 && c < 3) || (r < 3 && c >= grid - 3) || (r >= grid - 3 && c < 3)
                        val bit = ((seed ushr ((r * grid + c) % 31)) xor (r * 7 + c * 13)) and 1
                        if (isCorner || bit == 1) {
                            drawRect(
                                color = NavyDeep,
                                topLeft = Offset(c * cell + 1f, r * cell + 1f),
                                size = Size(cell - 2f, cell - 2f),
                            )
                        }
                    }
                }
            }
        }
    }
}
