package com.codewithrish.pdfreader.multiplatform

import com.codewithrish.pdfreader.core.pdf.PdfTool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PdfWorkspaceTest {
    private val workspace = PdfWorkspace()

    @Test
    fun exposesEveryAndroidPdfToolAcrossAllGroups() {
        assertEquals(PdfTool.entries.size, workspace.tools.size)
        assertEquals(PdfTool.entries.map { it.name }.toSet(), workspace.tools.map { it.id }.toSet())
        assertTrue(workspace.searchTools("watermark").any { it.id == "WATERMARK" })
        assertTrue(workspace.searchTools("security").isNotEmpty())
    }

    @Test
    fun pageOperationsProduceTheSameOrderingAndRotationOnEachClient() {
        assertEquals(listOf(2, 0, 0), workspace.plan("ORGANIZE", 3, "3, 1, 1").outputPages)
        assertEquals(listOf(0, 3), workspace.plan("DELETE", 4, "2-3").outputPages)
        assertEquals(listOf(3, 2), workspace.plan("EXTRACT", 4, "4-3").outputPages)
        assertEquals(listOf(0, 1, 2), workspace.plan("ROTATE", 3, "").pagesToRotate)
        assertEquals(PdfPagePlan(listOf(0, 1, 2), listOf(0, 1, 2)), workspace.plan("ROTATE", 3, ""))
        assertEquals(PdfPagePlan(listOf(0, 1, 2), listOf(1)), workspace.plan("ROTATE", 3, "2"))
        assertEquals(listOf(1), workspace.plan("ADD_FIELD", 3, "2").pagesToRotate)
    }

    @Test
    fun rejectsInvalidSelectionsBeforeAnyOutputIsWritten() {
        for ((id, pages) in listOf("DELETE" to "1-3", "ORGANIZE" to "", "EXTRACT" to "4")) {
            assertFailsWith<IllegalArgumentException> { workspace.plan(id, 3, pages) }
        }
        assertFailsWith<IllegalArgumentException> { workspace.validateFileCount(workspace.tools.first(), 1) }
        assertFailsWith<IllegalArgumentException> { workspace.validateAngle(30) }
        assertFailsWith<IllegalArgumentException> { workspace.parseMargins("10, -1, 10, 10") }
        assertFailsWith<IllegalArgumentException> { workspace.parsePercentRegion("50, 20, 40, 60") }
        assertFailsWith<IllegalArgumentException> { workspace.validateFieldName("bad.name") }
        assertFailsWith<IllegalArgumentException> { workspace.validateWorkflowSteps(listOf("ROTATE")) }
        assertFailsWith<IllegalArgumentException> { workspace.validateLanguagePair("en", "en") }
    }

    @Test
    fun sharedWorkflowCompareSummaryAndGeometryRulesMatchAndroid() {
        assertEquals(listOf("ROTATE", "WATERMARK", "PROTECT"), workspace.validateWorkflowSteps(listOf("PROTECT", "ROTATE", "WATERMARK")))
        val entries = workspace.parseFormEntries("name=Ada Lovelace\nrole = Engineer")
        assertEquals(listOf(FormFieldEntry("name", "Ada Lovelace"), FormFieldEntry("role", " Engineer")), entries)

        val rect = workspace.stampRect(600.0, 800.0, 3.0, "TOP_LEFT", watermark = false)
        assertEquals(18.0, rect.x)
        assertEquals(800.0 - 18.0 - 32.0, rect.y)

        val diff = workspace.compareTextPages(listOf("Alpha", "Same"), listOf("Beta", "Same"))
        assertTrue(diff.contains("Page 1"))
        assertTrue(diff.contains("Alpha"))
        assertTrue(diff.contains("Beta"))
        assertTrue(workspace.compareTextPages(listOf("Equal"), listOf("Equal")).contains("equal on every page"))

        val summary = workspace.summarizeText(
            "One App processes PDF documents locally on your device. PDF documents stay completely private. " +
                "Reminders support daily, weekly, and monthly schedules with subtasks.",
        )
        assertTrue(summary.contains("PDF documents"))
        assertTrue(workspace.toMarkdown(listOf("Hello")).startsWith("## Page 1"))
    }
}
