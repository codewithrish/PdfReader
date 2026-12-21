package com.codewithrish.pdfreader.ui.screen.home

import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.findSearchableLibraryPdfs
import com.codewithrish.pdfreader.ui.theme.StudioControlShape
import com.codewithrish.pdfreader.ui.theme.StudioFilter
import com.codewithrish.pdfreader.ui.theme.StudioHero
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.StudioPrimary
import com.codewithrish.pdfreader.ui.theme.StudioTone
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun DocumentLibrary(
    documents: List<Document>,
    query: String?,
    isLoading: Boolean,
    bookmarkedOnly: Boolean,
    onOpen: (Document) -> Unit,
    onBookmark: (Long, Boolean) -> Unit,
    onOptions: (Document) -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null,
    recentIds: List<Long> = emptyList(),
    onFormPack: (() -> Unit)? = null,
) {
    var category by rememberSaveable { mutableStateOf<DocumentType?>(null) }
    var scope by rememberSaveable { mutableStateOf("all") }
    val context = LocalContext.current.applicationContext
    val term = query.orEmpty().trim()
    val ocrMatches by produceState(initialValue = emptySet<Long>(), context, documents, term) {
        value = emptySet()
        if (term.isNotEmpty()) {
            delay(300)
            value = findSearchableLibraryPdfs(context, documents, term)
        }
    }
    val matching = remember(documents, term, ocrMatches) {
        val files = if (term.isEmpty()) documents else documents.filter { file ->
            file.name.contains(term, ignoreCase = true) || file.type.label.contains(term, ignoreCase = true) ||
                file.id in ocrMatches
        }
        files.sortedByDescending { it.modifiedMillis }.groupBy { it.type }
    }
    val selected = if (category in matching || term.isEmpty()) category else null
    val sections = remember(selected, matching, scope, recentIds) {
        val scoped = when (scope) {
            "favorites" -> matching.mapValues { (_, files) -> files.filter(Document::bookmarked) }
            "recent" -> {
                val positions = recentIds.withIndex().associate { it.value to it.index }
                matching.mapValues { (_, files) -> files.filter { it.id in positions }.sortedBy { positions[it.id] } }
            }
            else -> matching
        }.filterValues { it.isNotEmpty() }
        if (selected == null) scoped else scoped.filterKeys { it == selected }
    }
    val matchingCount = matching.values.sumOf { it.size }

    val dockClearance = LocalDashboardDockClearance.current
    val palette = studioPalette()
    Column(modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = query == null,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            StudioHero(
                title = stringResource(if (bookmarkedOnly) R.string.feature_bookmark else R.string.library),
                subtitle = pluralStringResource(R.plurals.document_count, documents.size, documents.size),
                tone = if (bookmarkedOnly) StudioTone.Rose else StudioTone.Blue,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                action = onRefresh?.let { refresh ->
                    {
                        Surface(shape = StudioControlShape, color = Color(0xFF16294D), contentColor = Color.White) {
                            IconButton(onClick = refresh, enabled = !isLoading) {
                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh_library))
                            }
                        }
                    }
                },
            )
        }
        if (matchingCount > 0 || onFormPack != null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    StudioFilter(
                        selected = selected == null && scope == "all",
                        onClick = { category = null; scope = "all" },
                        label = "${stringResource(R.string.all_documents)} $matchingCount",
                        accent = StudioPrimary,
                    )
                }
                if (!bookmarkedOnly && onFormPack != null) {
                    item {
                        StudioFilter(scope == "recent", { scope = "recent"; category = null },
                            stringResource(R.string.home_recent), palette.indigo)
                    }
                    item {
                        StudioFilter(scope == "favorites", { scope = "favorites"; category = null },
                            stringResource(R.string.feature_bookmark), palette.roseInk)
                    }
                    item {
                        StudioFilter(false, onFormPack, stringResource(R.string.form_pack), palette.amberInk)
                    }
                }
                items(DocumentType.entries.filter { it in matching }, key = { it.name }) { type ->
                    StudioFilter(
                        selected = selected == type,
                        onClick = { category = type; scope = "all" },
                        label = "${type.label} ${matching[type]?.size ?: 0}",
                        accent = typeTone(type).highlight,
                    )
                }
            }
        }
        if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp + dockClearance),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (sections.isEmpty() && !isLoading) {
                item(key = "empty-library") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        val message = when {
                            term.isNotBlank() -> R.string.no_matching_documents
                            matchingCount > 0 -> R.string.no_category_documents
                            bookmarkedOnly -> R.string.no_bookmarks
                            else -> R.string.no_documents
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(message), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (scope != "all" || category != null) {
                                TextButton(onClick = { scope = "all"; category = null }) { Text(stringResource(R.string.all_documents)) }
                            } else if (onRefresh != null) {
                                TextButton(onClick = onRefresh) { Text(stringResource(R.string.refresh_library)) }
                            }
                        }
                    }
                }
            }
            DocumentType.entries.forEach { type ->
                val files = sections[type] ?: return@forEach
                item(key = "section-${type.name}") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(type.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            pluralStringResource(R.plurals.document_count, files.size, files.size),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                items(files, key = { "file-${it.id}" }) { document ->
                    LibraryRow(
                        document, { onOpen(document) }, { onBookmark(document.id, !document.bookmarked) }, { onOptions(document) },
                        modifier = Modifier.animateItem(placementSpec = spring(dampingRatio = 0.78f, stiffness = 300f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    document: Document,
    onOpen: () -> Unit,
    onBookmark: () -> Unit,
    onOptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val type = document.type
    val color = typeColor(type)
    val palette = studioPalette()
    val detail = remember(document, context) {
        listOfNotNull(
            extensionOf(document.name).uppercase(Locale.ROOT).takeIf { it.isNotBlank() },
            if (document.isLocked) "Locked" else null,
            android.text.format.Formatter.formatFileSize(context, document.size).takeIf { document.size > 0 },
            if (document.modifiedMillis > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(document.modifiedMillis)) else null,
        ).joinToString(" · ")
    }
    StudioPanel(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable(onClick = onOpen).padding(start = 12.dp, end = 2.dp),
        ) {
            Box(
                Modifier.size(42.dp).background(color.copy(alpha = 0.13f), MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(typeIcon(type)), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(document.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                if (detail.isNotBlank()) Text(
                    detail, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onBookmark) {
                FavoriteGlyph(document.bookmarked)
            }
            IconButton(onClick = onOptions) {
                Icon(CwrIcons.Icon3Dots, contentDescription = "File options", tint = palette.muted)
            }
        }
    }
}

@DrawableRes
internal fun typeIcon(type: DocumentType): Int = when (type) {
    DocumentType.PDF, DocumentType.TXT -> R.drawable.ic_tool_file_text
    DocumentType.WORD -> R.drawable.ic_tool_file_type
    DocumentType.EXCEL, DocumentType.CSV -> R.drawable.ic_tool_sheet
    DocumentType.PPT -> R.drawable.ic_tool_presentation
    DocumentType.IMAGE -> R.drawable.ic_tool_image
    DocumentType.VIDEO -> R.drawable.ic_tool_presentation
    DocumentType.HTML -> R.drawable.ic_tool_globe
    DocumentType.EBOOK -> R.drawable.ic_tool_notebook_text
    DocumentType.ARCHIVE -> R.drawable.ic_tool_archive
    DocumentType.NONE -> R.drawable.ic_tool_files
}

private fun typeTone(type: DocumentType): StudioTone = when (type) {
    DocumentType.PDF, DocumentType.PPT -> StudioTone.Rose
    DocumentType.WORD, DocumentType.HTML -> StudioTone.Blue
    DocumentType.EXCEL, DocumentType.CSV -> StudioTone.Mint
    DocumentType.IMAGE, DocumentType.VIDEO, DocumentType.ARCHIVE -> StudioTone.Amber
    else -> StudioTone.Violet
}

@Composable
private fun typeColor(type: DocumentType): Color {
    val palette = studioPalette()
    return when (typeTone(type)) {
        StudioTone.Rose -> palette.roseInk
        StudioTone.Blue -> palette.indigo
        StudioTone.Mint -> palette.mintInk
        StudioTone.Amber -> palette.amberInk
        StudioTone.Violet -> palette.violetInk
    }
}
