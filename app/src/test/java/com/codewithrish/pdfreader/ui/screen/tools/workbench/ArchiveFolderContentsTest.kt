package com.codewithrish.pdfreader.ui.screen.tools.workbench

import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveFolderContentsTest {
    @Test
    fun listsImplicitAndExplicitFoldersWithoutDuplicatingThem() {
        val paths = listOf("page-3.pdf", "images/page-1.jpg", "images/", "images/nested/page-2.jpg", "empty/")
        assertEquals(
            listOf(ArchiveItem("images/", true), ArchiveItem("empty/", true), ArchiveItem("page-3.pdf", false)),
            archiveFolderContents(paths, ""),
        )
        assertEquals(
            listOf(ArchiveItem("images/nested/", true), ArchiveItem("images/page-1.jpg", false)),
            archiveFolderContents(paths, "images/"),
        )
        assertEquals(emptyList<ArchiveItem>(), archiveFolderContents(paths, "empty/"))
    }

    @Test
    fun ignoresPathsWithInvalidFolderSegments() {
        assertEquals(
            listOf(ArchiveItem("good.jpg", false)),
            archiveFolderContents(listOf("../bad", "safe/../bad", "/bad", "safe\\bad", "good.jpg"), ""),
        )
    }
}
