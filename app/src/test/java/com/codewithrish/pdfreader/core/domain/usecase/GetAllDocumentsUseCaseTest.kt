package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class GetAllDocumentsUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: GetAllDocumentsUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = GetAllDocumentsUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess() = runTest {
        val entities = listOf(testDocumentEntity(id = 1L), testDocumentEntity(id = 2L))
        every { repository.getAllDocuments() } returns flowOf(entities)

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem()
            assertThat(success).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenError_onException() = runTest {
        every { repository.getAllDocuments() } throws RuntimeException("DB error")

        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val error = awaitItem()
            assertThat(error).isInstanceOf(DbResultState.Error::class.java)
            awaitComplete()
        }
    }
}
