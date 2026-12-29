package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PreviewPlaybackState {
    data object Idle : PreviewPlaybackState
    data class Playing(
        val soundId: String,
        val label: String,
        val isEmulator: Boolean,
    ) : PreviewPlaybackState
    data class Failed(
        val soundId: String,
        val reason: String,
    ) : PreviewPlaybackState
}

/**
 * Lifecycle-safe native Android alarm preview player used inside Alarm Sound Settings.
 *
 * Uses USAGE_ALARM so users preview the exact selected tone natively. Always stops on
 * screen exit or when FindPhoneAlarmService starts, and never falls back to random sounds.
 */
object AlarmPreviewPlayer {
    private const val MAX_PREVIEW_DURATION_MS = 10_000L

    private var player: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable { stop() }

    private val _state = MutableStateFlow<PreviewPlaybackState>(PreviewPlaybackState.Idle)
    val state: StateFlow<PreviewPlaybackState> = _state.asStateFlow()

    fun togglePreview(
        context: Context,
        option: AlarmSoundOption,
        customUri: String = "",
        customDisplayName: String = "",
    ) {
        val current = _state.value
        if (current is PreviewPlaybackState.Playing && current.soundId == option.id) {
            stop()
            return
        }
        startPreview(context, option, customUri, customDisplayName)
    }

    fun startPreview(
        context: Context,
        option: AlarmSoundOption,
        customUri: String = "",
        customDisplayName: String = "",
    ) {
        stop()
        val appContext = context.applicationContext
        val isEmulator = FindPhoneAlarmService.isCurrentEnvironmentEmulator()
        val label = if (option.isCustom) {
            customDisplayName.ifBlank { "Custom Audio File" }
        } else {
            option.displayName
        }

        if (option.isCustom && customUri.isBlank()) {
            _state.value = PreviewPlaybackState.Failed(
                soundId = option.id,
                reason = "Choose an audio file from your phone before previewing Custom Sound.",
            )
            return
        }

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            if (option.isCustom) {
                mp.setDataSource(appContext, Uri.parse(customUri))
            } else {
                val wavFile = AlarmToneGenerator.resolveBuiltInToneFile(appContext, option)
                mp.setDataSource(wavFile.absolutePath)
            }
            mp.isLooping = !option.isCustom
            mp.setOnCompletionListener {
                stop()
            }
            mp.setOnErrorListener { _, what, extra ->
                releaseOnly()
                _state.value = PreviewPlaybackState.Failed(
                    soundId = option.id,
                    reason = "Unable to preview \"$label\" (audio error $what/$extra).",
                )
                true
            }
            mp.prepare()
            mp.start()

            if (!mp.isPlaying) {
                runCatching { mp.release() }
                _state.value = PreviewPlaybackState.Failed(
                    soundId = option.id,
                    reason = if (isEmulator) {
                        "Preview audio could not start in the browser preview / emulator. Test on your physical Android phone APK."
                    } else {
                        "Android audio playback did not start for \"$label\". Check device alarm volume."
                    },
                )
                return
            }

            player = mp
            mainHandler.removeCallbacks(autoStopRunnable)
            mainHandler.postDelayed(autoStopRunnable, MAX_PREVIEW_DURATION_MS)
            _state.value = PreviewPlaybackState.Playing(
                soundId = option.id,
                label = label,
                isEmulator = isEmulator,
            )
        } catch (e: SecurityException) {
            runCatching { mp.release() }
            _state.value = PreviewPlaybackState.Failed(
                soundId = option.id,
                reason = "Permission to read the selected custom audio file expired. Choose the file again.",
            )
        } catch (e: Exception) {
            runCatching { mp.release() }
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            _state.value = PreviewPlaybackState.Failed(
                soundId = option.id,
                reason = if (option.isCustom) {
                    "Could not open the selected custom audio file ($detail). Pick another MP3, WAV, or OGG file."
                } else {
                    "Could not preview \"$label\" ($detail)."
                },
            )
        }
    }

    fun stop() {
        mainHandler.removeCallbacks(autoStopRunnable)
        releaseOnly()
        _state.value = PreviewPlaybackState.Idle
    }

    fun clearError() {
        if (_state.value is PreviewPlaybackState.Failed) {
            _state.value = PreviewPlaybackState.Idle
        }
    }

    private fun releaseOnly() {
        val current = player ?: return
        player = null
        runCatching {
            if (current.isPlaying) current.stop()
        }
        runCatching { current.reset() }
        runCatching { current.release() }
    }
}
