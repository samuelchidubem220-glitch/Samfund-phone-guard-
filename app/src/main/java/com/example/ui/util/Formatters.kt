package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    fun relativeTime(timestampMillis: Long, now: Long = System.currentTimeMillis()): String {
        val diffMs = (now - timestampMillis).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 24 * 60 -> {
                val hours = minutes / 60
                val remMin = minutes % 60
                if (remMin > 0 && hours < 6) "${hours}h ${remMin}m ago" else "${hours}h ago"
            }
            else -> {
                val days = minutes / (24 * 60)
                if (days == 1L) "Yesterday" else "${days}d ago"
            }
        }
    }

    fun fullTimestamp(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
        return sdf.format(Date(timestampMillis))
    }

    fun fullTimestampWithSeconds(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy · HH:mm:ss", Locale.getDefault())
        return sdf.format(Date(timestampMillis))
    }

    fun shortTime(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        return sdf.format(Date(timestampMillis))
    }

    fun coordinates(lat: Double, lng: Double): String {
        val latDir = if (lat >= 0) "N" else "S"
        val lngDir = if (lng >= 0) "E" else "W"
        return String.format(Locale.US, "%.5f° %s, %.5f° %s", abs(lat), latDir, abs(lng), lngDir)
    }

    fun signalQuality(dbm: Int): String = when {
        dbm == 0 -> "No Signal"
        dbm >= -70 -> "Strong"
        dbm >= -85 -> "Good"
        dbm >= -100 -> "Fair"
        else -> "Weak"
    }
}
