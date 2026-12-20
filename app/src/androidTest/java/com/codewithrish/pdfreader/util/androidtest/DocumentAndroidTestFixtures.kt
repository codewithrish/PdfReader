package com.codewithrish.pdfreader.util.androidtest

import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.screen.bookmark.BookmarksUiState
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.HomeUiState

object DocumentAndroidTestFixtures {

    fun testDocument(
        id: Long = 1L,
        name: String = "test.pdf",
        path: String = "/storage/emulated/0/Download/test.pdf",
        uri: String = "content://media/external/file/$id",
        mimeType: String = DocumentType.PDF.name,
        size: Long = 1024L,
        bookmarked: Boolean = false,
        isLocked: Boolean = false
    ) = Document(
        id = id,
        path = path,
        uri = uri,
        name = name,
        dateTime = 1_716_000_000L,
        mimeType = mimeType,
        size = size,
        bookmarked = bookmarked,
        isLocked = isLocked,
        numberOfPages = 5
    )

    fun homeStateWithDocuments(
        documents: List<Document> = listOf(testDocument(name = "test.pdf"))
    ) = HomeUiState(
        isLoading = false,
        documents = documents
    )

    fun emptyHomeState() = HomeUiState(
        isLoading = false,
        documents = emptyList()
    )

    fun bookmarksStateWithDocuments(
        documents: List<Document> = listOf(testDocument(name = "bookmarked.pdf", bookmarked = true))
    ) = BookmarksUiState(
        isLoading = false,
        documents = documents
    )

    fun emptyBookmarksState() = BookmarksUiState(
        isLoading = false,
        documents = emptyList()
    )
}
