package com.codewithrish.pdfreader.ui.screen.tools.workbench

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.core.pdf.WatermarkStyle
import com.codewithrish.pdfreader.core.pdf.parsePercentRegion
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.components.DocumentPasswordField
import com.codewithrish.pdfreader.ui.screen.tools.studioTone
import com.codewithrish.pdfreader.ui.screen.tools.toolDescription
import com.codewithrish.pdfreader.ui.screen.tools.toolTitle
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.screen.tools.organize.OrganizePagesPanel
import com.codewithrish.pdfreader.ui.theme.StudioButton
import com.codewithrish.pdfreader.ui.theme.StudioHero
import com.codewithrish.pdfreader.ui.theme.StudioOnPrimary
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.rememberStudioHaptics
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
internal data class PdfToolRoute(val tool: String, val source: String? = null, val sources: List<String> = emptyList())

internal fun NavController.navigateToPdfTool(tool: PdfTool) = navigate(PdfToolRoute(tool.name))

internal fun NavController.navigateToPdfTool(tool: PdfTool, source: Uri) =
    navigate(PdfToolRoute(tool.name, source.toString()))

internal fun NavController.navigateToPdfTool(tool: PdfTool, sources: List<Uri>) =
    navigate(PdfToolRoute(tool.name, sources = sources.map(Uri::toString)))

internal fun NavGraphBuilder.pdfToolScreen(goBack: () -> Unit) {
    animatedComposable<PdfToolRoute> { entry ->
        val route = entry.toRoute<PdfToolRoute>()
        val tool = PdfTool.valueOf(route.tool)
        val viewModel: PdfToolViewModel = hiltViewModel()
        LaunchedEffect(route) {
            viewModel.seedInputs(tool, (listOfNotNull(route.source) + route.sources).map(Uri::parse))
        }
        if (tool == PdfTool.MERGE) {
            MergeWorkbench(viewModel, goBack)
        } else {
            PdfToolScreen(tool, viewModel, goBack)
        }
    }
}

@Composable
private fun PdfToolScreen(tool: PdfTool, viewModel: PdfToolViewModel, goBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val haptics = rememberStudioHaptics()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val doneSnackbar = stringResource(R.string.workbench_done_snackbar)
    val savedSnackbar = stringResource(R.string.workbench_saved_snackbar)
    val shareSnackbar = stringResource(R.string.workbench_share_snackbar)
    val compression = tool == PdfTool.COMPRESS
    var searchableScan by rememberSaveable { mutableStateOf(true) }
    var presetKb by rememberSaveable { mutableStateOf(200) }
    var customKb by rememberSaveable { mutableStateOf("") }
    val targetKb = if (presetKb > 0) presetKb else customKb.toIntOrNull()
    val canGenerate = !state.busy && state.inputs.size >= tool.minimumFiles &&
        (!compression || targetKb != null && targetKb in 1..100_000) &&
        (tool != PdfTool.ORGANIZE || state.options.pageOrganization?.outputPages?.isNotEmpty() == true) &&
        (tool != PdfTool.WATERMARK || state.options.text.isNotBlank()) &&
        (tool != PdfTool.SIGN || state.options.signatureImagePath != null || state.options.text.isNotBlank()) &&
        (tool != PdfTool.UNLOCK || state.options.inputPassword.isNotEmpty()) &&
        (!state.sourceLocked || state.options.inputPassword.isNotEmpty())

    var acknowledgedOutputPath by rememberSaveable { mutableStateOf<String?>(null) }
    var acknowledgedSavedPath by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(state.output?.file?.absolutePath) {
        val outputPath = state.output?.file?.absolutePath
        if (outputPath == null) {
            acknowledgedOutputPath = null
            acknowledgedSavedPath = null
            return@LaunchedEffect
        }
        if (outputPath != acknowledgedOutputPath) {
            acknowledgedOutputPath = outputPath
            haptics.confirm()
            val lastIndex = listState.layoutInfo.totalItemsCount - 1
            if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(doneSnackbar)
        }
    }
    LaunchedEffect(state.saved, state.output?.file?.absolutePath) {
        val outputPath = state.output?.file?.absolutePath
        if (state.saved && outputPath != null && outputPath != acknowledgedSavedPath) {
            acknowledgedSavedPath = outputPath
            haptics.confirm()
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(savedSnackbar)
        }
    }
    LaunchedEffect(state.error) {
        if (state.error != null) {
            haptics.reject()
        }
    }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    var previewOutput by rememberSaveable { mutableStateOf(false) }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    var sourceUrl by rememberSaveable { mutableStateOf("") }
    var loadedUrl by rememberSaveable { mutableStateOf<String?>(null) }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            loadedUrl = null
            viewModel.addInputs(tool, listOf(it))
        }
    }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        viewModel.addInputs(tool, it)
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(tool.outputType)) {
        it?.let(viewModel::save)
    }
    fun saveImages() {
        if (state.output == null) viewModel.generate(tool, saveImages = true)
        else viewModel.saveImagesToGallery()
    }
    val galleryPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) saveImages()
        else viewModel.showError("Allow storage access to save images to Gallery.")
    }
    fun requestGallerySave() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            galleryPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else saveImages()
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val file = cameraFile?.let(::File)
        cameraFile = null
        if (file != null) {
            if (captured) viewModel.addInputs(tool, listOf(providerUri(context, file)))
            else file.delete()
        }
    }

    fun back() {
        if (state.busy) confirmExit = true else goBack()
    }
    BackHandler(enabled = state.busy) { back() }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.workbench_stop)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    viewModel.cancel()
                    goBack()
                }) { Text(stringResource(R.string.workbench_stop_leave)) }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.workbench_keep_working)) } },
        )
    }

    state.output?.takeIf { previewOutput }?.let { output ->
        val close = { previewOutput = false }
        when (tool.outputExtension) {
            "pdf" -> {
                val password = if (tool == PdfTool.PROTECT || PdfTool.PROTECT in state.options.workflow) {
                    state.options.outputPassword
                } else ""
                PdfOutputPreview(providerUri(context, output.file), password, close)
            }
            "zip" -> OutputArchivePreview(output.file, onClose = close)
            "pptx" -> OutputArchivePreview(output.file, slides = true, onClose = close)
            else -> ToolDocumentPreview(output.file, onClose = close)
        }
    }

    val activity = LocalActivity.current
    val scannerError = stringResource(R.string.scan_unavailable)
    val documentScanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            if (pages.isNotEmpty()) viewModel.addInputs(tool, pages.map { it.imageUri })
            else viewModel.showError(scannerError)
        }
    }
    fun chooseFiles() {
        haptics.tap()
        val types = tool.inputTypes.toTypedArray()
        if (tool.maximumFiles > 1) multiPicker.launch(types) else singlePicker.launch(types)
    }
    val palette = studioPalette()
    val title = if (tool == PdfTool.ORGANIZE) stringResource(R.string.catalog_organize_pages) else toolTitle(tool)
    ToolWorkbenchScaffold(
        title = title,
        onBack = ::back,
        listState = listState,
        snackbarHostState = snackbarHostState,
        bottomActions = if (tool == PdfTool.HTML) null else {
            {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val output = state.output
                    when {
                        state.busy -> TextButton(onClick = { haptics.tap(); viewModel.cancel() }) { Text(stringResource(android.R.string.cancel)) }
                        output != null -> {
                            StudioButton(onClick = {
                                haptics.tap()
                                scope.launch { snackbarHostState.showSnackbar(shareSnackbar) }
                                try {
                                    val uri = providerUri(context, output.file)
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = tool.outputType
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        clipData = ClipData.newRawUri(output.file.name, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, null))
                                } catch (error: Exception) {
                                    com.codewithrish.pdfreader.core.analytics.NonFatal.report("pdf_tool_share", error)
                                }
                            }) { Text(stringResource(R.string.viewer_share), color = StudioOnPrimary) }
                            OutlinedButton(onClick = { haptics.tap(); savePicker.launch(output.file.name) }) {
                                if (state.saved) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF10B981))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.workbench_cta_saved))
                                } else {
                                    Text(stringResource(R.string.form_save))
                                }
                            }
                            TextButton(onClick = ::chooseFiles) { Text(stringResource(R.string.form_pick)) }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = ::chooseFiles,
                                enabled = tool.maximumFiles == 1 || state.inputs.size < tool.maximumFiles,
                            ) { Text(stringResource(R.string.form_pick)) }
                            StudioButton(enabled = canGenerate, onClick = {
                                haptics.tap()
                                focusManager.clearFocus()
                                keyboard?.hide()
                                viewModel.generate(tool, targetKb = targetKb.takeIf { compression }, searchableScan = searchableScan)
                            }) {
                                val ctaText = when (tool) {
                                    PdfTool.UNLOCK -> stringResource(R.string.workbench_cta_unlock)
                                    PdfTool.COMPRESS -> stringResource(R.string.workbench_cta_compress)
                                    PdfTool.SIGN -> stringResource(R.string.workbench_cta_sign)
                                    PdfTool.WATERMARK -> stringResource(R.string.workbench_cta_watermark)
                                    PdfTool.PROTECT -> stringResource(R.string.workbench_cta_protect)
                                    else -> if (tool.outputExtension == "pdf") stringResource(R.string.tools_create_pdf)
                                    else stringResource(R.string.tools_create_format, tool.outputExtension.uppercase())
                                }
                                Text(
                                    ctaText,
                                    color = if (canGenerate) StudioOnPrimary else palette.muted,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) {
        item {
            StudioHero(
                title = title,
                subtitle = if (tool == PdfTool.ORGANIZE) stringResource(R.string.catalog_organize_detail) else toolDescription(tool),
                tone = tool.group.studioTone(),
                compact = true,
            )
        }
        if (tool == PdfTool.SCAN) {
            item {
                StudioButton(
                    onClick = {
                        if (activity == null) {
                            viewModel.showError(scannerError)
                        } else {
                            val scannerOptions = GmsDocumentScannerOptions.Builder()
                                .setGalleryImportAllowed(true)
                                .setPageLimit(tool.maximumFiles - state.inputs.size)
                                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                                .build()
                            GmsDocumentScanning.getClient(scannerOptions).getStartScanIntent(activity)
                                .addOnSuccessListener { documentScanner.launch(IntentSenderRequest.Builder(it).build()) }
                                .addOnFailureListener {
                                    com.codewithrish.pdfreader.core.analytics.NonFatal.report("document_scanner", it)
                                    viewModel.showError(scannerError)
                                }
                        }
                    },
                    enabled = !state.busy && state.inputs.size < tool.maximumFiles,
                ) { Text(stringResource(R.string.scan_open), color = StudioOnPrimary) }
            }
            if (state.inputs.isNotEmpty()) item { Text(stringResource(R.string.scan_review)) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = searchableScan, enabled = !state.busy,
                        onCheckedChange = { searchableScan = it; viewModel.clearResult() },
                    )
                    Text(stringResource(R.string.scan_searchable))
                }
            }
            item {
                Button(
                    onClick = {
                        var file: File? = null
                        try {
                            file = File.createTempFile("capture-", ".jpg", context.cacheDir)
                            cameraFile = file.absolutePath
                            camera.launch(providerUri(context, file))
                        } catch (_: ActivityNotFoundException) {
                            cameraFile = null
                            file?.delete()
                            viewModel.showError("No camera app is available. You can choose images instead.")
                        }
                    },
                    enabled = !state.busy && state.inputs.size < tool.maximumFiles,
                ) { Text(stringResource(R.string.workbench_capture_page)) }
            }
        }
        if (tool == PdfTool.HTML) item {
            OutlinedButton(onClick = ::chooseFiles, enabled = !state.busy) { Text(stringResource(R.string.form_pick)) }
        }
        itemsIndexed(state.inputs, key = { _, input -> input.uri.toString() }) { index, input ->
            StudioPanel(Modifier.animateItem()) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        Text(
                            if (tool.maximumFiles > 1) "${index + 1}. ${input.label}" else input.label,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        input.size?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (state.inputs.size > 1) {
                        IconButton(onClick = { haptics.tap(); viewModel.moveInput(index, -1) }, enabled = !state.busy && index > 0) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.workbench_move_up))
                        }
                        IconButton(onClick = { haptics.tap(); viewModel.moveInput(index, 1) }, enabled = !state.busy && index < state.inputs.lastIndex) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.workbench_move_down))
                        }
                    }
                    IconButton(onClick = { haptics.tap(); viewModel.removeInput(index) }, enabled = !state.busy) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.workbench_remove_file))
                    }
                }
            }
        }
        state.inspection?.let { info ->
            item { Text(stringResource(R.string.workbench_number_of_pages, info.pageCount), style = MaterialTheme.typography.labelLarge) }
            if (tool == PdfTool.FORM) {
                item {
                    Text(
                        if (info.fields.isEmpty()) stringResource(R.string.workbench_no_fields)
                        else stringResource(R.string.workbench_field_list, info.fields.joinToString(limit = 20))
                    )
                }
            }
        }
        if (compression) item {
            StudioPanel {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.tools_target), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(50, 100, 200, 500, 0).forEach { kb ->
                            FilterChip(
                                selected = presetKb == kb,
                                enabled = !state.busy,
                                onClick = { haptics.select(); presetKb = kb; viewModel.clearResult() },
                                label = { Text(if (kb == 0) stringResource(R.string.tools_custom_kb) else stringResource(R.string.workbench_size_kb, kb)) },
                            )
                        }
                    }
                    if (presetKb == 0) {
                        OutlinedTextField(
                            value = customKb,
                            onValueChange = { customKb = it.filter { digit -> digit in '0'..'9' }.take(6); viewModel.clearResult() },
                            label = { Text(stringResource(R.string.tools_custom_kb)) },
                            singleLine = true, enabled = !state.busy,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(stringResource(R.string.tools_target_info), style = MaterialTheme.typography.bodySmall)
                    if (state.inputs.size == 1 && (!state.sourceLocked || state.options.inputPassword.isNotBlank())) {
                        TextButton(onClick = { haptics.tap(); viewModel.preview(1) }, enabled = !state.busy) {
                            Text(stringResource(R.string.tools_preview_source))
                        }
                        state.preview?.let { bitmap ->
                            Image(
                                bitmap.asImageBitmap(), stringResource(R.string.tools_preview_source),
                                Modifier.fillMaxWidth().height(180.dp),
                            )
                        }
                    }
                }
            }
        }
        if (state.inputs.isNotEmpty() && tool != PdfTool.HTML) {
            item {
                ToolOptions(
                    tool = tool,
                    state = state,
                    onChange = viewModel::changeOptions,
                    onInspect = viewModel::inspect,
                    onPreview = viewModel::preview,
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                )
            }
        }
        if (tool == PdfTool.ORGANIZE) {
            val source = state.inputs.singleOrNull()
            val pages = state.inspection?.pageCount
            if (source != null && pages != null) {
                item(key = "organize_pages") {
                    OrganizePagesPanel(
                        source = source.uri,
                        password = state.options.inputPassword,
                        pageCount = pages,
                        selection = state.options.pageOrganization,
                        enabled = !state.busy,
                        onChange = { selection -> viewModel.changeOptions { it.copy(pageOrganization = selection) } },
                    )
                }
            }
        }
        if ((tool == PdfTool.REDACT || tool == PdfTool.ADD_FIELD) && state.inputs.isNotEmpty()) {
            item { AreaPreview(state, tool, viewModel::preview) }
        }
        if (tool == PdfTool.HTML) {
            item {
                OutlinedTextField(
                    value = sourceUrl,
                    onValueChange = { sourceUrl = it },
                    label = { Text(stringResource(R.string.workbench_web_url)) },
                    placeholder = { Text(stringResource(R.string.workbench_url_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                val parsed = Uri.parse(sourceUrl.trim())
                OutlinedButton(
                    onClick = { loadedUrl = parsed.toString() },
                    enabled = parsed.scheme.equals("https", ignoreCase = true) &&
                        !parsed.host.isNullOrBlank() && parsed.userInfo == null,
                ) { Text(stringResource(R.string.workbench_web_load)) }
            }
            if (loadedUrl != null || state.html != null) {
                item {
                    key(loadedUrl, state.html) { HtmlPrintPreview(state.html, loadedUrl) }
                }
            }
        }
        if (tool == PdfTool.JPG && state.output == null) {
            item {
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.busy && state.inputs.size >= tool.minimumFiles,
                    onClick = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        requestGallerySave()
                    },
                ) { Text(stringResource(R.string.workbench_save_images)) }
            }
        }
        state.error?.let { error ->
            item(key = "tool_error") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFFCA5A5))
                        Text(error, color = palette.ink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        state.output?.let { output ->
            item(key = "tool_output") {
                AnimatedVisibility(visible = true, enter = fadeIn() + scaleIn(initialScale = 0.96f)) {
                    StudioPanel {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Color(0xFF10B981))
                                Text(stringResource(R.string.tools_output_ready), style = MaterialTheme.typography.titleMedium)
                            }
                            Text(stringResource(R.string.tools_original_kept), style = MaterialTheme.typography.bodySmall)
                            Text(output.file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(output.size, style = MaterialTheme.typography.bodySmall)
                            val launchOneSend = LocalOneSendLauncher.current
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { haptics.tap(); previewOutput = true }, enabled = !state.busy) {
                                    Text(stringResource(when (tool.outputExtension) {
                                        "pdf" -> R.string.workbench_preview_pdf
                                        "zip" -> R.string.workbench_zip_view
                                        "pptx" -> R.string.workbench_slides_view
                                        else -> R.string.workbench_preview_output
                                    }))
                                }
                                TextButton(
                                    onClick = {
                                        haptics.tap()
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        launchOneSend(listOf(providerUri(context, output.file)), false)
                                    },
                                    enabled = !state.busy,
                                ) {
                                    Text(stringResource(R.string.onesend_send_via))
                                }
                            }
                            if (tool == PdfTool.JPG && output.galleryCount == 0) {
                                OutlinedButton(onClick = { haptics.tap(); requestGallerySave() }, enabled = !state.busy) {
                                    Text(stringResource(R.string.workbench_save_images))
                                }
                            }
                            if (output.searchable) {
                                PdfOcrNoteAction(saved = output.ocrNoteSaved, enabled = !state.busy, onSave = viewModel::saveOcrNote)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    if (output.searchableCopySaved) {
                                        Text(stringResource(R.string.catalog_searchable_saved))
                                    } else {
                                        TextButton(onClick = { haptics.tap(); viewModel.saveSearchablePdfToLibrary() }, enabled = !state.busy) {
                                            Text(stringResource(R.string.catalog_save_searchable))
                                        }
                                    }
                                }
                            }
                            if (state.saved) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF10B981))
                                    Text(stringResource(R.string.workbench_copy_saved), color = Color(0xFF10B981), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (output.galleryCount > 0) Text(
                                pluralStringResource(R.plurals.workbench_gallery_count, output.galleryCount, output.galleryCount),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val WatermarkColors = listOf(
    0xFF6E2D2D.toInt(), // Deep burgundy
    0xFF475569.toInt(), // Slate gray
    0xFF1E3A8A.toInt(), // Navy blue
    0xFF047857.toInt(), // Emerald green
    0xFFB45309.toInt(), // Warm amber
)

@Composable
private fun ToolOptions(
    tool: PdfTool,
    state: ToolState,
    onChange: ((PdfToolOptions) -> PdfToolOptions) -> Unit,
    onInspect: () -> Unit,
    onPreview: (Int) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val haptics = rememberStudioHaptics()
    val options = state.options
    val enabled = !state.busy
    val workflow = tool == PdfTool.WORKFLOW
    val hasRotation = tool == PdfTool.ROTATE || (workflow && PdfTool.ROTATE in options.workflow)
    val hasWatermark = tool == PdfTool.WATERMARK || (workflow && PdfTool.WATERMARK in options.workflow)
    val hasNumbering = workflow && PdfTool.NUMBER in options.workflow
    val hasProtection = tool == PdfTool.PROTECT || (workflow && PdfTool.PROTECT in options.workflow)
    val showSourcePassword = tool == PdfTool.UNLOCK || (
        tool.maximumFiles == 1 && tool.inputTypes == listOf("application/pdf") &&
            (state.sourceLocked || state.inspection?.encrypted == true)
        )
    val editArea = tool in setOf(PdfTool.CROP, PdfTool.REDACT, PdfTool.ADD_FIELD)
    val usesRange = tool.usesPages && tool != PdfTool.ORGANIZE
    var drawSignatureMode by rememberSaveable(tool) { mutableStateOf(true) }
    if (!workflow && !usesRange && !tool.acceptsText && !tool.acceptsPosition &&
        !editArea && !showSourcePassword && tool != PdfTool.TRANSLATE && !hasProtection
    ) return
    StudioPanel {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (workflow) {
                Text(stringResource(R.string.workbench_order_steps), style = MaterialTheme.typography.labelLarge)
                for (step in listOf(PdfTool.ROTATE, PdfTool.NUMBER, PdfTool.WATERMARK, PdfTool.COMPRESS, PdfTool.PROTECT)) {
                    val index = options.workflow.indexOf(step)
                    FilterChip(
                        selected = index >= 0,
                        enabled = enabled,
                        onClick = {
                            haptics.select()
                            onChange { current ->
                                current.copy(workflow = if (index >= 0) current.workflow - step else current.workflow + step)
                            }
                        },
                        label = {
                            val title = toolTitle(step)
                            Text(if (index >= 0) stringResource(R.string.workbench_numbered_action, index + 1, title) else title)
                        },
                    )
                }
                if (hasProtection) Text(stringResource(R.string.workbench_password_last))
            }
            if (usesRange || hasRotation || hasWatermark || hasNumbering) {
                OutlinedTextField(
                    value = options.pages,
                    onValueChange = { text -> onChange { it.copy(pages = text) } },
                    label = { Text(stringResource(if (tool.requiresPages) R.string.tool_label_number else R.string.workbench_optional_pages)) },
                    supportingText = { Text(stringResource(if (tool.requiresPages) R.string.workbench_page_example else R.string.workbench_optional_page_example)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (hasRotation) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(90, 180, 270).forEach { angle ->
                        FilterChip(selected = options.angle == angle, onClick = { haptics.select(); onChange { it.copy(angle = angle) } },
                            label = { Text(stringResource(R.string.workbench_angle, angle)) }, enabled = enabled)
                    }
                }
            }
            if (tool == PdfTool.SIGN) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = drawSignatureMode,
                        enabled = enabled,
                        onClick = { haptics.select(); drawSignatureMode = true },
                        label = { Text(stringResource(R.string.sign_mode_draw)) },
                    )
                    FilterChip(
                        selected = !drawSignatureMode,
                        enabled = enabled,
                        onClick = {
                            haptics.select()
                            drawSignatureMode = false
                            onChange { it.copy(signatureImagePath = null) }
                        },
                        label = { Text(stringResource(R.string.sign_mode_type)) },
                    )
                }
                if (drawSignatureMode) {
                    SignaturePadSection(
                        selectedPath = options.signatureImagePath,
                        enabled = enabled,
                        onSelectPath = { path -> onChange { it.copy(signatureImagePath = path) } },
                        onSavedMessage = onShowMessage,
                    )
                }
            }
            val showTextField = (tool.acceptsText || hasWatermark) && (tool != PdfTool.SIGN || !drawSignatureMode)
            if (showTextField) {
                val label = stringResource(when (tool) {
                    PdfTool.FORM -> R.string.workbench_field_values
                    PdfTool.SIGN -> R.string.workbench_signature_text
                    PdfTool.WATERMARK, PdfTool.WORKFLOW -> R.string.workbench_watermark_text
                    PdfTool.ADD_FIELD -> R.string.workbench_field_name
                    else -> R.string.workbench_text_to_add
                })
                OutlinedTextField(
                    value = options.text,
                    onValueChange = { text -> onChange { it.copy(text = text) } },
                    label = { Text(label) },
                    supportingText = if (tool == PdfTool.FORM) {{ Text(stringResource(R.string.workbench_field_help)) }} else null,
                    singleLine = tool != PdfTool.FORM,
                    minLines = if (tool == PdfTool.FORM) 3 else 1,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (hasWatermark) {
                WatermarkControls(options = options, state = state, enabled = enabled, onChange = onChange, onPreview = onPreview)
            }
            if (tool.acceptsPosition || hasNumbering) {
                Column {
                    Text(stringResource(R.string.workbench_placement), style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        maxItemsInEachRow = 3,
                    ) {
                        StampPosition.entries.forEach { position ->
                            FilterChip(
                                selected = options.position == position,
                                onClick = { haptics.select(); onChange { it.copy(position = position) } },
                                enabled = enabled,
                                label = {
                                    Text(stringResource(when (position) {
                                        StampPosition.TOP_LEFT -> R.string.workbench_position_top_left
                                        StampPosition.TOP_CENTER -> R.string.workbench_position_top_center
                                        StampPosition.TOP_RIGHT -> R.string.workbench_position_top_right
                                        StampPosition.CENTER -> R.string.workbench_position_center
                                        StampPosition.BOTTOM_LEFT -> R.string.workbench_position_bottom_left
                                        StampPosition.BOTTOM_CENTER -> R.string.workbench_position_bottom_center
                                        StampPosition.BOTTOM_RIGHT -> R.string.workbench_position_bottom_right
                                    }))
                                },
                            )
                        }
                    }
                }
            }
            if (editArea) {
                val usingRegion = tool != PdfTool.CROP
                OutlinedTextField(
                    value = if (usingRegion) options.region else options.margins,
                    onValueChange = { value -> onChange { if (usingRegion) it.copy(region = value) else it.copy(margins = value) } },
                    label = { Text(stringResource(if (usingRegion) R.string.workbench_percent_area else R.string.workbench_margin_points)) },
                    supportingText = { Text(stringResource(if (usingRegion) R.string.workbench_percent_help else R.string.workbench_margin_help)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tool == PdfTool.REDACT) Text(stringResource(R.string.workbench_redact_result))
            }
            if (showSourcePassword) {
                PasswordField(
                    options.inputPassword,
                    stringResource(if (tool == PdfTool.UNLOCK) R.string.workbench_password_label else R.string.tools_source_password),
                    enabled,
                    onChange = { password -> onChange { it.copy(inputPassword = password) } },
                )
                if (tool == PdfTool.ORGANIZE && state.inspection == null) {
                    OutlinedButton(onClick = { haptics.tap(); onInspect() }, enabled = enabled && options.inputPassword.isNotEmpty()) {
                        Text(stringResource(R.string.catalog_open_pages))
                    }
                }
            }
            if (tool == PdfTool.FORM && state.inspection == null) {
                OutlinedButton(onClick = onInspect, enabled = enabled) { Text(stringResource(R.string.workbench_read_fields)) }
            }
            if (tool == PdfTool.TRANSLATE) {
                OutlinedTextField(
                    value = options.sourceLanguage,
                    onValueChange = { code -> onChange { it.copy(sourceLanguage = code.take(12)) } },
                    label = { Text(stringResource(R.string.workbench_source_language)) },
                    supportingText = { Text(stringResource(R.string.workbench_language_examples)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = options.targetLanguage,
                    onValueChange = { code -> onChange { it.copy(targetLanguage = code.take(12)) } },
                    label = { Text(stringResource(R.string.workbench_target_language)) },
                    supportingText = { Text(stringResource(R.string.workbench_language_download)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (hasProtection) {
                PasswordField(options.outputPassword, stringResource(R.string.workbench_new_password), enabled) { password ->
                    onChange { it.copy(outputPassword = password) }
                }
            }
        }
    }
}

@Composable
private fun WatermarkControls(
    options: PdfToolOptions,
    state: ToolState,
    enabled: Boolean,
    onChange: ((PdfToolOptions) -> PdfToolOptions) -> Unit,
    onPreview: (Int) -> Unit,
) {
    val haptics = rememberStudioHaptics()
    val palette = studioPalette()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.watermark_style), style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WatermarkStyle.entries.forEach { style ->
                val label = stringResource(when (style) {
                    WatermarkStyle.DIAGONAL -> R.string.watermark_style_diagonal
                    WatermarkStyle.CENTER -> R.string.watermark_style_center
                    WatermarkStyle.TILED -> R.string.watermark_style_tiled
                    WatermarkStyle.TOP_BANNER -> R.string.watermark_style_top
                    WatermarkStyle.BOTTOM_STAMP -> R.string.watermark_style_bottom
                })
                FilterChip(
                    selected = options.watermarkStyle == style,
                    enabled = enabled,
                    onClick = {
                        haptics.select()
                        val defaultAngle = when (style) {
                            WatermarkStyle.DIAGONAL -> -35
                            WatermarkStyle.TILED -> -30
                            WatermarkStyle.CENTER, WatermarkStyle.TOP_BANNER, WatermarkStyle.BOTTOM_STAMP -> 0
                        }
                        onChange { it.copy(watermarkStyle = style, watermarkAngle = defaultAngle) }
                    },
                    label = { Text(label) },
                )
            }
        }
        Column {
            Text(stringResource(R.string.watermark_angle, options.watermarkAngle), style = MaterialTheme.typography.bodySmall)
            Slider(
                value = options.watermarkAngle.toFloat(),
                onValueChange = { v -> onChange { it.copy(watermarkAngle = v.toInt()) } },
                valueRange = -90f..90f,
                enabled = enabled,
            )
        }
        Column {
            Text(stringResource(R.string.watermark_size, options.watermarkSize), style = MaterialTheme.typography.bodySmall)
            Slider(
                value = options.watermarkSize.toFloat(),
                onValueChange = { v -> onChange { it.copy(watermarkSize = v.toInt()) } },
                valueRange = 18f..96f,
                enabled = enabled,
            )
        }
        Column {
            Text(
                stringResource(R.string.watermark_opacity, (options.watermarkOpacity * 100).toInt()),
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = options.watermarkOpacity,
                onValueChange = { v -> onChange { it.copy(watermarkOpacity = v) } },
                valueRange = 0.10f..0.80f,
                enabled = enabled,
            )
        }
        Text(stringResource(R.string.watermark_color), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            WatermarkColors.forEach { colorArgb ->
                val selected = options.watermarkColorArgb == colorArgb
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) palette.amberInk else Color.White.copy(alpha = 0.6f), CircleShape)
                        .clickable(enabled = enabled) {
                            haptics.select()
                            onChange { it.copy(watermarkColorArgb = colorArgb) }
                        },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.watermark_preview), style = MaterialTheme.typography.labelLarge)
            if (state.inputs.size == 1 && state.preview == null && (!state.sourceLocked || options.inputPassword.isNotBlank())) {
                TextButton(onClick = { haptics.tap(); onPreview(1) }, enabled = enabled) {
                    Text(stringResource(R.string.workbench_preview_page))
                }
            }
        }
        WatermarkLivePreview(
            text = options.text.ifBlank { stringResource(R.string.watermark_sample_text) },
            options = options,
            pageBitmap = state.preview,
        )
    }
}

@Composable
private fun WatermarkLivePreview(
    text: String,
    options: PdfToolOptions,
    pageBitmap: android.graphics.Bitmap?,
) {
    val palette = studioPalette()
    val aspect = if (pageBitmap != null && pageBitmap.height > 0) {
        (pageBitmap.width.toFloat() / pageBitmap.height).coerceIn(0.6f, 1.6f)
    } else 595f / 842f
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .border(1.dp, palette.line, RoundedCornerShape(12.dp)),
    ) {
        if (pageBitmap != null) {
            Image(
                pageBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.watermark_preview),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (pageBitmap == null) {
                // Draw subtle document lines so the preview feels like a real page
                val linePaintColor = Color(0xFFE2E8F0)
                val margin = w * 0.10f
                drawRect(Color(0xFFCBD5E1), Offset(margin, h * 0.08f), Size(w * 0.42f, h * 0.022f))
                for (i in 0..11) {
                    val y = h * (0.16f + i * 0.06f)
                    val lineW = if (i % 4 == 3) w * 0.56f else w * 0.80f
                    drawRect(linePaintColor, Offset(margin, y), Size(lineW, h * 0.012f))
                }
            }
            val scale = w / 595f
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = options.watermarkColorArgb
                alpha = (options.watermarkOpacity.coerceIn(0.05f, 1f) * 255).toInt()
                textSize = (options.watermarkSize * scale).coerceAtLeast(8f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                textAlign = android.graphics.Paint.Align.CENTER
            }
            val canvas = drawContext.canvas.nativeCanvas
            val drawLabel: (Float, Float, Float) -> Unit = { cx, cy, angle ->
                canvas.save()
                canvas.rotate(angle, cx, cy)
                val metrics = paint.fontMetrics
                val baseline = cy - (metrics.ascent + metrics.descent) / 2f
                canvas.drawText(text, cx, baseline, paint)
                canvas.restore()
            }
            when (options.watermarkStyle) {
                WatermarkStyle.DIAGONAL -> drawLabel(w / 2f, h / 2f, options.watermarkAngle.toFloat())
                WatermarkStyle.CENTER -> drawLabel(w / 2f, h / 2f, options.watermarkAngle.toFloat())
                WatermarkStyle.TOP_BANNER -> drawLabel(w / 2f, h * 0.12f, options.watermarkAngle.toFloat())
                WatermarkStyle.BOTTOM_STAMP -> drawLabel(w / 2f, h * 0.88f, options.watermarkAngle.toFloat())
                WatermarkStyle.TILED -> {
                    paint.textSize = (options.watermarkSize * 0.62f * scale).coerceAtLeast(6f)
                    val rows = 4
                    val cols = 3
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val cx = w * (c + 0.5f) / cols
                            val cy = h * (r + 0.5f) / rows
                            drawLabel(cx, cy, options.watermarkAngle.toFloat())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaPreview(state: ToolState, tool: PdfTool, loadPage: (Int) -> Unit) {
    val bitmap = state.preview
    val page = state.previewPage
    if (bitmap == null) {
        OutlinedButton(onClick = { loadPage(1) }, enabled = !state.busy) { Text(stringResource(R.string.workbench_preview_page)) }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.workbench_page_preview, page), style = MaterialTheme.typography.labelLarge)
        Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
            Image(bitmap.asImageBitmap(), contentDescription = stringResource(R.string.workbench_page, page), modifier = Modifier.matchParentSize())
            val region = runCatching { parsePercentRegion(state.options.region) }.getOrNull()
            if (region != null) {
                val (left, top, right, bottom) = region
                val color = if (tool == PdfTool.REDACT) Color.Black else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                Canvas(Modifier.matchParentSize()) {
                    drawRect(
                        color = color,
                        topLeft = Offset(size.width * left / 100, size.height * top / 100),
                        size = Size(size.width * (right - left) / 100, size.height * (bottom - top) / 100),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { loadPage(page - 1) }, enabled = !state.busy && page > 1) { Text(stringResource(R.string.workbench_previous)) }
            OutlinedButton(onClick = { loadPage(page + 1) }, enabled = !state.busy && page < (state.inspection?.pageCount ?: 1)) {
                Text(stringResource(R.string.workbench_next_page))
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, label: String, enabled: Boolean, onChange: (String) -> Unit) {
    DocumentPasswordField(value = value, label = label, onChange = onChange, enabled = enabled)
}

@Composable
private fun HtmlPrintPreview(html: String?, url: String?) {
    val context = LocalContext.current
    var webView by remember(html, url) { mutableStateOf<WebView?>(null) }
    var ready by remember(html, url) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(300.dp),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = url == null
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) { ready = true }
                        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                            url == null || !request.url.scheme.equals("https", ignoreCase = true)
                    }
                    if (url != null) loadUrl(url)
                    else loadDataWithBaseURL(null, html.orEmpty(), "text/html", "UTF-8", null)
                    webView = this
                }
            },
            onRelease = { it.destroy() },
        )
        Text(stringResource(if (url == null) R.string.workbench_local_print_hint else R.string.workbench_remote_print_hint))
        val printName = stringResource(R.string.workbench_print_name)
        Button(enabled = ready, onClick = {
            webView?.let {
                context.getSystemService(PrintManager::class.java).print(
                    printName, it.createPrintDocumentAdapter(printName),
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
                )
            }
        }) { Text(stringResource(R.string.workbench_web_print)) }
    }
}

internal fun providerUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
