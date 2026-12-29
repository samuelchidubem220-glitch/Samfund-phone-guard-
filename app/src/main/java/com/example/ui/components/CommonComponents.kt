package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertSeverity
import com.example.data.model.DeviceStatus
import com.example.data.model.PendingOwnerAction
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SkyContainer
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PhoneGuardBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavyDeep, NavySurface, Color(0xFF050F1E)),
                )
            )
    ) {
        content()
    }
}

@Composable
fun PhoneGuardLogoMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val cornerRadius = size * 0.28f
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.White)
            .border(
                width = if (size >= 56.dp) 2.dp else 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(EmeraldBright, EmeraldDeep),
                ),
                shape = RoundedCornerShape(cornerRadius),
            )
            .padding(size * 0.10f),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = com.example.R.drawable.logo_samfund_gadgets),
            contentDescription = "SAMFUND GADGETS logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = NavyCard.copy(alpha = 0.92f),
    borderColor: Color = NavyOutlineSubtle,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

@Composable
fun StatusPill(
    status: DeviceStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, label) = when (status) {
        DeviceStatus.ONLINE -> Triple(EmeraldContainer, EmeraldBright, "Online")
        DeviceStatus.OFFLINE -> Triple(AmberContainer, AmberWarning, "Offline · Last Known")
        DeviceStatus.STOLEN -> Triple(CoralContainer, CoralAlert, "Reported Stolen")
        DeviceStatus.LOW_BATTERY -> Triple(AmberContainer, AmberWarning, "Low Battery")
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(fg)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SeverityPill(
    severity: AlertSeverity,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = when (severity) {
        AlertSeverity.CRITICAL -> CoralContainer to CoralAlert
        AlertSeverity.WARNING -> AmberContainer to AmberWarning
        AlertSeverity.INFO -> SkyContainer to SkyInfo
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = severity.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
        )
    }
}

@Composable
fun TransparencyNoticeBanner(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SkyContainer.copy(alpha = 0.65f))
            .border(1.dp, SkyInfo.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.PowerOff,
            contentDescription = "Power requirement notice",
            tint = SkyInfo,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(if (compact) 16.dp else 18.dp),
        )
        Text(
            text = if (compact) {
                "Works only when the phone is powered on, online & location is enabled."
            } else {
                "No covert tracking. Device location updates only while the phone is powered on, connected to the internet, and has foreground location permission enabled. Offline phones show last known coordinates only."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}

@Composable
fun LocationPermissionBanner(
    anyGranted: Boolean,
    fineGranted: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (anyGranted) EmeraldContainer.copy(alpha = 0.55f) else AmberContainer.copy(alpha = 0.72f)
    val accent = if (anyGranted) EmeraldBright else AmberWarning
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (anyGranted) Icons.Filled.CheckCircle else Icons.Filled.MyLocation,
                contentDescription = "Location permission status",
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    fineGranted -> "Precise Location Active"
                    anyGranted -> "Approximate Location Active"
                    else -> "Location Permission Needed"
                },
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Text(
                text = when {
                    fineGranted -> "Foreground GPS enabled for live device check-ins."
                    anyGranted -> "Upgrade to precise GPS for tighter recovery radius."
                    else -> "Allow foreground location to verify this phone's live position."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        if (!fineGranted) {
            TextButton(
                onClick = onRequestPermission,
                modifier = Modifier.testTag("grant_location_permission_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (anyGranted) "Refine" else "Enable",
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun PrimaryEmeraldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldPrimary,
            contentColor = TextOnEmerald,
            disabledContainerColor = NavyCardElevated,
            disabledContentColor = TextMuted,
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NavyOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = TextPrimary,
    borderColor: Color = NavyOutline,
    enabled: Boolean = true,
) {
    val activeTint = if (enabled) tint else TextMuted
    val activeBorder = if (enabled) borderColor else NavyOutlineSubtle
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        border = BorderStroke(1.dp, activeBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = activeTint,
            disabledContentColor = TextMuted,
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = activeTint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = activeTint,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TopScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("screen_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = TextPrimary,
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright,
                )
            }
        }
    }
}

@Composable
fun BundledAssetImage(
    resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
    )
}

@Composable
fun LiveModeBadge(
    isEmulator: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = if (isEmulator) AmberContainer.copy(alpha = 0.85f) else EmeraldContainer.copy(alpha = 0.85f)
    val accent = if (isEmulator) AmberWarning else EmeraldBright
    val label = if (isEmulator) "EMULATOR" else "LIVE DEVICE"
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
        )
    }
}

@Composable
fun OwnerVerificationDialog(
    action: PendingOwnerAction,
    hasCustomPin: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitPin: (String) -> Unit,
    onCreatePin: (String) -> Unit = onSubmitPin,
) {
    var pin by remember(action, hasCustomPin) { mutableStateOf("") }
    var firstEntryForSetup by remember(action, hasCustomPin) { mutableStateOf<String?>(null) }
    var localSetupError by remember(action, hasCustomPin) { mutableStateOf<String?>(null) }
    val isSetupMode = !hasCustomPin
    val displayError = localSetupError ?: errorMessage
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                ),
            shape = RoundedCornerShape(26.dp),
            color = NavyCard,
            border = BorderStroke(1.dp, NavyOutline),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(EmeraldContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Owner verification lock",
                        tint = EmeraldBright,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = when {
                        isSetupMode && firstEntryForSetup == null -> "Create Owner PIN"
                        isSetupMode -> "Confirm Owner PIN"
                        else -> action.title
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        isSetupMode && firstEntryForSetup == null ->
                            "Set a private 4-digit security PIN before authorizing sensitive actions. No default PIN is allowed."
                        isSetupMode ->
                            "Re-enter your new 4-digit PIN to save and authorize this action."
                        else -> action.subtitle
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))

                // 4-dot PIN indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) { index ->
                        val filled = index < pin.length
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                displayError != null -> CoralAlert
                                filled -> EmeraldBright
                                else -> NavyOutline
                            },
                            label = "pin_dot_color",
                        )
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) dotColor else Color.Transparent)
                                .border(2.dp, dotColor, CircleShape)
                        )
                    }
                }

                if (displayError != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = CoralAlert,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert,
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("", "0", "DEL"),
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "" -> Spacer(Modifier.size(64.dp))
                                "DEL" -> Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                        }
                                        .testTag("pin_key_delete"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "Delete digit",
                                        tint = TextSecondary,
                                    )
                                }
                                else -> Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(NavyCardElevated.copy(alpha = 0.7f))
                                        .clickable {
                                            if (pin.length < 4) {
                                                localSetupError = null
                                                pin += key
                                                if (pin.length == 4) {
                                                    if (isSetupMode) {
                                                        val first = firstEntryForSetup
                                                        if (first == null) {
                                                            firstEntryForSetup = pin
                                                        } else if (first == pin) {
                                                            onCreatePin(pin)
                                                            firstEntryForSetup = null
                                                        } else {
                                                            localSetupError = "PINs do not match. Try again."
                                                            firstEntryForSetup = null
                                                        }
                                                    } else {
                                                        onSubmitPin(pin)
                                                    }
                                                    pin = ""
                                                }
                                            }
                                        }
                                        .testTag("pin_key_$key"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = TextPrimary,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("pin_dialog_cancel"),
                ) {
                    Text(text = "Cancel", color = TextSecondary)
                }
            }
        }
    }
}
