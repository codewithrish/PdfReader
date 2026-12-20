package com.codewithrish.pdfreader.ui.screen.bookmark

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import com.codewithrish.pdfreader.util.androidtest.DocumentAndroidTestFixtures.bookmarksStateWithDocuments
import com.codewithrish.pdfreader.util.androidtest.DocumentAndroidTestFixtures.emptyBookmarksState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookmarksScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setBookmarksContent(state: BookmarksUiState) {
        composeTestRule.setContent {
            PdfReaderTheme {
                BookmarksScreen(
                    state = state,
                    onEvent = {},
                    onDocumentClick = {},
                )
            }
        }
    }

    @Test
    fun bookmarksScreen_showsBookmarkedDocument() {
        setBookmarksContent(bookmarksStateWithDocuments())
        composeTestRule.onNodeWithText("bookmarked.pdf").assertIsDisplayed()
    }

    @Test
    fun searchFiltersPdfsAndClearRestoresTheList() {
        setBookmarksContent(bookmarksStateWithDocuments())

        composeTestRule.onNodeWithContentDescription("Search bookmarks").performClick()
        val searchField = composeTestRule.onNode(hasSetTextAction())
        searchField.performTextReplacement("BOOKMARKED")
        composeTestRule.onNodeWithText("bookmarked.pdf").assertIsDisplayed()

        searchField.performTextReplacement("no match")
        composeTestRule.onNodeWithText("bookmarked.pdf").assertDoesNotExist()
        composeTestRule.onNodeWithText("No documents match your search").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Clear search").performClick()
        composeTestRule.onNodeWithText("bookmarked.pdf").assertIsDisplayed()
    }
}
