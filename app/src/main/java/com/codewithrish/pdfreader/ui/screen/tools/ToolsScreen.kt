package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.core.pdf.PdfTool
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    state: ToolsUiState,
    onEvent: (ToolsUiEvent) -> Unit,
    onToolClick: (PdfTool) -> Unit,
    onOneSend: () -> Unit,
    onEditPdf: () -> Unit = {},
    onExtractZip: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(modifier = modifier, containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { padding ->
        ToolsList(onToolClick = onToolClick, modifier = Modifier.padding(padding), onOneSend = onOneSend, onEditPdf = onEditPdf, onExtractZip = onExtractZip)
    }
    TrackScreenViewEvent(screenName = "Tools Screen")
}
