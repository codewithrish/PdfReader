package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.codewithrish.pdfreader.ui.permission.StoragePermissionManager
import com.codewithrish.pdfreader.ui.screen.bookmark.bookmarksScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import com.codewithrish.pdfreader.navigation.wrapper.dashboardComposable
import androidx.navigation.compose.navigation
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import kotlinx.serialization.Serializable

@Serializable data object HomeGraph
@Serializable data object HomeRoute
@Serializable internal data object LibraryRoute

fun NavController.navigateToHome(navOptions: NavOptions) = navigate(route = HomeRoute, navOptions = navOptions)

internal fun NavController.navigateToLibrary(navOptions: NavOptions) = navigate(route = LibraryRoute, navOptions = navOptions)

internal fun NavGraphBuilder.homeSection(
    onDocumentClick: (Document) -> Unit,
    onTool: (PdfTool, Document) -> Unit,
    usageStore: HomeUsageStore,
    onShortcut: (String) -> Unit,
    onBackFromBookmarks: () -> Unit,
) {
    navigation<HomeGraph>(startDestination = HomeRoute) {
        dashboardComposable<HomeRoute> {
            val usage by usageStore.state.collectAsStateWithLifecycle()
            val model: HomeRecentsViewModel = hiltViewModel()
            val recentFlow = remember(model, usage.recent) { model.observe(usage.recent) }
            val recents by recentFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            PersonalizedHome(
                usage = usage,
                recents = recents,
                onBrowse = { onShortcut("library") },
                onOpen = onDocumentClick,
                onShortcut = onShortcut,
                searchModel = model,
            )
        }
        bookmarksScreen(onDocumentClick, onTool, onBackFromBookmarks)
    }
    dashboardComposable<LibraryRoute> {
        StoragePermissionManager {
            val model: HomeViewModel = hiltViewModel()
            val state by model.state.collectAsStateWithLifecycle()
            val usage by usageStore.state.collectAsStateWithLifecycle()
            HomeScreen(
                state = state,
                onEvent = model.onEvent,
                onDocumentClick = onDocumentClick,
                onTool = onTool,
                recentIds = usage.recent,
                onResumeLibrary = { model.refreshIfStale() },
            )
        }
    }
}
