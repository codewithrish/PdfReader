package com.codewithrish.pdfreader.ui.screen.home

import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.components.DocumentSearchTopBar
import com.codewithrish.pdfreader.ui.screen.tools.MobileFormSheet


/**
 * [HomeViewModel]
 */

@Composable
fun HomeScreen(
    state: HomeUiState,
    onEvent: (HomeUiEvent) -> Unit,
    onDocumentClick: (Document) -> Unit,
    modifier: Modifier = Modifier,
    onTool: ((PdfTool, Document) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    recentIds: List<Long> = emptyList(),
    onResumeLibrary: () -> Unit = { onEvent(HomeUiEvent.OnDocumentsLoadInDb) },
) {
    TrackScreenViewEvent("library")
    val lifecycleOwner = LocalLifecycleOwner.current
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showFormPack by rememberSaveable { mutableStateOf(false) }
    val libraryFiles = remember(state.documents) {
        state.documents.filterNot { it.type == DocumentType.IMAGE || it.type == DocumentType.VIDEO }
    }
    if (showFormPack) MobileFormSheet(resize = false, onDismiss = { showFormPack = false })

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    onResumeLibrary()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            Column {
                if (onBack != null && searchQuery == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                        Text("Home", style = MaterialTheme.typography.labelLarge)
                    }
                }
                DocumentSearchTopBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    compact = true,
                )
            }
        },
        content = { paddingValues ->
            DocumentLibrary(
                documents = libraryFiles,
                recentIds = recentIds,
                onFormPack = { showFormPack = true },
                query = searchQuery,
                isLoading = state.isLoading,
                bookmarkedOnly = false,
                onOpen = onDocumentClick,
                onBookmark = { id, bookmarked -> onEvent(HomeUiEvent.OnBookmarkClick(id, bookmarked)) },
                onOptions = { document -> onEvent(HomeUiEvent.UpdateSelectedDocument(document)) },
                modifier = Modifier.padding(paddingValues),
                onRefresh = { onEvent(HomeUiEvent.OnDocumentsLoadInDb) },
            )
            state.selectedDocumentForDetails?.let { document ->
                DocumentActions(
                    document = document,
                    onDismiss = { onEvent(HomeUiEvent.UpdateSelectedDocument(null)) },
                    onBookmark = { id, bookmarked -> onEvent(HomeUiEvent.OnBookmarkClick(id, bookmarked)) },
                    onChanged = { onEvent(HomeUiEvent.OnDocumentsLoad) },
                    onTool = onTool,
                )
            }
        }
    )
}
