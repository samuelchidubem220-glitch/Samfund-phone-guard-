package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.PermissionStatus
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Snapshot of a real device GPS/Fused location fix.
 * Never populated from sample/hardcoded coordinates.
 */
data class DeviceLocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMillis: Long,
    val provider: String,
    val isLastKnownFallback: Boolean,
    val networkLabel: String,
)

sealed interface LocationFetchResult {
    data class Success(val fix: DeviceLocationFix) : LocationFetchResult
    data object PermissionDenied : LocationFetchResult
    data object GpsDisabled : LocationFetchResult
    data object NoInternet : LocationFetchResult
    data object GpsAndInternetUnavailable : LocationFetchResult
    data class LocationUnavailable(val reason: String) : LocationFetchResult
    data class Error(val message: String) : LocationFetchResult
}

data class DeviceHardwareSnapshot(
    val name: String,
    val model: String,
    val manufacturer: String,
    val androidVersion: String,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val isEmulator: Boolean = false,
)

interface LocationDataSource {
    fun checkPermissions(): PermissionStatus
    fun isLocationEnabled(): Boolean
    fun isInternetAvailable(): Boolean
    fun currentNetworkLabel(): String
    fun readDeviceHardwareSnapshot(): DeviceHardwareSnapshot
    suspend fun fetchCurrentForegroundLocation(): LocationFetchResult
}

class LocationHelper(private val context: Context) : LocationDataSource {

    override fun checkPermissions(): PermissionStatus {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return PermissionStatus(
            fineLocationGranted = fine,
            coarseLocationGranted = coarse,
            notificationsGranted = notifications,
        )
    }

    override fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { lm.isLocationEnabled }.getOrDefault(false)
        } else {
            val gps = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
            val net = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
            gps || net
        }
    }

    override fun isInternetAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    override fun currentNetworkLabel(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "Offline"
        val activeNetwork = cm.activeNetwork ?: return "Offline"
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return "Offline"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "Online"
            else -> "Offline"
        }
    }

    override fun readDeviceHardwareSnapshot(): DeviceHardwareSnapshot {
        val (manufacturer, name, model) = formatDeviceBrandAndModel(
            rawManufacturer = Build.MANUFACTURER.orEmpty(),
            rawModel = Build.MODEL.orEmpty(),
        )
        val isEmulator = isEmulatorEnvironment(
            fingerprint = Build.FINGERPRINT.orEmpty(),
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            hardware = Build.HARDWARE.orEmpty(),
        )
        val release = Build.VERSION.RELEASE.orEmpty().trim().ifBlank { Build.VERSION.SDK_INT.toString() }
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            -1
        }
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return DeviceHardwareSnapshot(
            name = name,
            model = model,
            manufacturer = manufacturer,
            androidVersion = "Android $release",
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            networkLabel = currentNetworkLabel(),
            isEmulator = isEmulator,
        )
    }

    @SuppressLint("MissingPermission")
    override suspend fun fetchCurrentForegroundLocation(): LocationFetchResult {
        val status = checkPermissions()
        if (!status.anyLocationGranted) {
            return LocationFetchResult.PermissionDenied
        }

        val gpsEnabled = isLocationEnabled()
        val hasInternet = isInternetAvailable()
        if (!gpsEnabled && !hasInternet) {
            return LocationFetchResult.GpsAndInternetUnavailable
        }
        if (!gpsEnabled) {
            return LocationFetchResult.GpsDisabled
        }
        if (!hasInternet) {
            return LocationFetchResult.NoInternet
        }

        val client = try {
            LocationServices.getFusedLocationProviderClient(context)
        } catch (e: Exception) {
            return LocationFetchResult.Error(
                e.localizedMessage ?: "Google Play location services are unavailable on this device."
            )
        }

        val priority = if (status.fineLocationGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val networkLabel = currentNetworkLabel()

        val result = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
            requestLocationFromFusedClient(client, priority, networkLabel)
        }

        return result ?: LocationFetchResult.LocationUnavailable(
            "Timed out waiting for a GPS fix. Move near a window or outdoors and try again."
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestLocationFromFusedClient(
        client: com.google.android.gms.location.FusedLocationProviderClient,
        priority: Int,
        networkLabel: String,
    ): LocationFetchResult = suspendCancellableCoroutine { continuation ->
        val cts = CancellationTokenSource()
        continuation.invokeOnCancellation { cts.cancel() }

        fun resumeOnce(value: LocationFetchResult) {
            if (continuation.isActive) {
                continuation.resume(value)
            }
        }

        fun Location.toFix(isFallback: Boolean): DeviceLocationFix = DeviceLocationFix(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = if (hasAccuracy() && accuracy > 0f) accuracy else 0f,
            timestampMillis = if (time > 0L) time else System.currentTimeMillis(),
            provider = provider?.uppercase()?.ifBlank { "FUSED" } ?: "FUSED",
            isLastKnownFallback = isFallback,
            networkLabel = networkLabel,
        )

        fun Location.isValidCoordinate(): Boolean =
            latitude.isFinite() &&
                longitude.isFinite() &&
                latitude in -90.0..90.0 &&
                longitude in -180.0..180.0 &&
                !(latitude == 0.0 && longitude == 0.0)

        fun tryLastLocationFallback(failureReason: String) {
            try {
                client.lastLocation
                    .addOnSuccessListener { last ->
                        if (last != null && last.isValidCoordinate()) {
                            resumeOnce(LocationFetchResult.Success(last.toFix(isFallback = true)))
                        } else {
                            resumeOnce(LocationFetchResult.LocationUnavailable(failureReason))
                        }
                    }
                    .addOnFailureListener { ex ->
                        resumeOnce(
                            LocationFetchResult.Error(
                                ex.localizedMessage ?: failureReason
                            )
                        )
                    }
            } catch (_: SecurityException) {
                resumeOnce(LocationFetchResult.PermissionDenied)
            } catch (ex: Exception) {
                resumeOnce(LocationFetchResult.Error(ex.localizedMessage ?: failureReason))
            }
        }

        try {
            val request = CurrentLocationRequest.Builder()
                .setPriority(priority)
                .setMaxUpdateAgeMillis(0L)
                .setDurationMillis(LOCATION_TIMEOUT_MS - 1500L)
                .build()

            client.getCurrentLocation(request, cts.token)
                .addOnSuccessListener { location ->
                    if (location != null && location.isValidCoordinate()) {
                        resumeOnce(LocationFetchResult.Success(location.toFix(isFallback = false)))
                    } else {
                        tryLastLocationFallback(
                            "GPS returned no valid coordinates. Ensure GPS signal is active and retry."
                        )
                    }
                }
                .addOnFailureListener { ex ->
                    tryLastLocationFallback(
                        ex.localizedMessage ?: "Unable to read current GPS location from Fused Location Provider."
                    )
                }
        } catch (_: SecurityException) {
            resumeOnce(LocationFetchResult.PermissionDenied)
        } catch (ex: Exception) {
            resumeOnce(
                LocationFetchResult.Error(
                    ex.localizedMessage ?: "Failed to request location from Fused Location Provider."
                )
            )
        }
    }

    companion object {
        const val LOCATION_TIMEOUT_MS = 12_000L

        /**
         * Formats real Build.MANUFACTURER and Build.MODEL cleanly for display while
         * preserving acronym OEM names (e.g. "TECNO", "OPPO", "TCL") and avoiding
         * duplicate prefixes like "TECNO TECNO CK7n".
         */
        fun formatDeviceBrandAndModel(
            rawManufacturer: String,
            rawModel: String,
        ): Triple<String, String, String> {
            val cleanedMfg = rawManufacturer.trim()
            val formattedMfg = when {
                cleanedMfg.isBlank() -> "Android"
                cleanedMfg.length <= 6 && cleanedMfg.all { !it.isLetter() || it.isUpperCase() } -> cleanedMfg
                cleanedMfg.equals("tecno", ignoreCase = true) -> "TECNO"
                cleanedMfg.equals("infinix", ignoreCase = true) -> "Infinix"
                cleanedMfg.equals("itel", ignoreCase = true) -> "itel"
                else -> cleanedMfg.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            val cleanedModel = rawModel.trim().ifBlank { "Android Phone" }
            val displayName = if (cleanedModel.startsWith(formattedMfg, ignoreCase = true)) {
                cleanedModel
            } else {
                "$formattedMfg $cleanedModel"
            }
            return Triple(formattedMfg, displayName, cleanedModel)
        }

        /**
         * Detects standard Android emulator signatures so SAMFUND PHONE GUARD can clearly
         * distinguish emulator hardware from a physical Android handset.
         */
        fun isEmulatorEnvironment(
            fingerprint: String,
            model: String,
            manufacturer: String,
            brand: String,
            device: String,
            product: String,
            hardware: String,
        ): Boolean {
            val fp = fingerprint.lowercase()
            val mdl = model.lowercase()
            val mfg = manufacturer.lowercase()
            val br = brand.lowercase()
            val dev = device.lowercase()
            val prod = product.lowercase()
            val hw = hardware.lowercase()

            return fp.startsWith("generic") ||
                fp.startsWith("unknown") ||
                fp.contains("emu") ||
                fp.contains("sdk_gphone") ||
                mdl.contains("google_sdk") ||
                mdl.contains("emulator") ||
                mdl.contains("android sdk built for") ||
                mdl.contains("sdk_gphone") ||
                mfg.contains("genymotion") ||
                mfg == "unknown" ||
                hw.contains("goldfish") ||
                hw.contains("ranchu") ||
                hw.contains("vbox86") ||
                (br.startsWith("generic") && dev.startsWith("generic")) ||
                prod == "google_sdk" ||
                prod.startsWith("sdk_gphone") ||
                prod.startsWith("sdk_google") ||
                prod == "emulator" ||
                prod == "vbox86p"
        }
    }
}
