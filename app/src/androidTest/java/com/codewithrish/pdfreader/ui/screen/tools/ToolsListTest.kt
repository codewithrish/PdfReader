package com.codewithrish.pdfreader.ui.screen.tools

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolsListTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun catalogRendersAndExcelSearchOpensTheExcelTool() {
        var selected: PdfTool? = null
        compose.setContent { PdfReaderTheme { ToolsList(onToolClick = { selected = it }) } }

        compose.onNodeWithText("Merge PDF").assertIsDisplayed()
        compose.onNodeWithContentDescription("Search tools").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Excel")
        compose.onNodeWithText("Excel to PDF").performClick()
        compose.runOnIdle { assertEquals(PdfTool.EXCEL, selected) }
    }
}
