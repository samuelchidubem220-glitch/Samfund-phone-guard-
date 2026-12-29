package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassCard
import com.example.ui.components.NavyOutlinedButton
import com.example.ui.components.PhoneGuardBackground
import com.example.ui.components.PhoneGuardLogoMark
import com.example.ui.components.PrimaryEmeraldButton
import com.example.ui.components.TransparencyNoticeBanner
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AuthScreen(
    errorMessage: String?,
    onClearError: () -> Unit,
    onLogin: (email: String, password: String) -> Unit,
    onRegister: (name: String, email: String, phone: String, password: String, pin: String) -> Unit,
    isCloudBusy: Boolean = false,
    onGoogleSignIn: (() -> Unit)? = null,
) {
    var isRegisterMode by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var ownerPin by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EmeraldBright,
        unfocusedBorderColor = NavyOutline,
        focusedLabelColor = EmeraldBright,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = EmeraldBright,
        focusedContainerColor = NavyCardElevated.copy(alpha = 0.45f),
        unfocusedContainerColor = NavyCard.copy(alpha = 0.55f),
    )

    PhoneGuardBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            PhoneGuardLogoMark(size = 78.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "SAMFUND PHONE GUARD",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "BY SAMFUND GADGETS",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldBright,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isRegisterMode) {
                    "Create your owner-verified account"
                } else {
                    "Sign in to protect your connected devices"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))

            // Mode Toggle Segmented Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NavyCard)
                    .border(1.dp, NavyOutline, RoundedCornerShape(14.dp))
                    .padding(4.dp),
            ) {
                AuthModeTab(
                    label = "Sign In",
                    selected = !isRegisterMode,
                    onClick = {
                        isRegisterMode = false
                        onClearError()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_login"),
                )
                AuthModeTab(
                    label = "Create Account",
                    selected = isRegisterMode,
                    onClick = {
                        isRegisterMode = true
                        onClearError()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_register"),
                )
            }

            Spacer(Modifier.height(18.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(visible = isRegisterMode) {
                    Column {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = {
                                fullName = it
                                onClearError()
                            },
                            label = { Text("Full Name") },
                            leadingIcon = { Icon(Icons.Filled.Person, null, tint = EmeraldBright) },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_name_input"),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        onClearError()
                    },
                    label = { Text("Email Address") },
                    placeholder = { Text("you@example.com", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Email, null, tint = EmeraldBright) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_email_input"),
                )

                AnimatedVisibility(visible = isRegisterMode) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = {
                                phone = it
                                onClearError()
                            },
                            label = { Text("Recovery Phone Number") },
                            placeholder = { Text("+1 555 000 0000", color = TextMuted) },
                            leadingIcon = { Icon(Icons.Filled.Phone, null, tint = EmeraldBright) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_phone_input"),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        onClearError()
                    },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Filled.Lock, null, tint = EmeraldBright) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = TextSecondary,
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input"),
                )

                AnimatedVisibility(visible = isRegisterMode) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = ownerPin,
                            onValueChange = { input ->
                                if (input.length <= 4 && input.all { it.isDigit() }) {
                                    ownerPin = input
                                    onClearError()
                                }
                            },
                            label = { Text("4-Digit Owner Verification PIN") },
                            supportingText = {
                                Text(
                                    "Required to authorize lock, stolen reports, and device removal.",
                                    color = TextMuted,
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Key, null, tint = EmeraldBright) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_pin_input"),
                        )
                    }
                }

                if (errorMessage != null) {
                    Spacer(Modifier.height(12.dp))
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
                        Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = CoralAlert)
                    }
                }

                Spacer(Modifier.height(18.dp))

                PrimaryEmeraldButton(
                    text = if (isRegisterMode) "Create Protected Account" else "Sign In",
                    icon = Icons.Filled.Shield,
                    onClick = {
                        if (isRegisterMode) {
                            onRegister(fullName, email, phone, password, ownerPin)
                        } else {
                            onLogin(email, password)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_submit_button"),
                )

                if (onGoogleSignIn != null) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f).height(1.dp).background(NavyOutline))
                        Text("CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Box(modifier = Modifier.weight(1f).height(1.dp).background(NavyOutline))
                    }
                    Spacer(Modifier.height(12.dp))
                    NavyOutlinedButton(
                        text = if (isCloudBusy) "Signing In with Google..." else "Continue with Google (Multi-Device)",
                        icon = Icons.Filled.Shield,
                        onClick = { if (!isCloudBusy) onGoogleSignIn() },
                        tint = EmeraldBright,
                        borderColor = EmeraldBright.copy(alpha = 0.7f),
                        enabled = !isCloudBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_google_sign_in_button"),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Required to pair two physical Android phones and sync devices, settings, and location history.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            TransparencyNoticeBanner()
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Local accounts stay on-device with stretched salted SHA-256 hashing. Google Sign-In enables TLS-encrypted Firebase multi-device pairing with explicit consent.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AuthModeTab(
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
