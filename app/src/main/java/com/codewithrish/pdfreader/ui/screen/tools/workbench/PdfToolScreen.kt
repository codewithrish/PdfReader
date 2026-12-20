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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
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
import com.codewithrish.pdfreader.core.pdf.parsePercentRegion
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.components.DocumentPasswordField
import com.codewithrish.pdfreader.ui.screen.tools.studioTone
import com.codewithrish.pdfreader.ui.theme.StudioButton
import com.codewithrish.pdfreader.ui.theme.StudioHero
import com.codewithrish.pdfreader.ui.theme.StudioOnPrimary
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.io.File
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfToolScreen(tool: PdfTool, viewModel: PdfToolViewModel, goBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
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
            title = { Text("Stop this operation?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    viewModel.cancel()
                    goBack()
                }) { Text("Stop and leave") }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Keep working") } },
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

    val palette = studioPalette()
    Scaffold(
        containerColor = palette.canvas,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_tools)) },
                navigationIcon = {
                    IconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StudioHero(
                    title = tool.label,
                    subtitle = tool.description,
                    tone = tool.group.studioTone(),
                    compact = true,
                )
            }
            if (tool == PdfTool.SCAN) {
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
                    ) { Text("Capture page") }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val types = tool.inputTypes.toTypedArray()
                        if (tool.maximumFiles > 1) multiPicker.launch(types) else singlePicker.launch(types)
                    },
                    enabled = !state.busy && (tool.maximumFiles == 1 || state.inputs.size < tool.maximumFiles),
                ) {
                    Text(if (tool.maximumFiles == 1 && state.inputs.isNotEmpty()) "Replace file" else "Choose files")
                }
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
                            IconButton(onClick = { viewModel.moveInput(index, -1) }, enabled = !state.busy && index > 0) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(onClick = { viewModel.moveInput(index, 1) }, enabled = !state.busy && index < state.inputs.lastIndex) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                            }
                        }
                        IconButton(onClick = { viewModel.removeInput(index) }, enabled = !state.busy) {
                            Icon(Icons.Default.Close, contentDescription = "Remove file")
                        }
                    }
                }
            }
            state.inspection?.let { info ->
                item { Text("Pages: ${info.pageCount}", style = MaterialTheme.typography.labelLarge) }
                if (tool == PdfTool.FORM) {
                    item {
                        Text(if (info.fields.isEmpty()) "No form fields found." else
                            "Fields: ${info.fields.joinToString(limit = 20)}")
                    }
                }
            }
            if (state.inputs.isNotEmpty() && tool != PdfTool.HTML) {
                item { ToolOptions(tool, state, viewModel::changeOptions, viewModel::inspect) }
            }
            if ((tool == PdfTool.REDACT || tool == PdfTool.ADD_FIELD) && state.inputs.isNotEmpty()) {
                item { AreaPreview(state, tool, viewModel::preview) }
            }
            if (tool == PdfTool.HTML) {
                item {
                    OutlinedTextField(
                        value = sourceUrl,
                        onValueChange = { sourceUrl = it },
                        label = { Text("Web page URL") },
                        placeholder = { Text("https://example.com") },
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
                    ) { Text("Load web page") }
                }
                if (loadedUrl != null || state.html != null) {
                    item {
                        key(loadedUrl, state.html) { HtmlPrintPreview(state.html, loadedUrl) }
                    }
                }
            } else {
                item {
                    StudioButton(modifier = Modifier.fillMaxWidth(), enabled = !state.busy && state.inputs.size >= tool.minimumFiles, onClick = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        viewModel.generate(tool)
                    }) {
                        Text(
                            if (tool.outputExtension == "pdf") "Create PDF" else "Create ${tool.outputExtension.uppercase()}",
                            color = if (!state.busy && state.inputs.size >= tool.minimumFiles) StudioOnPrimary else palette.muted,
                            style = MaterialTheme.typography.labelLarge,
                        )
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
                    ) { Text("Save images to Gallery") }
                }
            }
            if (state.busy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            state.output?.let { output ->
                item {
                    StudioPanel {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Output ready", style = MaterialTheme.typography.titleMedium)
                            Text(output.file.name)
                            Text(output.size, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { previewOutput = true }, enabled = !state.busy) {
                                Text(when (tool.outputExtension) {
                                    "pdf" -> "Preview PDF"
                                    "zip" -> "View ZIP contents"
                                    "pptx" -> "Preview slides"
                                    else -> "Preview output"
                                })
                            }
                            if (tool == PdfTool.JPG && output.galleryCount == 0) {
                                OutlinedButton(onClick = ::requestGallerySave, enabled = !state.busy) {
                                    Text("Save images to Gallery")
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { savePicker.launch(output.file.name) }, enabled = !state.busy) {
                                    Text(if (tool.outputExtension == "zip") "Save ZIP" else "Save a copy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val uri = providerUri(context, output.file)
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = tool.outputType
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            clipData = ClipData.newRawUri(output.file.name, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, null))
                                    },
                                    enabled = !state.busy,
                                ) { Text("Share") }
                            }
                            if (state.saved) Text("Copy saved.")
                            if (output.galleryCount > 0) Text(
                                if (output.galleryCount == 1) "1 image saved to Gallery."
                                else "${output.galleryCount} images saved to Gallery.",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolOptions(
    tool: PdfTool,
    state: ToolState,
    onChange: ((PdfToolOptions) -> PdfToolOptions) -> Unit,
    onInspect: () -> Unit,
) {
    val options = state.options
    val enabled = !state.busy
    val workflow = tool == PdfTool.WORKFLOW
    val hasRotation = tool == PdfTool.ROTATE || (workflow && PdfTool.ROTATE in options.workflow)
    val hasWatermark = tool == PdfTool.WATERMARK || (workflow && PdfTool.WATERMARK in options.workflow)
    val hasNumbering = workflow && PdfTool.NUMBER in options.workflow
    val hasProtection = tool == PdfTool.PROTECT || (workflow && PdfTool.PROTECT in options.workflow)
    val showSourcePassword = tool.maximumFiles == 1 && tool.inputTypes == listOf("application/pdf") &&
        (tool == PdfTool.UNLOCK || state.inspection?.encrypted != false || options.inputPassword.isNotEmpty())
    val editArea = tool in setOf(PdfTool.CROP, PdfTool.REDACT, PdfTool.ADD_FIELD)
    if (!workflow && !tool.usesPages && !tool.acceptsText && !tool.acceptsPosition &&
        !editArea && !showSourcePassword && tool != PdfTool.TRANSLATE && !hasProtection
    ) return
    StudioPanel {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (workflow) {
                Text("Choose steps in the order you want to run them.", style = MaterialTheme.typography.labelLarge)
                for (step in listOf(PdfTool.ROTATE, PdfTool.NUMBER, PdfTool.WATERMARK, PdfTool.COMPRESS, PdfTool.PROTECT)) {
                    val index = options.workflow.indexOf(step)
                    FilterChip(
                        selected = index >= 0,
                        enabled = enabled,
                        onClick = {
                            onChange { current ->
                                current.copy(workflow = if (index >= 0) current.workflow - step else current.workflow + step)
                            }
                        },
                        label = { Text(if (index >= 0) "${index + 1}. ${step.label}" else step.label) },
                    )
                }
                if (hasProtection) Text("Password protection runs last.")
            }
            if (tool.usesPages || hasRotation || hasWatermark || hasNumbering) {
                OutlinedTextField(
                    value = options.pages,
                    onValueChange = { text -> onChange { it.copy(pages = text) } },
                    label = { Text(if (tool.requiresPages) "Page numbers" else "Page numbers (optional)") },
                    supportingText = { Text(if (tool.requiresPages) "Example: 3, 1-2" else "Example: 1, 3-5. Leave blank for all pages.") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (hasRotation) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(90, 180, 270).forEach { angle ->
                        FilterChip(selected = options.angle == angle, onClick = { onChange { it.copy(angle = angle) } },
                            label = { Text("$angle°") }, enabled = enabled)
                    }
                }
            }
            if (tool.acceptsText || hasWatermark) {
                val label = when (tool) {
                    PdfTool.FORM -> "Field values"
                    PdfTool.SIGN -> "Signature text"
                    PdfTool.WATERMARK, PdfTool.WORKFLOW -> "Watermark text"
                    PdfTool.ADD_FIELD -> "Field name"
                    else -> "Text to add"
                }
                OutlinedTextField(
                    value = options.text,
                    onValueChange = { text -> onChange { it.copy(text = text) } },
                    label = { Text(label) },
                    supportingText = if (tool == PdfTool.FORM) {{ Text("Enter one field=value pair per line.") }} else null,
                    singleLine = tool != PdfTool.FORM,
                    minLines = if (tool == PdfTool.FORM) 3 else 1,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (tool.acceptsPosition || hasNumbering) {
                Column {
                    Text("Placement", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        maxItemsInEachRow = 3,
                    ) {
                        StampPosition.entries.forEach { position ->
                            FilterChip(
                                selected = options.position == position,
                                onClick = { onChange { it.copy(position = position) } },
                                enabled = enabled,
                                label = { Text(position.label) },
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
                    label = { Text(if (usingRegion) "Area in percent" else "Margins in points") },
                    supportingText = { Text(if (usingRegion) "Left, top, right, bottom. Example: 10, 20, 70, 35." else "Left, top, right, bottom.") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tool == PdfTool.REDACT) Text("The result has no searchable text. Review the saved copy before sharing it.")
            }
            if (showSourcePassword) {
                PasswordField(
                    options.inputPassword,
                    if (tool == PdfTool.UNLOCK) "Owner password" else "Source PDF password",
                    enabled,
                    onChange = { password -> onChange { it.copy(inputPassword = password) } },
                )
            }
            if (tool == PdfTool.FORM && state.inspection == null) {
                OutlinedButton(onClick = onInspect, enabled = enabled) { Text("Read form fields") }
            }
            if (tool == PdfTool.TRANSLATE) {
                OutlinedTextField(
                    value = options.sourceLanguage,
                    onValueChange = { code -> onChange { it.copy(sourceLanguage = code.take(12)) } },
                    label = { Text("Source language code") },
                    supportingText = { Text("Examples: en (English), hi (Hindi), es (Spanish)") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = options.targetLanguage,
                    onValueChange = { code -> onChange { it.copy(targetLanguage = code.take(12)) } },
                    label = { Text("Target language code") },
                    supportingText = { Text("The first translation downloads language models over Wi-Fi.") },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (hasProtection) {
                PasswordField(options.outputPassword, "New PDF password", enabled) { password ->
                    onChange { it.copy(outputPassword = password) }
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
        OutlinedButton(onClick = { loadPage(1) }, enabled = !state.busy) { Text("Preview page") }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Preview of page $page", style = MaterialTheme.typography.labelLarge)
        Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
            Image(bitmap.asImageBitmap(), contentDescription = "PDF page $page", modifier = Modifier.matchParentSize())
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
            OutlinedButton(onClick = { loadPage(page - 1) }, enabled = !state.busy && page > 1) { Text("Previous") }
            OutlinedButton(onClick = { loadPage(page + 1) }, enabled = !state.busy && page < (state.inspection?.pageCount ?: 1)) {
                Text("Next page")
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
        Text(if (url == null) {
            "Choose Save as PDF in Android’s print dialog. External images and styles are blocked for local files."
        } else {
            "Choose Save as PDF in Android’s print dialog. Pages that require scripts may look different."
        })
        Button(enabled = ready, onClick = {
            webView?.let {
                context.getSystemService(PrintManager::class.java).print(
                    "Web page", it.createPrintDocumentAdapter("Web page"),
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
                )
            }
        }) { Text("Print or save as PDF") }
    }
}

internal fun providerUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
