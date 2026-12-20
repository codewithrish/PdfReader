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

class GetAllDocumentsWithoutFlowUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: GetAllDocumentsWithoutFlowUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = GetAllDocumentsWithoutFlowUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withDocuments() = runTest {
        val entities = listOf(testDocumentEntity(id = 1L))
        coEvery { repository.getAllDocumentsWithoutFlow() } returns entities

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).hasSize(1)
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withEmptyList() = runTest {
        coEvery { repository.getAllDocumentsWithoutFlow() } returns emptyList()

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isEmpty()
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenError_onException() = runTest {
        coEvery { repository.getAllDocumentsWithoutFlow() } throws RuntimeException("error")

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val error = awaitItem() as DbResultState.Error
            assertThat(error.error).isNotEmpty()
            awaitComplete()
        }
    }
}
