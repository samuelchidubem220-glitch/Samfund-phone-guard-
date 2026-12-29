package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PreferencesManager
import com.example.data.location.LocationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

sealed interface AlarmPlaybackState {
    data object Idle : AlarmPlaybackState

    data class Starting(
        val isRemote: Boolean = false,
        val commandNonce: String = "",
    ) : AlarmPlaybackState

    data class Playing(
        val startedAtMillis: Long,
        val isEmulator: Boolean,
        val isRemote: Boolean,
        val volumeBoosted: Boolean,
        val volumeNote: String,
        val toneSource: String,
        val commandNonce: String = "",
    ) : AlarmPlaybackState

    data class Stopped(
        val reason: String,
        val isRemote: Boolean = false,
        val commandNonce: String = "",
    ) : AlarmPlaybackState

    data class Failed(
        val reason: String,
        val isEmulator: Boolean,
        val isRemote: Boolean = false,
        val commandNonce: String = "",
    ) : AlarmPlaybackState
}

/**
 * Native Android foreground alarm service for SAMFUND PHONE GUARD.
 *
 * Uses MediaPlayer on USAGE_ALARM / STREAM_ALARM with a persistent notification and
 * Stop Alarm action button. Never reports success unless MediaPlayer.isPlaying is true.
 */
class FindPhoneAlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioManager: AudioManager? = null
    private var savedAlarmVolume: Int? = null
    private var currentIsRemote: Boolean = false
    private var currentCommandNonce: String = ""
    private var startedForeground: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable {
        stopPlayback(
            reason = "Alarm stopped automatically after 2 minutes to save battery.",
            stopServiceAfter = true,
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        val incomingNonce = intent?.getStringExtra(EXTRA_COMMAND_NONCE).orEmpty()
        val isRemote = intent?.getBooleanExtra(EXTRA_IS_REMOTE, false) ?: false

        when (action) {
            ACTION_STOP -> {
                val nonceForAck = incomingNonce.ifBlank { currentCommandNonce }
                val remoteForAck = isRemote || currentIsRemote
                stopPlayback(
                    reason = if (remoteForAck) {
                        "Alarm stopped by authorized owner command."
                    } else {
                        "Alarm stopped."
                    },
                    overrideNonce = nonceForAck,
                    overrideIsRemote = remoteForAck,
                    stopServiceAfter = true,
                )
            }

            ACTION_START -> {
                currentIsRemote = isRemote
                currentCommandNonce = incomingNonce
                val soundId = intent?.getStringExtra(EXTRA_SOUND_ID)
                val customUri = intent?.getStringExtra(EXTRA_CUSTOM_URI)
                val customLabel = intent?.getStringExtra(EXTRA_CUSTOM_LABEL)
                val preference = if (!soundId.isNullOrBlank()) {
                    AlarmSoundPreference(
                        soundId = AlarmSoundOption.fromId(soundId).id,
                        customUri = customUri.orEmpty(),
                        customDisplayName = customLabel.orEmpty(),
                    )
                } else {
                    runBlocking {
                        runCatching {
                            PreferencesManager(applicationContext).alarmSoundPreferenceFlow.first()
                        }.getOrDefault(AlarmSoundPreference())
                    }
                }
                startAlarmPlayback(
                    preference = preference,
                    isRemote = isRemote,
                    commandNonce = incomingNonce,
                )
            }

            else -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startAlarmPlayback(
        preference: AlarmSoundPreference,
        isRemote: Boolean,
        commandNonce: String,
    ) {
        val isEmulator = isCurrentEnvironmentEmulator()
        AlarmPreviewPlayer.stop()
        _state.value = AlarmPlaybackState.Starting(isRemote = isRemote, commandNonce = commandNonce)

        // Start foreground immediately with mediaPlayback type so Android 14+ never kills the service.
        val notification = buildAlarmNotification(
            contentText = if (isEmulator) {
                "Emulator preview alarm test — not verified on physical speaker"
            } else {
                "Find Phone alarm is ringing loudly. Tap Stop Alarm to silence."
            }
        )
        val fgStarted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            startedForeground = true
        }.isSuccess

        if (!fgStarted) {
            _state.value = AlarmPlaybackState.Failed(
                reason = "Android blocked starting the foreground alarm service. Ensure notifications are allowed and open the app to retry.",
                isEmulator = isEmulator,
                isRemote = isRemote,
                commandNonce = commandNonce,
            )
            stopSelf()
            return
        }

        // Release any previous player before starting a fresh one.
        releaseMediaPlayerOnly()

        val outputAvailable = hasAudioOutputDevice()
        if (!outputAvailable) {
            _state.value = AlarmPlaybackState.Failed(
                reason = if (isEmulator) {
                    "No audio output speaker detected in this browser preview / emulator. Install the APK on a real Android phone to test alarm sound."
                } else {
                    "No audio output device is available on this phone right now."
                },
                isEmulator = isEmulator,
                isRemote = isRemote,
                commandNonce = commandNonce,
            )
            stopForegroundAndSelf()
            return
        }

        val selectedOption = preference.option
        val toneLabel = preference.effectiveLabel

        if (selectedOption == AlarmSoundOption.CUSTOM && preference.customUri.isBlank()) {
            _state.value = AlarmPlaybackState.Failed(
                reason = "Custom Sound is selected, but no audio file is saved. Open Alarm Sound Settings to pick a file or choose a built-in alarm.",
                isEmulator = isEmulator,
                isRemote = isRemote,
                commandNonce = commandNonce,
            )
            stopForegroundAndSelf()
            return
        }

        val (volumeBoosted, volumeNote) = raiseAlarmVolumeSafely()
        acquireWakeLockSafely()

        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            if (selectedOption == AlarmSoundOption.CUSTOM) {
                player.setDataSource(applicationContext, Uri.parse(preference.customUri))
            } else {
                val wavFile = AlarmToneGenerator.resolveBuiltInToneFile(applicationContext, selectedOption)
                player.setDataSource(wavFile.absolutePath)
            }
            player.isLooping = true
            player.setOnErrorListener { _, what, extra ->
                _state.value = AlarmPlaybackState.Failed(
                    reason = "Android MediaPlayer error (code $what/$extra) playing \"$toneLabel\". Alarm playback stopped.",
                    isEmulator = isEmulator,
                    isRemote = isRemote,
                    commandNonce = commandNonce,
                )
                stopForegroundAndSelf()
                true
            }
            player.prepare()
            player.start()

            if (!player.isPlaying) {
                player.release()
                restoreAlarmVolumeSafely()
                releaseWakeLockSafely()
                _state.value = AlarmPlaybackState.Failed(
                    reason = if (isEmulator) {
                        "Browser preview / emulator audio failed to start \"$toneLabel\". Test on a real Android phone APK."
                    } else {
                        "Android audio playback did not start for \"$toneLabel\". Check alarm volume and Do Not Disturb settings."
                    },
                    isEmulator = isEmulator,
                    isRemote = isRemote,
                    commandNonce = commandNonce,
                )
                stopForegroundAndSelf()
                return
            }

            mediaPlayer = player
            mainHandler.removeCallbacks(autoStopRunnable)
            mainHandler.postDelayed(autoStopRunnable, MAX_ALARM_DURATION_MS)

            _state.value = AlarmPlaybackState.Playing(
                startedAtMillis = System.currentTimeMillis(),
                isEmulator = isEmulator,
                isRemote = isRemote,
                volumeBoosted = volumeBoosted,
                volumeNote = volumeNote,
                toneSource = toneLabel,
                commandNonce = commandNonce,
            )
        } catch (_: SecurityException) {
            runCatching { player.release() }
            restoreAlarmVolumeSafely()
            releaseWakeLockSafely()
            _state.value = AlarmPlaybackState.Failed(
                reason = "Permission to access custom audio file \"$toneLabel\" expired. Re-select it in Alarm Sound Settings.",
                isEmulator = isEmulator,
                isRemote = isRemote,
                commandNonce = commandNonce,
            )
            stopForegroundAndSelf()
        } catch (e: Exception) {
            runCatching { player.release() }
            restoreAlarmVolumeSafely()
            releaseWakeLockSafely()
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            _state.value = AlarmPlaybackState.Failed(
                reason = if (isEmulator) {
                    "Audio playback failed in browser preview / emulator for \"$toneLabel\" ($detail). Test on a physical Android phone APK."
                } else {
                    "Unable to play selected alarm \"$toneLabel\" ($detail). Re-check Alarm Sound Settings."
                },
                isEmulator = isEmulator,
                isRemote = isRemote,
                commandNonce = commandNonce,
            )
            stopForegroundAndSelf()
        }
    }

    private fun stopPlayback(
        reason: String,
        overrideNonce: String = currentCommandNonce,
        overrideIsRemote: Boolean = currentIsRemote,
        stopServiceAfter: Boolean,
    ) {
        mainHandler.removeCallbacks(autoStopRunnable)
        releaseMediaPlayerOnly()
        restoreAlarmVolumeSafely()
        releaseWakeLockSafely()
        _state.value = AlarmPlaybackState.Stopped(
            reason = reason,
            isRemote = overrideIsRemote,
            commandNonce = overrideNonce,
        )
        if (stopServiceAfter) {
            stopForegroundAndSelf()
        }
    }

    private fun releaseMediaPlayerOnly() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        runCatching {
            if (player.isPlaying) {
                player.stop()
            }
        }
        runCatching { player.reset() }
        runCatching { player.release() }
    }

    private fun stopForegroundAndSelf() {
        if (startedForeground) {
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            startedForeground = false
        }
        stopSelf()
    }

    private fun hasAudioOutputDevice(): Boolean {
        val am = audioManager ?: return true
        val outputs = runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrNull() ?: return true
        // Some emulators report an empty device list when no speaker sink is attached.
        if (outputs.isEmpty()) return false
        return outputs.any {
            it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                it.type == AudioDeviceInfo.TYPE_HEARING_AID ||
                it.type == AudioDeviceInfo.TYPE_UNKNOWN
        }
    }

    private fun raiseAlarmVolumeSafely(): Pair<Boolean, String> {
        val am = audioManager ?: return false to "Audio manager unavailable; using current device volume."
        return try {
            if (am.isVolumeFixed) {
                false to "Device volume is fixed by system policy."
            } else {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                val current = am.getStreamVolume(AudioManager.STREAM_ALARM)
                if (max <= 0) {
                    false to "Alarm volume stream unavailable."
                } else {
                    if (savedAlarmVolume == null) {
                        savedAlarmVolume = current
                    }
                    am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
                    val after = am.getStreamVolume(AudioManager.STREAM_ALARM)
                    if (after > 0) {
                        true to "Alarm volume set to ${(after * 100) / max}%."
                    } else {
                        false to "Alarm volume stayed muted (check Do Not Disturb / Sound settings)."
                    }
                }
            }
        } catch (_: SecurityException) {
            false to "Do Not Disturb blocked raising alarm volume; playing at current level."
        } catch (_: Exception) {
            false to "Could not adjust alarm volume; playing at current level."
        }
    }

    private fun restoreAlarmVolumeSafely() {
        val previous = savedAlarmVolume ?: return
        savedAlarmVolume = null
        val am = audioManager ?: return
        runCatching {
            if (!am.isVolumeFixed) {
                am.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
            }
        }
    }

    private fun acquireWakeLockSafely() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "SamfundPhoneGuard::FindPhoneAlarmWakeLock",
                ).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(MAX_ALARM_DURATION_MS + 5_000L)
            }
        }
    }

    private fun releaseWakeLockSafely() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Find Phone Alarm",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Active alarm notification with one-tap stop control for SAMFUND PHONE GUARD."
                    // Service plays audio directly via MediaPlayer; keep channel silent so it does not double-play.
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildAlarmNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, FindPhoneAlarmService::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_IS_REMOTE, currentIsRemote)
            putExtra(EXTRA_COMMAND_NONCE, currentCommandNonce)
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SAMFUND PHONE GUARD Alarm Active")
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openAppPendingIntent)
            .addAction(0, "Stop Alarm", stopPendingIntent)
            .build()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoStopRunnable)
        releaseMediaPlayerOnly()
        restoreAlarmVolumeSafely()
        releaseWakeLockSafely()
        startedForeground = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.samfundgadgets.phoneguard.action.START_ALARM"
        const val ACTION_STOP = "com.samfundgadgets.phoneguard.action.STOP_ALARM"
        const val EXTRA_IS_REMOTE = "extra_is_remote"
        const val EXTRA_COMMAND_NONCE = "extra_command_nonce"
        const val EXTRA_SOUND_ID = "extra_sound_id"
        const val EXTRA_CUSTOM_URI = "extra_custom_uri"
        const val EXTRA_CUSTOM_LABEL = "extra_custom_label"

        private const val CHANNEL_ID = "samfund_alarm_channel"
        private const val NOTIFICATION_ID = 4102
        private const val MAX_ALARM_DURATION_MS = 120_000L

        private val _state = MutableStateFlow<AlarmPlaybackState>(AlarmPlaybackState.Idle)
        val state: StateFlow<AlarmPlaybackState> = _state.asStateFlow()

        fun isCurrentEnvironmentEmulator(): Boolean = LocationHelper.isEmulatorEnvironment(
            fingerprint = Build.FINGERPRINT.orEmpty(),
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            hardware = Build.HARDWARE.orEmpty(),
        )

        fun startAlarm(
            context: Context,
            preference: AlarmSoundPreference? = null,
            isRemote: Boolean = false,
            commandNonce: String = "",
        ): Result<Unit> {
            val intent = Intent(context, FindPhoneAlarmService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_IS_REMOTE, isRemote)
                putExtra(EXTRA_COMMAND_NONCE, commandNonce)
                if (preference != null) {
                    putExtra(EXTRA_SOUND_ID, preference.soundId)
                    putExtra(EXTRA_CUSTOM_URI, preference.customUri)
                    putExtra(EXTRA_CUSTOM_LABEL, preference.customDisplayName)
                }
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                Result.success(Unit)
            } catch (e: Exception) {
                val isEmulator = isCurrentEnvironmentEmulator()
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                val reason = "Unable to start foreground alarm service ($detail). Open SAMFUND PHONE GUARD on the phone and ensure notifications are permitted."
                _state.value = AlarmPlaybackState.Failed(
                    reason = reason,
                    isEmulator = isEmulator,
                    isRemote = isRemote,
                    commandNonce = commandNonce,
                )
                Result.failure(e)
            }
        }

        fun stopAlarm(
            context: Context,
            isRemote: Boolean = false,
            commandNonce: String = "",
        ) {
            val intent = Intent(context, FindPhoneAlarmService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_IS_REMOTE, isRemote)
                putExtra(EXTRA_COMMAND_NONCE, commandNonce)
            }
            val started = runCatching { context.startService(intent) }.isSuccess
            if (!started) {
                runCatching { context.stopService(Intent(context, FindPhoneAlarmService::class.java)) }
                _state.value = AlarmPlaybackState.Stopped(
                    reason = "Alarm stopped.",
                    isRemote = isRemote,
                    commandNonce = commandNonce,
                )
            }
        }
    }
}
