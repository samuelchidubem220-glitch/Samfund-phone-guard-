package com.example.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.DeviceEntity
import java.util.Locale

object LocationIntents {

    fun hasValidCoordinates(device: DeviceEntity): Boolean {
        if (!device.hasRealGpsFix) return false
        val finite = device.latitude.isFinite() && device.longitude.isFinite()
        val inRange = device.latitude in -90.0..90.0 && device.longitude in -180.0..180.0
        val nonZero = !(device.latitude == 0.0 && device.longitude == 0.0)
        return finite && inRange && nonZero
    }

    fun buildGoogleMapsGeoUri(latitude: Double, longitude: Double, label: String): Uri {
        val lat = String.format(Locale.US, "%.6f", latitude)
        val lng = String.format(Locale.US, "%.6f", longitude)
        val encodedLabel = Uri.encode(label)
        return Uri.parse("geo:$lat,$lng?q=$lat,$lng($encodedLabel)")
    }

    fun buildGoogleMapsWebUrl(latitude: Double, longitude: Double): String {
        val lat = String.format(Locale.US, "%.6f", latitude)
        val lng = String.format(Locale.US, "%.6f", longitude)
        return "https://www.google.com/maps/search/?api=1&query=$lat,$lng"
    }

    fun buildShareLocationText(device: DeviceEntity): String = buildString {
        val lat = String.format(Locale.US, "%.6f", device.latitude)
        val lng = String.format(Locale.US, "%.6f", device.longitude)
        appendLine("SAMFUND PHONE GUARD Live GPS Location")
        appendLine("Device: ${device.name} (${device.model})")
        appendLine("Status: ${device.status.label}")
        appendLine("Source: ${device.locationSourceLabel}")
        appendLine("Coordinates: $lat, $lng")
        if (device.accuracyMeters > 0f) {
            appendLine("Accuracy: ±${device.accuracyMeters.toInt()}m")
        }
        if (device.lastSeenMillis > 0L) {
            appendLine("Updated: ${Formatters.fullTimestampWithSeconds(device.lastSeenMillis)}")
        }
        append("Google Maps: ${buildGoogleMapsWebUrl(device.latitude, device.longitude)}")
    }

    fun openInGoogleMaps(
        context: Context,
        device: DeviceEntity,
        labelOverride: String? = null,
        onError: (String) -> Unit,
    ) {
        if (!hasValidCoordinates(device)) {
            onError("No real GPS coordinates available yet. Tap Ping Device first.")
            return
        }
        val label = labelOverride ?: "${device.name} (Live GPS)"
        val geoUri = buildGoogleMapsGeoUri(device.latitude, device.longitude, label)

        val googleMapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (runCatching { context.startActivity(googleMapsIntent) }.isSuccess) {
            return
        }

        val webMapsUrl = buildGoogleMapsWebUrl(device.latitude, device.longitude)
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webMapsUrl))
        if (runCatching { context.startActivity(webIntent) }.isSuccess) {
            return
        }

        val genericGeoIntent = Intent(Intent.ACTION_VIEW, geoUri)
        if (runCatching { context.startActivity(genericGeoIntent) }.isSuccess) {
            return
        }

        onError("No map app or browser is installed to open these coordinates.")
    }

    fun shareDeviceCoordinates(
        context: Context,
        device: DeviceEntity,
        onError: (String) -> Unit,
    ) {
        if (!hasValidCoordinates(device)) {
            onError("No real GPS coordinates available to share yet. Tap Ping Device first.")
            return
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${device.name} Location")
            putExtra(Intent.EXTRA_TEXT, buildShareLocationText(device))
        }
        val chooser = Intent.createChooser(sendIntent, "Share Device Coordinates")
        if (runCatching { context.startActivity(chooser) }.isFailure) {
            onError("Unable to open the Android share sheet on this device.")
        }
    }

    fun copyDeviceCoordinates(
        context: Context,
        device: DeviceEntity,
        onMessage: (String) -> Unit,
    ) {
        if (!hasValidCoordinates(device)) {
            onMessage("No real GPS coordinates available to copy yet. Tap Ping Device first.")
            return
        }
        val coords = Formatters.coordinates(device.latitude, device.longitude)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Device Coordinates", coords))
        onMessage("Coordinates copied: $coords")
    }
}
