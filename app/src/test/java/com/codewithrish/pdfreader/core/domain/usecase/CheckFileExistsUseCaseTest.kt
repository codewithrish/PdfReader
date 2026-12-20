package com.codewithrish.pdfreader.core.domain.usecase

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.data.repository.FileRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class CheckFileExistsUseCaseTest {

    private lateinit var repository: FileRepository
    private lateinit var useCase: CheckFileExistsUseCase

    @Before
    fun setUp() {
        repository = mockk()
        useCase = CheckFileExistsUseCase(repository)
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_true_whenFileExists() = runTest {
        val uri = "content://media/external/file/1"
        coEvery { repository.checkFileExists(uri) } returns true

        useCase(uri).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isTrue()
            awaitComplete()
        }
    }

    @Test
    fun invoke_emitsLoading_thenSuccess_false_whenFileNotFound() = runTest {
        val uri = "content://media/external/file/999"
        coEvery { repository.checkFileExists(uri) } returns false

        useCase(uri).test {
            assertThat(awaitItem()).isEqualTo(DbResultState.Loading)
            val success = awaitItem() as DbResultState.Success
            assertThat(success.data).isFalse()
            awaitComplete()
        }
    }
}
