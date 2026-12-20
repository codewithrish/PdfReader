package com.codewithrish.pdfreader.ui.screen.document_viewer

import com.codewithrish.pdfreader.core.analytics.NonFatal
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import coil3.compose.SubcomposeAsyncImage
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.core.pdf.copyBounded
import com.codewithrish.pdfreader.core.pdf.csvToText
import com.codewithrish.pdfreader.core.pdf.readLimitedText
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.extensionOf
import com.codewithrish.pdfreader.ui.screen.home.type
import com.codewithrish.pdfreader.ui.util.documentUri
import com.codewithrish.pdfreader.ui.util.openDocumentExternally
import com.codewithrish.pdfreader.ui.util.shareDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

private sealed interface DocumentPreview {
    data object Loading : DocumentPreview
    data class TextContent(val lines: List<String>, val note: String? = null, val monospace: Boolean = false) : DocumentPreview
    data class Unavailable(val message: String) : DocumentPreview
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryDocumentPreview(document: Document, onBack: () -> Unit) {
    val context = LocalContext.current
    val uri = remember(document, context) { runCatching { context.documentUri(document) }.getOrNull() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun openOriginal() {
        if (!runCatching { context.openDocumentExternally(document) }.getOrDefault(false)) {
            scope.launch { snackbar.showSnackbar("No app is available to open this file.") }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(document.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(document.type.label, style = MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = ::openOriginal) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open original in another app")
                    }
                    IconButton(onClick = {
                        if (runCatching { context.shareDocument(document) }.isFailure) {
                            scope.launch { snackbar.showSnackbar("Could not share this file.") }
                        }
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share file")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        if (uri == null) {
            PreviewMessage("This file is no longer available.", ::openOriginal, modifier)
        } else if (document.type == DocumentType.IMAGE) {
            SubcomposeAsyncImage(
                model = uri,
                contentDescription = document.name,
                modifier = modifier.padding(16.dp),
                contentScale = ContentScale.Fit,
                loading = { Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() } },
                error = { PreviewMessage("This image could not be displayed.", ::openOriginal, Modifier.fillMaxSize()) },
            )
        } else {
            val preview by produceState<DocumentPreview>(DocumentPreview.Loading, document, uri) {
                value = DocumentPreview.Loading
                value = try {
                    withContext(Dispatchers.IO) { loadPreview(context, uri, document) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (invalid: IllegalArgumentException) {
                    DocumentPreview.Unavailable(invalid.message ?: "A preview is unavailable for this file.")
                } catch (error: Exception) {
                    NonFatal.report("document_preview", error)
                    DocumentPreview.Unavailable("This file could not be read. Try opening the original in another app.")
                }
            }
            when (val result = preview) {
                DocumentPreview.Loading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is DocumentPreview.Unavailable -> PreviewMessage(result.message, ::openOriginal, modifier)
                is DocumentPreview.TextContent -> LazyColumn(
                    modifier = modifier,
                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(if (result.monospace) 4.dp else 10.dp),
                ) {
                    result.note?.let { note ->
                        item {
                            Text(
                                note,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                    }
                    items(result.lines) { line ->
                        SelectionContainer {
                            Text(
                                line.ifBlank { " " },
                                modifier = Modifier.fillMaxWidth(),
                                style = if (result.monospace) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                                else MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMessage(message: String, openOriginal: () -> Unit, modifier: Modifier) {
    Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(message, style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = openOriginal) { Text("Open original") }
        }
    }
}

private suspend fun loadPreview(context: Context, uri: Uri, document: Document): DocumentPreview {
    val extension = extensionOf(document.name)
    val processor = PdfToolProcessor(context)
    fun localText(): String = requireNotNull(context.contentResolver.openInputStream(uri)) {
        "This file is no longer available."
    }.use { it.readLimitedText() }
    val preview = when (document.type) {
        DocumentType.WORD -> textPreview(processor.readOffice(PdfTool.WORD, uri, document.name), "Word · Readable text")
        DocumentType.EXCEL -> textPreview(processor.readOffice(PdfTool.EXCEL, uri, document.name), "Spreadsheet · Cell values", true)
        DocumentType.PPT -> textPreview(processor.readOffice(PdfTool.SLIDES, uri, document.name), "Presentation · Slide text")
        DocumentType.CSV -> textPreview(csvToText(localText(), if (extension == "tsv") '\t' else ','), "Delimited data · Cell values", true)
        DocumentType.HTML -> textPreview(HtmlCompat.fromHtml(localText(), HtmlCompat.FROM_HTML_MODE_COMPACT).toString(), "Web page · Readable text")
        DocumentType.TXT -> if (extension == "rtf") {
            DocumentPreview.Unavailable("Open the original to read this rich text file.")
        } else textPreview(localText(), monospace = extension in setOf("log", "json", "xml"))
        DocumentType.EBOOK -> if (extension == "epub") {
            textPreview(processor.readBook(uri), "E-book · Chapter text")
        } else DocumentPreview.Unavailable("Open the original in an e-book reader.")
        DocumentType.ARCHIVE -> if (extension == "zip") {
            val file = File.createTempFile("archive-preview-", ".zip", context.cacheDir)
            try {
                requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    file.outputStream().use { input.copyBounded(it, 100L * 1024 * 1024) }
                }
                ZipFile(file).use { zip ->
                    DocumentPreview.TextContent(zip.entries().asSequence().take(200).map { it.name }.toList(),
                        if (zip.size() > 200) "First 200 archive entries" else "Archive contents", true)
                }
            } finally {
                file.delete()
            }
        } else DocumentPreview.Unavailable("Open this archive in another app.")
        else -> DocumentPreview.Unavailable("An in-app preview is unavailable for this format.")
    }
    return if (preview is DocumentPreview.TextContent && preview.lines.none(String::isNotBlank)) {
        DocumentPreview.Unavailable("No readable text was found in this file.")
    } else preview
}

private fun textPreview(text: String, note: String? = null, monospace: Boolean = false): DocumentPreview =
    DocumentPreview.TextContent(text.lineSequence().flatMap { it.chunked(2_000).ifEmpty { listOf("") } }.toList(), note, monospace)
