package com.codewithrish.pdfreader

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.data.repository.UserDataRepository
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.core.model.ThemeBrand
import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.codewithrish.pdfreader.util.testUserData
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class MainViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun buildViewModel(userData: UserDataRepository): MainViewModel =
        MainViewModel(userData)

    @Test
    fun uiState_isLoading_initially_beforeDataEmits() = runTest {
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns emptyFlow()
        val viewModel = buildViewModel(repo)

        // With WhileSubscribed, initial value is Loading until subscription starts
        viewModel.uiState.test {
            assertThat(awaitItem()).isEqualTo(MainUiState.Loading)
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun uiState_isSuccess_whenUserDataEmits() = runTest {
        val userData = testUserData(themeBrand = ThemeBrand.DEFAULT)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            // initial Loading, then Success once upstream emits
            val first = awaitItem()
            if (first is MainUiState.Loading) {
                assertThat(awaitItem()).isInstanceOf(MainUiState.Success::class.java)
            } else {
                assertThat(first).isInstanceOf(MainUiState.Success::class.java)
            }
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun shouldUseAndroidTheme_returnsTrue_whenAndroidTheme() = runTest {
        val userData = testUserData(themeBrand = ThemeBrand.ANDROID)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            val state = awaitItem().let {
                if (it is MainUiState.Loading) awaitItem() else it
            } as MainUiState.Success
            assertThat(state.shouldUseAndroidTheme).isTrue()
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun shouldUseAndroidTheme_returnsFalse_whenDefaultTheme() = runTest {
        val userData = testUserData(themeBrand = ThemeBrand.DEFAULT)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            val state = awaitItem().let {
                if (it is MainUiState.Loading) awaitItem() else it
            } as MainUiState.Success
            assertThat(state.shouldUseAndroidTheme).isFalse()
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun shouldUseDarkTheme_returnsTrue_whenDarkConfig() = runTest {
        val userData = testUserData(darkThemeConfig = DarkThemeConfig.DARK)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            val state = awaitItem().let {
                if (it is MainUiState.Loading) awaitItem() else it
            } as MainUiState.Success
            assertThat(state.shouldUseDarkTheme(isSystemDarkTheme = false)).isTrue()
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun shouldUseDarkTheme_returnsFalse_whenLightConfig() = runTest {
        val userData = testUserData(darkThemeConfig = DarkThemeConfig.LIGHT)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            val state = awaitItem().let {
                if (it is MainUiState.Loading) awaitItem() else it
            } as MainUiState.Success
            assertThat(state.shouldUseDarkTheme(isSystemDarkTheme = true)).isFalse()
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun shouldUseDarkTheme_followsSystem_whenFollowSystemConfig() = runTest {
        val userData = testUserData(darkThemeConfig = DarkThemeConfig.FOLLOW_SYSTEM)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            val state = awaitItem().let {
                if (it is MainUiState.Loading) awaitItem() else it
            } as MainUiState.Success
            assertThat(state.shouldUseDarkTheme(isSystemDarkTheme = true)).isTrue()
            assertThat(state.shouldUseDarkTheme(isSystemDarkTheme = false)).isFalse()
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun shouldDisableDynamicTheming_returnsFalse_whenDynamicColorEnabled() = runTest {
        val userData = testUserData(useDynamicColor = true)
        val repo = mockk<UserDataRepository>()
        every { repo.userData } returns flowOf(userData)
        val viewModel = buildViewModel(repo)

        viewModel.uiState.test {
            val state = awaitItem().let {
                if (it is MainUiState.Loading) awaitItem() else it
            } as MainUiState.Success
            assertThat(state.shouldDisableDynamicTheming).isFalse()
            cancelAndConsumeRemainingEvents()
        }
    }
}
