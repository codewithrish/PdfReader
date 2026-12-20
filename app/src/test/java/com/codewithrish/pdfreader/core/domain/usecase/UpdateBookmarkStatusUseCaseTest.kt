package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class UpdateBookmarkStatusUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: UpdateBookmarkStatusUseCase

    @Before
    fun setUp() {
        repository = mockk(relaxed = true)
        useCase = UpdateBookmarkStatusUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess() = runTest {
        useCase(3L, true).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_callsRepository_withCorrectParams() = runTest {
        useCase(7L, false).test { cancelAndConsumeRemainingEvents() }

        // The use case delegates to updateBookmark (not updateBookmarkStatus)
        coVerify(exactly = 1) { repository.updateBookmark(7L, false) }
    }
}
