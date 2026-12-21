package com.codewithrish.pdfreader.ui.screen.tools.zip

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
internal data class ZipExtractRoute(val source: String? = null)

internal fun NavController.navigateToZipExtract(source: Uri? = null) =
    navigate(ZipExtractRoute(source?.toString())) { launchSingleTop = true }

internal fun NavGraphBuilder.zipExtractScreen(onBack: () -> Unit) {
    animatedComposable<ZipExtractRoute> { entry ->
        val route = entry.toRoute<ZipExtractRoute>()
        ZipExtractScreen(initialSource = route.source?.let(Uri::parse), onBack = onBack)
    }
}

@Composable
internal fun ZipExtractScreen(
    initialSource: Uri? = null,
    onBack: () -> Unit,
) {
    TrackScreenViewEvent("extract_zip")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = studioPalette()
    val analytics = LocalAnalyticsHelper.current

    var zipUri by remember { mutableStateOf(initialSource) }
    var preview by remember { mutableStateOf<ZipPreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progressCount by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<ZipExtractResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var autoExtracted by remember { mutableStateOf(false) }

    val openError = stringResource(R.string.zip_open_error)
    val extractError = stringResource(R.string.zip_extract_error)

    fun startInPlaceExtract(uri: Uri, info: ZipPreview) {
        if (busy) return
        busy = true
        error = null
        progressCount = 0
        scope.launch {
            try {
                val extracted = withContext(Dispatchers.IO) {
                    ZipExtractEngine.extractInPlaceOrDownloads(context, uri, info) { count ->
                        progressCount = count
                    }
                }
                result = extracted
                analytics.track(GrowthEvent.PDF_TOOL_COMPLETE, "tool" to "extract_zip")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                NonFatal.report("zip_extract", failure)
                error = extractError
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(zipUri) {
        val uri = zipUri ?: return@LaunchedEffect
        busy = true
        error = null
        result = null
        progressCount = 0
        try {
            val loaded = withContext(Dispatchers.IO) { ZipExtractEngine.inspect(context, uri) }
            preview = loaded
            analytics.track(GrowthEvent.PDF_TOOL_OPEN, "tool" to "extract_zip")
            // When launched via "Open with One App" on a writable source folder, extract right into that folder immediately.
            if (initialSource != null && uri == initialSource && loaded.sourceParentDir != null && !autoExtracted) {
                autoExtracted = true
                busy = false
                startInPlaceExtract(uri, loaded)
                return@LaunchedEffect
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            NonFatal.report("zip_inspect", failure)
            preview = null
            error = openError
        } finally {
            busy = false
        }
    }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            zipUri = uri
            autoExtracted = false
        }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        val uri = zipUri
        val info = preview
        if (treeUri != null && uri != null && info != null && !busy) {
            busy = true
            error = null
            progressCount = 0
            scope.launch {
                try {
                    val extracted = withContext(Dispatchers.IO) {
                        ZipExtractEngine.extractToTreeUri(context, uri, treeUri, info.baseFolderName) { count ->
                            progressCount = count
                        }
                    }
                    result = extracted
                    analytics.track(GrowthEvent.PDF_TOOL_COMPLETE, "tool" to "extract_zip")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    NonFatal.report("zip_extract_tree", failure)
                    error = extractError
                } finally {
                    busy = false
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(palette.canvas).statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = palette.ink)
            }
            Text(stringResource(R.string.zip_title), style = MaterialTheme.typography.titleLarge, color = palette.ink)
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val info = preview
            if (zipUri == null || (info == null && !busy)) {
                Column(
                    Modifier.fillMaxWidth().studioGlass(palette, StudioCardShape).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = palette.amberInk, modifier = Modifier.size(44.dp))
                    Text(stringResource(R.string.zip_empty_hint), style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                    Button(onClick = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed")) }) {
                        Text(stringResource(R.string.zip_choose))
                    }
                }
            }

            if (info != null) {
                Column(
                    Modifier.fillMaxWidth().studioGlass(palette, StudioCardShape).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = palette.amberInk, modifier = Modifier.size(30.dp))
                        Column(Modifier.weight(1f)) {
                            Text(info.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sizePart = if (info.uncompressedBytes > 0) " · ${Formatter.formatShortFileSize(context, info.uncompressedBytes)}" else ""
                            Text(
                                stringResource(R.string.zip_meta, info.fileCount, info.entryCount) + sizePart,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                        }
                    }
                    val destMessage = if (info.sourceParentDir != null) {
                        stringResource(R.string.zip_destination_same, info.sourceParentDir.absolutePath)
                    } else {
                        stringResource(R.string.zip_destination_fallback, info.baseFolderName)
                    }
                    Text(destMessage, style = MaterialTheme.typography.bodySmall, color = if (info.sourceParentDir != null) palette.mintInk else palette.amberInk)
                }

                if (busy) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (progressCount > 0) {
                            Text(stringResource(R.string.zip_extracting, progressCount, info.fileCount.coerceAtLeast(progressCount)), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                    }
                }

                result?.let { done ->
                    Column(
                        Modifier.fillMaxWidth().background(palette.mint.copy(alpha = 0.25f), RoundedCornerShape(16.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = palette.mintInk)
                            Text(stringResource(R.string.zip_done, done.extractedFiles), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = palette.ink)
                        }
                        Text(stringResource(R.string.zip_saved_to, done.destinationLabel), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                    }
                }

                if (info.sampleEntries.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().studioGlass(palette, StudioCardShape).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(stringResource(R.string.zip_preview_title), style = MaterialTheme.typography.labelLarge, color = palette.indigo)
                        info.sampleEntries.forEach { entry ->
                            Text(entry, style = MaterialTheme.typography.bodySmall, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val remaining = info.entryCount - info.sampleEntries.size
                        if (remaining > 0) {
                            Text(stringResource(R.string.zip_more_entries, remaining), style = MaterialTheme.typography.labelSmall, color = palette.muted)
                        }
                    }
                }
            }

            error?.let {
                Text(it, color = palette.roseInk, style = MaterialTheme.typography.bodyMedium)
            }
        }

        val info = preview
        if (info != null && zipUri != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { treePicker.launch(null) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.zip_choose_folder), maxLines = 1)
                }
                Button(
                    onClick = { startInPlaceExtract(zipUri!!, info) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.zip_extract_here), maxLines = 1)
                }
            }
        }
    }
}
