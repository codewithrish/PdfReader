package com.codewithrish.pdfreader.ui.screen.bookmark

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import com.codewithrish.pdfreader.navigation.wrapper.dashboardComposable
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import kotlinx.serialization.Serializable

@Serializable object BookmarksRoute

fun NavController.navigateToBookmarks(navOptions: NavOptions) =
    navigate(route = BookmarksRoute, navOptions)

fun NavGraphBuilder.bookmarksScreen(
    onDocumentClick: (Document) -> Unit,
    onTool: (PdfTool, Document) -> Unit,
    onBack: () -> Unit,
) {
    dashboardComposable<BookmarksRoute>() {
        val bookmarksViewModel: BookmarksViewModel = hiltViewModel()
        val bookmarksUiState by bookmarksViewModel.state.collectAsStateWithLifecycle()
        val bookmarksUiEvent = bookmarksViewModel.onEvent

        BookmarksScreen(
            state = bookmarksUiState,
            onEvent = bookmarksUiEvent,
            onDocumentClick = onDocumentClick,
            onTool = onTool,
            onBack = onBack,
        )
    }
}
