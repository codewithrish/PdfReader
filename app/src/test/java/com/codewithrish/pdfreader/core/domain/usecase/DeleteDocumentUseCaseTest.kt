package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.util.testDocument
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DeleteDocumentUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: DeleteDocumentUseCase

    @Before
    fun setUp() {
        repository = mockk(relaxed = true)
        useCase = DeleteDocumentUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess() = runTest {
        val document = testDocument(id = 5L)

        useCase(document).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_callsRepository_delete_withCorrectId() = runTest {
        val document = testDocument(id = 10L)

        useCase(document).test {
            cancelAndConsumeRemainingEvents()
        }

        coVerify(exactly = 1) { repository.delete(10L) }
    }
}
