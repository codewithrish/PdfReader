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

class GetDocumentByIdUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: GetDocumentByIdUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = GetDocumentByIdUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_whenFound() = runTest {
        val entity = testDocumentEntity(id = 7L)
        coEvery { repository.getDocumentById(7L) } returns entity

        useCase(7L).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data?.id).isEqualTo(7L)
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withNullData_whenNotFound() = runTest {
        coEvery { repository.getDocumentById(999L) } returns null

        useCase(999L).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isNull()
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenError_onException() = runTest {
        coEvery { repository.getDocumentById(any()) } throws RuntimeException("DB error")

        useCase(1L).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Error::class.java)
            awaitComplete()
        }
    }
}
