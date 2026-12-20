package com.codewithrish.pdfreader.ui.screen.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun settingsScreen_rendersWithoutCrash() {
        composeTestRule.setContent {
            PdfReaderTheme {
                SettingsScreen(
                    state = SettingsUiState(),
                    onEvent = {},
                    goToThemeSettings = {},
                    goToLanguageSettings = {},
                )
            }
        }

        // If we reach here, SettingsScreen rendered without crashing
        composeTestRule.waitForIdle()
    }
}
