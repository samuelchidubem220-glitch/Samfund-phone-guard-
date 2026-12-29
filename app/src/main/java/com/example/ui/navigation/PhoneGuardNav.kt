package com.example.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AlertSeverity
import com.example.data.model.DeviceEntity
import com.example.data.model.PhoneGuardUiState
import com.example.data.model.StolenReportEntity
import com.example.ui.components.OwnerVerificationDialog
import com.example.ui.components.PhoneGuardBackground
import com.example.ui.components.PhoneGuardLogoMark
import com.example.ui.screens.AlarmSoundSettingsScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LastKnownLocationScreen
import com.example.ui.screens.LocatePhoneScreen
import com.example.ui.screens.LocationHistoryScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.RegisterDeviceScreen
import com.example.ui.screens.ReportStolenScreen
import com.example.ui.screens.SamfundSplashScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.PhoneGuardViewModel

object Routes {
    const val WELCOME = "welcome"
    const val AUTH = "auth"
    const val DASHBOARD = "dashboard"
    const val REGISTER_DEVICE = "register_device"
    const val LOCATE = "locate"
    const val LAST_KNOWN = "last_known"
    const val REPORT_STOLEN = "report_stolen"
    const val HISTORY = "history"
    const val ALERTS = "alerts"
    const val PROFILE = "profile"
    const val ALARM_SOUND_SETTINGS = "alarm_sound_settings"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val primaryTabs = listOf(
    NavTab(Routes.DASHBOARD, "Dashboard", Icons.Filled.Shield, Icons.Outlined.Shield, "nav_dashboard"),
    NavTab(Routes.LOCATE, "Locate", Icons.Filled.MyLocation, Icons.Outlined.MyLocation, "nav_locate"),
    NavTab(Routes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History, "nav_history"),
    NavTab(Routes.ALERTS, "Alerts", Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_alerts"),
    NavTab(Routes.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
)

private val primaryTabRoutes = primaryTabs.map { it.route }.toSet()

private val backStackSaver = listSaver<List<String>, String>(
    save = { it },
    restore = { it.ifEmpty { listOf(Routes.WELCOME) } },
)

@Composable
fun PhoneGuardApp(viewModel: PhoneGuardViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    // Re-sync permissions whenever the user returns from Android App Settings or Location Settings
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Foreground location permission launcher (NO background location!)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val fine = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(fineGranted = fine, coarseGranted = coarse)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        viewModel.showStatusMessage(
            if (granted) "Security notifications enabled." else "Notifications remain disabled."
        )
    }

    val requestLocationPermissions: () -> Unit = {
        val launched = runCatching {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }.isSuccess
        if (!launched) {
            viewModel.showStatusMessage("Location permission prompt is unavailable on this screen.")
        }
    }

    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val launched = runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }.isSuccess
            if (!launched) {
                viewModel.showStatusMessage("Notification permission prompt is unavailable on this screen.")
            }
        } else {
            viewModel.showStatusMessage("Notifications are enabled on this Android version.")
        }
    }

    var splashFinished by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!splashFinished) {
            kotlinx.coroutines.delay(1100L)
            splashFinished = true
        }
    }

    if (uiState.isLoading || !splashFinished) {
        PhoneGuardLoadingSplash()
        return
    }

    LaunchedEffect(splashFinished, uiState.userProfile.onboardingComplete) {
        if (splashFinished && uiState.userProfile.onboardingComplete && !uiState.isCloudSignedIn) {
            viewModel.attemptAutoGoogleSignIn(context)
        }
    }

    val initialRoute = when {
        !uiState.userProfile.onboardingComplete -> Routes.WELCOME
        !uiState.userProfile.isLoggedIn -> Routes.AUTH
        else -> Routes.DASHBOARD
    }

    PhoneGuardAppShell(
        uiState = uiState,
        initialRoute = initialRoute,
        onCompleteOnboarding = viewModel::completeOnboarding,
        onClearAuthError = viewModel::clearAuthError,
        onLogin = viewModel::login,
        onRegisterAccount = viewModel::registerAccount,
        onSelectDevice = viewModel::selectDevice,
        onRequestLocationPermission = requestLocationPermissions,
        onRequestNotificationPermission = requestNotificationPermission,
        onShowMessage = viewModel::showStatusMessage,
        onClearStatusMessage = viewModel::clearStatusMessage,
        onRefreshLocation = { device ->
            val currentPerms = viewModel.refreshPermissions()
            if (device.isCurrentDevice && !currentPerms.anyLocationGranted) {
                viewModel.queuePingAfterPermission(device)
                requestLocationPermissions()
            } else {
                viewModel.refreshSelectedDeviceLocation(device)
            }
        },
        onClearLocationError = viewModel::clearLocationError,
        onToggleRing = viewModel::toggleDeviceRing,
        onClearRingFeedback = viewModel::clearRingFeedback,
        onSaveAlarmSound = viewModel::saveAlarmSound,
        onStartSavedAlarm = viewModel::startSavedAlarmOnThisDevice,
        onStopAllAlarms = viewModel::stopAllAlarms,
        onToggleLockVerified = viewModel::toggleDeviceLockVerified,
        onMarkRecoveredVerified = viewModel::markDeviceRecoveredVerified,
        onClearPairingCodeBanner = viewModel::clearPairingCodeBanner,
        onRegisterDevice = viewModel::registerDevice,
        onSubmitStolenReportVerified = viewModel::submitStolenReportVerified,
        onSetHistoryDeviceFilter = viewModel::setHistoryDeviceFilter,
        onSelectHistoryPoint = viewModel::selectHistoryPoint,
        onClearHistoryVerified = viewModel::clearHistoryVerified,
        onSetAlertFilter = viewModel::setAlertFilter,
        onMarkAlertRead = viewModel::markAlertRead,
        onMarkAllAlertsRead = viewModel::markAllAlertsRead,
        onDeleteAlert = viewModel::deleteAlert,
        onUpdateProfile = viewModel::updateProfile,
        onUpdatePin = viewModel::updateOwnerPin,
        onToggleAlerts = viewModel::setAlertsEnabled,
        onToggleHistoryRecording = viewModel::setHistoryRecordingEnabled,
        onToggleLowBatteryAlerts = viewModel::setLowBatteryAlertsEnabled,
        onRemoveDeviceVerified = viewModel::removeDeviceVerified,
        onSignOut = viewModel::signOut,
        onDeleteAccount = viewModel::deleteAccountVerified,
        onDismissOwnerVerification = viewModel::dismissOwnerVerification,
        onSubmitOwnerPin = viewModel::submitOwnerPin,
        onCreateOwnerPin = viewModel::createInitialOwnerPin,
        onGoogleSignIn = { onSuccess ->
            viewModel.signInWithGoogle(context, onSuccess)
        },
        onClearCloudError = viewModel::clearCloudError,
        onSetCloudSyncConsent = viewModel::setCloudSyncConsent,
        onSyncCloudNow = viewModel::syncCloudNow,
        onDisconnectGoogle = viewModel::disconnectGoogleAccount,
        onCreateCloudPairing = viewModel::createCloudPairingSession,
        onCancelCloudPairing = viewModel::cancelActivePairingSession,
        onLookupPairingCode = viewModel::lookupPairingCode,
        onClearLookedUpPairing = viewModel::clearLookedUpPairing,
        onConnectThisPhoneWithConsent = { nickname, imei, consent, onConnected ->
            viewModel.confirmConnectThisPhoneWithConsent(nickname, imei, consent, onConnected)
        },
        onSendManualUpdateToController = viewModel::sendManualHeartbeatAndLocationToController,
        onRevokeRemoteSharing = viewModel::revokeRemoteSharingConsent,
    )
}

@Composable
private fun PhoneGuardLoadingSplash() {
    SamfundSplashScreen()
}

@Composable
fun PhoneGuardAppShell(
    uiState: PhoneGuardUiState,
    initialRoute: String,
    onCompleteOnboarding: () -> Unit,
    onClearAuthError: () -> Unit,
    onLogin: (email: String, password: String, onSuccess: () -> Unit) -> Unit,
    onRegisterAccount: (
        fullName: String,
        email: String,
        phone: String,
        password: String,
        pin: String,
        onSuccess: () -> Unit,
    ) -> Unit,
    onSelectDevice: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    onClearStatusMessage: () -> Unit,
    onRefreshLocation: (DeviceEntity) -> Unit,
    onClearLocationError: () -> Unit = {},
    onToggleRing: (DeviceEntity) -> Unit,
    onClearRingFeedback: () -> Unit = {},
    onSaveAlarmSound: (soundId: String, customUri: String, customDisplayName: String) -> Unit = { _, _, _ -> },
    onStartSavedAlarm: () -> Unit = {},
    onStopAllAlarms: () -> Unit = {},
    onToggleLockVerified: (DeviceEntity) -> Unit,
    onMarkRecoveredVerified: (DeviceEntity) -> Unit,
    onClearPairingCodeBanner: () -> Unit,
    onRegisterDevice: (
        name: String,
        model: String,
        manufacturer: String,
        androidVersion: String,
        imeiLastFour: String,
        consentConfirmed: Boolean,
        onRegistered: (String) -> Unit,
    ) -> Unit,
    onSubmitStolenReportVerified: (
        device: DeviceEntity,
        incidentDateLabel: String,
        lastSeenArea: String,
        policeReportNumber: String,
        contactPhone: String,
        details: String,
        onSubmitted: (StolenReportEntity) -> Unit,
    ) -> Unit,
    onSetHistoryDeviceFilter: (String?) -> Unit,
    onSelectHistoryPoint: (Long?) -> Unit,
    onClearHistoryVerified: () -> Unit,
    onSetAlertFilter: (AlertSeverity?) -> Unit,
    onMarkAlertRead: (Long) -> Unit,
    onMarkAllAlertsRead: () -> Unit,
    onDeleteAlert: (Long) -> Unit,
    onUpdateProfile: (fullName: String, phone: String, emergencyContact: String) -> Unit,
    onUpdatePin: (currentPin: String, newPin: String, onResult: (Boolean, String) -> Unit) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onToggleHistoryRecording: (Boolean) -> Unit,
    onToggleLowBatteryAlerts: (Boolean) -> Unit,
    onRemoveDeviceVerified: (DeviceEntity) -> Unit,
    onSignOut: (onSignedOut: () -> Unit) -> Unit,
    onDeleteAccount: (onDeleted: () -> Unit) -> Unit = {},
    onDismissOwnerVerification: () -> Unit,
    onSubmitOwnerPin: (String) -> Unit,
    onCreateOwnerPin: (String) -> Unit = onSubmitOwnerPin,
    onGoogleSignIn: ((onSuccess: () -> Unit) -> Unit)? = null,
    onClearCloudError: () -> Unit = {},
    onSetCloudSyncConsent: (Boolean) -> Unit = {},
    onSyncCloudNow: () -> Unit = {},
    onDisconnectGoogle: () -> Unit = {},
    onCreateCloudPairing: (controllerLabel: String) -> Unit = {},
    onCancelCloudPairing: () -> Unit = {},
    onLookupPairingCode: (rawCode: String) -> Unit = {},
    onClearLookedUpPairing: () -> Unit = {},
    onConnectThisPhoneWithConsent: (
        nickname: String,
        imeiLastFour: String,
        consent: Boolean,
        onConnected: () -> Unit,
    ) -> Unit = { _, _, _, _ -> },
    onSendManualUpdateToController: () -> Unit = {},
    onRevokeRemoteSharing: () -> Unit = {},
) {
    var backStack by rememberSaveable(stateSaver = backStackSaver) {
        mutableStateOf(listOf(initialRoute))
    }
    val currentRoute = backStack.lastOrNull() ?: initialRoute
    val snackbarHostState = remember { SnackbarHostState() }

    val navigateReplacingStack: (String) -> Unit = { route ->
        snackbarHostState.currentSnackbarData?.dismiss()
        backStack = listOf(route)
    }

    val navigateToTab: (String) -> Unit = { route ->
        snackbarHostState.currentSnackbarData?.dismiss()
        if (currentRoute != route) {
            backStack = if (route == Routes.DASHBOARD) {
                listOf(Routes.DASHBOARD)
            } else {
                listOf(Routes.DASHBOARD, route)
            }
        }
    }

    val pushRoute: (String) -> Unit = { route ->
        snackbarHostState.currentSnackbarData?.dismiss()
        if (backStack.lastOrNull() != route) {
            backStack = backStack + route
        }
    }

    val popBack: () -> Unit = {
        snackbarHostState.currentSnackbarData?.dismiss()
        if (backStack.size > 1) {
            backStack = backStack.dropLast(1)
        } else if (currentRoute != Routes.DASHBOARD && currentRoute in primaryTabRoutes) {
            backStack = listOf(Routes.DASHBOARD)
        }
    }

    BackHandler(enabled = uiState.pendingOwnerAction == null && backStack.size > 1) {
        popBack()
    }

    // Show transient status messages in snackbar
    LaunchedEffect(uiState.lastStatusMessage) {
        val message = uiState.lastStatusMessage
        if (message != null) {
            snackbarHostState.showSnackbar(
                message = message,
                withDismissAction = true,
            )
            onClearStatusMessage()
        }
    }

    LaunchedEffect(currentRoute) {
        snackbarHostState.currentSnackbarData?.dismiss()
    }

    LaunchedEffect(uiState.pendingOwnerAction) {
        if (uiState.pendingOwnerAction != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    // Automatically enter Dashboard when Firebase Google Sign-In completes asynchronously
    LaunchedEffect(uiState.isCloudSignedIn, currentRoute) {
        if (uiState.isCloudSignedIn && currentRoute == Routes.AUTH) {
            navigateReplacingStack(Routes.DASHBOARD)
        }
    }

    val showChrome = currentRoute in primaryTabRoutes

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep),
    ) {
        val useNavigationRail = maxWidth >= 600.dp && showChrome

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = NavySurface,
                    contentColor = TextPrimary,
                    header = {
                        PhoneGuardLogoMark(
                            size = 40.dp,
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                        )
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    primaryTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                TabIconWithBadge(
                                    tab = tab,
                                    selected = selected,
                                    unreadAlerts = uiState.unreadAlertCount,
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldBright,
                                selectedTextColor = EmeraldBright,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = EmeraldContainer,
                            ),
                            modifier = Modifier.testTag("rail_${tab.tag}"),
                        )
                    }
                }
            }

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = NavyCardElevated,
                            contentColor = TextPrimary,
                            actionColor = EmeraldBright,
                        )
                    }
                },
                bottomBar = {
                    if (showChrome && !useNavigationRail) {
                        NavigationBar(
                            containerColor = NavySurface.copy(alpha = 0.98f),
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp,
                        ) {
                            primaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            unreadAlerts = uiState.unreadAlertCount,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = EmeraldBright,
                                        selectedTextColor = EmeraldBright,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted,
                                        indicatorColor = EmeraldContainer,
                                    ),
                                    modifier = Modifier.testTag(tab.tag),
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) { innerPadding ->
                PhoneGuardBackground {
                    // Prevent double top status bar inset when Welcome/Auth handle their own insets
                    val safeNavModifier = if (currentRoute == Routes.WELCOME || currentRoute == Routes.AUTH) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    }

                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(160)) togetherWith
                                fadeOut(animationSpec = tween(120))
                        },
                        label = "phone_guard_route_transition",
                        modifier = safeNavModifier,
                    ) { route ->
                        when (route) {
                            Routes.WELCOME -> WelcomeScreen(
                                onGetStarted = {
                                    onCompleteOnboarding()
                                    navigateReplacingStack(Routes.AUTH)
                                },
                                onSkip = {
                                    onCompleteOnboarding()
                                    navigateReplacingStack(Routes.AUTH)
                                },
                            )

                            Routes.AUTH -> AuthScreen(
                                errorMessage = uiState.activeAuthError ?: uiState.cloudError,
                                onClearError = {
                                    onClearAuthError()
                                    onClearCloudError()
                                },
                                onLogin = { email, password ->
                                    onLogin(email, password) {
                                        navigateReplacingStack(Routes.DASHBOARD)
                                    }
                                },
                                onRegister = { name, email, phone, password, pin ->
                                    onRegisterAccount(name, email, phone, password, pin) {
                                        navigateReplacingStack(Routes.DASHBOARD)
                                    }
                                },
                                isCloudBusy = uiState.isCloudBusy,
                                onGoogleSignIn = onGoogleSignIn?.let { signIn ->
                                    {
                                        signIn {
                                            navigateReplacingStack(Routes.DASHBOARD)
                                        }
                                    }
                                },
                            )

                            Routes.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                onSelectDevice = onSelectDevice,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onNavigateLocate = { navigateToTab(Routes.LOCATE) },
                                onNavigateLastKnown = { pushRoute(Routes.LAST_KNOWN) },
                                onNavigateHistory = { navigateToTab(Routes.HISTORY) },
                                onNavigateRegisterDevice = {
                                    onClearPairingCodeBanner()
                                    pushRoute(Routes.REGISTER_DEVICE)
                                },
                                onNavigateReportStolen = { pushRoute(Routes.REPORT_STOLEN) },
                                onNavigateAlerts = { navigateToTab(Routes.ALERTS) },
                                onNavigateProfile = { navigateToTab(Routes.PROFILE) },
                                onGoogleSignIn = onGoogleSignIn?.let { signIn -> { signIn {} } },
                                onClearCloudError = onClearCloudError,
                            )

                            Routes.REGISTER_DEVICE -> RegisterDeviceScreen(
                                generatedPairingCode = uiState.lastGeneratedPairingCode,
                                onBack = {
                                    onClearPairingCodeBanner()
                                    popBack()
                                },
                                onRegisterDevice = { name, model, brand, os, imei, consent ->
                                    onRegisterDevice(name, model, brand, os, imei, consent) {}
                                },
                                onDone = {
                                    onClearPairingCodeBanner()
                                    popBack()
                                },
                                localDeviceId = uiState.localDeviceId,
                                isCloudSignedIn = uiState.isCloudSignedIn,
                                cloudUserEmail = uiState.cloudUserEmail,
                                isCloudBusy = uiState.isCloudBusy,
                                cloudError = uiState.cloudError,
                                activePairingCode = uiState.activePairingCode,
                                activePairingExpiresAtMillis = uiState.activePairingExpiresAtMillis,
                                activePairingStatus = uiState.activePairingStatus,
                                activePairingClaimedName = uiState.activePairingClaimedName,
                                lookedUpPairingCode = uiState.lookedUpPairingCode,
                                lookedUpControllerLabel = uiState.lookedUpControllerLabel,
                                remotePairingControllerLabel = uiState.remotePairingControllerLabel,
                                remotePairingCode = uiState.remotePairingCode,
                                remoteSharingConsentEnabled = uiState.remoteSharingConsentEnabled,
                                locationPermissionGranted = uiState.permissions.anyLocationGranted,
                                onGoogleSignIn = { onGoogleSignIn?.invoke {} },
                                onCreateCloudPairing = onCreateCloudPairing,
                                onCancelCloudPairing = onCancelCloudPairing,
                                onLookupPairingCode = onLookupPairingCode,
                                onClearLookedUpPairing = onClearLookedUpPairing,
                                onConnectThisPhoneWithConsent = { nickname, imei, consent ->
                                    onConnectThisPhoneWithConsent(nickname, imei, consent) {}
                                },
                                onSendManualUpdateToController = onSendManualUpdateToController,
                                onRevokeRemoteSharing = onRevokeRemoteSharing,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onShowMessage = onShowMessage,
                            )

                            Routes.LOCATE -> LocatePhoneScreen(
                                uiState = uiState,
                                onSelectDevice = onSelectDevice,
                                onRefreshLocation = onRefreshLocation,
                                onClearLocationError = onClearLocationError,
                                onToggleRing = onToggleRing,
                                onClearRingFeedback = onClearRingFeedback,
                                onOpenAlarmSettings = { pushRoute(Routes.ALARM_SOUND_SETTINGS) },
                                onToggleLockVerified = onToggleLockVerified,
                                onMarkRecoveredVerified = onMarkRecoveredVerified,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onShowMessage = onShowMessage,
                                onOpenLastKnown = { pushRoute(Routes.LAST_KNOWN) },
                                onOpenHistory = { navigateToTab(Routes.HISTORY) },
                                onOpenReportStolen = { pushRoute(Routes.REPORT_STOLEN) },
                            )

                            Routes.ALARM_SOUND_SETTINGS -> AlarmSoundSettingsScreen(
                                uiState = uiState,
                                onBack = popBack,
                                onSaveSelection = onSaveAlarmSound,
                                onStartFullAlarm = onStartSavedAlarm,
                                onStopAllAlarm = onStopAllAlarms,
                                onShowMessage = onShowMessage,
                            )

                            Routes.LAST_KNOWN -> LastKnownLocationScreen(
                                uiState = uiState,
                                onBack = popBack,
                                onShowMessage = onShowMessage,
                                onNavigateReportStolen = { pushRoute(Routes.REPORT_STOLEN) },
                                onNavigateHistory = { navigateToTab(Routes.HISTORY) },
                            )

                            Routes.REPORT_STOLEN -> ReportStolenScreen(
                                uiState = uiState,
                                onBack = popBack,
                                onShowMessage = onShowMessage,
                                onSubmitReportVerified = onSubmitStolenReportVerified,
                            )

                            Routes.HISTORY -> LocationHistoryScreen(
                                uiState = uiState,
                                onSelectDeviceFilter = onSetHistoryDeviceFilter,
                                onSelectPoint = onSelectHistoryPoint,
                                onClearHistoryVerified = onClearHistoryVerified,
                            )

                            Routes.ALERTS -> AlertsScreen(
                                uiState = uiState,
                                onSetFilter = onSetAlertFilter,
                                onMarkRead = onMarkAlertRead,
                                onMarkAllRead = onMarkAllAlertsRead,
                                onDeleteAlert = onDeleteAlert,
                                onOpenDeviceLocation = { deviceId ->
                                    onSelectDevice(deviceId)
                                    navigateToTab(Routes.LOCATE)
                                },
                                onRequestNotificationPermission = onRequestNotificationPermission,
                            )

                            Routes.PROFILE -> ProfileSettingsScreen(
                                uiState = uiState,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onRequestNotificationPermission = onRequestNotificationPermission,
                                onShowMessage = onShowMessage,
                                onUpdateProfile = onUpdateProfile,
                                onUpdatePin = onUpdatePin,
                                onToggleAlerts = onToggleAlerts,
                                onToggleHistoryRecording = onToggleHistoryRecording,
                                onToggleLowBatteryAlerts = onToggleLowBatteryAlerts,
                                onRemoveDeviceVerified = onRemoveDeviceVerified,
                                onClearHistoryVerified = onClearHistoryVerified,
                                onOpenAlarmSoundSettings = { pushRoute(Routes.ALARM_SOUND_SETTINGS) },
                                onSignOut = {
                                    onSignOut {
                                        navigateReplacingStack(Routes.AUTH)
                                    }
                                },
                                onDeleteAccount = {
                                    onDeleteAccount {
                                        navigateReplacingStack(Routes.WELCOME)
                                    }
                                },
                                onGoogleSignIn = onGoogleSignIn?.let { signIn -> { signIn {} } },
                                onClearCloudError = onClearCloudError,
                                onSetCloudSyncConsent = onSetCloudSyncConsent,
                                onSyncCloudNow = onSyncCloudNow,
                                onDisconnectGoogle = onDisconnectGoogle,
                                onRevokeRemoteSharing = onRevokeRemoteSharing,
                            )
                        }
                    }
                }
            }
        }

        // Global Device-Owner Verification PIN Modal
        val pendingAction = uiState.pendingOwnerAction
        if (pendingAction != null) {
            OwnerVerificationDialog(
                action = pendingAction,
                hasCustomPin = uiState.userProfile.hasCustomPin,
                errorMessage = uiState.ownerPinError,
                onDismiss = onDismissOwnerVerification,
                onSubmitPin = onSubmitOwnerPin,
                onCreatePin = onCreateOwnerPin,
            )
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: NavTab,
    selected: Boolean,
    unreadAlerts: Int,
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab.route == Routes.ALERTS && unreadAlerts > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = CoralAlert, contentColor = TextPrimary) {
                    Text(if (unreadAlerts > 9) "9+" else "$unreadAlerts")
                }
            }
        ) {
            Icon(icon, contentDescription = tab.label)
        }
    } else {
        Icon(icon, contentDescription = tab.label)
    }
}
