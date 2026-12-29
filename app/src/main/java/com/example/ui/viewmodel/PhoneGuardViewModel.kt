package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmPlaybackState
import com.example.alarm.AlarmPreviewPlayer
import com.example.alarm.AlarmSoundPreference
import com.example.alarm.FindPhoneAlarmService
import com.example.data.cloud.CloudAuthSnapshot
import com.example.data.cloud.CloudDevice
import com.example.data.cloud.CloudMultiDeviceRepository
import com.example.data.cloud.GoogleAuthHelper
import com.example.data.cloud.GoogleSignInResult
import com.example.data.cloud.PairingSessionDoc
import com.example.data.cloud.QrCodeHelper
import com.example.data.cloud.authSnapshotFlow
import com.example.data.cloud.unwrapFirestoreMessage
import com.example.data.local.PhoneGuardDatabase
import com.example.data.local.PreferencesManager
import com.example.data.local.RemotePairingLink
import com.example.data.location.LocationFetchResult
import com.example.data.location.LocationHelper
import com.example.data.model.AlertSeverity
import com.example.data.model.DeviceActionType
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.LocationPointEntity
import com.example.data.model.PendingOwnerAction
import com.example.data.model.PermissionStatus
import com.example.data.model.PhoneGuardUiState
import com.example.data.model.SecurityAlertEntity
import com.example.data.model.StolenReportEntity
import com.example.data.model.UserProfile
import com.example.data.repository.PhoneGuardRepository
import com.example.data.repository.PingLocationOutcome
import com.example.ui.util.Formatters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class PhoneGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val database = PhoneGuardDatabase.getInstance(application)
    private val prefs = PreferencesManager(application)
    private val locationHelper = LocationHelper(application)
    private val repository = PhoneGuardRepository(database.dao(), prefs, locationHelper)
    private val firebaseAuth: FirebaseAuth? get() = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    private var cachedGoogleAuthHelper: GoogleAuthHelper? = null
    private var cachedCloudRepo: CloudMultiDeviceRepository? = null

    private fun getGoogleAuthHelper(): GoogleAuthHelper? {
        cachedGoogleAuthHelper?.let { return it }
        val auth = firebaseAuth ?: return null
        return runCatching { GoogleAuthHelper(getApplication(), auth) }
            .onSuccess { cachedGoogleAuthHelper = it }
            .onFailure { e -> Log.e(TAG, "Unable to initialize GoogleAuthHelper", e) }
            .getOrNull()
    }

    private fun getCloudRepo(): CloudMultiDeviceRepository? {
        cachedCloudRepo?.let { return it }
        return runCatching { CloudMultiDeviceRepository(getApplication()) }
            .onSuccess { cachedCloudRepo = it }
            .onFailure { e -> Log.e(TAG, "Unable to initialize CloudMultiDeviceRepository", e) }
            .getOrNull()
    }

    private val _localState = MutableStateFlow(LocalTransientState())
    private var ownedDevicesJob: Job? = null
    private var userProfileJob: Job? = null
    private val cloudHistoryJobs = mutableMapOf<String, Job>()
    private val cloudHistoryByDevice = mutableMapOf<String, List<LocationPointEntity>>()
    private var pairingSessionJob: Job? = null
    private var remoteLinkObserverJob: Job? = null
    private var activePairingDoc: PairingSessionDoc? = null
    private var lastHandledPingNonce: String = ""
    private var lastHandledRingNonce: String = ""
    private var awaitingPingDeviceId: String? = null
    private var awaitingPingNonce: String? = null
    private var awaitingRingDeviceId: String? = null
    private var awaitingRingNonce: String? = null
    private var activeCloudUid: String? = null
    private var isApplyingCloudSettings: Boolean = false
    private var authObserverStarted: Boolean = false

    private data class LocalTransientState(
        val isRefreshingLocation: Boolean = false,
        val locationError: String? = null,
        val pendingPingDevice: DeviceEntity? = null,
        val lastStatusMessage: String? = null,
        val pendingOwnerAction: PendingOwnerAction? = null,
        val ownerPinError: String? = null,
        val alertFilter: AlertSeverity? = null,
        val historyDeviceFilterId: String? = null,
        val selectedHistoryPointId: Long? = null,
        val activeAuthError: String? = null,
        val lastGeneratedPairingCode: String? = null,
        val permissionsInitialized: Boolean = false,
        val fineGranted: Boolean = false,
        val coarseGranted: Boolean = false,
        val notificationsGranted: Boolean = false,
        val lastVerifiedActionCallback: (() -> Unit)? = null,
        val isSeeded: Boolean = false,
        val localDeviceId: String = "",
        val cloudAuth: CloudAuthSnapshot? = null,
        val cloudDevices: List<DeviceEntity> = emptyList(),
        val isCloudBusy: Boolean = false,
        val cloudError: String? = null,
        val activePairingCode: String? = null,
        val activePairingExpiresAtMillis: Long = 0L,
        val activePairingStatus: String = "",
        val activePairingClaimedName: String = "",
        val lookedUpPairingCode: String? = null,
        val lookedUpControllerLabel: String? = null,
        val remotePairingLink: RemotePairingLink? = null,
        val isAwaitingRemotePing: Boolean = false,
        val isRunningOnEmulator: Boolean = false,
        val isAlarmActuallyPlaying: Boolean = false,
        val isAlarmInPreviewMode: Boolean = false,
        val alarmStatusMessage: String? = null,
        val ringError: String? = null,
        val isAwaitingRemoteRing: Boolean = false,
        val alarmSound: AlarmSoundPreference = AlarmSoundPreference(),
        val cloudHistoryPoints: List<LocationPointEntity> = emptyList(),
        val lastCloudSyncMillis: Long = 0L,
    )

    val uiState: StateFlow<PhoneGuardUiState> = combine(
        repository.userProfile.catch { emit(UserProfile()) },
        repository.devices.catch { emit(emptyList()) },
        repository.locationHistory.catch { emit(emptyList()) },
        repository.alerts.catch { emit(emptyList()) },
        repository.stolenReports.catch { emit(emptyList()) },
        repository.selectedDeviceId.catch { emit("") },
        _localState,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profile = values[0] as UserProfile
        @Suppress("UNCHECKED_CAST")
        val localDevices = values[1] as List<DeviceEntity>
        @Suppress("UNCHECKED_CAST")
        val history = values[2] as List<LocationPointEntity>
        @Suppress("UNCHECKED_CAST")
        val alerts = values[3] as List<SecurityAlertEntity>
        @Suppress("UNCHECKED_CAST")
        val reports = values[4] as List<StolenReportEntity>
        val selectedId = values[5] as String
        val local = values[6] as LocalTransientState

        val effectiveDevices = if (local.cloudAuth?.isSignedIn == true && local.cloudDevices.isNotEmpty()) {
            // Live cloud mode: show real Firestore-registered devices (this phone + paired phones)
            local.cloudDevices.sortedWith(compareByDescending<DeviceEntity> { it.isCurrentDevice }.thenBy { it.name.lowercase() })
        } else {
            localDevices.map { device ->
                if (device.isCurrentDevice && local.localDeviceId.isNotBlank()) {
                    device.copy(id = local.localDeviceId)
                } else {
                    device
                }
            }
        }

        val localHistory = if (local.localDeviceId.isNotBlank()) {
            history.map { point ->
                if (point.deviceId == PhoneGuardRepository.CURRENT_DEVICE_ID) {
                    point.copy(deviceId = local.localDeviceId)
                } else {
                    point
                }
            }
        } else {
            history
        }

        val effectiveHistory = if (local.cloudAuth?.isSignedIn == true && local.cloudHistoryPoints.isNotEmpty()) {
            val seenKeys = mutableSetOf<String>()
            val merged = mutableListOf<LocationPointEntity>()
            for (pt in (localHistory + local.cloudHistoryPoints).sortedByDescending { it.timestampMillis }) {
                val dedupeKey = "${pt.deviceId}:${pt.timestampMillis / 1000L}"
                if (seenKeys.add(dedupeKey)) {
                    merged.add(pt)
                }
            }
            merged
        } else {
            localHistory
        }

        val effectiveAlerts = if (local.localDeviceId.isNotBlank()) {
            alerts.map { alert ->
                if (alert.deviceId == PhoneGuardRepository.CURRENT_DEVICE_ID) {
                    alert.copy(deviceId = local.localDeviceId)
                } else {
                    alert
                }
            }
        } else {
            alerts
        }

        val resolvedSelectedId = if (effectiveDevices.any { it.id == selectedId }) {
            selectedId
        } else {
            effectiveDevices.firstOrNull { it.isCurrentDevice }?.id ?: effectiveDevices.firstOrNull()?.id.orEmpty()
        }

        PhoneGuardUiState(
            isLoading = !local.isSeeded,
            userProfile = profile,
            devices = effectiveDevices,
            selectedDeviceId = resolvedSelectedId,
            locationHistory = effectiveHistory,
            alerts = effectiveAlerts,
            stolenReports = reports,
            permissions = PermissionStatus(
                fineLocationGranted = local.fineGranted,
                coarseLocationGranted = local.coarseGranted,
                notificationsGranted = local.notificationsGranted,
            ),
            isRefreshingLocation = local.isRefreshingLocation,
            locationError = local.locationError,
            lastStatusMessage = local.lastStatusMessage,
            pendingOwnerAction = local.pendingOwnerAction,
            ownerPinError = local.ownerPinError,
            alertFilter = local.alertFilter,
            historyDeviceFilterId = local.historyDeviceFilterId,
            selectedHistoryPointId = local.selectedHistoryPointId,
            activeAuthError = local.activeAuthError,
            lastGeneratedPairingCode = local.lastGeneratedPairingCode,
            localDeviceId = local.localDeviceId,
            isCloudSignedIn = local.cloudAuth?.isSignedIn == true,
            cloudUserEmail = local.cloudAuth?.email.orEmpty(),
            cloudUserName = local.cloudAuth?.displayName.orEmpty(),
            isCloudBusy = local.isCloudBusy,
            cloudError = local.cloudError,
            activePairingCode = local.activePairingCode,
            activePairingExpiresAtMillis = local.activePairingExpiresAtMillis,
            activePairingStatus = local.activePairingStatus,
            activePairingClaimedName = local.activePairingClaimedName,
            lookedUpPairingCode = local.lookedUpPairingCode,
            lookedUpControllerLabel = local.lookedUpControllerLabel,
            remotePairingControllerLabel = local.remotePairingLink?.controllerLabel,
            remotePairingCode = local.remotePairingLink?.pairingCode,
            remoteSharingConsentEnabled = local.remotePairingLink?.consentEnabled == true,
            isAwaitingRemotePing = local.isAwaitingRemotePing,
            isRunningOnEmulator = local.isRunningOnEmulator,
            isAlarmActuallyPlaying = local.isAlarmActuallyPlaying,
            isAlarmInPreviewMode = local.isAlarmInPreviewMode,
            alarmStatusMessage = local.alarmStatusMessage,
            ringError = local.ringError,
            isAwaitingRemoteRing = local.isAwaitingRemoteRing,
            alarmSound = local.alarmSound,
            lastCloudSyncMillis = local.lastCloudSyncMillis,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PhoneGuardUiState(isLoading = true),
    )

    init {
        refreshPermissions()
        val isEmulator = runCatching { locationHelper.readDeviceHardwareSnapshot().isEmulator }.getOrDefault(false)
        _localState.value = _localState.value.copy(isRunningOnEmulator = isEmulator)
        viewModelScope.launch {
            val deviceId = runCatching { prefs.getOrCreateLocalDeviceId() }.getOrDefault("")
            val savedLink = runCatching { prefs.remotePairingLinkFlow.first() }.getOrNull()
            _localState.value = _localState.value.copy(
                localDeviceId = deviceId,
                remotePairingLink = savedLink,
            )
            runCatching { repository.ensureSeeded() }
            _localState.value = _localState.value.copy(isSeeded = true)
            startCloudAuthObserver()
        }
        viewModelScope.launch {
            prefs.remotePairingLinkFlow.collect { link ->
                _localState.value = _localState.value.copy(remotePairingLink = link)
                val auth = _localState.value.cloudAuth
                if (auth != null && auth.isSignedIn) {
                    syncRemoteLinkListener(link)
                }
            }
        }
        viewModelScope.launch {
            observeAlarmServiceState()
        }
        viewModelScope.launch {
            repository.alarmSoundPreference
                .catch { emit(AlarmSoundPreference()) }
                .collect { pref ->
                    _localState.value = _localState.value.copy(alarmSound = pref)
                }
        }
        viewModelScope.launch {
            repository.lastCloudSyncMillis
                .catch { emit(0L) }
                .collect { millis ->
                    _localState.value = _localState.value.copy(lastCloudSyncMillis = millis)
                }
        }
    }

    private suspend fun observeAlarmServiceState() {
        FindPhoneAlarmService.state.collect { alarmState ->
            val remoteLink = _localState.value.remotePairingLink
            val uid = firebaseAuth?.currentUser?.uid
            when (alarmState) {
                AlarmPlaybackState.Idle -> Unit
                is AlarmPlaybackState.Starting -> {
                    _localState.value = _localState.value.copy(
                        ringError = null,
                        alarmStatusMessage = "Starting native Android alarm audio...",
                    )
                }
                is AlarmPlaybackState.Playing -> {
                    val previewOnly = alarmState.isEmulator
                    val message = if (previewOnly) {
                        "Preview mode only (${alarmState.toneSource}): Android emulator audio started, but no physical phone speaker is verified here. Install the APK on a real Android phone to confirm loud alarm playback."
                    } else {
                        "Alarm ringing on this Android phone (${alarmState.toneSource}). ${alarmState.volumeNote}"
                    }
                    _localState.value = _localState.value.copy(
                        isAlarmActuallyPlaying = true,
                        isAlarmInPreviewMode = previewOnly,
                        ringError = null,
                        alarmStatusMessage = message,
                        lastStatusMessage = if (previewOnly) {
                            "Emulator preview only — test on a real Android APK for physical sound."
                        } else {
                            "Alarm active on this device."
                        },
                    )
                    repository.updateDeviceRinging(PhoneGuardRepository.CURRENT_DEVICE_ID, true)
                    repository.recordAlarmEvent(
                        deviceId = PhoneGuardRepository.CURRENT_DEVICE_ID,
                        deviceName = if (previewOnly) "Emulator Preview" else "This Phone",
                        title = if (previewOnly) "Alarm Tested in Emulator Preview" else "Alarm Sound Active",
                        description = message,
                        severity = if (previewOnly) AlertSeverity.WARNING else AlertSeverity.INFO,
                    )
                    if (alarmState.isRemote && alarmState.commandNonce.isNotBlank() && uid != null && remoteLink != null) {
                        getCloudRepo()?.publishRingCommandResult(
                            ownerUid = remoteLink.ownerUid,
                            deviceId = remoteLink.deviceDocId,
                            respondedNonce = alarmState.commandNonce,
                            ringing = true,
                            status = if (previewOnly) "EMULATOR_PREVIEW" else "PLAYING",
                            message = message,
                        )
                    }
                }
                is AlarmPlaybackState.Stopped -> {
                    _localState.value = _localState.value.copy(
                        isAlarmActuallyPlaying = false,
                        isAlarmInPreviewMode = false,
                        alarmStatusMessage = alarmState.reason,
                    )
                    repository.updateDeviceRinging(PhoneGuardRepository.CURRENT_DEVICE_ID, false)
                    if (alarmState.isRemote && alarmState.commandNonce.isNotBlank() && uid != null && remoteLink != null) {
                        getCloudRepo()?.publishRingCommandResult(
                            ownerUid = remoteLink.ownerUid,
                            deviceId = remoteLink.deviceDocId,
                            respondedNonce = alarmState.commandNonce,
                            ringing = false,
                            status = "STOPPED",
                            message = alarmState.reason,
                        )
                    }
                }
                is AlarmPlaybackState.Failed -> {
                    _localState.value = _localState.value.copy(
                        isAlarmActuallyPlaying = false,
                        isAlarmInPreviewMode = false,
                        alarmStatusMessage = null,
                        ringError = alarmState.reason,
                        lastStatusMessage = "Alarm playback failed.",
                    )
                    repository.updateDeviceRinging(PhoneGuardRepository.CURRENT_DEVICE_ID, false)
                    repository.recordAlarmEvent(
                        deviceId = PhoneGuardRepository.CURRENT_DEVICE_ID,
                        deviceName = if (alarmState.isEmulator) "Emulator Preview" else "This Phone",
                        title = "Alarm Playback Failed",
                        description = alarmState.reason,
                        severity = AlertSeverity.WARNING,
                    )
                    if (alarmState.isRemote && alarmState.commandNonce.isNotBlank() && uid != null && remoteLink != null) {
                        getCloudRepo()?.publishRingCommandResult(
                            ownerUid = remoteLink.ownerUid,
                            deviceId = remoteLink.deviceDocId,
                            respondedNonce = alarmState.commandNonce,
                            ringing = false,
                            status = "FAILED",
                            message = alarmState.reason,
                        )
                    }
                }
            }
        }
    }

    private fun startCloudAuthObserver() {
        if (authObserverStarted) return
        val auth = firebaseAuth ?: run {
            Log.w(TAG, "FirebaseAuth unavailable during observer startup")
            return
        }
        authObserverStarted = true
        viewModelScope.launch {
            auth.authSnapshotFlow().collect { snapshot ->
                _localState.value = _localState.value.copy(cloudAuth = snapshot)
                if (snapshot != null && snapshot.isSignedIn) {
                    // Always keep DataStore session synced with live FirebaseAuth state
                    runCatching {
                        prefs.recordGoogleAccountSession(snapshot.displayName, snapshot.email)
                        repository.ensureLiveModeInitialized()
                    }
                    onCloudAuthenticated(snapshot)
                } else {
                    stopCloudListeners()
                }
            }
        }
    }

    private fun onCloudAuthenticated(snapshot: CloudAuthSnapshot) {
        if (activeCloudUid == snapshot.uid && ownedDevicesJob != null) return
        stopCloudListeners()
        activeCloudUid = snapshot.uid
        val repo = getCloudRepo() ?: run {
            activeCloudUid = null
            _localState.value = _localState.value.copy(
                cloudError = "Cloud Firestore sync could not be initialized. Check Firebase configuration."
            )
            return
        }

        // Bootstrap user profile & local device safely even if localDeviceId wasn't cached yet
        viewModelScope.launch {
            val localId = _localState.value.localDeviceId.ifBlank {
                runCatching { prefs.getOrCreateLocalDeviceId() }.getOrDefault("")
            }
            if (localId.isBlank()) {
                activeCloudUid = null
                _localState.value = _localState.value.copy(
                    cloudError = "Could not prepare a local device ID for cloud sync."
                )
                return@launch
            }
            if (_localState.value.localDeviceId != localId) {
                _localState.value = _localState.value.copy(localDeviceId = localId)
            }

            val profileResult = repo.upsertUserProfile(snapshot.displayName, snapshot.email)
            if (profileResult.isFailure) {
                val msg = profileResult.exceptionOrNull()
                    ?.unwrapFirestoreMessage("Could not sync your Google profile with Firebase.")
                _localState.value = _localState.value.copy(cloudError = msg)
            }

            val hw = locationHelper.readDeviceHardwareSnapshot()
            val savedFix = prefs.lastKnownRealLocationFlow.first()
            val localProfile = prefs.userProfileFlow.first()
            val consent = locationHelper.checkPermissions().anyLocationGranted &&
                localProfile.locationConsentAccepted
            val devResult = repo.registerOrRefreshLocalDevice(
                localDeviceId = localId,
                hw = hw,
                latestFix = savedFix,
                locationConsentGranted = consent,
            )
            if (devResult.isFailure) {
                val msg = devResult.exceptionOrNull()
                    ?.unwrapFirestoreMessage("Signed in, but registering this device in cloud sync failed.")
                _localState.value = _localState.value.copy(cloudError = msg)
            } else {
                val now = System.currentTimeMillis()
                repository.setLastCloudSyncMillis(now)
            }
        }

        userProfileJob = viewModelScope.launch {
            repo.observeUserProfile(snapshot.uid)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing cloud user profile", fsError ?: error)
                }
                .collect { cloudProfile ->
                    if (cloudProfile == null) return@collect
                    val shouldPullSettings = cloudProfile.cloudSyncConsentEnabled == true
                    if (shouldPullSettings) {
                        isApplyingCloudSettings = true
                        try {
                            prefs.applySyncedSettings(
                                displayName = cloudProfile.displayName,
                                phoneNumber = cloudProfile.phoneNumber,
                                emergencyContact = cloudProfile.emergencyContact,
                                alertsEnabled = cloudProfile.alertsEnabled,
                                historyRecordingEnabled = cloudProfile.historyRecordingEnabled,
                                lowBatteryAlertsEnabled = cloudProfile.lowBatteryAlertsEnabled,
                                locationConsentAccepted = cloudProfile.locationConsentAccepted,
                                alarmSoundId = cloudProfile.alarmSoundId,
                                cloudSyncConsentEnabled = cloudProfile.cloudSyncConsentEnabled,
                            )
                        } finally {
                            isApplyingCloudSettings = false
                        }
                    }
                }
        }

        ownedDevicesJob = viewModelScope.launch {
            repo.observeOwnedDevices(snapshot.uid)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val message = (fsError ?: error).unwrapFirestoreMessage("Failed to sync registered devices.")
                    Log.w(TAG, "Error observing owned devices", fsError ?: error)
                    _localState.value = _localState.value.copy(cloudError = message)
                }
                .collect { cloudList ->
                    val currentLocalId = _localState.value.localDeviceId
                    val entities = cloudList.map { it.toDeviceEntity(currentLocalId) }
                    syncCloudHistoryListeners(snapshot.uid, cloudList)
                    val pendingId = awaitingPingDeviceId
                    val pendingNonce = awaitingPingNonce
                    if (pendingId != null && pendingNonce != null) {
                        val match = cloudList.firstOrNull { (it.deviceId.ifBlank { it.id }) == pendingId }
                        if (match != null && match.lastRespondedNonce == pendingNonce) {
                            awaitingPingDeviceId = null
                            awaitingPingNonce = null
                            val feedback = if (match.hasRealGpsFix && match.lastLocationUpdatedAt != null) {
                                "Live GPS received from ${match.name} at ${Formatters.fullTimestampWithSeconds(match.lastLocationUpdatedAt.toDate().time)}."
                            } else {
                                "${match.name} responded: ${match.locationSourceLabel}"
                            }
                            _localState.value = _localState.value.copy(
                                cloudDevices = entities,
                                isAwaitingRemotePing = false,
                                lastStatusMessage = feedback,
                                locationError = if (match.hasRealGpsFix) null else match.locationSourceLabel,
                            )
                            return@collect
                        }
                    }
                    val pendingRingId = awaitingRingDeviceId
                    val pendingRingNonce = awaitingRingNonce
                    if (pendingRingId != null && pendingRingNonce != null) {
                        val ringMatch = cloudList.firstOrNull { (it.deviceId.ifBlank { it.id }) == pendingRingId }
                        if (ringMatch != null && ringMatch.lastRingRespondedNonce == pendingRingNonce) {
                            awaitingRingDeviceId = null
                            awaitingRingNonce = null
                            val status = ringMatch.ringCommandStatus
                            val detail = ringMatch.ringCommandMessage.ifBlank {
                                "Paired phone responded with status: $status"
                            }
                            when (status) {
                                "PLAYING" -> _localState.value = _localState.value.copy(
                                    cloudDevices = entities,
                                    isAwaitingRemoteRing = false,
                                    ringError = null,
                                    alarmStatusMessage = "${ringMatch.name} confirmed alarm audio is playing.",
                                    lastStatusMessage = "${ringMatch.name} is ringing.",
                                )
                                "EMULATOR_PREVIEW" -> _localState.value = _localState.value.copy(
                                    cloudDevices = entities,
                                    isAwaitingRemoteRing = false,
                                    ringError = null,
                                    isAlarmInPreviewMode = true,
                                    alarmStatusMessage = "${ringMatch.name} (emulator preview): $detail",
                                    lastStatusMessage = "Emulator preview only — not verified on physical speaker.",
                                )
                                "STOPPED" -> _localState.value = _localState.value.copy(
                                    cloudDevices = entities,
                                    isAwaitingRemoteRing = false,
                                    ringError = null,
                                    alarmStatusMessage = "${ringMatch.name} confirmed alarm stopped.",
                                    lastStatusMessage = "Alarm stopped on ${ringMatch.name}.",
                                )
                                else -> _localState.value = _localState.value.copy(
                                    cloudDevices = entities,
                                    isAwaitingRemoteRing = false,
                                    alarmStatusMessage = null,
                                    ringError = "${ringMatch.name} could not play alarm: $detail",
                                    lastStatusMessage = "Remote alarm failed on ${ringMatch.name}.",
                                )
                            }
                            return@collect
                        }
                    }
                    _localState.value = _localState.value.copy(
                        cloudDevices = entities,
                        cloudError = null,
                    )
                }
        }

        syncRemoteLinkListener(_localState.value.remotePairingLink)
    }

    private fun syncCloudHistoryListeners(ownerUid: String, devices: List<CloudDevice>) {
        val repo = getCloudRepo() ?: return
        val activeIds = devices.mapNotNull { dev -> (dev.deviceId.ifBlank { dev.id }).takeIf { it.isNotBlank() } }.toSet()
        val staleIds = cloudHistoryJobs.keys - activeIds
        for (staleId in staleIds) {
            cloudHistoryJobs.remove(staleId)?.cancel()
            cloudHistoryByDevice.remove(staleId)
        }
        for (deviceId in activeIds) {
            if (cloudHistoryJobs.containsKey(deviceId)) continue
            cloudHistoryJobs[deviceId] = viewModelScope.launch {
                repo.observeDeviceHistory(ownerUid, deviceId)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing cloud history for $deviceId", fsError ?: error)
                    }
                    .collect { cloudPoints ->
                        val mapped = cloudPoints
                            .filter { !(it.latitude == 0.0 && it.longitude == 0.0) && it.timestampMillis > 0L }
                            .map { pt ->
                                val stableNegativeId = -((deviceId + ":" + pt.timestampMillis).hashCode().toLong() and 0x7fffffffL) - 1L
                                LocationPointEntity(
                                    id = stableNegativeId,
                                    deviceId = deviceId,
                                    latitude = pt.latitude,
                                    longitude = pt.longitude,
                                    accuracyMeters = pt.accuracyMeters.toFloat(),
                                    batteryPercent = pt.batteryPercent.toInt().coerceIn(-1, 100),
                                    addressLabel = Formatters.coordinates(pt.latitude, pt.longitude),
                                    neighborhood = "Synced Cloud Check-In",
                                    source = pt.source.ifBlank { "Cloud Sync GPS" },
                                    timestampMillis = pt.timestampMillis,
                                )
                            }
                        cloudHistoryByDevice[deviceId] = mapped
                        _localState.value = _localState.value.copy(
                            cloudHistoryPoints = cloudHistoryByDevice.values.flatten().sortedByDescending { it.timestampMillis },
                        )
                    }
            }
        }
    }

    private fun syncRemoteLinkListener(link: RemotePairingLink?) {
        remoteLinkObserverJob?.cancel()
        remoteLinkObserverJob = null
        val repo = getCloudRepo() ?: return
        val uid = firebaseAuth?.currentUser?.uid ?: return
        if (link == null || !link.consentEnabled) return

        remoteLinkObserverJob = viewModelScope.launch {
            repo.observePairedDeviceDoc(link.ownerUid, link.deviceDocId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing paired remote device doc", fsError ?: error)
                }
                .collect { doc ->
                    if (doc == null) {
                        prefs.clearRemotePairingLink()
                        _localState.value = _localState.value.copy(
                            lastStatusMessage = "This device was disconnected by ${link.controllerLabel}."
                        )
                        return@collect
                    }
                    if (!doc.locationSharingConsent) {
                        prefs.setRemoteSharingConsent(false)
                        return@collect
                    }
                    val incomingNonce = doc.pingRequestNonce
                    if (incomingNonce.isNotBlank() &&
                        incomingNonce != doc.lastRespondedNonce &&
                        incomingNonce != lastHandledPingNonce &&
                        doc.pairedDeviceUid == uid
                    ) {
                        lastHandledPingNonce = incomingNonce
                        respondToRemotePingRequest(link, incomingNonce)
                    }
                    val incomingRingNonce = doc.ringCommandNonce
                    if (incomingRingNonce.isNotBlank() &&
                        incomingRingNonce != doc.lastRingRespondedNonce &&
                        incomingRingNonce != lastHandledRingNonce &&
                        doc.pairedDeviceUid == uid
                    ) {
                        lastHandledRingNonce = incomingRingNonce
                        handleRemoteRingCommand(link, incomingRingNonce, doc.ringCommandAction, doc.locationSharingConsent)
                    }
                }
        }
    }

    private fun handleRemoteRingCommand(
        link: RemotePairingLink,
        nonce: String,
        action: String,
        consentActive: Boolean,
    ) {
        val repo = getCloudRepo() ?: return
        if (!consentActive) {
            viewModelScope.launch {
                repo.publishRingCommandResult(
                    ownerUid = link.ownerUid,
                    deviceId = link.deviceDocId,
                    respondedNonce = nonce,
                    ringing = false,
                    status = "FAILED",
                    message = "Remote alarm blocked because device consent is disabled.",
                )
            }
            return
        }
        when (action) {
            "START" -> FindPhoneAlarmService.startAlarm(
                context = getApplication(),
                preference = _localState.value.alarmSound,
                isRemote = true,
                commandNonce = nonce,
            )
            "STOP" -> FindPhoneAlarmService.stopAlarm(
                context = getApplication(),
                isRemote = true,
                commandNonce = nonce,
            )
        }
    }

    private fun respondToRemotePingRequest(link: RemotePairingLink, nonce: String) {
        val repo = getCloudRepo() ?: return
        viewModelScope.launch {
            val hw = locationHelper.readDeviceHardwareSnapshot()
            val perms = locationHelper.checkPermissions()
            if (!perms.anyLocationGranted) {
                repo.publishLocationResponse(
                    ownerUid = link.ownerUid,
                    deviceId = link.deviceDocId,
                    hw = hw,
                    fix = null,
                    respondedNonce = nonce,
                    failureReason = "Location permission denied on paired phone",
                )
                return@launch
            }
            when (val result = locationHelper.fetchCurrentForegroundLocation()) {
                is LocationFetchResult.Success -> {
                    prefs.saveLastKnownRealLocation(result.fix)
                    repo.publishLocationResponse(
                        ownerUid = link.ownerUid,
                        deviceId = link.deviceDocId,
                        hw = hw,
                        fix = result.fix,
                        respondedNonce = nonce,
                    )
                    _localState.value = _localState.value.copy(
                        lastStatusMessage = "Shared live GPS fix with ${link.controllerLabel} (consented).",
                    )
                }
                LocationFetchResult.GpsDisabled -> repo.publishLocationResponse(
                    link.ownerUid, link.deviceDocId, hw, null, nonce,
                    failureReason = "GPS / Location Services turned off on paired phone",
                )
                LocationFetchResult.NoInternet -> repo.publishLocationResponse(
                    link.ownerUid, link.deviceDocId, hw, null, nonce,
                    failureReason = "Internet unavailable on paired phone",
                )
                LocationFetchResult.PermissionDenied -> repo.publishLocationResponse(
                    link.ownerUid, link.deviceDocId, hw, null, nonce,
                    failureReason = "Location permission not granted on paired phone",
                )
                else -> repo.publishLocationResponse(
                    link.ownerUid, link.deviceDocId, hw, null, nonce,
                    failureReason = "Unable to obtain GPS fix on paired phone right now",
                )
            }
        }
    }

    private fun stopCloudListeners() {
        ownedDevicesJob?.cancel()
        ownedDevicesJob = null
        userProfileJob?.cancel()
        userProfileJob = null
        cloudHistoryJobs.values.forEach { it.cancel() }
        cloudHistoryJobs.clear()
        cloudHistoryByDevice.clear()
        pairingSessionJob?.cancel()
        pairingSessionJob = null
        remoteLinkObserverJob?.cancel()
        remoteLinkObserverJob = null
        activeCloudUid = null
        awaitingPingDeviceId = null
        awaitingPingNonce = null
        awaitingRingDeviceId = null
        awaitingRingNonce = null
        _localState.value = _localState.value.copy(
            cloudDevices = emptyList(),
            cloudHistoryPoints = emptyList(),
            isAwaitingRemotePing = false,
            isAwaitingRemoteRing = false,
            cloudError = null,
        )
    }

    fun attemptAutoGoogleSignIn(activityContext: Context, onSignedIn: () -> Unit = {}) {
        val helper = getGoogleAuthHelper() ?: return
        val existingUser = firebaseAuth?.currentUser
        if (existingUser != null) {
            val snap = CloudAuthSnapshot(
                uid = existingUser.uid,
                displayName = existingUser.displayName.orEmpty(),
                email = existingUser.email.orEmpty(),
            )
            viewModelScope.launch {
                prefs.recordGoogleAccountSession(snap.displayName, snap.email)
                repository.ensureLiveModeInitialized()
                _localState.value = _localState.value.copy(cloudAuth = snap, activeAuthError = null)
                onCloudAuthenticated(snap)
                onSignedIn()
            }
            return
        }
        viewModelScope.launch {
            val autoAllowed = runCatching { prefs.isGoogleAutoSignInAllowedFlow.first() }.getOrDefault(false)
            if (!autoAllowed) return@launch
            when (val result = helper.attemptAutoSignIn(activityContext)) {
                is GoogleSignInResult.Success -> {
                    prefs.recordGoogleAccountSession(result.snapshot.displayName, result.snapshot.email)
                    repository.ensureLiveModeInitialized()
                    _localState.value = _localState.value.copy(
                        cloudAuth = result.snapshot,
                        activeAuthError = null,
                        cloudError = null,
                        lastStatusMessage = "Signed in with Google (${result.snapshot.email}).",
                    )
                    onCloudAuthenticated(result.snapshot)
                    onSignedIn()
                }
                else -> Unit
            }
        }
    }

    fun signInWithGoogle(activityContext: Context, onSuccess: () -> Unit = {}) {
        if (_localState.value.isCloudBusy) return
        val helper = getGoogleAuthHelper()
        if (helper == null) {
            val msg = "Google Sign-In is unavailable on this build. Check Firebase initialization and google-services.json."
            _localState.value = _localState.value.copy(
                activeAuthError = msg,
                cloudError = msg,
            )
            return
        }
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true, activeAuthError = null, cloudError = null)
            when (val result = helper.signInWithGoogle(activityContext)) {
                is GoogleSignInResult.Success -> {
                    prefs.recordGoogleAccountSession(result.snapshot.displayName, result.snapshot.email)
                    repository.ensureLiveModeInitialized()
                    _localState.value = _localState.value.copy(
                        isCloudBusy = false,
                        cloudAuth = result.snapshot,
                        activeAuthError = null,
                        cloudError = null,
                        lastStatusMessage = "Google Sign-In connected (${result.snapshot.email.ifBlank { "Account linked" }}).",
                    )
                    onCloudAuthenticated(result.snapshot)
                    onSuccess()
                }
                is GoogleSignInResult.Cancelled -> {
                    _localState.value = _localState.value.copy(
                        isCloudBusy = false,
                        activeAuthError = result.diagnosticMessage,
                        cloudError = result.diagnosticMessage,
                    )
                }
                is GoogleSignInResult.Error -> {
                    _localState.value = _localState.value.copy(
                        isCloudBusy = false,
                        activeAuthError = result.message,
                        cloudError = result.message,
                    )
                }
            }
        }
    }

    fun setCloudSyncConsent(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCloudSyncConsent(enabled)
            val uid = firebaseAuth?.currentUser?.uid
            val repo = getCloudRepo()
            if (uid != null && repo != null) {
                val profile = prefs.userProfileFlow.first()
                val sound = prefs.alarmSoundPreferenceFlow.first()
                val res = repo.updateUserSettings(
                    ownerUid = uid,
                    displayName = profile.fullName.ifBlank { firebaseAuth?.currentUser?.displayName.orEmpty() },
                    email = profile.email.ifBlank { firebaseAuth?.currentUser?.email.orEmpty() },
                    phoneNumber = profile.phoneNumber,
                    emergencyContact = profile.emergencyContact,
                    alertsEnabled = profile.alertsEnabled,
                    historyRecordingEnabled = profile.historyRecordingEnabled,
                    lowBatteryAlertsEnabled = profile.lowBatteryAlertsEnabled,
                    locationConsentAccepted = profile.locationConsentAccepted,
                    alarmSoundId = sound.soundId,
                    cloudSyncConsentEnabled = enabled,
                )
                if (res.isFailure) {
                    _localState.value = _localState.value.copy(
                        cloudError = res.exceptionOrNull()?.unwrapFirestoreMessage("Failed to update cloud sync preference.")
                    )
                    return@launch
                }
                if (enabled) {
                    syncCloudNow()
                } else {
                    showStatusMessage("Cloud settings & history sync paused. Devices remain connected locally.")
                }
            } else if (enabled) {
                showStatusMessage("Sign in with Google to activate encrypted cloud sync.")
            } else {
                showStatusMessage("Cloud sync consent disabled.")
            }
        }
    }

    fun syncCloudNow() {
        val uid = firebaseAuth?.currentUser?.uid
        val repo = getCloudRepo()
        if (uid == null || repo == null) {
            _localState.value = _localState.value.copy(
                cloudError = "Sign in with Google first to sync devices, settings, and location history."
            )
            return
        }
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true, cloudError = null)
            val profile = prefs.userProfileFlow.first()
            if (!profile.cloudSyncConsentEnabled) {
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    cloudError = "Enable Cloud Sync Consent before uploading your settings and location history.",
                )
                return@launch
            }

            val localId = _localState.value.localDeviceId.ifBlank { prefs.getOrCreateLocalDeviceId() }
            val sound = prefs.alarmSoundPreferenceFlow.first()
            val hw = locationHelper.readDeviceHardwareSnapshot()
            val savedFix = prefs.lastKnownRealLocationFlow.first()
            val locationConsent = locationHelper.checkPermissions().anyLocationGranted &&
                profile.locationConsentAccepted

            val settingsRes = repo.updateUserSettings(
                ownerUid = uid,
                displayName = profile.fullName.ifBlank { firebaseAuth?.currentUser?.displayName.orEmpty() },
                email = profile.email.ifBlank { firebaseAuth?.currentUser?.email.orEmpty() },
                phoneNumber = profile.phoneNumber,
                emergencyContact = profile.emergencyContact,
                alertsEnabled = profile.alertsEnabled,
                historyRecordingEnabled = profile.historyRecordingEnabled,
                lowBatteryAlertsEnabled = profile.lowBatteryAlertsEnabled,
                locationConsentAccepted = profile.locationConsentAccepted,
                alarmSoundId = sound.soundId,
                cloudSyncConsentEnabled = true,
            )
            if (settingsRes.isFailure) {
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    cloudError = settingsRes.exceptionOrNull()?.unwrapFirestoreMessage("Failed syncing profile & settings."),
                )
                return@launch
            }

            val deviceRes = repo.registerOrRefreshLocalDevice(
                localDeviceId = localId,
                hw = hw,
                latestFix = if (locationConsent) savedFix else null,
                locationConsentGranted = locationConsent,
            )
            if (deviceRes.isFailure) {
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    cloudError = deviceRes.exceptionOrNull()?.unwrapFirestoreMessage("Failed syncing this device."),
                )
                return@launch
            }

            var syncedPoints = 0
            if (locationConsent && profile.historyRecordingEnabled) {
                val localPoints = repository.locationHistory.first()
                    .filter { !(it.latitude == 0.0 && it.longitude == 0.0) && it.timestampMillis > 0L }
                    .take(25)
                for (pt in localPoints) {
                    val uploadRes = repo.uploadLocalHistoryPoint(
                        ownerUid = uid,
                        deviceId = localId,
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        accuracyMeters = pt.accuracyMeters,
                        batteryPercent = pt.batteryPercent,
                        source = pt.source,
                        timestampMillis = pt.timestampMillis,
                    )
                    if (uploadRes.isSuccess) syncedPoints++
                }
            }

            val now = System.currentTimeMillis()
            repository.setLastCloudSyncMillis(now)
            _localState.value = _localState.value.copy(
                isCloudBusy = false,
                cloudError = null,
                lastStatusMessage = if (syncedPoints > 0) {
                    "Cloud sync complete: settings, device, and $syncedPoints location check-ins synced."
                } else {
                    "Cloud sync complete: settings and device status synced."
                },
            )
        }
    }

    private fun pushSettingsIfConsented() {
        if (isApplyingCloudSettings) return
        val uid = firebaseAuth?.currentUser?.uid ?: return
        val repo = getCloudRepo() ?: return
        viewModelScope.launch {
            val profile = prefs.userProfileFlow.first()
            if (!profile.cloudSyncConsentEnabled) return@launch
            val sound = prefs.alarmSoundPreferenceFlow.first()
            val res = repo.updateUserSettings(
                ownerUid = uid,
                displayName = profile.fullName.ifBlank { firebaseAuth?.currentUser?.displayName.orEmpty() },
                email = profile.email.ifBlank { firebaseAuth?.currentUser?.email.orEmpty() },
                phoneNumber = profile.phoneNumber,
                emergencyContact = profile.emergencyContact,
                alertsEnabled = profile.alertsEnabled,
                historyRecordingEnabled = profile.historyRecordingEnabled,
                lowBatteryAlertsEnabled = profile.lowBatteryAlertsEnabled,
                locationConsentAccepted = profile.locationConsentAccepted,
                alarmSoundId = sound.soundId,
                cloudSyncConsentEnabled = true,
            )
            if (res.isSuccess) {
                repository.setLastCloudSyncMillis(System.currentTimeMillis())
            } else {
                Log.w(TAG, "Consented settings push failed", res.exceptionOrNull())
            }
        }
    }

    fun refreshPermissions(): PermissionStatus {
        val status = repository.checkPermissions()
        _localState.value = _localState.value.copy(
            permissionsInitialized = true,
            fineGranted = status.fineLocationGranted,
            coarseGranted = status.coarseLocationGranted,
            notificationsGranted = status.notificationsGranted,
        )
        return status
    }

    fun clearStatusMessage() {
        _localState.value = _localState.value.copy(lastStatusMessage = null)
    }

    fun showStatusMessage(message: String) {
        _localState.value = _localState.value.copy(lastStatusMessage = message)
    }

    fun clearCloudError() {
        _localState.value = _localState.value.copy(cloudError = null)
    }

    fun completeOnboarding() {
        viewModelScope.launch { repository.setOnboardingComplete(true) }
    }

    fun clearAuthError() {
        _localState.value = _localState.value.copy(activeAuthError = null)
    }

    fun registerAccount(
        fullName: String,
        email: String,
        phoneNumber: String,
        password: String,
        pin: String,
        onSuccess: () -> Unit,
    ) {
        when {
            fullName.trim().length < 2 -> {
                _localState.value = _localState.value.copy(activeAuthError = "Enter your full name.")
                return
            }
            !email.contains("@") || !email.contains(".") -> {
                _localState.value = _localState.value.copy(activeAuthError = "Enter a valid email address.")
                return
            }
            password.length < 6 -> {
                _localState.value = _localState.value.copy(activeAuthError = "Password must be at least 6 characters.")
                return
            }
            pin.length != 4 || pin.any { !it.isDigit() } -> {
                _localState.value = _localState.value.copy(activeAuthError = "Owner verification PIN must be 4 digits.")
                return
            }
        }
        viewModelScope.launch {
            repository.registerAccount(fullName, email, phoneNumber, password, pin)
            _localState.value = _localState.value.copy(
                activeAuthError = null,
                lastStatusMessage = "Local account created. Sign in with Google to sync multiple phones.",
            )
            onSuccess()
        }
    }

    fun login(email: String, password: String, onSuccess: () -> Unit) {
        if (!email.contains("@") || password.length < 6) {
            _localState.value = _localState.value.copy(
                activeAuthError = "Enter a valid email and password (6+ characters)."
            )
            return
        }
        viewModelScope.launch {
            if (!repository.hasRegisteredLocalAccount()) {
                _localState.value = _localState.value.copy(
                    activeAuthError = "No local account registered on this device. Create an account or sign in with Google."
                )
                return@launch
            }
            val ok = repository.login(email, password)
            if (ok) {
                _localState.value = _localState.value.copy(
                    activeAuthError = null,
                    lastStatusMessage = "Signed in to SAMFUND PHONE GUARD.",
                )
                onSuccess()
            } else {
                _localState.value = _localState.value.copy(
                    activeAuthError = "Incorrect email or password."
                )
            }
        }
    }

    fun signOut(onSignedOut: () -> Unit) {
        stopCloudListeners()
        onSignedOut()
        viewModelScope.launch {
            runCatching { repository.signOut() }
            runCatching { getGoogleAuthHelper()?.signOut() }
        }
    }

    fun disconnectGoogleAccount() {
        stopCloudListeners()
        viewModelScope.launch {
            runCatching { repository.setGoogleAutoSignInAllowed(false) }
            runCatching { getGoogleAuthHelper()?.signOut() }
            _localState.value = _localState.value.copy(
                cloudAuth = null,
                cloudError = null,
                lastStatusMessage = "Disconnected from Google Cloud Sync. Your local account remains on this device.",
            )
        }
    }

    fun deleteAccountVerified(onDeleted: () -> Unit) {
        requestOwnerVerification(
            actionType = DeviceActionType.DELETE_ACCOUNT,
            title = "Delete Account & Data",
            subtitle = "Enter your 4-digit security PIN to permanently erase your SAMFUND PHONE GUARD account, devices, alerts, and location history.",
        ) {
            viewModelScope.launch {
                val remoteLink = _localState.value.remotePairingLink
                val currentUser = firebaseAuth?.currentUser
                val repo = getCloudRepo()
                stopCloudListeners()

                var needsRecentLoginNotice = false
                if (currentUser != null && repo != null) {
                    if (remoteLink != null) {
                        runCatching { repo.revokeConsentOnCloud(remoteLink.ownerUid, remoteLink.deviceDocId) }
                    }
                    runCatching { repo.deleteAccountCloudData(currentUser.uid) }
                    try {
                        currentUser.delete().await()
                    } catch (_: FirebaseAuthRecentLoginRequiredException) {
                        needsRecentLoginNotice = true
                        runCatching { getGoogleAuthHelper()?.signOut() }
                    } catch (_: Exception) {
                        runCatching { getGoogleAuthHelper()?.signOut() }
                    }
                } else {
                    runCatching { getGoogleAuthHelper()?.signOut() }
                }

                runCatching { repository.deleteAllAccountData() }
                val newLocalDeviceId = runCatching { prefs.getOrCreateLocalDeviceId() }.getOrDefault("")
                _localState.value = _localState.value.copy(
                    localDeviceId = newLocalDeviceId,
                    cloudAuth = null,
                    cloudDevices = emptyList(),
                    activePairingCode = null,
                    activePairingExpiresAtMillis = 0L,
                    activePairingStatus = "",
                    activePairingClaimedName = "",
                    lookedUpPairingCode = null,
                    lookedUpControllerLabel = null,
                    remotePairingLink = null,
                    lastGeneratedPairingCode = null,
                    lastStatusMessage = if (needsRecentLoginNotice) {
                        "Local and cloud app data deleted. Sign in again with Google to complete authentication account removal."
                    } else {
                        "Your account and all saved data have been permanently deleted."
                    },
                )
                onDeleted()
            }
        }
    }

    fun selectDevice(deviceId: String) {
        _localState.value = _localState.value.copy(locationError = null)
        viewModelScope.launch { repository.setSelectedDeviceId(deviceId) }
    }

    fun clearLocationError() {
        _localState.value = _localState.value.copy(locationError = null)
    }

    fun clearRingFeedback() {
        _localState.value = _localState.value.copy(
            ringError = null,
            alarmStatusMessage = null,
        )
    }

    fun queuePingAfterPermission(device: DeviceEntity) {
        _localState.value = _localState.value.copy(
            pendingPingDevice = device,
            locationError = null,
        )
    }

    fun onLocationPermissionResult(fineGranted: Boolean, coarseGranted: Boolean) {
        refreshPermissions()
        val pending = _localState.value.pendingPingDevice
        _localState.value = _localState.value.copy(pendingPingDevice = null)
        if (fineGranted || coarseGranted) {
            setLocationConsent(true)
            if (pending != null) {
                refreshSelectedDeviceLocation(pending)
            } else {
                showStatusMessage(
                    if (fineGranted) "Precise foreground location enabled." else "Approximate foreground location enabled."
                )
            }
        } else {
            val denialMessage = "Location permission denied. Live GPS cannot be read without foreground location permission. Open App Settings to allow Location access if you denied it permanently."
            _localState.value = _localState.value.copy(
                locationError = denialMessage,
                lastStatusMessage = "Location permission denied.",
            )
        }
    }

    fun refreshSelectedDeviceLocation(device: DeviceEntity) {
        if (_localState.value.isRefreshingLocation) return

        // Paired remote phone in live cloud mode -> send encrypted Firestore GPS request!
        if (!device.isCurrentDevice && uiState.value.isCloudSignedIn) {
            val repo = getCloudRepo() ?: return
            val ownerUid = firebaseAuth?.currentUser?.uid ?: return
            if (!device.consentVerified) {
                _localState.value = _localState.value.copy(
                    locationError = "${device.name} has not granted location sharing consent. Consent must be enabled on that phone first.",
                    lastStatusMessage = "Waiting for consent on ${device.name}.",
                )
                return
            }
            viewModelScope.launch {
                _localState.value = _localState.value.copy(
                    isRefreshingLocation = true,
                    isAwaitingRemotePing = true,
                    locationError = null,
                )
                val result = repo.requestRemoteDeviceLocation(ownerUid, device.id)
                result.onSuccess { nonce ->
                    awaitingPingDeviceId = device.id
                    awaitingPingNonce = nonce
                    _localState.value = _localState.value.copy(
                        isRefreshingLocation = false,
                        isAwaitingRemotePing = true,
                        lastStatusMessage = "GPS request sent to ${device.name}. It must be powered on, online, with SAMFUND PHONE GUARD open.",
                    )
                }.onFailure { err ->
                    _localState.value = _localState.value.copy(
                        isRefreshingLocation = false,
                        isAwaitingRemotePing = false,
                        locationError = err.unwrapFirestoreMessage("Unable to send GPS request to ${device.name}."),
                    )
                }
            }
            return
        }

        // Local device ping via Android Fused Location Provider
        val localTarget = if (device.isCurrentDevice) {
            device.copy(id = PhoneGuardRepository.CURRENT_DEVICE_ID)
        } else {
            device
        }

        viewModelScope.launch {
            _localState.value = _localState.value.copy(
                isRefreshingLocation = true,
                locationError = null,
            )
            val recordHistory = uiState.value.userProfile.historyRecordingEnabled
            when (val outcome = repository.refreshDeviceLocation(localTarget, recordHistory)) {
                is PingLocationOutcome.Success -> {
                    val savedFix = prefs.lastKnownRealLocationFlow.first()
                    val uid = firebaseAuth?.currentUser?.uid
                    val localId = _localState.value.localDeviceId
                    val hw = locationHelper.readDeviceHardwareSnapshot()
                    val syncConsent = uiState.value.userProfile.cloudSyncConsentEnabled
                    val activeCloud = getCloudRepo()
                    if (uid != null && localId.isNotBlank() && savedFix != null && activeCloud != null) {
                        activeCloud.registerOrRefreshLocalDevice(
                            localDeviceId = localId,
                            hw = hw,
                            latestFix = savedFix,
                            locationConsentGranted = true,
                        )
                        if (recordHistory && syncConsent) {
                            val uploadRes = activeCloud.uploadLocalHistoryPoint(
                                ownerUid = uid,
                                deviceId = localId,
                                latitude = savedFix.latitude,
                                longitude = savedFix.longitude,
                                accuracyMeters = savedFix.accuracyMeters,
                                batteryPercent = hw.batteryPercent,
                                source = if (savedFix.isLastKnownFallback) "Last Known GPS (${savedFix.provider})" else "Live GPS (${savedFix.provider})",
                                timestampMillis = savedFix.timestampMillis,
                            )
                            if (uploadRes.isSuccess) {
                                repository.setLastCloudSyncMillis(System.currentTimeMillis())
                            }
                        }
                    }
                    // Also push to paired controller if this phone is actively linked as a second phone
                    val remoteLink = _localState.value.remotePairingLink
                    if (uid != null && remoteLink != null && remoteLink.consentEnabled && savedFix != null) {
                        activeCloud?.publishLocationResponse(
                            ownerUid = remoteLink.ownerUid,
                            deviceId = remoteLink.deviceDocId,
                            hw = hw,
                            fix = savedFix,
                            respondedNonce = lastHandledPingNonce,
                        )
                    }
                    _localState.value = _localState.value.copy(
                        isRefreshingLocation = false,
                        locationError = null,
                        lastStatusMessage = outcome.message,
                    )
                }
                is PingLocationOutcome.PermissionRequired -> _localState.value = _localState.value.copy(
                    isRefreshingLocation = false,
                    locationError = outcome.message,
                    lastStatusMessage = outcome.message,
                )
                is PingLocationOutcome.GpsDisabled -> _localState.value = _localState.value.copy(
                    isRefreshingLocation = false,
                    locationError = outcome.message,
                    lastStatusMessage = outcome.message,
                )
                is PingLocationOutcome.NoInternet -> _localState.value = _localState.value.copy(
                    isRefreshingLocation = false,
                    locationError = outcome.message,
                    lastStatusMessage = outcome.message,
                )
                is PingLocationOutcome.Unavailable -> _localState.value = _localState.value.copy(
                    isRefreshingLocation = false,
                    locationError = outcome.message,
                    lastStatusMessage = outcome.message,
                )
                is PingLocationOutcome.RemoteDevicePending -> _localState.value = _localState.value.copy(
                    isRefreshingLocation = false,
                    locationError = outcome.message,
                    lastStatusMessage = outcome.message,
                )
            }
        }
    }

    // ---- Cloud Multi-Device Pairing (Controller creates QR / pairing code) ----
    fun createCloudPairingSession(controllerLabel: String) {
        val repo = getCloudRepo() ?: return
        val localId = _localState.value.localDeviceId
        if (localId.isBlank()) return
        if (!uiState.value.isCloudSignedIn) {
            _localState.value = _localState.value.copy(
                cloudError = "Sign in with Google first to create an encrypted multi-device pairing code."
            )
            return
        }
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true, cloudError = null)
            val hw = locationHelper.readDeviceHardwareSnapshot()
            val label = controllerLabel.trim().ifBlank { hw.name }
            val result = repo.createPairingSession(localId, label)
            result.onSuccess { session ->
                activePairingDoc = session
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    activePairingCode = session.code,
                    activePairingExpiresAtMillis = session.expiresAt?.toDate()?.time
                        ?: (System.currentTimeMillis() + CloudMultiDeviceRepository.PAIRING_TTL_MILLIS),
                    activePairingStatus = session.status,
                    activePairingClaimedName = "",
                    lastStatusMessage = "Pairing QR ready. Scan it on your second Android phone.",
                )
                observeActivePairingSession(session.code)
            }.onFailure { err ->
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    cloudError = err.unwrapFirestoreMessage("Could not create pairing session."),
                )
            }
        }
    }

    private fun observeActivePairingSession(code: String) {
        val repo = getCloudRepo() ?: return
        pairingSessionJob?.cancel()
        pairingSessionJob = viewModelScope.launch {
            repo.observePairingSession(code)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Pairing session listener error", fsError ?: error)
                }
                .collect { doc ->
                    if (doc == null) return@collect
                    _localState.value = _localState.value.copy(
                        activePairingStatus = doc.status,
                        activePairingClaimedName = doc.pairedDeviceName,
                    )
                    if (doc.status == "CLAIMED" && doc.pairedDeviceId.isNotBlank()) {
                        repository.setSelectedDeviceId(doc.pairedDeviceId)
                        _localState.value = _localState.value.copy(
                            lastStatusMessage = "${doc.pairedDeviceName.ifBlank { "Second phone" }} connected with consent!",
                        )
                    }
                }
        }
    }

    fun cancelActivePairingSession() {
        val code = _localState.value.activePairingCode
        pairingSessionJob?.cancel()
        pairingSessionJob = null
        activePairingDoc = null
        _localState.value = _localState.value.copy(
            activePairingCode = null,
            activePairingExpiresAtMillis = 0L,
            activePairingStatus = "",
            activePairingClaimedName = "",
            lookedUpPairingCode = null,
            lookedUpControllerLabel = null,
            cloudError = null,
        )
        if (!code.isNullOrBlank()) {
            viewModelScope.launch { getCloudRepo()?.cancelPairingSession(code) }
        }
    }

    // ---- Cloud Multi-Device Pairing (Second phone looks up & claims with explicit consent) ----
    fun lookupPairingCode(rawInput: String) {
        val repo = getCloudRepo() ?: return
        if (!uiState.value.isCloudSignedIn) {
            _localState.value = _localState.value.copy(
                cloudError = "Sign in with Google before connecting this phone to a controller."
            )
            return
        }
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true, cloudError = null)
            val result = repo.lookupPairingSession(rawInput)
            result.onSuccess { session ->
                activePairingDoc = session
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    lookedUpPairingCode = session.code,
                    lookedUpControllerLabel = session.controllerLabel,
                    cloudError = null,
                )
            }.onFailure { err ->
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    lookedUpPairingCode = null,
                    lookedUpControllerLabel = null,
                    cloudError = err.unwrapFirestoreMessage("Invalid or expired pairing code."),
                )
            }
        }
    }

    fun clearLookedUpPairing() {
        activePairingDoc = null
        _localState.value = _localState.value.copy(
            lookedUpPairingCode = null,
            lookedUpControllerLabel = null,
            cloudError = null,
        )
    }

    fun confirmConnectThisPhoneWithConsent(
        nickname: String,
        imeiLastFour: String,
        explicitConsentGranted: Boolean,
        onConnected: () -> Unit,
    ) {
        val repo = getCloudRepo() ?: return
        val session = activePairingDoc
        if (session == null) {
            _localState.value = _localState.value.copy(cloudError = "Scan a QR code or verify a pairing code first.")
            return
        }
        if (!explicitConsentGranted) {
            _localState.value = _localState.value.copy(cloudError = "You must confirm explicit location sharing consent.")
            return
        }
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true, cloudError = null)
            val localId = _localState.value.localDeviceId.ifBlank { prefs.getOrCreateLocalDeviceId() }
            val hw = locationHelper.readDeviceHardwareSnapshot()
            val perms = locationHelper.checkPermissions()
            val initialFix = if (perms.anyLocationGranted) {
                (locationHelper.fetchCurrentForegroundLocation() as? LocationFetchResult.Success)?.fix
            } else {
                null
            }
            if (initialFix != null) {
                prefs.saveLastKnownRealLocation(initialFix)
            }
            val result = repo.claimPairingSessionWithConsent(
                session = session,
                localDeviceId = localId,
                deviceNickname = nickname,
                imeiLastFour = imeiLastFour,
                hw = hw,
                initialFix = initialFix,
                explicitConsentGranted = true,
            )
            result.onSuccess {
                val link = RemotePairingLink(
                    ownerUid = session.ownerUid,
                    deviceDocId = localId,
                    controllerLabel = session.controllerLabel,
                    pairingCode = QrCodeHelper.normalizeCode(session.code),
                    consentEnabled = true,
                )
                prefs.saveRemotePairingLink(link)
                syncRemoteLinkListener(link)
                activePairingDoc = null
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    lookedUpPairingCode = null,
                    lookedUpControllerLabel = null,
                    lastStatusMessage = "Connected to ${session.controllerLabel} with explicit consent.",
                )
                onConnected()
            }.onFailure { err ->
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    cloudError = err.unwrapFirestoreMessage("Unable to pair this device."),
                )
            }
        }
    }

    fun sendManualHeartbeatAndLocationToController() {
        val link = _localState.value.remotePairingLink ?: return
        val repo = getCloudRepo() ?: return
        if (!link.consentEnabled) {
            showStatusMessage("Location sharing consent is disabled.")
            return
        }
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true, cloudError = null)
            val hw = locationHelper.readDeviceHardwareSnapshot()
            val fix = if (locationHelper.checkPermissions().anyLocationGranted) {
                (locationHelper.fetchCurrentForegroundLocation() as? LocationFetchResult.Success)?.fix
            } else {
                null
            }
            if (fix != null) prefs.saveLastKnownRealLocation(fix)
            val result = repo.publishLocationResponse(
                ownerUid = link.ownerUid,
                deviceId = link.deviceDocId,
                hw = hw,
                fix = fix,
                respondedNonce = lastHandledPingNonce,
                failureReason = if (fix == null) "GPS fix unavailable; hardware status updated" else null,
            )
            result.onSuccess {
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    lastStatusMessage = if (fix != null) {
                        "Sent live GPS and battery status to ${link.controllerLabel}."
                    } else {
                        "Sent battery/network status to ${link.controllerLabel} (no GPS fix available yet)."
                    },
                )
            }.onFailure { err ->
                _localState.value = _localState.value.copy(
                    isCloudBusy = false,
                    cloudError = err.unwrapFirestoreMessage("Failed to share update with controller."),
                )
            }
        }
    }

    fun revokeRemoteSharingConsent() {
        val link = _localState.value.remotePairingLink ?: return
        val repo = getCloudRepo() ?: return
        viewModelScope.launch {
            _localState.value = _localState.value.copy(isCloudBusy = true)
            repo.revokeConsentOnCloud(link.ownerUid, link.deviceDocId)
            prefs.clearRemotePairingLink()
            remoteLinkObserverJob?.cancel()
            remoteLinkObserverJob = null
            _localState.value = _localState.value.copy(
                isCloudBusy = false,
                lastStatusMessage = "Location sharing consent revoked and disconnected.",
            )
        }
    }

    // ---- Existing Local / Demo Registration (preserved for Demo Mode) ----
    fun registerDevice(
        name: String,
        model: String,
        manufacturer: String,
        androidVersion: String,
        imeiLastFour: String,
        consentConfirmed: Boolean,
        onRegistered: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val device = repository.registerDevice(
                name = name,
                model = model,
                manufacturer = manufacturer,
                androidVersion = androidVersion,
                imeiLastFour = imeiLastFour,
                consentConfirmed = consentConfirmed,
            )
            _localState.value = _localState.value.copy(
                lastGeneratedPairingCode = device.pairingCode,
                lastStatusMessage = "${device.name} connected (Code ${device.pairingCode}).",
            )
            onRegistered(device.pairingCode)
        }
    }

    fun clearPairingCodeBanner() {
        _localState.value = _localState.value.copy(lastGeneratedPairingCode = null)
        cancelActivePairingSession()
    }

    // ---- Owner PIN Verification Gate ----
    fun requestOwnerVerification(
        actionType: DeviceActionType,
        deviceId: String? = null,
        title: String,
        subtitle: String,
        onAuthorized: () -> Unit,
    ) {
        _localState.value = _localState.value.copy(
            pendingOwnerAction = PendingOwnerAction(
                actionType = actionType,
                deviceId = deviceId,
                title = title,
                subtitle = subtitle,
            ),
            ownerPinError = null,
            lastVerifiedActionCallback = onAuthorized,
        )
    }

    fun dismissOwnerVerification() {
        _localState.value = _localState.value.copy(
            pendingOwnerAction = null,
            ownerPinError = null,
            lastVerifiedActionCallback = null,
        )
    }

    fun submitOwnerPin(pin: String) {
        viewModelScope.launch {
            val verified = repository.verifyOwnerPin(pin)
            if (verified) {
                val callback = _localState.value.lastVerifiedActionCallback
                _localState.value = _localState.value.copy(
                    pendingOwnerAction = null,
                    ownerPinError = null,
                    lastVerifiedActionCallback = null,
                )
                callback?.invoke()
            } else {
                _localState.value = _localState.value.copy(
                    ownerPinError = "Incorrect security PIN. Try again."
                )
            }
        }
    }

    fun createInitialOwnerPin(newPin: String) {
        if (newPin.length != 4 || newPin.any { !it.isDigit() }) {
            _localState.value = _localState.value.copy(
                ownerPinError = "Owner verification PIN must be exactly 4 digits."
            )
            return
        }
        viewModelScope.launch {
            repository.updateOwnerPin(newPin)
            val callback = _localState.value.lastVerifiedActionCallback
            _localState.value = _localState.value.copy(
                pendingOwnerAction = null,
                ownerPinError = null,
                lastVerifiedActionCallback = null,
                lastStatusMessage = "Private owner verification PIN created.",
            )
            callback?.invoke()
        }
    }

    fun toggleDeviceLockVerified(device: DeviceEntity) {
        requestOwnerVerification(
            actionType = DeviceActionType.LOCK_DEVICE,
            deviceId = device.id,
            title = if (device.isLocked) "Clear Lock Request" else "Verify Remote Lock",
            subtitle = "Confirm owner identity for ${device.name}. Lock applies when the device is online.",
        ) {
            viewModelScope.launch {
                val uid = firebaseAuth?.currentUser?.uid
                val activeCloud = getCloudRepo()
                if (uid != null && activeCloud != null) {
                    activeCloud.updateControllerControlFlags(uid, device.id, locked = !device.isLocked)
                }
                if (device.isCurrentDevice) {
                    repository.toggleLock(device.copy(id = PhoneGuardRepository.CURRENT_DEVICE_ID))
                }
                showStatusMessage(
                    if (!device.isLocked) "Lock request queued for ${device.name}."
                    else "Lock request cleared for ${device.name}."
                )
            }
        }
    }

    fun saveAlarmSound(
        soundId: String,
        customUri: String,
        customDisplayName: String,
    ) {
        viewModelScope.launch {
            repository.saveAlarmSoundPreference(soundId, customUri, customDisplayName)
            val savedPref = AlarmSoundPreference(
                soundId = soundId,
                customUri = customUri,
                customDisplayName = customDisplayName,
            )
            _localState.value = _localState.value.copy(
                alarmSound = savedPref,
                ringError = null,
                lastStatusMessage = "Alarm sound saved: ${savedPref.effectiveLabel}.",
            )
            pushSettingsIfConsented()
        }
    }

    fun startSavedAlarmOnThisDevice() {
        AlarmPreviewPlayer.stop()
        val selectedSound = _localState.value.alarmSound
        _localState.value = _localState.value.copy(
            ringError = null,
            alarmStatusMessage = "Starting \"${selectedSound.effectiveLabel}\"...",
        )
        FindPhoneAlarmService.startAlarm(
            context = getApplication(),
            preference = selectedSound,
            isRemote = false,
        )
    }

    fun stopAllAlarms() {
        AlarmPreviewPlayer.stop()
        FindPhoneAlarmService.stopAlarm(getApplication())
    }

    fun toggleDeviceRing(device: DeviceEntity) {
        if (device.isCurrentDevice) {
            if (_localState.value.isAlarmActuallyPlaying) {
                stopAllAlarms()
            } else {
                startSavedAlarmOnThisDevice()
            }
            return
        }

        // Paired remote device: enforce cloud auth + consent + real acknowledgement.
        if (!uiState.value.isCloudSignedIn) {
            _localState.value = _localState.value.copy(
                alarmStatusMessage = null,
                ringError = "Sign in with Google to send a secure remote alarm command to ${device.name}.",
            )
            return
        }
        if (!device.consentVerified) {
            _localState.value = _localState.value.copy(
                alarmStatusMessage = null,
                ringError = "Remote alarm blocked: ${device.name} has not granted device protection consent.",
            )
            return
        }
        val uid = firebaseAuth?.currentUser?.uid
        val repo = getCloudRepo()
        if (uid == null || repo == null) {
            _localState.value = _localState.value.copy(
                alarmStatusMessage = null,
                ringError = "Encrypted cloud command channel is unavailable right now.",
            )
            return
        }
        val commandAction = if (device.isRinging) "STOP" else "START"
        viewModelScope.launch {
            _localState.value = _localState.value.copy(
                isAwaitingRemoteRing = true,
                ringError = null,
                alarmStatusMessage = "Sending secure $commandAction alarm command to ${device.name}...",
            )
            val result = repo.requestRemoteRingCommand(uid, device.id, commandAction)
            result.onSuccess { nonce ->
                awaitingRingDeviceId = device.id
                awaitingRingNonce = nonce
                _localState.value = _localState.value.copy(
                    isAwaitingRemoteRing = true,
                    ringError = null,
                    alarmStatusMessage = "Command sent to ${device.name}. Waiting for the target phone to confirm audio playback (app must be open and online).",
                )
                repository.recordAlarmEvent(
                    deviceId = device.id,
                    deviceName = device.name,
                    title = if (commandAction == "START") "Remote Alarm Command Sent" else "Remote Stop Command Sent",
                    description = "Awaiting playback confirmation from ${device.name}.",
                    severity = AlertSeverity.INFO,
                )
            }.onFailure { err ->
                _localState.value = _localState.value.copy(
                    isAwaitingRemoteRing = false,
                    alarmStatusMessage = null,
                    ringError = err.unwrapFirestoreMessage("Unable to deliver remote alarm command to ${device.name}."),
                )
            }
        }
    }

    fun markDeviceRecoveredVerified(device: DeviceEntity) {
        requestOwnerVerification(
            actionType = DeviceActionType.MARK_RECOVERED,
            deviceId = device.id,
            title = "Mark Device Recovered",
            subtitle = "Confirm that ${device.name} is safely back in your possession.",
        ) {
            viewModelScope.launch {
                val uid = firebaseAuth?.currentUser?.uid
                val activeCloud = getCloudRepo()
                if (uid != null && activeCloud != null) {
                    activeCloud.updateControllerControlFlags(uid, device.id, locked = false, ringing = false, status = DeviceStatus.ONLINE)
                }
                if (device.isCurrentDevice) {
                    repository.markDeviceRecovered(device.copy(id = PhoneGuardRepository.CURRENT_DEVICE_ID))
                }
                showStatusMessage("${device.name} marked as recovered and protected.")
            }
        }
    }

    fun removeDeviceVerified(device: DeviceEntity) {
        requestOwnerVerification(
            actionType = DeviceActionType.REMOVE_DEVICE,
            deviceId = device.id,
            title = "Remove Paired Device",
            subtitle = "Disconnecting ${device.name} will stop remote requests and clear its saved history.",
        ) {
            viewModelScope.launch {
                val uid = firebaseAuth?.currentUser?.uid
                val activeCloud = getCloudRepo()
                if (uid != null && activeCloud != null) {
                    activeCloud.deleteCloudDevice(uid, device.id)
                }
                repository.removeDevice(device.id)
                showStatusMessage("${device.name} removed from SAMFUND PHONE GUARD.")
            }
        }
    }

    fun submitStolenReportVerified(
        device: DeviceEntity,
        incidentDateLabel: String,
        lastSeenArea: String,
        policeReportNumber: String,
        contactPhone: String,
        details: String,
        onSubmitted: (StolenReportEntity) -> Unit,
    ) {
        requestOwnerVerification(
            actionType = DeviceActionType.REPORT_STOLEN,
            deviceId = device.id,
            title = "Authorize Stolen Report",
            subtitle = "Verify ownership before flagging ${device.name} as stolen and queueing lock protection.",
        ) {
            viewModelScope.launch {
                val uid = firebaseAuth?.currentUser?.uid
                val activeCloud = getCloudRepo()
                if (uid != null && activeCloud != null) {
                    activeCloud.updateControllerControlFlags(uid, device.id, locked = true, status = DeviceStatus.STOLEN)
                }
                val report = repository.submitStolenReport(
                    device = device,
                    incidentDateLabel = incidentDateLabel,
                    lastSeenArea = lastSeenArea,
                    policeReportNumber = policeReportNumber,
                    contactPhone = contactPhone,
                    details = details,
                )
                showStatusMessage("Recovery case ${report.referenceCode} created.")
                onSubmitted(report)
            }
        }
    }

    fun clearHistoryVerified() {
        requestOwnerVerification(
            actionType = DeviceActionType.CLEAR_HISTORY,
            title = "Clear Location History",
            subtitle = "Permanently remove all saved location check-ins from this device.",
        ) {
            viewModelScope.launch {
                val uid = firebaseAuth?.currentUser?.uid
                val repo = getCloudRepo()
                if (uid != null && repo != null && uiState.value.userProfile.cloudSyncConsentEnabled) {
                    val deviceIds = (_localState.value.cloudDevices.map { it.id } + _localState.value.localDeviceId)
                        .filter { it.isNotBlank() }
                        .distinct()
                    for (devId in deviceIds) {
                        runCatching { repo.clearDeviceHistory(uid, devId) }
                    }
                    cloudHistoryByDevice.clear()
                    _localState.value = _localState.value.copy(cloudHistoryPoints = emptyList())
                }
                repository.clearLocationHistory()
                showStatusMessage("Location history cleared.")
            }
        }
    }

    fun setAlertFilter(filter: AlertSeverity?) {
        _localState.value = _localState.value.copy(alertFilter = filter)
    }

    fun markAlertRead(alertId: Long) {
        viewModelScope.launch { repository.markAlertRead(alertId) }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch {
            repository.markAllAlertsRead()
            showStatusMessage("All security alerts marked as read.")
        }
    }

    fun deleteAlert(alertId: Long) {
        viewModelScope.launch { repository.deleteAlert(alertId) }
    }

    fun setHistoryDeviceFilter(deviceId: String?) {
        _localState.value = _localState.value.copy(historyDeviceFilterId = deviceId)
    }

    fun selectHistoryPoint(pointId: Long?) {
        _localState.value = _localState.value.copy(selectedHistoryPointId = pointId)
    }

    fun updateProfile(fullName: String, phoneNumber: String, emergencyContact: String) {
        viewModelScope.launch {
            repository.updateProfile(fullName, phoneNumber, emergencyContact)
            pushSettingsIfConsented()
            showStatusMessage("Profile details saved.")
        }
    }

    fun updateOwnerPin(currentPin: String, newPin: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val hasPin = repository.hasOwnerPin()
            if (hasPin && !repository.verifyOwnerPin(currentPin)) {
                onResult(false, "Current PIN is incorrect.")
                return@launch
            }
            if (newPin.length != 4 || newPin.any { !it.isDigit() }) {
                onResult(false, "New PIN must be exactly 4 digits.")
                return@launch
            }
            repository.updateOwnerPin(newPin)
            onResult(true, if (hasPin) "Owner verification PIN updated." else "Owner verification PIN created.")
            showStatusMessage("Security PIN saved.")
        }
    }

    fun setLocationConsent(accepted: Boolean) {
        viewModelScope.launch {
            repository.setLocationConsent(accepted)
            pushSettingsIfConsented()
        }
    }

    fun setAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlertsEnabled(enabled)
            pushSettingsIfConsented()
        }
    }

    fun setHistoryRecordingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHistoryRecordingEnabled(enabled)
            pushSettingsIfConsented()
        }
    }

    fun setLowBatteryAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setLowBatteryAlertsEnabled(enabled)
            pushSettingsIfConsented()
        }
    }

    private companion object {
        const val TAG = "PhoneGuardVM"
    }
}
