package com.codewithrish.pdfreader.pbt

import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.google.common.truth.Truth.assertThat
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.string
import io.kotest.property.forAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * PBT: Invariant properties for [DbResultState] (PBT-03).
 *
 * Properties:
 * - Success<T> always has non-null data access
 * - Error always has a non-null error string
 */
class DbResultStatePBT {

    @Test
    fun successState_dataIsAccessible_forAnyIntValue() = runTest {
        forAll(Arb.int()) { value ->
            val state = DbResultState.Success(value)
            state.data == value
        }
    }

    @Test
    fun errorState_errorIsNeverNull() = runTest {
        forAll(Arb.string(1..200)) { message ->
            val state = DbResultState.Error(message)
            state.error != null && state.error.isNotEmpty()
        }
    }

    @Test
    fun successState_isNotError() = runTest {
        forAll(Arb.int()) { value ->
            val state: DbResultState<Int> = DbResultState.Success(value)
            state !is DbResultState.Error
        }
    }

    @Test
    fun loadingState_isNeitherSuccessNorError() = runTest {
        val state: DbResultState<String> = DbResultState.Loading
        assertThat(state).isNotInstanceOf(DbResultState.Success::class.java)
        assertThat(state).isNotInstanceOf(DbResultState.Error::class.java)
    }
}
