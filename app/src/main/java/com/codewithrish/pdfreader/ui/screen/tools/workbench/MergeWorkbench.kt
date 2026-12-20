package com.codewithrish.pdfreader.ui.screen.tools.workbench

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.screen.document_viewer.PdfUnlockSheet
import com.codewithrish.pdfreader.ui.theme.StudioButton
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.StudioControlShape
import com.codewithrish.pdfreader.ui.theme.StudioHeroEnd
import com.codewithrish.pdfreader.ui.theme.StudioHeroStart
import com.codewithrish.pdfreader.ui.theme.StudioOnPrimary
import com.codewithrish.pdfreader.ui.theme.studioPalette
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioGlassFill
import com.codewithrish.pdfreader.ui.theme.studioBackdrop

@Composable
internal fun MergeWorkbench(viewModel: PdfToolViewModel, goBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = studioPalette()
    val context = LocalContext.current
    var selectedForUnlock by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    var showPreview by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        viewModel.addInputs(PdfTool.MERGE, it)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        it?.let(viewModel::save)
    }
    val locked = state.inputs.count { it.mergeAccess is MergeAccess.Locked }
    val unavailable = state.inputs.count { it.mergeAccess == MergeAccess.Unavailable }
    val canMerge = !state.busy && state.inputs.size >= 2 && state.inputs.all { it.mergeAccess is MergeAccess.Ready }
    val output = state.output

    fun back() {
        if (state.busy) confirmExit = true else goBack()
    }
    BackHandler(enabled = state.busy) { back() }

    fun outputUri() = output?.let {
        FileProvider.getUriForFile(context, "${context.packageName}.provider", it.file)
    }

    Column(
        Modifier.fillMaxSize().background(studioBackdrop(palette))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 18.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MergeIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", true, palette.ink, ::back)
            Text("Merge PDF", color = palette.ink, style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("hero") {
                Column(
                    Modifier.fillMaxWidth().clip(StudioCardShape)
                        .background(Brush.horizontalGradient(listOf(StudioHeroStart, StudioHeroEnd)))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(38.dp).background(Color(0xFF7866C1), StudioControlShape), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_tool_combine), contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Text("Combine documents", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    }
                    Text("Add PDFs, arrange their order, and save them as one file.", color = Color(0xFFE5E6FF), style = MaterialTheme.typography.bodyMedium)
                    StudioButton(
                        onClick = { picker.launch(arrayOf("application/pdf")) },
                        enabled = !state.busy && state.inputs.size < PdfTool.MERGE.maximumFiles,
                    ) {
                        Text(if (state.inputs.isEmpty()) "Choose PDFs" else "Add PDFs", color = StudioOnPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (state.inputs.isNotEmpty()) {
                item("files-title") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Merge order", color = palette.ink, style = MaterialTheme.typography.titleMedium)
                        Text("${state.inputs.size} ${if (state.inputs.size == 1) "file" else "files"}", color = palette.muted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            itemsIndexed(state.inputs, key = { _, input -> input.uri.toString() }) { index, input ->
                MergeSourceCard(
                    input = input,
                    index = index,
                    canMoveUp = !state.busy && index > 0,
                    canMoveDown = !state.busy && index < state.inputs.lastIndex,
                    busy = state.busy,
                    onUp = { viewModel.moveInput(index, -1) },
                    onDown = { viewModel.moveInput(index, 1) },
                    onRemove = { viewModel.removeInput(index) },
                    onUnlock = {
                        viewModel.clearMergeUnlockError()
                        selectedForUnlock = input.uri.toString()
                    },
                    modifier = Modifier.animateItem(placementSpec = spring(stiffness = 300f, dampingRatio = 0.78f)),
                )
            }
            state.error?.let { error ->
                item("error") {
                    Text(error, color = palette.roseInk, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().background(palette.rose, StudioControlShape).padding(12.dp))
                }
            }
            if (output != null) {
                item("result") {
                    Column(
                        Modifier.fillMaxWidth().background(palette.mint, StudioCardShape).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(if (state.saved) "Merged PDF saved" else "Merged PDF ready", style = MaterialTheme.typography.titleMedium, color = palette.mintInk)
                        Text(output.file.name, color = palette.ink, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { showPreview = true }, enabled = !state.busy) { Text("Preview PDF", color = palette.mintInk) }
                            TextButton(
                                enabled = !state.busy,
                                onClick = {
                                    outputUri()?.let { uri ->
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            clipData = ClipData.newRawUri(output.file.name, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, null))
                                    }
                                },
                            ) { Text("Share", color = palette.mintInk) }
                        }
                    }
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().background(studioGlassFill(palette)).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            val hint = when {
                locked > 0 -> "Unlock $locked ${if (locked == 1) "file" else "files"} to continue."
                unavailable > 0 -> "Remove the unavailable files to continue."
                state.busy -> "Working on your PDFs…"
                state.inputs.size < 2 -> "Add at least two PDFs to merge."
                output != null -> null
                else -> "${state.inputs.mapNotNull { (it.mergeAccess as? MergeAccess.Ready)?.pages }.sum()} pages ready to combine"
            }
            AnimatedContent(
                hint, transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "Merge readiness",
            ) { message ->
                if (message != null) Text(message, style = MaterialTheme.typography.bodySmall, color = palette.muted)
            }
            StudioButton(
                onClick = {
                    if (output != null) save.launch(output.file.name) else viewModel.generate(PdfTool.MERGE)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = if (output != null) !state.busy else canMerge,
            ) {
                if (state.busy) CircularProgressIndicator(color = palette.indigo, strokeWidth = 2.dp, modifier = Modifier.size(21.dp))
                else Text(if (output == null) "Merge PDFs" else "Save merged PDF", color = if (canMerge || output != null) StudioOnPrimary else palette.muted, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    val pending = state.inputs.firstOrNull { it.uri.toString() == selectedForUnlock }
    val lockedAccess = pending?.mergeAccess as? MergeAccess.Locked
    if (pending != null && lockedAccess != null) {
        PdfUnlockSheet(
            documentName = pending.label,
            busy = state.busy,
            error = state.mergeUnlockError,
            onEdit = viewModel::clearMergeUnlockError,
            onDismiss = { if (!state.busy) selectedForUnlock = null },
            onSubmit = { viewModel.unlockMergeInput(pending.uri, it) },
            actionLabel = "Unlock and include",
            explanation = if (lockedAccess.ownerRequired) "Enter the owner password to permit merging."
                else "Unlock this file for the merge. The combined PDF will have no password.",
        )
    } else if (selectedForUnlock != null) {
        androidx.compose.runtime.LaunchedEffect(selectedForUnlock) { selectedForUnlock = null }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Stop this operation?") },
            confirmButton = { TextButton(onClick = { viewModel.cancel(); goBack() }) { Text("Stop and leave") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Keep working") } },
        )
    }
    if (showPreview) outputUri()?.let { PdfOutputPreview(it, "") { showPreview = false } }
}

@Composable
private fun MergeSourceCard(
    input: ToolInput,
    index: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    busy: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    val access = input.mergeAccess
    Column(
        modifier.fillMaxWidth().studioGlass(palette, StudioCardShape).padding(start = 13.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(31.dp).background(palette.violet, CircleShape), contentAlignment = Alignment.Center) {
                Text((index + 1).toString(), color = palette.violetInk, style = MaterialTheme.typography.labelLarge)
            }
            Column(Modifier.weight(1f)) {
                Text(input.label, maxLines = 2, overflow = TextOverflow.Ellipsis, color = palette.ink, style = MaterialTheme.typography.titleSmall)
                val pageLabel = (access as? MergeAccess.Ready)?.pages?.let { "$it ${if (it == 1) "page" else "pages"}" }
                val details = listOfNotNull(input.size, pageLabel).joinToString(" · ")
                if (details.isNotEmpty()) Text(details, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }
            MergeIconButton(Icons.Default.Close, "Remove ${input.label}", !busy, palette.muted, onRemove)
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AnimatedContent(
                targetState = access,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "File readiness",
            ) { current ->
                when (current) {
                    is MergeAccess.Locked -> StudioButton(
                        onClick = onUnlock,
                        modifier = Modifier.semantics { contentDescription = "Unlock ${input.label}" },
                        enabled = !busy,
                        background = palette.amber,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = palette.amberInk, modifier = Modifier.size(15.dp))
                            Text("Locked · Unlock", color = palette.amberInk, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    is MergeAccess.Ready -> StatusPill(if (current.unlocked) "Unlocked" else "Ready", palette.mint, palette.mintInk, current.unlocked)
                    MergeAccess.Unavailable -> StatusPill("Unavailable", palette.rose, palette.roseInk)
                    else -> StatusPill("Checking…", palette.violet, palette.violetInk)
                }
            }
            MergeIconButton(Icons.Default.ArrowUpward, "Move ${input.label} up", canMoveUp, palette.indigo, onUp)
            MergeIconButton(Icons.Default.ArrowDownward, "Move ${input.label} down", canMoveDown, palette.indigo, onDown)
        }
    }
}

@Composable
private fun StatusPill(label: String, background: Color, tint: Color, unlocked: Boolean = false) {
    Row(
        Modifier.background(background, CircleShape).padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (unlocked) Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MergeIconButton(icon: ImageVector, label: String, enabled: Boolean, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) tint else tint.copy(alpha = 0.33f), modifier = Modifier.size(21.dp))
    }
}
