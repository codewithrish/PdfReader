package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.core.pdf.PdfTool
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolsCatalogTest {
    @Test
    fun catalogKeepsAllExistingPdfToolsAndTheRequiredCategoryOrder() {
        val groups = catalogToolsBySection(emptySet())
        assertEquals(
            listOf("DAILY", "ORGANIZE", "CONVERT_TO", "CONVERT_FROM", "EDIT", "SECURITY", "OPTIMIZE", "KAJU"),
            groups.keys.map { it.name },
        )
        assertEquals(PdfTool.entries.toSet(), groups.values.flatten().mapNotNull(CatalogTool::pdf).toSet())
    }

    @Test
    fun pinsFollowTheSixDailyToolsWithoutRemovingCategoryEntries() {
        val groups = catalogToolsBySection(setOf("MERGE", "EXCEL", "ONE_SEND"))
        assertEquals(
            listOf("COMPRESS", "RESIZE", "MERGE", "SCAN", "FORM_PACK", "ONE_SEND", "EXCEL"),
            groups.getValue(CatalogSection.DAILY).map(CatalogTool::id),
        )
        assertEquals(PdfTool.EXCEL, groups.getValue(CatalogSection.CONVERT_TO).first { it.id == "EXCEL" }.pdf)
    }

    @Test
    fun searchDoesNotRepeatToolsWithTwoCatalogPlacements() {
        val groups = catalogToolsBySection(setOf("MERGE")) { it.pdf == PdfTool.MERGE }
        assertEquals(listOf("MERGE"), groups.values.flatten().map(CatalogTool::id))
    }
}
