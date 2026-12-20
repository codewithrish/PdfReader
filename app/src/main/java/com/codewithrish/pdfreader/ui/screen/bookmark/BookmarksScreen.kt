package com.codewithrish.pdfreader.ui.screen.bookmark

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.ui.components.DocumentSearchTopBar
import com.codewithrish.pdfreader.ui.screen.home.DocumentLibrary
import com.codewithrish.pdfreader.ui.screen.home.DocumentActions

/**
 * [BookmarksViewModel]
 */

@Composable
fun BookmarksScreen(
    state: BookmarksUiState,
    onEvent: (BookmarksUiEvent) -> Unit,
    onDocumentClick: (Document) -> Unit,
    modifier: Modifier = Modifier,
    onTool: ((PdfTool, Document) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {

    val lifecycleOwner = LocalLifecycleOwner.current
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }

    // Observe lifecycle events
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    onEvent(BookmarksUiEvent.LoadBookMarks)
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold (
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            Column {
                if (onBack != null && searchQuery == null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        Text(stringResource(R.string.feature_bookmark), style = MaterialTheme.typography.titleLarge)
                    }
                }
                DocumentSearchTopBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    hint = stringResource(R.string.search_bookmarks),
                )
            }
        },
        content = { paddingValues ->
            DocumentLibrary(
                documents = state.documents,
                query = searchQuery,
                isLoading = state.isLoading,
                bookmarkedOnly = true,
                onOpen = onDocumentClick,
                onBookmark = { id, bookmarked -> onEvent(BookmarksUiEvent.OnBookmarkClick(id, bookmarked)) },
                onOptions = { document -> onEvent(BookmarksUiEvent.UpdateSelectedDocument(document)) },
                modifier = Modifier.padding(paddingValues),
            )
            state.selectedDocumentForDetails?.let { document ->
                DocumentActions(
                    document = document,
                    onDismiss = { onEvent(BookmarksUiEvent.UpdateSelectedDocument(null)) },
                    onOpen = { onDocumentClick(document) },
                    onBookmark = { id, bookmarked -> onEvent(BookmarksUiEvent.OnBookmarkClick(id, bookmarked)) },
                    onChanged = { onEvent(BookmarksUiEvent.LoadBookMarks) },
                    onTool = onTool,
                )
            }
        }
    )
    TrackScreenViewEvent(screenName = "Bookmarks Screen")
}
