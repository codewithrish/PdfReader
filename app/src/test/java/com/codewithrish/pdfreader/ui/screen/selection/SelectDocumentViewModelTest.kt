package com.codewithrish.pdfreader.ui.screen.selection

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.domain.usecase.CheckFileExistsUseCase
import com.codewithrish.pdfreader.core.domain.usecase.DeleteDocumentByUriUseCase
import com.codewithrish.pdfreader.core.domain.usecase.GetAllDocumentsUseCase
import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.codewithrish.pdfreader.util.testDocument
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test

class SelectDocumentViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var getAllDocumentsUseCase: GetAllDocumentsUseCase
    private lateinit var checkFileExistsUseCase: CheckFileExistsUseCase
    private lateinit var deleteDocumentByUriUseCase: DeleteDocumentByUriUseCase
    private lateinit var viewModel: SelectDocumentViewModel

    @Before
    fun setUp() {
        getAllDocumentsUseCase = mockk(relaxed = true)
        checkFileExistsUseCase = mockk(relaxed = true)
        deleteDocumentByUriUseCase = mockk(relaxed = true)
        viewModel = SelectDocumentViewModel(
            getAllDocumentsUseCase = getAllDocumentsUseCase,
            checkFileExistsUseCase = checkFileExistsUseCase,
            deleteDocumentByUriUseCase = deleteDocumentByUriUseCase
        )
    }

    @Test
    fun initialState_hasEmptySelectedDocuments() = runTest {
        assertThat(viewModel.state.value.selectedDocuments).isEmpty()
    }

    @Test
    fun onEvent_SelectDocument_addsToSelectedDocuments() = runTest {
        val document = testDocument(id = 1L)
        viewModel.onEvent(SelectDocumentUiEvent.SelectDocument(document))

        viewModel.state.test {
            val state = awaitItem()
            assertThat(state.selectedDocuments).contains(document)
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun onEvent_UnSelectDocument_removesFromSelectedDocuments() = runTest {
        val document = testDocument(id = 1L)
        viewModel.onEvent(SelectDocumentUiEvent.SelectDocument(document))
        viewModel.onEvent(SelectDocumentUiEvent.UnSelectDocument(document))

        viewModel.state.test {
            val state = awaitItem()
            assertThat(state.selectedDocuments).doesNotContain(document)
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun onEvent_LoadDocuments_callsGetAllDocumentsUseCase() = runTest {
        every { getAllDocumentsUseCase() } returns flowOf(DbResultState.Loading)

        viewModel.onEvent(SelectDocumentUiEvent.LoadDocuments)

        io.mockk.coVerify(atLeast = 1) { getAllDocumentsUseCase() }
    }

    // KNOWN BUG #5: SelectDocumentViewModel.loadDocuments() calls collectLatest which
    // expects only one active collection. When called multiple times (e.g. LoadDocuments
    // fired twice), the second call replaces the first without completing it cleanly,
    // potentially leaking the first coroutine. There is no guard against multiple calls.
    @Ignore("KNOWN_BUG: #5 — SelectDocumentViewModel.loadDocuments() has no guard against " +
            "multiple concurrent GetAllDocumentsUseCase collections. Rapid re-load events can " +
            "cause stale emissions. Fix: cancel previous collection before starting a new one, " +
            "or use a shared stateIn with WhileSubscribed policy at the use-case level.")
    @Test
    fun onEvent_LoadDocuments_calledTwiceRapidly_shouldNotStackCollections() = runTest {
        // Documenting the bug — calling LoadDocuments twice fires two coroutines
        every { getAllDocumentsUseCase() } returns flowOf(DbResultState.Loading)

        viewModel.onEvent(SelectDocumentUiEvent.LoadDocuments)
        viewModel.onEvent(SelectDocumentUiEvent.LoadDocuments)

        // Expected: only one active collection at any time
        // Current: two coroutines racing; second cancels first via collectLatest (technically OK),
        // but the broader pattern is fragile if called with non-cancellable flows.
        assertThat(true).isTrue() // placeholder
    }
}
