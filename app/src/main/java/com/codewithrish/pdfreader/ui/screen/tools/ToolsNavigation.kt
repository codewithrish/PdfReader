package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.core.pdf.PdfTool
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import com.codewithrish.pdfreader.navigation.wrapper.dashboardComposable
import androidx.navigation.navigation
import kotlinx.serialization.Serializable

@Serializable data object ToolsGraph
@Serializable data object ToolsRoute

fun NavController.navigateToTools(navOptions: NavOptions) =
    navigate(route = ToolsRoute, navOptions)

fun NavGraphBuilder.toolsSection(
    onToolClick: (PdfTool) -> Unit,
    onOneSend: () -> Unit,
    onEditPdf: () -> Unit = {},
    onExtractZip: () -> Unit = {},
) {
    navigation<ToolsGraph>(startDestination = ToolsRoute) {
        dashboardComposable<ToolsRoute>() {
            val toolsViewModel: ToolsViewModel = hiltViewModel()
            val toolsUiState by toolsViewModel.state.collectAsStateWithLifecycle()
            val toolsUiEvent = toolsViewModel.onEvent

            ToolsScreen(
                state = toolsUiState,
                onEvent = toolsUiEvent,
                onToolClick = onToolClick,
                onOneSend = onOneSend,
                onEditPdf = onEditPdf,
                onExtractZip = onExtractZip,
            )
        }
    }
}
