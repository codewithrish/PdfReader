package com.codewithrish.pdfreader.ui.screen.home

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeUsageTest {
    @Test
    fun frequentFeaturesRankFirstAndBookmarksAlwaysStayAvailable() {
        val merge = toolShortcut(PdfTool.MERGE)
        val rotate = toolShortcut(PdfTool.ROTATE)
        val usage = HomeUsage().recordAction(rotate).recordAction(merge).recordAction(merge)
            .recordAction(toolShortcut(PdfTool.IMAGE)).recordAction(toolShortcut(PdfTool.SPLIT))
        assertThat(usage.shortcuts().first()).isEqualTo(merge)
        assertThat(usage.shortcuts()).containsAtLeastElementsIn(HomeShortcut.entries.map { it.id })
    }

    @Test
    fun recentFilesAreDeduplicatedAndBounded() {
        val usage = (1L..30L).fold(HomeUsage()) { current, id -> current.recordDocument(id) }.recordDocument(26)
        assertThat(usage.recent).hasSize(12)
        assertThat(usage.recent.take(2)).containsExactly(26L, 30L).inOrder()
        assertThat(usage.recent.distinct()).hasSize(12)
    }
}
