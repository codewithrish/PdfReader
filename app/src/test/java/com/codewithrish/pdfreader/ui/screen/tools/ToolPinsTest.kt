package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ToolPinsTest {
    @Test
    fun storedPinsKeepOrderAndIgnoreDuplicatesAndRetiredTools() {
        assertThat(readToolPins("MERGE,REMOVED,ROTATE,MERGE,,EXCEL"))
            .containsExactly(PdfTool.MERGE, PdfTool.ROTATE, PdfTool.EXCEL).inOrder()
    }

    @Test
    fun addingAndRemovingAPinPreservesOtherTools() {
        val starting = readToolPins("MERGE,ROTATE")
        val pinned = toggleToolPin(starting, PdfTool.EXCEL)
        assertThat(pinned).containsExactly(PdfTool.EXCEL, PdfTool.MERGE, PdfTool.ROTATE).inOrder()
        assertThat(toggleToolPin(pinned, PdfTool.MERGE))
            .containsExactly(PdfTool.EXCEL, PdfTool.ROTATE).inOrder()
        assertThat(readToolPins(null)).isEmpty()
    }
}
