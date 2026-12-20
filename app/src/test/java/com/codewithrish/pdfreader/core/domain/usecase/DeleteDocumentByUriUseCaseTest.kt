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

class DeleteDocumentByUriUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: DeleteDocumentByUriUseCase

    @Before
    fun setUp() {
        repository = mockk(relaxed = true)
        useCase = DeleteDocumentByUriUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess() = runTest {
        useCase("content://media/42").test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_callsRepository_deleteByUri() = runTest {
        val uri = "content://media/external/file/55"

        useCase(uri).test { cancelAndConsumeRemainingEvents() }

        coVerify(exactly = 1) { repository.deleteByUri(uri) }
    }
}
