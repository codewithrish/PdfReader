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

class GetDocumentByIdAsFlowUseCaseTest {

    private lateinit var repository: DocumentsRepository
    private lateinit var useCase: GetDocumentByIdAsFlowUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = GetDocumentByIdAsFlowUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_withDocumentFlow() = runTest {
        val entity = testDocumentEntity(id = 3L)
        every { repository.getDocumentByIdAsFlow(3L) } returns flowOf(entity)

        useCase(3L).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isNotNull()
            awaitComplete()
        }
    }
}
