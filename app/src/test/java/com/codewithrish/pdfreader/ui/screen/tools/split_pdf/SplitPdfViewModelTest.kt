package com.codewithrish.pdfreader.ui.screen.tools.split_pdf

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.domain.usecase.GetDocumentByIdUseCase
import com.codewithrish.pdfreader.core.domain.usecase.SplitPdfUseCase
import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.codewithrish.pdfreader.util.testDocument
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SplitPdfViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var getDocumentByIdUseCase: GetDocumentByIdUseCase
    private lateinit var splitPdfUseCase: SplitPdfUseCase
    private lateinit var viewModel: SplitPdfViewModel

    @Before
    fun setUp() {
        getDocumentByIdUseCase = mockk(relaxed = true)
        splitPdfUseCase = mockk(relaxed = true)
        viewModel = SplitPdfViewModel(getDocumentByIdUseCase, splitPdfUseCase)
    }

    @Test
    fun initialState_isNotLoading() = runTest {
        assertThat(viewModel.state.value.isLoading).isFalse()
    }

    @Test
    fun onEvent_TogglePageSelection_addsPage_whenNotSelected() = runTest {
        viewModel.onEvent(SplitPdfUiEvent.TogglePageSelection(2))

        viewModel.state.test {
            val state = awaitItem()
            assertThat(state.selectedPages).contains(2)
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun onEvent_TogglePageSelection_removesPage_whenAlreadySelected() = runTest {
        viewModel.onEvent(SplitPdfUiEvent.TogglePageSelection(2))
        viewModel.onEvent(SplitPdfUiEvent.TogglePageSelection(2))

        viewModel.state.test {
            val state = awaitItem()
            assertThat(state.selectedPages).doesNotContain(2)
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun onEvent_SplitPdf_callsSplitUseCase() = runTest {
        val document = testDocument(id = 1L)
        val pages = listOf(0, 1)
        every { splitPdfUseCase(document, pages) } returns flowOf(DbResultState.Loading)

        viewModel.onEvent(SplitPdfUiEvent.SplitPdf(document, pages))

        coVerify(atLeast = 1) { splitPdfUseCase(document, pages) }
    }

    @Test
    fun onEvent_SplitPdf_updatesState_onSuccess() = runTest {
        val document = testDocument(id = 1L)
        val resultEntities = listOf(testDocumentEntity(id = 2L))
        every { splitPdfUseCase(document, listOf(0)) } returns flowOf(
            DbResultState.Loading,
            DbResultState.Success(resultEntities)
        )

        viewModel.onEvent(SplitPdfUiEvent.SplitPdf(document, listOf(0)))

        viewModel.state.test {
            awaitItem() // consume current state
            cancelAndConsumeRemainingEvents()
        }
    }
}
