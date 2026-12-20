package com.codewithrish.pdfreader.ui.screen.bookmark

import com.codewithrish.pdfreader.core.model.home.Document

sealed class BookmarksUiEvent {
    data object LoadBookMarks: BookmarksUiEvent()
    data class OnBookmarkClick(val id: Long, val isBookmarked: Boolean): BookmarksUiEvent()
    // Toggle Bottom Sheet
    data class UpdateSelectedDocument(val document: Document?): BookmarksUiEvent()
    // Bottom Sheet Options
    data class ShareDocument(val document: Document): BookmarksUiEvent()
    data class PrintDocument(val document: Document): BookmarksUiEvent()
    data class DeleteDocument(val document: Document): BookmarksUiEvent()
}