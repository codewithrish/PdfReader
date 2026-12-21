package com.codewithrish.pdfreader.ui.screen.tools.workbench

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codewithrish.pdfreader.R
import coil3.compose.SubcomposeAsyncImage
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.copyBounded
import com.codewithrish.pdfreader.ui.screen.document_viewer.LibraryDocumentPreview
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

@Composable
internal fun OutputArchivePreview(archive: File, slides: Boolean = false, onClose: () -> Unit) {
    val paths by produceState<Result<List<String>>?>(null, archive, slides) {
        value = previewResult("tool_archive_list") {
            withContext(Dispatchers.IO) {
                ZipFile(archive).use { zip ->
                    zip.entries().asSequence().map { it.name }.filter { path ->
                        !slides || path.matches(Regex("ppt/media/page[0-9]+\\.jpg"))
                    }.toList()
                }
            }
        }
    }
    var folder by rememberSaveable(archive.path) { mutableStateOf("") }
    var selected by rememberSaveable(archive.path) { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = { if (folder.isNotEmpty() && !slides) folder = parentFolder(folder) else onClose() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (slides) stringResource(R.string.workbench_slide_title) else stringResource(R.string.workbench_zip_title), style = MaterialTheme.typography.titleLarge)
                if (folder.isNotEmpty() && !slides) {
                    Text(folder.trimEnd('/'), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { folder = parentFolder(folder) }) { Text(stringResource(R.string.workbench_up_folder)) }
                }
                val result = paths
                when {
                    result == null -> CircularProgressIndicator()
                    result.isFailure -> Text(stringResource(R.string.workbench_output_failed))
                    else -> {
                        val entries = if (slides) result.getOrThrow().distinct().map { ArchiveItem(it, false) }
                        else archiveFolderContents(result.getOrThrow(), folder)
                        if (entries.isEmpty()) Text(stringResource(R.string.workbench_empty_folder))
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                            items(entries, key = ArchiveItem::path) { entry ->
                                val name = entry.path.trimEnd('/').substringAfterLast('/')
                                Text(
                                    if (slides) stringResource(R.string.workbench_slide_number, name.substringAfter("page").substringBefore('.'))
                                    else if (entry.folder) "$name /" else name,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        if (entry.folder) folder = entry.path else selected = entry.path
                                    }.padding(vertical = 13.dp, horizontal = 8.dp),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.workbench_close_preview)) }
            }
        }
    }
    selected?.let { path -> ArchiveEntryPreview(archive, path) { selected = null } }
}

internal data class ArchiveItem(val path: String, val folder: Boolean)

internal fun archiveFolderContents(paths: List<String>, folder: String): List<ArchiveItem> {
    val items = linkedMapOf<String, ArchiveItem>()
    for (path in paths) {
        if (path.startsWith('/') || '\\' in path || path.trimEnd('/').split('/').any { it.isBlank() || it == "." || it == ".." }) continue
        if (!path.startsWith(folder) || path == folder) continue
        val relative = path.removePrefix(folder)
        val name = relative.substringBefore('/')
        val isFolder = '/' in relative
        val child = folder + name + if (isFolder) "/" else ""
        items.putIfAbsent(child, ArchiveItem(child, isFolder))
    }
    return items.values.sortedByDescending(ArchiveItem::folder)
}

private fun parentFolder(folder: String): String = folder.trimEnd('/').substringBeforeLast('/', "").let {
    if (it.isEmpty()) "" else "$it/"
}

@Composable
private fun ArchiveEntryPreview(archive: File, path: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val name = path.substringAfterLast('/')
    val extension = name.substringAfterLast('.', "").lowercase()
    val supported = extension in setOf("pdf", "jpg", "jpeg", "png", "webp", "txt", "md", "csv", "docx", "xlsx")
    val extracted by produceState<Result<File>?>(null, archive, path) {
        if (!supported) return@produceState
        var temp: File? = null
        try {
            value = previewResult("tool_archive_entry") {
                withContext(Dispatchers.IO) {
                    val file = File.createTempFile("tool-entry-", ".$extension", context.cacheDir)
                    temp = file
                    ZipFile(archive).use { zip ->
                        val entry = checkNotNull(zip.getEntry(path))
                        check(!entry.isDirectory)
                        zip.getInputStream(entry).use { source ->
                            file.outputStream().use { source.copyBounded(it, 128L * 1024 * 1024) }
                        }
                    }
                    file
                }
            }
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { temp?.delete() }
        }
    }

    val result = extracted
    val file = result?.getOrNull()
    when {
        file != null && extension == "pdf" -> PdfOutputPreview(providerUri(context, file), "", onClose)
        file != null && extension !in setOf("jpg", "jpeg", "png", "webp") -> ToolDocumentPreview(file, name, onClose)
        else -> Dialog(onDismissRequest = onClose) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    when {
                        !supported -> Text(stringResource(R.string.workbench_file_no_preview))
                        result?.isFailure == true -> Text(stringResource(R.string.workbench_file_open_failed))
                        file == null -> CircularProgressIndicator()
                        else -> SubcomposeAsyncImage(
                            model = file,
                            contentDescription = name,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                            error = { Text(stringResource(R.string.workbench_image_failed)) },
                        )
                    }
                    TextButton(onClick = onClose) { Text(stringResource(R.string.workbench_archive_back)) }
                }
            }
        }
    }
}

@Composable
internal fun ToolDocumentPreview(file: File, name: String = file.name, onClose: () -> Unit) {
    val context = LocalContext.current
    val document = Document(
        id = 0, path = file.path, uri = providerUri(context, file).toString(),
        name = name, dateTime = file.lastModified(), mimeType = "", size = file.length(),
        bookmarked = false, isLocked = false,
    )
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) { LibraryDocumentPreview(document, onClose) }
    }
}

private suspend fun <T> previewResult(operation: String, block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    NonFatal.report(operation, error)
    Result.failure(error)
}
