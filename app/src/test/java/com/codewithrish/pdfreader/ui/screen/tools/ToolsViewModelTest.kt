package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class ToolsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val viewModel = ToolsViewModel()

    @Test
    fun initialState_isNotLoading() = runTest {
        assertThat(viewModel.state.value.isLoading).isFalse()
    }

    @Test
    fun initialState_hasDefaultErrorMessage() = runTest {
        assertThat(viewModel.state.value.errorMessage.first).isEqualTo("Tools Screen Error")
    }

    @Test
    fun onEvent_OnToolsClick_doesNotChangeState() = runTest {
        val stateBefore = viewModel.state.value
        viewModel.onEvent(ToolsUiEvent.OnToolsClick(ToolType.SPLIT_PDF))
        assertThat(viewModel.state.value).isEqualTo(stateBefore)
    }
}
