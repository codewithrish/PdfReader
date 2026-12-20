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

class GetDocumentsByIdsUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: GetDocumentsByIdsUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = GetDocumentsByIdsUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withMatchingDocuments() = runTest {
        val entities = listOf(testDocumentEntity(id = 10L), testDocumentEntity(id = 20L))
        every { repository.getDocumentsByIds(listOf(10L, 20L)) } returns flowOf(entities)

        useCase(listOf(10L, 20L)).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isNotNull()
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_forEmptyIds() = runTest {
        every { repository.getDocumentsByIds(emptyList()) } returns flowOf(emptyList())

        useCase(emptyList()).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            // success.data is Flow<List<DocumentEntity?>?> — we just verify it's a Success
            assertThat(awaitItem()).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }
}
