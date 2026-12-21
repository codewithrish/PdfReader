package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import com.codewithrish.pdfreader.core.pdf.PdfTool
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersonalizedHomeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun firstRunOffersTheQuickActionsWithoutShowingAFileList() {
        var shortcut: String? = null
        compose.setContent {
            PdfReaderTheme {
                PersonalizedHome(HomeUsage(), emptyList(), {}, {}, { shortcut = it })
            }
        }
        compose.onNodeWithText("Quick actions").assertIsDisplayed()
        compose.onNodeWithText("Scan").assertIsDisplayed()
        compose.onNodeWithText("Photo to PDF").assertIsDisplayed()
        compose.onNodeWithText("Merge PDFs").assertIsDisplayed()
        compose.onNodeWithText("Recently opened").assertDoesNotExist()
        compose.onNodeWithText("Compress to a target KB").performClick()
        compose.runOnIdle { assertEquals(toolShortcut(PdfTool.COMPRESS), shortcut) }
    }
}
