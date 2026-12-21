package com.codewithrish.pdfreader.ui.screen.onesend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneSendQrEncoderTest {
    @Test
    fun encodesShortAndLanUrlsWithValidFinderAndDarkModule() {
        val matrix = OneSendQrEncoder.encode("http://192.168.1.42:45455/s/482913")
        assertEquals(29, matrix.size) // Version 3 for 34-byte URL
        // Top-left finder corners must be dark
        assertTrue(matrix[0][0])
        assertTrue(matrix[0][6])
        assertTrue(matrix[6][0])
        assertTrue(matrix[6][6])
        assertTrue(matrix[3][3])
        // Dark module at (4 * version + 9, 8) = (21, 8)
        assertTrue(matrix[21][8])
    }
}
