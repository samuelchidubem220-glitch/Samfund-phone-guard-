package com.example.alarm

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Deterministic native PCM WAV synthesizer for SAMFUND PHONE GUARD built-in alarm sounds.
 *
 * Produces real, distinct, high-visibility 16-bit mono 22.05 kHz WAV files cached inside
 * app-internal storage so MediaPlayer plays the exact user-selected sound with zero random
 * fallback and zero dependency on OEM default ringtones.
 */
object AlarmToneGenerator {

    private const val SAMPLE_RATE = 22050
    private const val CACHE_DIR_NAME = "alarm_tones"
    private const val FILE_VERSION = "v1"

    fun resolveBuiltInToneFile(context: Context, option: AlarmSoundOption): File {
        require(!option.isCustom) { "Custom audio option must be loaded from its saved URI." }
        val dir = File(context.filesDir, CACHE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val target = File(dir, "${FILE_VERSION}_${option.id}.wav")
        if (target.exists() && target.length() > 44L) {
            return target
        }

        val samples = synthesizeSamples(option)
        writeWavFile(target, samples, SAMPLE_RATE)
        return target
    }

    private fun synthesizeSamples(option: AlarmSoundOption): ShortArray = when (option) {
        AlarmSoundOption.CLASSIC_ALARM -> synthesizeClassicAlarm()
        AlarmSoundOption.EMERGENCY_SIREN -> synthesizeEmergencySiren()
        AlarmSoundOption.POLICE_ALERT -> synthesizePoliceAlert()
        AlarmSoundOption.LOUD_WARNING -> synthesizeLoudWarning()
        AlarmSoundOption.CONTINUOUS_ALARM -> synthesizeContinuousAlarm()
        AlarmSoundOption.CUSTOM -> throw IllegalArgumentException("Custom sound cannot be synthesized.")
    }

    /** Classic rhythmic double-beep digital alarm clock pulse (1.2s loop). */
    private fun synthesizeClassicAlarm(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 1.20).toInt()
        val out = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val beep1 = t in 0.00..0.14
            val beep2 = t in 0.22..0.36
            val beep3 = t in 0.44..0.58
            val beep4 = t in 0.66..0.80
            val localT = when {
                beep1 -> t - 0.00
                beep2 -> t - 0.22
                beep3 -> t - 0.44
                beep4 -> t - 0.66
                else -> -1.0
            }
            if (localT >= 0.0) {
                val env = pulseEnvelope(localT, 0.14, 0.008)
                val freq = 1046.5 // C6 — crisp alarm clock tone
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val wave = 0.80 * sin(phase) + 0.18 * sin(2.0 * phase)
                out[i] = toPcm16(wave * env * 0.90)
            } else {
                out[i] = 0
            }
        }
        return out
    }

    /** Smooth sweeping emergency wail siren between 520 Hz and 1480 Hz (2.4s loop). */
    private fun synthesizeEmergencySiren(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 2.40).toInt()
        val out = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val normalized = t / 2.40
            // Smooth triangle-sine rise and fall
            val sweep = 0.5 - 0.5 * kotlin.math.cos(2.0 * PI * normalized)
            val freq = 520.0 + (1480.0 - 520.0) * sweep
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val raw = 0.78 * sin(phase) + 0.22 * sin(3.0 * phase)
            val shaped = tanh(raw * 1.15)
            val edgeEnv = loopEdgeEnvelope(i, totalSamples, 200)
            out[i] = toPcm16(shaped * edgeEnv * 0.92)
        }
        return out
    }

    /** Urgent alternating two-tone hi-lo police alert (1.0s loop). */
    private fun synthesizePoliceAlert(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 1.00).toInt()
        val out = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            // Four alternating rapid tones per second (high/low/high/low)
            val quarter = (t * 4.0).toInt()
            val freq = if (quarter % 2 == 0) 698.46 else 1244.51
            val localT = (t * 4.0) - quarter
            val env = when {
                localT < 0.03 -> localT / 0.03
                localT > 0.97 -> (1.0 - localT) / 0.03
                else -> 1.0
            }
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val raw = 0.72 * sin(phase) + 0.25 * sin(2.0 * phase)
            val shaped = tanh(raw * 1.35)
            out[i] = toPcm16(shaped * env * 0.92)
        }
        return out
    }

    /** Powerful brassy dual-frequency klaxon warning horn (1.1s loop). */
    private fun synthesizeLoudWarning(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 1.10).toInt()
        val out = ShortArray(totalSamples)
        var phaseA = 0.0
        var phaseB = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val inFirst = t in 0.00..0.42
            val inSecond = t in 0.54..0.96
            val localT = when {
                inFirst -> t
                inSecond -> t - 0.54
                else -> -1.0
            }
            if (localT >= 0.0) {
                val env = pulseEnvelope(localT, 0.42, 0.015)
                phaseA += 2.0 * PI * 440.0 / SAMPLE_RATE
                phaseB += 2.0 * PI * 587.33 / SAMPLE_RATE
                val raw = 0.52 * sin(phaseA) + 0.48 * sin(phaseB) + 0.28 * sin(2.0 * phaseA)
                // Slight soft clipping for horn-like presence without harsh digital wrap
                val klaxon = tanh(raw * 1.65)
                out[i] = toPcm16(klaxon * env * 0.95)
            } else {
                out[i] = 0
            }
        }
        return out
    }

    /** Continuous penetrating beacon tone with subtle 6 Hz urgency tremolo (1.0s loop). */
    private fun synthesizeContinuousAlarm(): ShortArray {
        val totalSamples = SAMPLE_RATE // exact 1.0s seamless loop
        val out = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val tremolo = 0.72 + 0.28 * sin(2.0 * PI * 6.0 * t)
            phase += 2.0 * PI * 980.0 / SAMPLE_RATE
            val raw = 0.80 * sin(phase) + 0.20 * sin(2.0 * phase)
            val edgeEnv = loopEdgeEnvelope(i, totalSamples, 120)
            out[i] = toPcm16(raw * tremolo * edgeEnv * 0.92)
        }
        return out
    }

    private fun pulseEnvelope(localT: Double, duration: Double, fadeSec: Double): Double = when {
        localT < fadeSec -> (localT / fadeSec).coerceIn(0.0, 1.0)
        localT > duration - fadeSec -> ((duration - localT) / fadeSec).coerceIn(0.0, 1.0)
        else -> 1.0
    }

    private fun loopEdgeEnvelope(index: Int, total: Int, fadeSamples: Int): Double = when {
        index < fadeSamples -> index.toDouble() / fadeSamples
        index >= total - fadeSamples -> (total - 1 - index).toDouble() / fadeSamples
        else -> 1.0
    }

    private fun toPcm16(sample: Double): Short =
        (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val dataByteCount = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataByteCount)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1) // AudioFormat = PCM
            putShort(1) // NumChannels = Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // ByteRate = sampleRate * channels * bytesPerSample
            putShort(2) // BlockAlign = channels * bytesPerSample
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataByteCount)
        }.array()

        val pcmBuffer = ByteBuffer.allocate(dataByteCount).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            pcmBuffer.putShort(sample)
        }

        val tempFile = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tempFile).use { fos ->
            fos.write(header)
            fos.write(pcmBuffer.array())
            fos.flush()
        }
        if (file.exists()) file.delete()
        tempFile.renameTo(file)
    }
}
