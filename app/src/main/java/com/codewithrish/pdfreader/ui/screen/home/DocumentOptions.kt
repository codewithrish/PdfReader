package com.codewithrish.pdfreader.ui.screen.home

import com.codewithrish.pdfreader.ui.theme.StudioPanel
import android.app.Activity
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.codewithrish.pdfreader.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.util.documentUri
import com.codewithrish.pdfreader.ui.util.openDocumentExternally
import com.codewithrish.pdfreader.ui.util.printPdf
import com.codewithrish.pdfreader.ui.util.shareDocument
import java.text.DateFormat
import java.util.Date

private enum class SheetContent { ACTIONS, PROTECT, RENAME, DETAILS, DELETE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DocumentActions(
    document: Document,
    onDismiss: () -> Unit,
    onBookmark: (Long, Boolean) -> Unit,
    onChanged: (Document?) -> Unit,
    onTool: ((PdfTool, Document) -> Unit)?,
    onMessage: ((String) -> Unit)? = null,
    viewModel: DocumentActionsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy = state == FileActionState.Busy || state is FileActionState.Permission
    var mode by rememberSaveable(document.id) { mutableStateOf(SheetContent.ACTIONS) }
    var name by rememberSaveable(document.id) { mutableStateOf(document.name.substringBeforeLast('.', document.name)) }
    val size = remember(document.size, context) { Formatter.formatFileSize(context, document.size) }
    val isPdf = document.type == DocumentType.PDF
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        (viewModel.state.value as? FileActionState.Permission)?.let {
            viewModel.permissionResult(result.resultCode == Activity.RESULT_OK, it)
        }
    }
    val copy = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(document.type.mimeFor(document.name) ?: "application/octet-stream")
    ) { result -> result?.let { viewModel.copy(document, it) } }
    val notify: (String) -> Unit = onMessage ?: { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }

    fun dismiss() {
        if (!busy) {
            viewModel.clear()
            onDismiss()
        }
    }

    LaunchedEffect(state) {
        when (val result = state) {
            is FileActionState.Permission -> {
                try {
                    permission.launch(IntentSenderRequest.Builder(result.sender).build())
                } catch (_: Exception) {
                    viewModel.permissionResult(false, result)
                }
            }
            is FileActionState.Complete -> {
                viewModel.clear()
                notify(result.message)
                if (!result.copied) {
                    onDismiss()
                    onChanged(result.document)
                }
            }
            else -> Unit
        }
    }

    fun runExternal(action: () -> Boolean) {
        if (runCatching(action).getOrDefault(false)) dismiss()
        else notify("This action isn’t available for the selected file.")
    }

    if (mode == SheetContent.ACTIONS) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = ::dismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioPanel {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(
                                painter = painterResource(typeIcon(document.type)), contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp).size(22.dp),
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(document.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (document.isLocked) "$size · Password protected" else "$size · ${document.type.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onBookmark(document.id, !document.bookmarked) }, enabled = !busy) {
                            FavoriteGlyph(document.bookmarked)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickFileAction(Icons.Outlined.Share, "Share", Modifier.weight(1f), !busy) {
                        runExternal { context.shareDocument(document); true }
                    }
                    QuickFileAction(Icons.Outlined.Edit, "Rename", Modifier.weight(1f), !busy) {
                        mode = SheetContent.RENAME
                    }
                    QuickFileAction(Icons.Outlined.ContentCopy, "Save a copy", Modifier.weight(1f), !busy) {
                        copy.launch(document.name)
                    }
                }

                val launchOneSend = LocalOneSendLauncher.current
                FileAction(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.onesend_send_via), "Instant Wi-Fi · No internet", enabled = !busy) {
                    val resolved = runCatching { context.documentUri(document) }.getOrNull()
                    if (resolved != null) {
                        dismiss()
                        launchOneSend(listOf(resolved), false)
                    }
                }
                if (isPdf) {
                    FileAction(
                        Icons.Default.Lock,
                        if (document.isLocked) "Change password on a copy" else "Protect a copy",
                        "Set a password while keeping the original",
                        enabled = !busy,
                    ) { mode = SheetContent.PROTECT }
                }
                if (isPdf && onTool != null) {
                    if (document.isLocked) {
                        FileAction(Icons.Outlined.LockOpen, "Save an unlocked copy", enabled = !busy) {
                            dismiss(); onTool(PdfTool.UNLOCK, document)
                        }
                    }
                    FileAction(CwrIcons.Compress, "Compress PDF", enabled = !busy) {
                        dismiss(); onTool(PdfTool.COMPRESS, document)
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 1.dp))
                FileAction(Icons.AutoMirrored.Outlined.OpenInNew, "Open in another app", enabled = !busy) {
                    runExternal { context.openDocumentExternally(document) }
                }
                if (isPdf && !document.isLocked) {
                    FileAction(Icons.Outlined.Print, "Print", enabled = !busy) {
                        runExternal { context.printPdf(document); true }
                    }
                }
                FileAction(Icons.Outlined.Info, "File details", enabled = !busy) { mode = SheetContent.DETAILS }
                FileAction(Icons.Outlined.Delete, "Delete file", enabled = !busy, destructive = true) {
                    mode = SheetContent.DELETE
                }
                (state as? FileActionState.Error)?.let { Text(it.message, color = MaterialTheme.colorScheme.error) }
                if (busy) Text("Working…", style = MaterialTheme.typography.labelMedium)
            }
        }
    } else {
        fun backToOptions() {
            if (!busy) {
                viewModel.clear()
                mode = SheetContent.ACTIONS
            }
        }
        val error = (state as? FileActionState.Error)?.message
        when (mode) {
            SheetContent.PROTECT -> ProtectCopySheet(
                document = document,
                onDismiss = ::backToOptions,
                onSaved = {
                    notify("Protected copy saved.")
                    onDismiss()
                    onChanged(document)
                },
            )
            SheetContent.RENAME -> AlertDialog(
                onDismissRequest = ::backToOptions,
                title = { Text("Rename file") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = name, onValueChange = { name = it; if (error != null) viewModel.clear() },
                            label = { Text("File name") }, singleLine = true, enabled = !busy,
                            isError = error != null, modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            error ?: "The file extension stays the same.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.rename(document, name) }, enabled = name.isNotBlank() && !busy) {
                        Text(if (busy) "Renaming…" else "Rename")
                    }
                },
                dismissButton = { TextButton(onClick = ::backToOptions, enabled = !busy) { Text("Cancel") } },
            )
            SheetContent.DETAILS -> AlertDialog(
                onDismissRequest = ::backToOptions,
                title = { Text("File details") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text(document.name, style = MaterialTheme.typography.titleSmall)
                        Text("Size · $size")
                        if (document.modifiedMillis > 0) {
                            Text("Modified · ${DateFormat.getDateInstance().format(Date(document.modifiedMillis))}")
                        }
                        if (document.isLocked) Text("Password protected")
                        if (document.path.isNotBlank()) Text(document.path, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = ::backToOptions) { Text("Done") } },
            )
            SheetContent.DELETE -> AlertDialog(
                onDismissRequest = ::backToOptions,
                title = { Text("Delete this file?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("This permanently deletes ${document.name} from this device.")
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.delete(document) }, enabled = !busy) {
                        Text(if (busy) "Deleting…" else "Delete file", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = ::backToOptions, enabled = !busy) { Text("Cancel") } },
            )
            SheetContent.ACTIONS -> Unit
        }
    }
}

@Composable
private fun QuickFileAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.heightIn(min = 76.dp).padding(horizontal = 5.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun FileAction(
    icon: ImageVector,
    label: String,
    detail: String? = null,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Surface(onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium) {
        ListItem(
            leadingContent = {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = tint) }
            },
            headlineContent = { Text(label, color = tint) },
            supportingContent = detail?.let { text -> { Text(text) } },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        )
    }
}


@Composable
internal fun FavoriteGlyph(bookmarked: Boolean, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(
        if (bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "Bookmark tint",
    )
    Crossfade(
        targetState = bookmarked,
        modifier = modifier.size(24.dp).semantics {
            contentDescription = if (bookmarked) "Remove bookmark" else "Add bookmark"
        },
        label = "Bookmark symbol",
    ) { saved ->
        Icon(
            if (saved) CwrIcons.BookmarkAdded else CwrIcons.BookmarkAdd,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}
