package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.PdfOperationsRepository
import com.codewithrish.pdfreader.util.testDocument
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class SplitPdfUseCaseTest {

    private lateinit var repository: PdfOperationsRepository
    private lateinit var useCase: SplitPdfUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = SplitPdfUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_onSplit() = runTest {
        val document = testDocument(id = 1L)
        val splitEntities = listOf(testDocumentEntity(id = 2L), testDocumentEntity(id = 3L))
        coEvery { repository.splitPdf(document, listOf(0, 1)) } returns splitEntities

        useCase(document, listOf(0, 1)).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).hasSize(2)
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenError_whenRepositoryThrows() = runTest {
        val document = testDocument(id = 1L)
        coEvery { repository.splitPdf(document, any()) } throws RuntimeException("split failed")

        useCase(document, listOf(0)).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Error::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_passesCorrectParams_toRepository() = runTest {
        val document = testDocument(id = 5L)
        val selectedPages = listOf(1, 3, 5)
        coEvery { repository.splitPdf(document, selectedPages) } returns emptyList()

        useCase(document, selectedPages).test { cancelAndConsumeRemainingEvents() }

        coVerify(exactly = 1) { repository.splitPdf(document, selectedPages) }
    }
}
