package com.codewithrish.pdfreader.ui.screen.tools

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolsListTest {
    @get:Rule
    val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = context.getSharedPreferences("tools_catalog_instrumentation", Context.MODE_PRIVATE)

    @Before
    fun clearTestPins() {
        preferences.edit().clear().commit()
    }

    @Test
    fun dailyToolsOpenDirectly() {
        var opened: PdfTool? = null
        var oneSendOpened = false
        compose.setContent {
            PdfReaderTheme {
                ToolsList(onToolClick = { opened = it }, onOneSend = { oneSendOpened = true }, toolPreferences = preferences)
            }
        }

        compose.onNodeWithText(context.getString(R.string.catalog_daily)).assertIsDisplayed()
        compose.onNodeWithTag("DAILY/COMPRESS").performClick()
        compose.runOnIdle { assertEquals(PdfTool.COMPRESS, opened) }
        compose.onNodeWithTag("tools_catalog").performScrollToNode(hasTestTag("DAILY/ONE_SEND"))
        compose.onNodeWithTag("DAILY/ONE_SEND").performClick()
        compose.runOnIdle { assertTrue(oneSendOpened) }
    }

    @Test
    fun englishAndHindiSearchOpenTheSameTool() {
        var opened: PdfTool? = null
        compose.setContent {
            PdfReaderTheme { ToolsList(onToolClick = { opened = it }, toolPreferences = preferences) }
        }
        compose.onNodeWithContentDescription(context.getString(R.string.search_tools)).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Excel")
        compose.onNodeWithTag("CONVERT_TO/EXCEL").performClick()
        compose.runOnIdle { assertEquals(PdfTool.EXCEL, opened) }
        compose.onNode(hasSetTextAction()).performTextReplacement("एक्सेल")
        compose.onNodeWithTag("CONVERT_TO/EXCEL").performClick()
        compose.runOnIdle { assertEquals(PdfTool.EXCEL, opened) }
    }

    @Test
    fun pinAddsToDailyImmediatelyAndUnpinKeepsTheCategoryEntry() {
        compose.setContent {
            PdfReaderTheme { ToolsList(onToolClick = {}, toolPreferences = preferences) }
        }
        val title = context.getString(R.string.tool_label_excel)
        compose.onNodeWithTag("tools_catalog").performScrollToNode(hasTestTag("CONVERT_TO/EXCEL"))
        compose.onNode(
            hasContentDescription(context.getString(R.string.pin_tool, title)) and
                hasAnyAncestor(hasTestTag("CONVERT_TO/EXCEL")),
        ).performClick()
        compose.onNodeWithTag("tools_catalog").performScrollToNode(hasTestTag("DAILY/EXCEL"))
        compose.onNode(
            hasContentDescription(context.getString(R.string.unpin_tool, title)) and
                hasAnyAncestor(hasTestTag("DAILY/EXCEL")),
        ).performClick()
        compose.onNodeWithTag("DAILY/EXCEL").assertDoesNotExist()
        compose.onNodeWithTag("tools_catalog").performScrollToNode(hasTestTag("CONVERT_TO/EXCEL"))
        compose.onNodeWithTag("CONVERT_TO/EXCEL").assertIsDisplayed()
        compose.runOnIdle { assertEquals("", preferences.getString("pinned", null)) }
    }
}
