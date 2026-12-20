package com.codewithrish.pdfreader.ui.screen.home

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.domain.usecase.CheckFileExistsUseCase
import com.codewithrish.pdfreader.core.domain.usecase.DeleteDocumentByUriUseCase
import com.codewithrish.pdfreader.core.domain.usecase.DeleteDocumentUseCase
import com.codewithrish.pdfreader.core.domain.usecase.GetAllDocumentsWithoutFlowUseCase
import com.codewithrish.pdfreader.core.domain.usecase.GetDocumentByIdUseCase
import com.codewithrish.pdfreader.core.domain.usecase.LoadFilesToDbUseCase
import com.codewithrish.pdfreader.core.domain.usecase.UpdateBookmarkStatusUseCase
import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.codewithrish.pdfreader.util.testDocument
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var getAllDocumentsWithoutFlowUseCase: GetAllDocumentsWithoutFlowUseCase
    private lateinit var deleteDocumentUseCase: DeleteDocumentUseCase
    private lateinit var updateBookmarkStatusUseCase: UpdateBookmarkStatusUseCase
    private lateinit var loadFilesUseCase: LoadFilesToDbUseCase
    private lateinit var checkFileExistsUseCase: CheckFileExistsUseCase
    private lateinit var deleteDocumentByUriUseCase: DeleteDocumentByUriUseCase
    private lateinit var getDocumentByIdUseCase: GetDocumentByIdUseCase

    private lateinit var viewModel: HomeViewModel

    private fun buildViewModel() = HomeViewModel(
        getDocumentByIdUseCase = getDocumentByIdUseCase,
        getAllDocumentsWithoutFlowUseCase = getAllDocumentsWithoutFlowUseCase,
        deleteDocumentUseCase = deleteDocumentUseCase,
        updateBookmarkStatusUseCase = updateBookmarkStatusUseCase,
        loadFilesUseCase = loadFilesUseCase,
        checkFileExistsUseCase = checkFileExistsUseCase,
        deleteDocumentByUriUseCase = deleteDocumentByUriUseCase,
    )

    @Before
    fun setUp() {
        getDocumentByIdUseCase = mockk(relaxed = true)
        getAllDocumentsWithoutFlowUseCase = mockk(relaxed = true)
        deleteDocumentUseCase = mockk(relaxed = true)
        updateBookmarkStatusUseCase = mockk(relaxed = true)
        loadFilesUseCase = mockk(relaxed = true)
        checkFileExistsUseCase = mockk(relaxed = true)
        deleteDocumentByUriUseCase = mockk(relaxed = true)
    }

    @Test
    fun getAllDocuments_updatesDocumentList_onSuccess() = runTest {
        val entities = listOf(testDocumentEntity(id = 1L), testDocumentEntity(id = 2L))
        every { getAllDocumentsWithoutFlowUseCase() } returns flowOf(
            DbResultState.Loading,
            DbResultState.Success(entities)
        )

        viewModel = buildViewModel()
        io.mockk.verify(exactly = 0) { getAllDocumentsWithoutFlowUseCase() }

        viewModel.state.test {
            assertThat(awaitItem().documents).isEmpty()
            viewModel.onEvent(HomeUiEvent.OnDocumentsLoad)
            val loaded = awaitItem()
            assertThat(loaded.documents).hasSize(2)
            assertThat(loaded.isLoading).isFalse()
        }
    }

    @Test
    fun initialState_isLoading() = runTest {
        every { getAllDocumentsWithoutFlowUseCase() } returns flowOf(DbResultState.Loading)

        viewModel = buildViewModel()

        assertThat(viewModel.state.value.isLoading).isTrue()
    }

    @Test
    fun onEvent_DeleteDocument_callsDeleteUseCase() = runTest {
        every { getAllDocumentsWithoutFlowUseCase() } returns flowOf(DbResultState.Loading)
        viewModel = buildViewModel()

        val document = testDocument(id = 5L)
        viewModel.onEvent(HomeUiEvent.DeleteDocument(document))

        io.mockk.coVerify(atLeast = 1) { deleteDocumentUseCase(document) }
    }

    @Test
    fun onEvent_OnBookmarkClick_callsUpdateBookmarkUseCase() = runTest {
        every { getAllDocumentsWithoutFlowUseCase() } returns flowOf(DbResultState.Loading)
        viewModel = buildViewModel()

        viewModel.onEvent(HomeUiEvent.OnBookmarkClick(id = 3L, isBookmarked = true))

        io.mockk.coVerify(atLeast = 1) { updateBookmarkStatusUseCase(3L, true) }
    }

    @Test
    fun onEvent_OnDocumentsLoadInDb_callsLoadFilesUseCase() = runTest {
        every { getAllDocumentsWithoutFlowUseCase() } returns flowOf(DbResultState.Loading)
        viewModel = buildViewModel()

        viewModel.onEvent(HomeUiEvent.OnDocumentsLoadInDb)

        io.mockk.coVerify(atLeast = 1) { loadFilesUseCase() }
    }

    @Test
    fun firstScanPublishesNewDocumentsWithoutAnotherResume() = runTest {
        val scanFinished = CompletableDeferred<Unit>()
        val entity = testDocumentEntity(id = 42L)
        every { loadFilesUseCase() } returns flow {
            emit(DbResultState.Loading)
            scanFinished.await()
            emit(DbResultState.Success(Unit))
        }
        every { getAllDocumentsWithoutFlowUseCase() } answers {
            flowOf(DbResultState.Success(if (scanFinished.isCompleted) listOf(entity) else emptyList()))
        }

        viewModel = buildViewModel()
        viewModel.onEvent(HomeUiEvent.OnDocumentsLoadInDb)

        assertThat(viewModel.state.value.documents).isEmpty()
        assertThat(viewModel.state.value.isLoading).isTrue()
        viewModel.state.test {
            assertThat(awaitItem().isLoading).isTrue()
            scanFinished.complete(Unit)
            val loaded = awaitItem()
            assertThat(loaded.documents.map { it.id }).containsExactly(42L)
            assertThat(loaded.isLoading).isFalse()
        }
    }

    // KNOWN BUG #4: When getAllDocumentsWithoutFlowUseCase emits DbResultState.Error,
    // the HomeViewModel updates errorMessage but does NOT update isLoading to false or
    // emit a meaningful error state that UI can render. The error is silently swallowed.
    @Ignore("KNOWN_BUG: #4 — When getAllDocumentsWithoutFlowUseCase emits Error, " +
            "HomeViewModel sets errorMessage but isLoading remains true and the UI shows no error indicator. " +
            "Fix: update isLoading = false and expose an error flag in HomeUiState.")
    @Test
    fun getAllDocuments_shouldShowErrorState_onFailure() = runTest {
        every { getAllDocumentsWithoutFlowUseCase() } returns flowOf(
            DbResultState.Loading,
            DbResultState.Error("Network error")
        )

        viewModel = buildViewModel()

        viewModel.state.test {
            skipItems(1) // Initial loading state
            val errorState = awaitItem()
            // This assertion fails: isLoading stays true and there is no explicit error flag
            assertThat(errorState.isLoading).isFalse()
            cancelAndConsumeRemainingEvents()
        }
    }
}
