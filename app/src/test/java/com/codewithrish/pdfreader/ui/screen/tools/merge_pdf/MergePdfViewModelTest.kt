package com.codewithrish.pdfreader.ui.screen.tools.merge_pdf

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.domain.usecase.GetDocumentsByIdsUseCase
import com.codewithrish.pdfreader.core.domain.usecase.MergePdfUseCase
import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.codewithrish.pdfreader.util.testDocument
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class MergePdfViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var getDocumentsByIdsUseCase: GetDocumentsByIdsUseCase
    private lateinit var mergePdfUseCase: MergePdfUseCase
    private lateinit var viewModel: MergePdfViewModel

    @Before
    fun setUp() {
        getDocumentsByIdsUseCase = mockk(relaxed = true)
        mergePdfUseCase = mockk(relaxed = true)
        viewModel = MergePdfViewModel(getDocumentsByIdsUseCase, mergePdfUseCase)
    }

    @Test
    fun initialState_isNotLoading() = runTest {
        assertThat(viewModel.state.value.isLoading).isFalse()
    }

    @Test
    fun onEvent_LoadDocuments_callsGetDocumentsByIdsUseCase() = runTest {
        val ids = listOf(1L, 2L)
        every { getDocumentsByIdsUseCase(ids) } returns flowOf(DbResultState.Loading)

        viewModel.onEvent(MergePdfUiEvent.LoadDocuments(ids))

        coVerify(atLeast = 1) { getDocumentsByIdsUseCase(ids) }
    }

    @Test
    fun onEvent_MergePdf_callsMergeUseCase() = runTest {
        val documents = listOf(testDocument(id = 1L, uri = "content://1"), testDocument(id = 2L, uri = "content://2"))
        every { mergePdfUseCase(listOf("content://1", "content://2"), "merged.pdf") } returns flowOf(DbResultState.Loading)

        viewModel.onEvent(MergePdfUiEvent.MergePdf(documents, "merged.pdf"))

        coVerify(atLeast = 1) { mergePdfUseCase(listOf("content://1", "content://2"), "merged.pdf") }
    }

    @Test
    fun onEvent_MergePdf_setsLoading_true() = runTest {
        val documents = listOf(testDocument(id = 1L))
        every { mergePdfUseCase(any(), any()) } returns flowOf(DbResultState.Loading)

        viewModel.onEvent(MergePdfUiEvent.MergePdf(documents, "merged.pdf"))

        viewModel.state.test {
            assertThat(awaitItem().isLoading).isTrue()
            cancelAndConsumeRemainingEvents()
        }
    }
}
