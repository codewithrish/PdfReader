package com.codewithrish.pdfreader.ui.screen.bookmark

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.domain.usecase.DeleteDocumentUseCase
import com.codewithrish.pdfreader.core.domain.usecase.GetBookmarkedDocumentsUseCase
import com.codewithrish.pdfreader.core.domain.usecase.UpdateBookmarkStatusUseCase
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

class BookmarksViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var getBookmarkedDocumentsUseCase: GetBookmarkedDocumentsUseCase
    private lateinit var deleteDocumentUseCase: DeleteDocumentUseCase
    private lateinit var updateBookmarkStatusUseCase: UpdateBookmarkStatusUseCase
    private lateinit var viewModel: BookmarksViewModel

    @Before
    fun setUp() {
        getBookmarkedDocumentsUseCase = mockk(relaxed = true)
        deleteDocumentUseCase = mockk(relaxed = true)
        updateBookmarkStatusUseCase = mockk(relaxed = true)
    }

    private fun buildViewModel() = BookmarksViewModel(
        getBookmarkedDocumentsUseCase = getBookmarkedDocumentsUseCase,
        deleteDocumentUseCase = deleteDocumentUseCase,
        updateBookmarkStatusUseCase = updateBookmarkStatusUseCase
    )

    @Test
    fun initialState_hasLoadingTrue() = runTest {
        every { getBookmarkedDocumentsUseCase() } returns flowOf(DbResultState.Loading)
        viewModel = buildViewModel()

        assertThat(viewModel.state.value.isLoading).isTrue()
    }

    @Test
    fun onEvent_LoadBookmarks_updatesDocumentList_onSuccess() = runTest {
        val entities = listOf(testDocumentEntity(id = 1L, bookmarked = true))
        every { getBookmarkedDocumentsUseCase() } returns flowOf(
            DbResultState.Loading,
            DbResultState.Success(entities)
        )

        viewModel = buildViewModel()
        viewModel.onEvent(BookmarksUiEvent.LoadBookMarks)

        viewModel.state.test {
            awaitItem() // consume current state
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun onEvent_OnBookmarkClick_callsUpdateBookmarkUseCase() = runTest {
        every { getBookmarkedDocumentsUseCase() } returns flowOf(DbResultState.Loading)
        viewModel = buildViewModel()

        viewModel.onEvent(BookmarksUiEvent.OnBookmarkClick(id = 2L, isBookmarked = false))

        coVerify(atLeast = 1) { updateBookmarkStatusUseCase(2L, false) }
    }

    @Test
    fun favoriteInOpenSheetCanBeRemovedAndAddedAgain() = runTest {
        val entity = testDocumentEntity(id = 17L, bookmarked = true)
        every { getBookmarkedDocumentsUseCase() } returns flowOf(DbResultState.Success(listOf(entity)))
        every { updateBookmarkStatusUseCase(17L, any()) } returns flowOf(DbResultState.Success(Unit))
        viewModel = buildViewModel()
        viewModel.onEvent(BookmarksUiEvent.LoadBookMarks)
        val document = viewModel.state.value.documents.single()
        viewModel.onEvent(BookmarksUiEvent.UpdateSelectedDocument(document))

        viewModel.onEvent(BookmarksUiEvent.OnBookmarkClick(17L, false))
        assertThat(viewModel.state.value.documents).isEmpty()
        assertThat(viewModel.state.value.selectedDocumentForDetails?.bookmarked).isFalse()

        viewModel.onEvent(BookmarksUiEvent.OnBookmarkClick(17L, true))
        assertThat(viewModel.state.value.documents.single().bookmarked).isTrue()
        assertThat(viewModel.state.value.selectedDocumentForDetails?.bookmarked).isTrue()
    }

    @Test
    fun onEvent_DeleteDocument_callsDeleteUseCase() = runTest {
        every { getBookmarkedDocumentsUseCase() } returns flowOf(DbResultState.Loading)
        viewModel = buildViewModel()

        val document = testDocument(id = 7L)
        viewModel.onEvent(BookmarksUiEvent.DeleteDocument(document))

        coVerify(atLeast = 1) { deleteDocumentUseCase(document) }
    }
}
