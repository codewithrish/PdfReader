package com.codewithrish.pdfreader.ui.screen.tools.split_pdf

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SplitPdfScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun splitPdfScreen_rendersWithoutCrash_withDefaultState() {
        composeTestRule.setContent {
            PdfReaderTheme {
                SplitPdfScreen(
                    state = SplitPdfUiState(isLoading = false, document = null),
                    onEvent = {},
                    goBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
