package com.codewithrish.pdfreader.ui.screen.home

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import com.codewithrish.pdfreader.util.androidtest.DocumentAndroidTestFixtures.homeStateWithDocuments
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI tests for [HomeScreen].
 *
 * These tests use fake state objects instead of a real ViewModel to keep tests
 * hermetic and fast. The state is passed directly as a [HomeUiState].
 */
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun homeScreen_showsDocumentName_whenDocumentsExist() {
        val state = homeStateWithDocuments()

        composeTestRule.setContent {
            PdfReaderTheme {
                HomeScreen(
                    state = state,
                    onEvent = {},
                    onDocumentClick = {},
                )
            }
        }

        composeTestRule.onNodeWithText("test.pdf").assertIsDisplayed()
    }

    @Test
    fun searchFiltersPdfsAndClearRestoresTheList() {
        composeTestRule.setContent {
            PdfReaderTheme {
                HomeScreen(homeStateWithDocuments(), {}, {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Search documents").performClick()
        val searchField = composeTestRule.onNode(hasSetTextAction())
        searchField.performTextReplacement("TEST")
        composeTestRule.onNodeWithText("test.pdf").assertIsDisplayed()

        searchField.performTextReplacement("no match")
        composeTestRule.onNodeWithText("test.pdf").assertDoesNotExist()
        composeTestRule.onNodeWithText("No documents match your search").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Clear search").performClick()
        composeTestRule.onNodeWithText("test.pdf").assertIsDisplayed()
    }

    @Test
    fun libraryGroupsAndOpensOfficeDocuments() {
        val base = homeStateWithDocuments().documents.single()
        val spreadsheet = base.copy(id = 7, name = "Budget.xlsx", mimeType = "application/octet-stream")
        val word = base.copy(id = 8, name = "Notes.doc", mimeType = "application/msword")
        var opened: Long? = null
        composeTestRule.setContent {
            PdfReaderTheme {
                HomeScreen(homeStateWithDocuments(listOf(base, spreadsheet, word)), {}, { opened = it.id })
            }
        }

        composeTestRule
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .performScrollToNode(hasText("Spreadsheets 1"))
        composeTestRule.onNodeWithText("Spreadsheets 1").performClick()
        composeTestRule.onNodeWithText("test.pdf").assertDoesNotExist()
        composeTestRule.onNodeWithText("Budget.xlsx").performClick()
        composeTestRule.runOnIdle { assertEquals(7L, opened) }
    }

    @Test
    fun voiceSearchOpensTheSameResultsAsTyping() {
        var requestCode = 0
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                code: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, (input as Intent).action)
                requestCode = code
            }
        }
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                PdfReaderTheme {
                    HomeScreen(homeStateWithDocuments(), {}, {})
                }
            }
        }

        composeTestRule.onNodeWithContentDescription("Voice search").performClick()
        composeTestRule.runOnIdle {
            val result = Intent().putStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS,
                arrayListOf("TEST"),
            )
            registry.dispatchResult(requestCode, Activity.RESULT_OK, result)
        }

        composeTestRule.onNodeWithText("TEST").assertIsDisplayed()
        composeTestRule.onNodeWithText("test.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Close search").assertIsDisplayed()
    }
}
