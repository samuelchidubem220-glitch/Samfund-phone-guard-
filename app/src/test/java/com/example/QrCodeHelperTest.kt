package com.example

import com.example.data.cloud.QrCodeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeHelperTest {

    @Test
    fun generatePairingCode_createsHighEntropyAlphanumericCode() {
        val codeA = QrCodeHelper.generatePairingCode()
        val codeB = QrCodeHelper.generatePairingCode()
        assertEquals(10, codeA.length)
        assertTrue(codeA.all { it in 'A'..'Z' || it in '2'..'9' })
        assertNotEquals(codeA, codeB)
    }

    @Test
    fun normalizeAndFormat_handlesQrUriAndDashes() {
        val raw = "phoneguard://pair?code=abCde-fgh23"
        assertEquals("ABCDEFGH23", QrCodeHelper.normalizeCode(raw))
        assertEquals("ABCDE-FGH23", QrCodeHelper.formatForDisplay(raw))
        assertEquals("phoneguard://pair?code=ABCDEFGH23", QrCodeHelper.buildQrPayload("abcde-fgh23"))
    }
}
