package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.FileRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class LoadFilesToDbUseCaseTest {

    private lateinit var repository: FileRepository
    private lateinit var useCase: LoadFilesToDbUseCase

    @Before
    fun setUp() {
        repository = mockk(relaxed = true)
        useCase = LoadFilesToDbUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess() = runTest {
        useCase().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Success::class.java)
            awaitComplete()
        }
    }

    @Test
    fun invoke_callsRepository_loadAllFilesToDatabase() = runTest {
        useCase().test { cancelAndConsumeRemainingEvents() }

        coVerify(exactly = 1) { repository.loadAllFilesToDatabase() }
    }

    @Test
    fun invoke_emitsLoading_thenError_onException() = runTest {
        val failRepo = mockk<FileRepository> {
            io.mockk.coEvery { loadAllFilesToDatabase() } throws RuntimeException("storage error")
        }
        LoadFilesToDbUseCase(failRepo)().test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            assertThat(awaitItem()).isInstanceOf(DbResultState.Error::class.java)
            awaitComplete()
        }
    }
}
