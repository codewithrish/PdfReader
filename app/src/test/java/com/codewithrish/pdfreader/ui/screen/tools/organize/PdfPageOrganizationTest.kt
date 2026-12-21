package com.codewithrish.pdfreader.ui.screen.tools.organize

import com.codewithrish.pdfreader.core.pdf.PdfPageEdit
import com.codewithrish.pdfreader.core.pdf.PdfPageOrganization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageOrganizationTest {
    @Test
    fun editsFollowTheSourcePageThroughReorderingAndExtraction() {
        val ordered = PdfPageOrganization.fromPageCount(4)
            .move(3, 0)
            .rotate(3)
            .remove(1)
        assertEquals(listOf(PdfPageEdit(3, 90), PdfPageEdit(0), PdfPageEdit(2)), ordered.outputPages)

        val extract = ordered.copy(extractMode = true).toggleExtracted(2).toggleExtracted(3)
        assertEquals(listOf(PdfPageEdit(3, 90), PdfPageEdit(2)), extract.outputPages)
        assertEquals(listOf(PdfPageEdit(2)), extract.toggleExtracted(3).outputPages)
    }

    @Test
    fun lastPageStaysAndRotationWraps() {
        val initial = PdfPageOrganization.fromPageCount(1)
        assertEquals(initial, initial.remove(0))
        assertEquals(initial, initial.move(0, 1))
        assertEquals(initial, initial.rotate(0).rotate(0).rotate(0).rotate(0))
        assertTrue(initial.copy(extractMode = true).toggleExtracted(99).outputPages.isEmpty())
    }
}
