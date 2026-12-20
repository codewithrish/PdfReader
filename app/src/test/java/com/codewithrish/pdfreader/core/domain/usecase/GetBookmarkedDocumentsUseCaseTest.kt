package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class GetBookmarkedDocumentsUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: GetBookmarkedDocumentsUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = GetBookmarkedDocumentsUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withBookmarkedDocuments() = runTest {
        val bookmarked = listOf(testDocumentEntity(id = 1L, bookmarked = true))
        coEvery { repository.getBookmarkedDocuments() } returns bookmarked

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).hasSize(1)
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withEmptyList_whenNoBookmarks() = runTest {
        coEvery { repository.getBookmarkedDocuments() } returns emptyList()

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isEmpty()
            awaitComplete()
        }
    }
}
