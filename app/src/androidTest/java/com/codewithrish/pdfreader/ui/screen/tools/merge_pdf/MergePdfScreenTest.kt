package com.codewithrish.pdfreader.ui.screen.tools.merge_pdf

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MergePdfScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun mergePdfScreen_rendersWithoutCrash_withDefaultState() {
        composeTestRule.setContent {
            PdfReaderTheme {
                MergePdfScreen(
                    state = MergePdfUiState(),
                    onEvent = {},
                    goBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
