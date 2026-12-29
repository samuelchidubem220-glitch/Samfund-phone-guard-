package com.example.data.local

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.alarm.AlarmSoundOption
import com.example.alarm.AlarmSoundPreference
import com.example.data.location.DeviceLocationFix
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "phone_guard_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val FULL_NAME = stringPreferencesKey("full_name")
        val EMAIL = stringPreferencesKey("email")
        val PHONE_NUMBER = stringPreferencesKey("phone_number")
        val EMERGENCY_CONTACT = stringPreferencesKey("emergency_contact")
        val PASSWORD_HASH = stringPreferencesKey("password_hash")
        val PASSWORD_SALT = stringPreferencesKey("password_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val HAS_CUSTOM_PIN = booleanPreferencesKey("has_custom_pin")
        val LOCATION_CONSENT = booleanPreferencesKey("location_consent")
        val ALERTS_ENABLED = booleanPreferencesKey("alerts_enabled")
        val HISTORY_RECORDING_ENABLED = booleanPreferencesKey("history_recording_enabled")
        val LOW_BATTERY_ALERTS = booleanPreferencesKey("low_battery_alerts")
        val SELECTED_DEVICE_ID = stringPreferencesKey("selected_device_id")
        val LAST_REAL_LAT = doublePreferencesKey("last_real_lat")
        val LAST_REAL_LNG = doublePreferencesKey("last_real_lng")
        val LAST_REAL_ACCURACY = floatPreferencesKey("last_real_accuracy")
        val LAST_REAL_TIME = longPreferencesKey("last_real_time")
        val LAST_REAL_PROVIDER = stringPreferencesKey("last_real_provider")
        val LAST_REAL_NETWORK = stringPreferencesKey("last_real_network")
        val LOCAL_DEVICE_ID = stringPreferencesKey("local_device_id")
        val PAIRED_OWNER_UID = stringPreferencesKey("paired_owner_uid")
        val PAIRED_DEVICE_DOC_ID = stringPreferencesKey("paired_device_doc_id")
        val PAIRED_CONTROLLER_LABEL = stringPreferencesKey("paired_controller_label")
        val PAIRED_CODE = stringPreferencesKey("paired_code")
        val REMOTE_SHARING_CONSENT = booleanPreferencesKey("remote_sharing_consent")
        val ALARM_SOUND_ID = stringPreferencesKey("alarm_sound_id")
        val CUSTOM_ALARM_URI = stringPreferencesKey("custom_alarm_uri")
        val CUSTOM_ALARM_NAME = stringPreferencesKey("custom_alarm_name")
        val CLOUD_SYNC_CONSENT = booleanPreferencesKey("cloud_sync_consent")
        val LAST_CLOUD_SYNC_MILLIS = longPreferencesKey("last_cloud_sync_millis")
        val GOOGLE_AUTO_SIGN_IN_ALLOWED = booleanPreferencesKey("google_auto_sign_in_allowed")
    }

    private val safePrefsFlow = context.dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val userProfileFlow: Flow<UserProfile> = safePrefsFlow.map { prefs ->
        val pinConfigured = prefs[Keys.HAS_CUSTOM_PIN] == true &&
            !prefs[Keys.PIN_SALT].isNullOrBlank() &&
            !prefs[Keys.PIN_HASH].isNullOrBlank()
        UserProfile(
            fullName = prefs[Keys.FULL_NAME] ?: "",
            email = prefs[Keys.EMAIL] ?: "",
            phoneNumber = prefs[Keys.PHONE_NUMBER] ?: "",
            emergencyContact = prefs[Keys.EMERGENCY_CONTACT] ?: "",
            isLoggedIn = prefs[Keys.IS_LOGGED_IN] ?: false,
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            hasCustomPin = pinConfigured,
            locationConsentAccepted = prefs[Keys.LOCATION_CONSENT] ?: false,
            alertsEnabled = prefs[Keys.ALERTS_ENABLED] ?: true,
            historyRecordingEnabled = prefs[Keys.HISTORY_RECORDING_ENABLED] ?: true,
            lowBatteryAlertsEnabled = prefs[Keys.LOW_BATTERY_ALERTS] ?: true,
            cloudSyncConsentEnabled = prefs[Keys.CLOUD_SYNC_CONSENT] ?: false,
        )
    }

    val lastCloudSyncMillisFlow: Flow<Long> = safePrefsFlow.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_MILLIS] ?: 0L
    }

    val isGoogleAutoSignInAllowedFlow: Flow<Boolean> = safePrefsFlow.map { prefs ->
        prefs[Keys.GOOGLE_AUTO_SIGN_IN_ALLOWED] ?: true
    }

    val selectedDeviceIdFlow: Flow<String> = safePrefsFlow.map { prefs ->
        prefs[Keys.SELECTED_DEVICE_ID] ?: ""
    }

    val alarmSoundPreferenceFlow: Flow<AlarmSoundPreference> = safePrefsFlow.map { prefs ->
        AlarmSoundPreference(
            soundId = AlarmSoundOption.fromId(prefs[Keys.ALARM_SOUND_ID]).id,
            customUri = prefs[Keys.CUSTOM_ALARM_URI].orEmpty(),
            customDisplayName = prefs[Keys.CUSTOM_ALARM_NAME].orEmpty(),
        )
    }

    suspend fun saveAlarmSoundPreference(
        soundId: String,
        customUri: String,
        customDisplayName: String,
    ) {
        val validatedOption = AlarmSoundOption.fromId(soundId)
        context.dataStore.edit { prefs ->
            prefs[Keys.ALARM_SOUND_ID] = validatedOption.id
            prefs[Keys.CUSTOM_ALARM_URI] = customUri.trim()
            prefs[Keys.CUSTOM_ALARM_NAME] = customDisplayName.trim()
        }
    }

    val lastKnownRealLocationFlow: Flow<DeviceLocationFix?> = safePrefsFlow.map { prefs ->
        val lat = prefs[Keys.LAST_REAL_LAT] ?: return@map null
        val lng = prefs[Keys.LAST_REAL_LNG] ?: return@map null
        val time = prefs[Keys.LAST_REAL_TIME] ?: return@map null
        DeviceLocationFix(
            latitude = lat,
            longitude = lng,
            accuracyMeters = prefs[Keys.LAST_REAL_ACCURACY] ?: 0f,
            timestampMillis = time,
            provider = prefs[Keys.LAST_REAL_PROVIDER] ?: "FUSED",
            isLastKnownFallback = true,
            networkLabel = prefs[Keys.LAST_REAL_NETWORK] ?: "Saved locally",
        )
    }

    suspend fun saveLastKnownRealLocation(fix: DeviceLocationFix) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_REAL_LAT] = fix.latitude
            prefs[Keys.LAST_REAL_LNG] = fix.longitude
            prefs[Keys.LAST_REAL_ACCURACY] = fix.accuracyMeters
            prefs[Keys.LAST_REAL_TIME] = fix.timestampMillis
            prefs[Keys.LAST_REAL_PROVIDER] = fix.provider
            prefs[Keys.LAST_REAL_NETWORK] = fix.networkLabel
        }
    }

    suspend fun clearLastKnownRealLocation() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.LAST_REAL_LAT)
            prefs.remove(Keys.LAST_REAL_LNG)
            prefs.remove(Keys.LAST_REAL_ACCURACY)
            prefs.remove(Keys.LAST_REAL_TIME)
            prefs.remove(Keys.LAST_REAL_PROVIDER)
            prefs.remove(Keys.LAST_REAL_NETWORK)
        }
    }

    suspend fun getOrCreateLocalDeviceId(): String {
        val current = context.dataStore.data.first()[Keys.LOCAL_DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val generated = "pg_dev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        context.dataStore.edit { prefs ->
            if (prefs[Keys.LOCAL_DEVICE_ID].isNullOrBlank()) {
                prefs[Keys.LOCAL_DEVICE_ID] = generated
            }
        }
        return context.dataStore.data.first()[Keys.LOCAL_DEVICE_ID] ?: generated
    }

    val remotePairingLinkFlow: Flow<RemotePairingLink?> = safePrefsFlow.map { prefs ->
        val ownerUid = prefs[Keys.PAIRED_OWNER_UID].orEmpty()
        val deviceDocId = prefs[Keys.PAIRED_DEVICE_DOC_ID].orEmpty()
        if (ownerUid.isBlank() || deviceDocId.isBlank()) {
            null
        } else {
            RemotePairingLink(
                ownerUid = ownerUid,
                deviceDocId = deviceDocId,
                controllerLabel = prefs[Keys.PAIRED_CONTROLLER_LABEL].orEmpty().ifBlank { "Controller Phone" },
                pairingCode = prefs[Keys.PAIRED_CODE].orEmpty(),
                consentEnabled = prefs[Keys.REMOTE_SHARING_CONSENT] ?: false,
            )
        }
    }

    suspend fun saveRemotePairingLink(link: RemotePairingLink) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PAIRED_OWNER_UID] = link.ownerUid
            prefs[Keys.PAIRED_DEVICE_DOC_ID] = link.deviceDocId
            prefs[Keys.PAIRED_CONTROLLER_LABEL] = link.controllerLabel
            prefs[Keys.PAIRED_CODE] = link.pairingCode
            prefs[Keys.REMOTE_SHARING_CONSENT] = link.consentEnabled
        }
    }

    suspend fun setRemoteSharingConsent(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REMOTE_SHARING_CONSENT] = enabled }
    }

    suspend fun clearRemotePairingLink() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PAIRED_OWNER_UID)
            prefs.remove(Keys.PAIRED_DEVICE_DOC_ID)
            prefs.remove(Keys.PAIRED_CONTROLLER_LABEL)
            prefs.remove(Keys.PAIRED_CODE)
            prefs[Keys.REMOTE_SHARING_CONSENT] = false
        }
    }

    suspend fun recordGoogleAccountSession(displayName: String, email: String) {
        context.dataStore.edit { prefs ->
            if (displayName.isNotBlank()) prefs[Keys.FULL_NAME] = displayName.trim()
            if (email.isNotBlank()) prefs[Keys.EMAIL] = email.trim().lowercase()
            prefs[Keys.IS_LOGGED_IN] = true
            prefs[Keys.ONBOARDING_COMPLETE] = true
            prefs[Keys.GOOGLE_AUTO_SIGN_IN_ALLOWED] = true
        }
    }

    suspend fun setCloudSyncConsent(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CLOUD_SYNC_CONSENT] = enabled
        }
    }

    suspend fun setLastCloudSyncMillis(millis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CLOUD_SYNC_MILLIS] = millis
        }
    }

    suspend fun setGoogleAutoSignInAllowed(allowed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GOOGLE_AUTO_SIGN_IN_ALLOWED] = allowed
        }
    }

    /**
     * Applies consented settings pulled from Firestore without overwriting
     * local-only credentials (PIN hash, password hash) or local custom audio URIs.
     */
    suspend fun applySyncedSettings(
        displayName: String?,
        phoneNumber: String?,
        emergencyContact: String?,
        alertsEnabled: Boolean?,
        historyRecordingEnabled: Boolean?,
        lowBatteryAlertsEnabled: Boolean?,
        locationConsentAccepted: Boolean?,
        alarmSoundId: String?,
        cloudSyncConsentEnabled: Boolean?,
    ) {
        context.dataStore.edit { prefs ->
            if (!displayName.isNullOrBlank()) prefs[Keys.FULL_NAME] = displayName.trim()
            if (!phoneNumber.isNullOrBlank()) prefs[Keys.PHONE_NUMBER] = phoneNumber.trim()
            if (!emergencyContact.isNullOrBlank()) prefs[Keys.EMERGENCY_CONTACT] = emergencyContact.trim()
            if (alertsEnabled != null) prefs[Keys.ALERTS_ENABLED] = alertsEnabled
            if (historyRecordingEnabled != null) prefs[Keys.HISTORY_RECORDING_ENABLED] = historyRecordingEnabled
            if (lowBatteryAlertsEnabled != null) prefs[Keys.LOW_BATTERY_ALERTS] = lowBatteryAlertsEnabled
            if (locationConsentAccepted != null) prefs[Keys.LOCATION_CONSENT] = locationConsentAccepted
            if (cloudSyncConsentEnabled != null) prefs[Keys.CLOUD_SYNC_CONSENT] = cloudSyncConsentEnabled
            if (!alarmSoundId.isNullOrBlank()) {
                val option = AlarmSoundOption.fromId(alarmSoundId)
                // Keep local custom URI intact if the user selected a custom file on this phone
                if (option != AlarmSoundOption.CUSTOM || !prefs[Keys.CUSTOM_ALARM_URI].isNullOrBlank()) {
                    prefs[Keys.ALARM_SOUND_ID] = option.id
                }
            }
        }
    }

    suspend fun setOnboardingComplete(complete: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = complete }
    }

    suspend fun registerAccount(
        fullName: String,
        email: String,
        phoneNumber: String,
        password: String,
        pin: String,
    ) {
        val pwSalt = generateSalt()
        val pwHash = hashSecret(password, pwSalt)
        val pinSalt = generateSalt()
        val pinHash = hashSecret(pin, pinSalt)
        context.dataStore.edit { prefs ->
            prefs[Keys.FULL_NAME] = fullName.trim()
            prefs[Keys.EMAIL] = email.trim().lowercase()
            prefs[Keys.PHONE_NUMBER] = phoneNumber.trim()
            prefs[Keys.PASSWORD_SALT] = pwSalt
            prefs[Keys.PASSWORD_HASH] = pwHash
            prefs[Keys.PIN_SALT] = pinSalt
            prefs[Keys.PIN_HASH] = pinHash
            prefs[Keys.HAS_CUSTOM_PIN] = true
            prefs[Keys.IS_LOGGED_IN] = true
            prefs[Keys.ONBOARDING_COMPLETE] = true
        }
    }

    /**
     * Verifies a locally registered owner account using constant-time comparison
     * against the salted stretched SHA-256 hash. Never bypasses authentication
     * when no account exists.
     */
    suspend fun verifyLogin(email: String, password: String): Boolean {
        val prefs = context.dataStore.data.first()
        val storedEmail = prefs[Keys.EMAIL] ?: return false
        val storedSalt = prefs[Keys.PASSWORD_SALT] ?: return false
        val storedHash = prefs[Keys.PASSWORD_HASH] ?: return false
        val computedHash = hashSecret(password, storedSalt)
        val matches = storedEmail.equals(email.trim(), ignoreCase = true) &&
            constantTimeEquals(computedHash, storedHash)
        if (matches) {
            context.dataStore.edit { it[Keys.IS_LOGGED_IN] = true }
        }
        return matches
    }

    suspend fun hasRegisteredLocalAccount(): Boolean {
        val prefs = context.dataStore.data.first()
        return !prefs[Keys.EMAIL].isNullOrBlank() &&
            !prefs[Keys.PASSWORD_SALT].isNullOrBlank() &&
            !prefs[Keys.PASSWORD_HASH].isNullOrBlank()
    }

    suspend fun signOut() {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_LOGGED_IN] = false
            prefs[Keys.GOOGLE_AUTO_SIGN_IN_ALLOWED] = false
        }
    }

    suspend fun clearAllAccountData() {
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    /**
     * Strictly verifies the owner's custom PIN against the stored salted hash.
     * No default/hardcoded demo PIN exists in production builds.
     */
    suspend fun verifyOwnerPin(pin: String): Boolean {
        if (pin.length != 4 || pin.any { !it.isDigit() }) return false
        val prefs = context.dataStore.data.first()
        val salt = prefs[Keys.PIN_SALT] ?: return false
        val hash = prefs[Keys.PIN_HASH] ?: return false
        return constantTimeEquals(hashSecret(pin, salt), hash)
    }

    suspend fun hasOwnerPin(): Boolean {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.HAS_CUSTOM_PIN] == true &&
            !prefs[Keys.PIN_SALT].isNullOrBlank() &&
            !prefs[Keys.PIN_HASH].isNullOrBlank()
    }

    suspend fun updateOwnerPin(newPin: String) {
        require(newPin.length == 4 && newPin.all { it.isDigit() }) {
            "Owner verification PIN must be exactly 4 digits."
        }
        val salt = generateSalt()
        val hash = hashSecret(newPin, salt)
        context.dataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.HAS_CUSTOM_PIN] = true
        }
    }

    suspend fun updateProfile(fullName: String, phoneNumber: String, emergencyContact: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FULL_NAME] = fullName.trim()
            prefs[Keys.PHONE_NUMBER] = phoneNumber.trim()
            prefs[Keys.EMERGENCY_CONTACT] = emergencyContact.trim()
        }
    }

    suspend fun setLocationConsent(accepted: Boolean) {
        context.dataStore.edit { it[Keys.LOCATION_CONSENT] = accepted }
    }

    suspend fun setAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALERTS_ENABLED] = enabled }
    }

    suspend fun setHistoryRecordingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HISTORY_RECORDING_ENABLED] = enabled }
    }

    suspend fun setLowBatteryAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOW_BATTERY_ALERTS] = enabled }
    }

    suspend fun setSelectedDeviceId(deviceId: String) {
        context.dataStore.edit { it[Keys.SELECTED_DEVICE_ID] = deviceId }
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun hashSecret(secret: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var state = "$salt:$secret".toByteArray(Charsets.UTF_8)
        // Stretched key derivation compatible across API 24-37+
        repeat(HASH_ITERATIONS) {
            digest.reset()
            digest.update(salt.toByteArray(Charsets.UTF_8))
            state = digest.digest(state)
        }
        return state.joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8),
        )

    private companion object {
        const val HASH_ITERATIONS = 10_000
    }
}

data class RemotePairingLink(
    val ownerUid: String,
    val deviceDocId: String,
    val controllerLabel: String,
    val pairingCode: String,
    val consentEnabled: Boolean,
)
