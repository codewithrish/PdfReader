package com.codewithrish.pdfreader.core.common.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DataUnitConverterTest {

    @Test
    fun bytesToKilobytes_isCorrect() {
        assertThat(DataUnitConverter.bytesToKilobytes(1024L)).isEqualTo(1.0)
    }

    @Test
    fun bytesToMegabytes_isCorrect() {
        assertThat(DataUnitConverter.bytesToMegabytes(1_048_576L)).isEqualTo(1.0)
    }

    @Test
    fun bytesToGigabytes_isCorrect() {
        assertThat(DataUnitConverter.bytesToGigabytes(1_073_741_824L)).isEqualTo(1.0)
    }

    @Test
    fun bytesToTerabytes_isCorrect() {
        assertThat(DataUnitConverter.bytesToTerabytes(1_099_511_627_776L)).isEqualTo(1.0)
    }

    @Test
    fun bitsToBytes_isCorrect() {
        assertThat(DataUnitConverter.bitsToBytes(8L)).isEqualTo(1.0)
    }

    @Test
    fun formatDataSize_returnsBytes_forSmallValues() {
        val result = DataUnitConverter.formatDataSize(512L)
        assertThat(result).isEqualTo("512 Bytes")
    }

    @Test
    fun formatDataSize_returnsBytes_forZero() {
        val result = DataUnitConverter.formatDataSize(0L)
        assertThat(result).isEqualTo("0 Bytes")
    }

    @Test
    fun formatDataSize_returnsKB_forExactKilobyte() {
        val result = DataUnitConverter.formatDataSize(1024L)
        assertThat(result).isEqualTo("1.00 KB")
    }

    @Test
    fun formatDataSize_returnsMB_forExactMegabyte() {
        val result = DataUnitConverter.formatDataSize(1_048_576L)
        assertThat(result).isEqualTo("1.00 MB")
    }

    @Test
    fun formatDataSize_returnsGB_forExactGigabyte() {
        val result = DataUnitConverter.formatDataSize(1_073_741_824L)
        assertThat(result).isEqualTo("1.00 GB")
    }

    @Test
    fun formatDataSize_returnsTB_forExactTerabyte() {
        val result = DataUnitConverter.formatDataSize(1_099_511_627_776L)
        assertThat(result).isEqualTo("1.00 TB")
    }

    @Test
    fun formatDataSize_isNotEmpty_forAnyPositiveValue() {
        listOf(0L, 1L, 512L, 1024L, 1_048_576L, 1_073_741_824L).forEach { bytes ->
            assertThat(DataUnitConverter.formatDataSize(bytes)).isNotEmpty()
        }
    }
}
