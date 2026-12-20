package com.codewithrish.pdfreader.pbt

import com.codewithrish.pdfreader.core.common.util.DataUnitConverter
import com.codewithrish.pdfreader.pbt.generators.DocumentGenerators
import com.google.common.truth.Truth.assertThat
import io.kotest.property.forAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * PBT: Invariant properties for [DataUnitConverter] (PBT-03).
 *
 * Properties checked:
 * - formatDataSize(n) is always non-empty for n ≥ 0
 * - formatDataSize(n) is deterministic (same input → same output)
 */
class DataUnitConverterPBT {

    @Test
    fun formatDataSize_isNonEmpty_forAnyNonNegativeByteCount() = runTest {
        forAll(DocumentGenerators.positiveByteCount) { bytes ->
            DataUnitConverter.formatDataSize(bytes).isNotEmpty()
        }
    }

    @Test
    fun formatDataSize_isDeterministic_forSameInput() = runTest {
        forAll(DocumentGenerators.positiveByteCount) { bytes ->
            val first = DataUnitConverter.formatDataSize(bytes)
            val second = DataUnitConverter.formatDataSize(bytes)
            first == second
        }
    }

    @Test
    fun bytesToKilobytes_isNonNegative_forNonNegativeInput() = runTest {
        forAll(DocumentGenerators.positiveByteCount) { bytes ->
            DataUnitConverter.bytesToKilobytes(bytes) >= 0.0
        }
    }

    @Test
    fun bytesToMegabytes_isNonNegative_forNonNegativeInput() = runTest {
        forAll(DocumentGenerators.positiveByteCount) { bytes ->
            DataUnitConverter.bytesToMegabytes(bytes) >= 0.0
        }
    }
}
