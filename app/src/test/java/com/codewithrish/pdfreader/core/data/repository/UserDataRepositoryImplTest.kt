package com.codewithrish.pdfreader.core.data.repository

import com.codewithrish.pdfreader.core.datastore.CwrPreferencesDataSource
import com.codewithrish.pdfreader.core.model.AppLanguage
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.core.model.ThemeBrand
import com.codewithrish.pdfreader.util.testUserData
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class UserDataRepositoryImplTest {

    private lateinit var dataSource: CwrPreferencesDataSource
    private lateinit var repository: UserDataRepositoryImpl

    @Before
    fun setUp() {
        dataSource = mockk(relaxed = true)
        repository = UserDataRepositoryImpl(dataSource)
    }

    @Test
    fun userData_emitsFromDataSource() = runTest {
        val userData = testUserData(themeBrand = ThemeBrand.ANDROID)
        every { dataSource.userData } returns flowOf(userData)
        // UserDataRepositoryImpl.userData is eagerly assigned from dataSource.userData at
        // construction time, so the mock must be configured before building the repository.
        val repo = UserDataRepositoryImpl(dataSource)

        val result = repo.userData.first()

        assertThat(result.themeBrand).isEqualTo(ThemeBrand.ANDROID)
    }

    @Test
    fun setThemeBrand_delegatesToDataSource() = runTest {
        repository.setThemeBrand(ThemeBrand.ANDROID)

        coVerify(exactly = 1) { dataSource.setThemeBrand(ThemeBrand.ANDROID) }
    }

    @Test
    fun setDarkThemeConfig_delegatesToDataSource() = runTest {
        repository.setDarkThemeConfig(DarkThemeConfig.DARK)

        coVerify(exactly = 1) { dataSource.setDarkThemeConfig(DarkThemeConfig.DARK) }
    }

    @Test
    fun setDynamicColorPreference_delegatesToDataSource() = runTest {
        repository.setDynamicColorPreference(true)

        coVerify(exactly = 1) { dataSource.setDynamicColorPreference(true) }
    }

    @Test
    fun setAppLanguage_delegatesToDataSource() = runTest {
        repository.setAppLanguage(AppLanguage.HINDI)

        coVerify(exactly = 1) { dataSource.setAppLanguage(AppLanguage.HINDI) }
    }

    @Test
    fun setShouldHideOnboarding_delegatesToDataSource() = runTest {
        repository.setShouldHideOnboarding(true)

        coVerify(exactly = 1) { dataSource.setShouldHideOnboarding(true) }
    }
}
