package com.codewithrish.pdfreader.core.common

import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DbResultStateTest {

    @Test
    fun successState_holdsData() {
        val state = DbResultState.Success("hello")
        assertThat(state.data).isEqualTo("hello")
    }

    @Test
    fun successState_withNullableData_holdsNull() {
        val state: DbResultState.Success<String?> = DbResultState.Success(null)
        assertThat(state.data).isNull()
    }

    @Test
    fun errorState_holdsMessage() {
        val state = DbResultState.Error("Something failed")
        assertThat(state.error).isEqualTo("Something failed")
    }

    @Test
    fun errorState_holdsOptionalCode() {
        val state = DbResultState.Error("not found", errorCode = 404)
        assertThat(state.error).isEqualTo("not found")
        assertThat(state.errorCode).isEqualTo(404)
    }

    @Test
    fun errorState_errorCodeIsNullByDefault() {
        val state = DbResultState.Error("oops")
        assertThat(state.errorCode).isNull()
    }

    @Test
    fun loadingState_isNotSuccess() {
        val state: DbResultState<String> = DbResultState.Loading
        assertThat(state).isNotInstanceOf(DbResultState.Success::class.java)
    }

    @Test
    fun idleState_isNotError() {
        val state: DbResultState<String> = DbResultState.Idle
        assertThat(state).isNotInstanceOf(DbResultState.Error::class.java)
    }

    @Test
    fun successState_canBeCastToDbResultState() {
        val state: DbResultState<Int> = DbResultState.Success(42)
        assertThat(state is DbResultState).isTrue()
        assertThat((state as DbResultState.Success).data).isEqualTo(42)
    }

    @Test
    fun allVariants_areDistinct() {
        val loading = DbResultState.Loading
        val idle = DbResultState.Idle
        val success = DbResultState.Success(1)
        val error = DbResultState.Error("e")

        assertThat(loading).isNotEqualTo(idle)
        assertThat(loading).isNotEqualTo(success)
        assertThat(loading).isNotEqualTo(error)
    }
}
