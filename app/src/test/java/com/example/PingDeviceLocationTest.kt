package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PhoneGuardDatabase
import com.example.data.local.PreferencesManager
import com.example.data.location.DeviceHardwareSnapshot
import com.example.data.location.DeviceLocationFix
import com.example.data.location.LocationDataSource
import com.example.data.location.LocationFetchResult
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.PermissionStatus
import com.example.data.model.PhoneGuardUiState
import com.example.data.model.UserProfile
import com.example.data.repository.PhoneGuardRepository
import com.example.data.repository.PingLocationOutcome
import com.example.ui.screens.LastKnownLocationScreen
import com.example.ui.screens.LocatePhoneScreen
import com.example.ui.theme.PhoneGuardTheme
import com.example.ui.util.Formatters
import com.example.ui.util.LocationIntents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PingDeviceLocationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: PhoneGuardDatabase
    private lateinit var prefs: PreferencesManager

    private class FakeLocationDataSource(
        var nextResult: LocationFetchResult,
        var permissions: PermissionStatus = PermissionStatus(fineLocationGranted = true, coarseLocationGranted = true),
        var hardware: DeviceHardwareSnapshot = DeviceHardwareSnapshot(
            name = "Google Test Device",
            model = "Test Device",
            manufacturer = "Google",
            androidVersion = "Android 15",
            batteryPercent = 76,
            isCharging = false,
            networkLabel = "Wi-Fi",
        ),
    ) : LocationDataSource {
        override fun checkPermissions(): PermissionStatus = permissions
        override fun isLocationEnabled(): Boolean =
            nextResult !is LocationFetchResult.GpsDisabled && nextResult !is LocationFetchResult.GpsAndInternetUnavailable
        override fun isInternetAvailable(): Boolean =
            nextResult !is LocationFetchResult.NoInternet && nextResult !is LocationFetchResult.GpsAndInternetUnavailable
        override fun currentNetworkLabel(): String = hardware.networkLabel
        override fun readDeviceHardwareSnapshot(): DeviceHardwareSnapshot = hardware
        override suspend fun fetchCurrentForegroundLocation(): LocationFetchResult = nextResult
    }

    private fun testCurrentDevice(
        hasRealGpsFix: Boolean = false,
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        accuracyMeters: Float = 0f,
        lastSeenMillis: Long = 0L,
    ) = DeviceEntity(
        id = PhoneGuardRepository.CURRENT_DEVICE_ID,
        name = "Google Test Device",
        model = "Test Device",
        manufacturer = "Google",
        androidVersion = "Android 15",
        imeiLastFour = "----",
        status = DeviceStatus.ONLINE,
        batteryPercent = 82,
        isCharging = false,
        networkType = "Wi-Fi",
        signalStrengthDbm = 0,
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracyMeters,
        addressLabel = if (hasRealGpsFix) "Live GPS Fix (Fused Location)" else "No GPS fix recorded yet",
        areaLabel = if (hasRealGpsFix) "On-device GPS" else "Tap Ping Device to capture live location",
        lastSeenMillis = lastSeenMillis,
        isCurrentDevice = true,
        isLocked = false,
        isRinging = false,
        consentVerified = true,
        pairingCode = "LOCAL",
        hasRealGpsFix = hasRealGpsFix,
        locationSourceLabel = if (hasRealGpsFix) "Live GPS (GPS)" else "No GPS fix yet",
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PhoneGuardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = PreferencesManager(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun initialization_containsNoFakeDevicesOrSampleCoordinates() = runTest {
        prefs.clearLastKnownRealLocation()
        val repo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.PermissionDenied))
        repo.ensureSeeded()

        val devices = db.dao().observeDevices().first()
        assertEquals(1, devices.size)
        val live = devices.first()
        assertEquals(PhoneGuardRepository.CURRENT_DEVICE_ID, live.id)
        assertTrue(live.isCurrentDevice)
        assertFalse(live.hasRealGpsFix)
        assertEquals(0.0, live.latitude, 0.0)
        assertEquals(0.0, live.longitude, 0.0)
        assertEquals(0L, live.lastSeenMillis)
        assertEquals("Google Test Device", live.name)
        assertEquals(76, live.batteryPercent)
        assertTrue(db.dao().observeAllLocationHistory().first().isEmpty())
    }

    @Test
    fun initialization_restoresPreviouslySavedRealGpsFix() = runTest {
        val realFix = DeviceLocationFix(
            latitude = 6.524379,
            longitude = 3.379206,
            accuracyMeters = 9f,
            timestampMillis = 1_766_610_005_000L,
            provider = "GPS",
            isLastKnownFallback = false,
            networkLabel = "Wi-Fi",
        )
        prefs.saveLastKnownRealLocation(realFix)

        val repo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.PermissionDenied))
        repo.ensureSeeded()

        val live = db.dao().observeDevices().first().single()
        assertTrue(live.hasRealGpsFix)
        assertEquals(6.524379, live.latitude, 0.000001)
        assertEquals(3.379206, live.longitude, 0.000001)
        assertEquals(1_766_610_005_000L, live.lastSeenMillis)
    }

    @Test
    fun registerDevice_neverAssignsFakeCoordinatesOrBattery() = runTest {
        val repo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.PermissionDenied))
        val created = repo.registerDevice(
            name = "My Tablet",
            model = "Tab S9",
            manufacturer = "Samsung",
            androidVersion = "Android 15",
            imeiLastFour = "1234",
            consentConfirmed = true,
        )
        assertFalse(created.hasRealGpsFix)
        assertEquals(0.0, created.latitude, 0.0)
        assertEquals(0.0, created.longitude, 0.0)
        assertEquals(0f, created.accuracyMeters, 0.0f)
        assertEquals(-1, created.batteryPercent)
        assertEquals(0L, created.lastSeenMillis)
        assertTrue(db.dao().observeAllLocationHistory().first().isEmpty())
    }

    @Test
    fun pingCurrentDevice_whenRealFixReturned_savesToRoomAndDataStore_andUpdatesHardware() = runTest {
        val device = testCurrentDevice()
        db.dao().insertDevice(device)

        val realFix = DeviceLocationFix(
            latitude = 6.524379,
            longitude = 3.379206,
            accuracyMeters = 7.5f,
            timestampMillis = 1_766_610_005_000L,
            provider = "GPS",
            isLastKnownFallback = false,
            networkLabel = "Wi-Fi",
        )
        val repo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.Success(realFix)))

        val outcome = repo.refreshDeviceLocation(device, recordHistory = true)
        assertTrue(outcome is PingLocationOutcome.Success)

        val savedDevice = db.dao().observeDevices().first().first { it.id == device.id }
        assertTrue(savedDevice.hasRealGpsFix)
        assertEquals(6.524379, savedDevice.latitude, 0.000001)
        assertEquals(3.379206, savedDevice.longitude, 0.000001)
        assertEquals(7.5f, savedDevice.accuracyMeters, 0.01f)
        assertEquals(76, savedDevice.batteryPercent)
        assertEquals("Wi-Fi", savedDevice.networkType)
        assertEquals(1_766_610_005_000L, savedDevice.lastSeenMillis)
        assertEquals("Live GPS (GPS)", savedDevice.locationSourceLabel)

        val history = db.dao().observeAllLocationHistory().first()
        assertEquals(1, history.size)
        assertEquals(6.524379, history.first().latitude, 0.000001)
        assertEquals(1_766_610_005_000L, history.first().timestampMillis)

        val savedRealPref = prefs.lastKnownRealLocationFlow.first()
        assertEquals(6.524379, savedRealPref!!.latitude, 0.000001)
        assertEquals(3.379206, savedRealPref.longitude, 0.000001)
        assertEquals(1_766_610_005_000L, savedRealPref.timestampMillis)
    }

    @Test
    fun pingCurrentDevice_whenGpsDisabledOrNoInternet_neverMutatesCoords() = runTest {
        val device = testCurrentDevice()
        db.dao().insertDevice(device)

        val gpsOffRepo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.GpsDisabled))
        assertTrue(gpsOffRepo.refreshDeviceLocation(device, true) is PingLocationOutcome.GpsDisabled)

        val noNetRepo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.NoInternet))
        assertTrue(noNetRepo.refreshDeviceLocation(device, true) is PingLocationOutcome.NoInternet)

        val deniedRepo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.PermissionDenied))
        assertTrue(deniedRepo.refreshDeviceLocation(device, true) is PingLocationOutcome.PermissionRequired)

        val persisted = db.dao().observeDevices().first().first { it.id == device.id }
        assertFalse(persisted.hasRealGpsFix)
        assertEquals(0.0, persisted.latitude, 0.0)
        assertEquals(0.0, persisted.longitude, 0.0)
        assertEquals(0L, persisted.lastSeenMillis)
        assertEquals(0, db.dao().observeAllLocationHistory().first().size)
    }

    @Test
    fun pingRemoteDevice_neverFakesLiveGpsUpdate() = runTest {
        val remote = testCurrentDevice().copy(
            id = "dev_remote_01",
            name = "Second Phone",
            isCurrentDevice = false,
            consentVerified = true,
        )
        db.dao().insertDevice(remote)

        val repo = PhoneGuardRepository(db.dao(), prefs, FakeLocationDataSource(LocationFetchResult.GpsDisabled))
        val outcome = repo.refreshDeviceLocation(remote, recordHistory = true)
        assertTrue(outcome is PingLocationOutcome.RemoteDevicePending)

        val persisted = db.dao().observeDevices().first().first { it.id == remote.id }
        assertFalse(persisted.hasRealGpsFix)
        assertEquals(0L, persisted.lastSeenMillis)
    }

    @Test
    fun ownerPinSecurity_noDefaultPin_andRejectsWrongPin() = runTest {
        assertFalse(prefs.verifyOwnerPin("2468"))
        assertFalse(prefs.verifyOwnerPin("0000"))

        prefs.updateOwnerPin("5831")
        assertTrue(prefs.hasOwnerPin())
        assertFalse(prefs.verifyOwnerPin("2468"))
        assertFalse(prefs.verifyOwnerPin("1111"))
        assertTrue(prefs.verifyOwnerPin("5831"))
    }

    @Test
    fun locationIntents_validatesRealCoordinates_andBuildsExactGoogleMapsUrls() {
        val unlocated = testCurrentDevice(hasRealGpsFix = false)
        assertFalse(LocationIntents.hasValidCoordinates(unlocated))

        val spoofed = testCurrentDevice(
            hasRealGpsFix = false,
            latitude = 6.524379,
            longitude = 3.379206,
            accuracyMeters = 8f,
            lastSeenMillis = 1_766_610_005_000L,
        )
        assertFalse(LocationIntents.hasValidCoordinates(spoofed))

        val located = testCurrentDevice(
            hasRealGpsFix = true,
            latitude = 6.524379,
            longitude = 3.379206,
            accuracyMeters = 8f,
            lastSeenMillis = 1_766_610_005_000L,
        )
        assertTrue(LocationIntents.hasValidCoordinates(located))

        val geoUri = LocationIntents.buildGoogleMapsGeoUri(6.524379, 3.379206, "My Phone")
        assertTrue(geoUri.toString().startsWith("geo:6.524379,3.379206?q=6.524379,3.379206("))

        val webUrl = LocationIntents.buildGoogleMapsWebUrl(6.524379, 3.379206)
        assertEquals("https://www.google.com/maps/search/?api=1&query=6.524379,3.379206", webUrl)

        val shareText = LocationIntents.buildShareLocationText(located)
        assertTrue(shareText.contains("SAMFUND PHONE GUARD Live GPS Location"))
        assertTrue(shareText.contains("6.524379, 3.379206"))
        assertTrue(shareText.contains(webUrl))
        assertTrue(shareText.contains("±8m"))
    }

    @Test
    fun locateScreen_withoutFix_showsAwaitingGps_notSampleData() {
        val unlocated = testCurrentDevice(hasRealGpsFix = false)
        composeRule.setContent {
            PhoneGuardTheme {
                LocatePhoneScreen(
                    uiState = PhoneGuardUiState(
                        isLoading = false,
                        userProfile = UserProfile(),
                        devices = listOf(unlocated),
                        selectedDeviceId = unlocated.id,
                        permissions = PermissionStatus(fineLocationGranted = true, coarseLocationGranted = true),
                    ),
                    onSelectDevice = {},
                    onRefreshLocation = {},
                    onToggleRing = {},
                    onToggleLockVerified = {},
                    onMarkRecoveredVerified = {},
                    onRequestLocationPermission = {},
                    onShowMessage = {},
                    onOpenLastKnown = {},
                    onOpenHistory = {},
                    onOpenReportStolen = {},
                )
            }
        }
        composeRule.onNodeWithText("No GPS Fix Recorded Yet").assertIsDisplayed()
        composeRule.onNodeWithText("AWAITING GPS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("GPS: Not acquired yet").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lastKnownScreen_withoutFix_showsHonestEmptyState() {
        val unlocated = testCurrentDevice(hasRealGpsFix = false)
        composeRule.setContent {
            PhoneGuardTheme {
                LastKnownLocationScreen(
                    uiState = PhoneGuardUiState(
                        isLoading = false,
                        userProfile = UserProfile(),
                        devices = listOf(unlocated),
                        selectedDeviceId = unlocated.id,
                    ),
                    onBack = {},
                    onShowMessage = {},
                    onNavigateReportStolen = {},
                    onNavigateHistory = {},
                )
            }
        }
        composeRule.onNodeWithText("No Real GPS Location Saved Yet").assertIsDisplayed()
    }

    @Test
    fun locateScreen_displaysLiveGpsLabel_realCoords_andTimestamp() {
        val ts = 1_766_610_005_000L
        val realDevice = testCurrentDevice(
            hasRealGpsFix = true,
            latitude = 6.52438,
            longitude = 3.37921,
            accuracyMeters = 8f,
            lastSeenMillis = ts,
        )
        composeRule.setContent {
            PhoneGuardTheme {
                LocatePhoneScreen(
                    uiState = PhoneGuardUiState(
                        isLoading = false,
                        userProfile = UserProfile(),
                        devices = listOf(realDevice),
                        selectedDeviceId = realDevice.id,
                        permissions = PermissionStatus(fineLocationGranted = true, coarseLocationGranted = true),
                        locationError = "GPS / Location Services are turned off. Enable Location in device settings and tap Ping Device again.",
                    ),
                    onSelectDevice = {},
                    onRefreshLocation = {},
                    onToggleRing = {},
                    onToggleLockVerified = {},
                    onMarkRecoveredVerified = {},
                    onRequestLocationPermission = {},
                    onShowMessage = {},
                    onOpenLastKnown = {},
                    onOpenHistory = {},
                    onOpenReportStolen = {},
                )
            }
        }
        composeRule.onNodeWithTag("locate_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("locate_open_gps_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("LIVE GPS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("GPS: ${Formatters.coordinates(6.52438, 3.37921)}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(Formatters.fullTimestampWithSeconds(ts), substring = true).performScrollTo().assertIsDisplayed()
    }
}
