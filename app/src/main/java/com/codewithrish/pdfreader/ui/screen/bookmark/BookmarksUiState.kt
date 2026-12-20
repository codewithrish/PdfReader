package com.codewithrish.pdfreader.ui.screen.bookmark

import com.codewithrish.pdfreader.core.model.home.Document

data class BookmarksUiState (
    val isLoading: Boolean = true,
    val documents: List<Document> = emptyList(),
    val selectedDocumentForDetails: Document? = null,
    val errorMessage: Pair<String, String> = Pair("Bookmarks Screen Error", "Something went wrong")
)