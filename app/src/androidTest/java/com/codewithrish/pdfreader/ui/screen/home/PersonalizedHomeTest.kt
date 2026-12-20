package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersonalizedHomeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun firstRunOffersLibraryWithoutShowingAFileList() {
        var browsed = false
        compose.setContent {
            PdfReaderTheme {
                PersonalizedHome(HomeUsage(), emptyList(), { browsed = true }, {}, {})
            }
        }
        compose.onNodeWithText("Welcome to One App").assertIsDisplayed()
        compose.onNodeWithText("Library").assertDoesNotExist()
        compose.onNodeWithText("Browse files").performClick()
        compose.runOnIdle { assertTrue(browsed) }
    }
}
