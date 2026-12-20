package com.codewithrish.pdfreader.core.datastore

import androidx.datastore.core.DataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.core.model.AppLanguage
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.core.model.ThemeBrand
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CwrPreferencesDataSourceTest {

    @get:Rule
    val tmpFolder: TemporaryFolder = TemporaryFolder.builder().assureDeletion().build()

    private fun preferencesTest(block: suspend (CwrPreferencesDataSource) -> Unit) = runTest {
        val dataStore = DataStoreFactory.create(
            serializer = UserPreferencesSerializer(),
            produceFile = { tmpFolder.root.resolve("user_prefs_test.pb") },
            scope = backgroundScope,
        )
        block(CwrPreferencesDataSource(dataStore))
    }

    @Test
    fun getPreferences_returnsDefaultValues_initially() = preferencesTest { dataSource ->
        val userData = dataSource.userData.first()

        assertThat(userData.themeBrand).isEqualTo(ThemeBrand.DEFAULT)
        assertThat(userData.darkThemeConfig).isEqualTo(DarkThemeConfig.DARK)
        assertThat(userData.useDynamicColor).isFalse()
        assertThat(userData.appLanguage).isEqualTo(AppLanguage.ENGLISH)
    }

    @Test
    fun setThemeBrand_persistsAndEmits() = preferencesTest { dataSource ->
        dataSource.setThemeBrand(ThemeBrand.ANDROID)

        val userData = dataSource.userData.first()
        assertThat(userData.themeBrand).isEqualTo(ThemeBrand.ANDROID)
    }

    @Test
    fun setDarkThemeConfig_persistsAndEmits() = preferencesTest { dataSource ->
        dataSource.setDarkThemeConfig(DarkThemeConfig.DARK)

        val userData = dataSource.userData.first()
        assertThat(userData.darkThemeConfig).isEqualTo(DarkThemeConfig.DARK)
    }

    @Test
    fun setDarkThemeConfig_light_persistsAndEmits() = preferencesTest { dataSource ->
        dataSource.setDarkThemeConfig(DarkThemeConfig.LIGHT)

        val userData = dataSource.userData.first()
        assertThat(userData.darkThemeConfig).isEqualTo(DarkThemeConfig.LIGHT)
    }

    @Test
    fun setAppLanguage_hindi_persistsAndEmits() = preferencesTest { dataSource ->
        dataSource.setAppLanguage(AppLanguage.HINDI)

        val userData = dataSource.userData.first()
        assertThat(userData.appLanguage).isEqualTo(AppLanguage.HINDI)
    }

    @Test
    fun setDynamicColorPreference_persistsAndEmits() = preferencesTest { dataSource ->
        dataSource.setDynamicColorPreference(true)

        val userData = dataSource.userData.first()
        assertThat(userData.useDynamicColor).isTrue()
    }
}
