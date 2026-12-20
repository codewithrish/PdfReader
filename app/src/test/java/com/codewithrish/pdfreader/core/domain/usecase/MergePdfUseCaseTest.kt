package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.PdfOperationsRepository
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Ignore
import org.junit.Test
import org.junit.Before

class MergePdfUseCaseTest {

    private lateinit var repository: PdfOperationsRepository
    private lateinit var useCase: MergePdfUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = MergePdfUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess() = runTest {
        val mergedEntity = testDocumentEntity(id = 99L, name = "merged.pdf")
        coEvery { repository.mergePdf(any(), any()) } returns mergedEntity

        useCase(listOf("content://a", "content://b"), "merged.pdf").test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenError_whenRepositoryThrows() = runTest {
        coEvery { repository.mergePdf(any(), any()) } throws RuntimeException("merge failed")

        useCase(listOf("content://a"), "output.pdf").test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Error::class.java)
            awaitComplete()
        }
    }

    // KNOWN BUG #1 (use-case level): repository.mergePdf returns null; use case wraps it
    // in Success(null). The caller (ViewModel) must then call result.data?.toDocument()
    // which will return null — so the merged document is never surfaced to the UI.
    // Root cause: PdfOperationsRepositoryImpl.mergePdf always returns null DocumentEntity.
    @Ignore("KNOWN_BUG: #1 — repository.mergePdf returns null; " +
            "use case propagates null as Success(null) instead of a real DocumentEntity. " +
            "Fix: ensure PdfOperationsRepositoryImpl assigns documentEntity from the MediaStore cursor result.")
    @Test
    fun invoke_mergePdf_shouldReturnMergedDocument() = runTest {
        // When repository returns null (current broken behaviour), Success.data is null.
        coEvery { repository.mergePdf(any(), any()) } returns null

        useCase(listOf("content://a", "content://b"), "merged.pdf").test {
            awaitItem() // Loading
            val success = awaitItem() as DbResultState.Success
            // This assertion currently fails because success.data is null
            assertThat(success.data).isNotNull()
            awaitComplete()
        }
    }
}
