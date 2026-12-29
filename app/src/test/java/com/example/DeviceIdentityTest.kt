package com.example

import com.example.data.location.LocationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceIdentityTest {

    @Test
    fun formatDeviceBrandAndModel_preservesTecnoWithoutDuplicatePrefix() {
        val (mfg, display, model) = LocationHelper.formatDeviceBrandAndModel(
            rawManufacturer = "TECNO",
            rawModel = "TECNO CK7n",
        )
        assertEquals("TECNO", mfg)
        assertEquals("TECNO CK7n", display)
        assertEquals("TECNO CK7n", model)
    }

    @Test
    fun formatDeviceBrandAndModel_normalizesLowercaseTecnoAndSamsung() {
        val (tecnoMfg, tecnoDisplay, _) = LocationHelper.formatDeviceBrandAndModel(
            rawManufacturer = "tecno",
            rawModel = "LH7n",
        )
        assertEquals("TECNO", tecnoMfg)
        assertEquals("TECNO LH7n", tecnoDisplay)

        val (samsungMfg, samsungDisplay, _) = LocationHelper.formatDeviceBrandAndModel(
            rawManufacturer = "samsung",
            rawModel = "SM-S928B",
        )
        assertEquals("Samsung", samsungMfg)
        assertEquals("Samsung SM-S928B", samsungDisplay)
    }

    @Test
    fun isEmulatorEnvironment_detectsAndroidSdkEmulator() {
        val result = LocationHelper.isEmulatorEnvironment(
            fingerprint = "google/sdk_gphone64_x86_64/emu64xa:15/AP31.240617.003/123456:userdebug/dev-keys",
            model = "sdk_gphone64_x86_64",
            manufacturer = "Google",
            brand = "google",
            device = "emu64xa",
            product = "sdk_gphone64_x86_64",
            hardware = "ranchu",
        )
        assertTrue(result)
    }

    @Test
    fun isEmulatorEnvironment_returnsFalseForPhysicalTecnoPhone() {
        val result = LocationHelper.isEmulatorEnvironment(
            fingerprint = "TECNO/CK7n-OP/TECNO-CK7n:14/UP1A.231005.007/240715V1234:user/release-keys",
            model = "TECNO CK7n",
            manufacturer = "TECNO",
            brand = "TECNO",
            device = "TECNO-CK7n",
            product = "CK7n-OP",
            hardware = "mt6789",
        )
        assertFalse(result)
    }
}
