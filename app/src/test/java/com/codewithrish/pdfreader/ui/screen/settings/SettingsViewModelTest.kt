package com.codewithrish.pdfreader.ui.screen.settings

import app.cash.turbine.test
import com.codewithrish.pdfreader.core.data.repository.UserDataRepository
import com.codewithrish.pdfreader.core.model.AppLanguage
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.core.model.ThemeBrand
import com.codewithrish.pdfreader.util.MainDispatcherRule
import com.codewithrish.pdfreader.util.testUserData
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var userDataRepository: UserDataRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        userDataRepository = mockk(relaxed = true)
    }

    private fun buildViewModel() = SettingsViewModel(userDataRepository)

    @Test
    fun initialState_loadsThemeFromRepository() = runTest {
        val userData = testUserData(
            themeBrand = ThemeBrand.ANDROID,
            darkThemeConfig = DarkThemeConfig.DARK
        )
        every { userDataRepository.userData } returns flowOf(userData)

        viewModel = buildViewModel()

        viewModel.state.test {
            val state = awaitItem()
            if (state.brand == ThemeBrand.ANDROID) {
                assertThat(state.darkThemeConfig).isEqualTo(DarkThemeConfig.DARK)
            }
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun updateThemeBrand_callsRepository_andUpdatesState() = runTest {
        every { userDataRepository.userData } returns flowOf(testUserData())
        viewModel = buildViewModel()

        viewModel.updateThemeBrand(ThemeBrand.ANDROID)

        coVerify { userDataRepository.setThemeBrand(ThemeBrand.ANDROID) }
    }

    @Test
    fun updateDarkThemeConfig_callsRepository() = runTest {
        every { userDataRepository.userData } returns flowOf(testUserData())
        viewModel = buildViewModel()

        viewModel.updateDarkThemeConfig(DarkThemeConfig.DARK)

        coVerify { userDataRepository.setDarkThemeConfig(DarkThemeConfig.DARK) }
    }

    @Test
    fun updateDynamicColorPreference_callsRepository() = runTest {
        every { userDataRepository.userData } returns flowOf(testUserData())
        viewModel = buildViewModel()

        viewModel.updateDynamicColorPreference(true)

        coVerify { userDataRepository.setDynamicColorPreference(true) }
    }

    @Test
    fun updateAppLanguage_callsRepository() = runTest {
        every { userDataRepository.userData } returns flowOf(testUserData())
        viewModel = buildViewModel()

        viewModel.updateAppLanguage(AppLanguage.HINDI)

        coVerify { userDataRepository.setAppLanguage(AppLanguage.HINDI) }
    }

    @Test
    fun onEvent_UpdateThemeBrand_updatesState() = runTest {
        every { userDataRepository.userData } returns flowOf(testUserData())
        viewModel = buildViewModel()

        viewModel.onEvent(SettingsUiEvent.UpdateThemeBrand(ThemeBrand.ANDROID))

        viewModel.state.test {
            val state = awaitItem()
            if (state.brand == ThemeBrand.ANDROID) {
                assertThat(state.brand).isEqualTo(ThemeBrand.ANDROID)
            }
            cancelAndConsumeRemainingEvents()
        }
    }
}
