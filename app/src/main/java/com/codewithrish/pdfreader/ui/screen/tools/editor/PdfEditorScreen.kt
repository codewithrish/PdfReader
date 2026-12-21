package com.codewithrish.pdfreader.ui.screen.tools.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.ShapeLine
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
internal data class PdfEditorRoute(val source: String? = null)

internal fun NavController.navigateToPdfEditor(source: Uri? = null) =
    navigate(PdfEditorRoute(source?.toString())) { launchSingleTop = true }

internal fun NavGraphBuilder.pdfEditorScreen(
    onBack: () -> Unit,
    onRunOcr: (Uri) -> Unit,
) {
    animatedComposable<PdfEditorRoute> { entry ->
        val route = entry.toRoute<PdfEditorRoute>().source
        PdfEditorScreen(
            initialSource = route?.let(Uri::parse),
            onBack = onBack,
            onRunOcr = onRunOcr,
        )
    }
}

@Composable
internal fun PdfEditorScreen(
    initialSource: Uri? = null,
    onBack: () -> Unit,
    onRunOcr: (Uri) -> Unit,
) {
    TrackScreenViewEvent("pdf_editor")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = studioPalette()
    val analytics = LocalAnalyticsHelper.current
    val launchOneSend = LocalOneSendLauncher.current

    var sourceUri by remember { mutableStateOf(initialSource) }
    var password by remember { mutableStateOf("") }
    var needsPassword by remember { mutableStateOf(false) }
    var passwordDraft by remember { mutableStateOf("") }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageInfo by remember { mutableStateOf<PdfEditorPageInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    var activeTool by remember { mutableStateOf(PdfEditorTool.SELECT) }
    var selectedShape by remember { mutableStateOf(PdfShapeKind.RECTANGLE) }
    var history by remember { mutableStateOf(PdfEditorHistory()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val activeStroke = remember { mutableStateListOf<PdfPoint>() }

    var textDialogState by remember { mutableStateOf<PdfEditElement.TextBox?>(null) }
    var linkDialogCoords by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var savedOutputFile by remember { mutableStateOf<File?>(null) }

    val openFailed = stringResource(R.string.editor_open_failed)
    val saveFailed = stringResource(R.string.editor_save_failed)
    val savedLabel = stringResource(R.string.editor_saved)

    LaunchedEffect(sourceUri, pageIndex, password) {
        val uri = sourceUri ?: return@LaunchedEffect
        busy = true
        isError = false
        try {
            val loaded = withContext(Dispatchers.IO) {
                PdfEditorEngine.inspectAndRenderPage(context, uri, password, pageIndex)
            }
            pageInfo = loaded
            needsPassword = false
            message = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: InvalidPasswordException) {
            needsPassword = true
            isError = true
            message = context.getString(R.string.tools_pdf_locked)
        } catch (error: Exception) {
            NonFatal.report("pdf_editor_load", error)
            isError = true
            message = openFailed
        } finally {
            busy = false
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            sourceUri = uri
            pageIndex = 0
            password = ""
            history = PdfEditorHistory()
            selectedId = null
            savedOutputFile = null
            analytics.track(GrowthEvent.PDF_TOOL_OPEN, "tool" to "edit_pdf")
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val staged = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(context.cacheDir, "editor-images").apply { mkdirs() }
                        val file = File(dir, "img-${UUID.randomUUID()}.bin")
                        context.contentResolver.openInputStream(uri)?.use { inp ->
                            file.outputStream().use { out -> inp.copyTo(out) }
                        } ?: error("Missing stream")
                        file
                    }.getOrNull()
                }
                if (staged != null) {
                    val bmp = BitmapFactory.decodeFile(staged.absolutePath)
                    val ratio = if (bmp != null && bmp.width > 0) (bmp.height.toFloat() / bmp.width).coerceIn(0.3f, 2.5f) else 0.75f
                    bmp?.recycle()
                    val item = PdfEditElement.ImageItem(
                        pageIndex = pageIndex,
                        x = 0.25f,
                        y = 0.25f,
                        width = 0.34f,
                        height = (0.34f * ratio).coerceIn(0.12f, 0.55f),
                        imagePath = staged.absolutePath,
                    )
                    history = history.add(item)
                    selectedId = item.id
                    activeTool = PdfEditorTool.SELECT
                }
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val src = sourceUri
        if (target != null && src != null) {
            busy = true
            isError = false
            scope.launch {
                try {
                    val out = withContext(Dispatchers.IO) {
                        val temp = File(context.cacheDir, "editor-exports").apply { mkdirs() }
                            .let { File(it, "one-app-edited.pdf") }
                        PdfEditorEngine.exportEditedCopy(context, src, password, history.elements, temp)
                        requireNotNull(context.contentResolver.openOutputStream(target, "wt")).use { os ->
                            temp.inputStream().use { it.copyTo(os) }
                        }
                        temp
                    }
                    savedOutputFile = out
                    message = savedLabel
                    isError = false
                    analytics.track(GrowthEvent.PDF_TOOL_COMPLETE, "tool" to "edit_pdf")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    NonFatal.report("pdf_editor_export", error)
                    isError = true
                    message = saveFailed
                } finally {
                    busy = false
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(palette.canvas).statusBarsPadding().navigationBarsPadding(),
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = palette.ink)
            }
            Text(
                stringResource(R.string.editor_title),
                style = MaterialTheme.typography.titleLarge,
                color = palette.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { history = history.undo(); selectedId = null }, enabled = history.canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.editor_undo))
            }
            IconButton(onClick = { history = history.redo(); selectedId = null }, enabled = history.canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.editor_redo))
            }
            Button(
                onClick = { saveLauncher.launch("one-app-edited.pdf") },
                enabled = sourceUri != null && pageInfo != null && !busy,
                modifier = Modifier.padding(end = 6.dp),
            ) {
                Text(stringResource(R.string.editor_save_copy))
            }
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        // Main Workspace
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
            if (sourceUri == null) {
                Column(
                    Modifier.align(Alignment.Center).studioGlass(palette, StudioCardShape).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.editor_empty_hint), color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { pdfPicker.launch(arrayOf("application/pdf")) }) {
                        Text(stringResource(R.string.editor_choose_pdf))
                    }
                }
            } else if (needsPassword) {
                Column(
                    Modifier.align(Alignment.Center).studioGlass(palette, StudioCardShape).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.tools_pdf_locked), color = palette.ink)
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        label = { Text(stringResource(R.string.editor_password_hint)) },
                        singleLine = true,
                    )
                    Button(onClick = { password = passwordDraft }) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            } else {
                val info = pageInfo
                if (info != null) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!info.hasSelectableText) {
                            Row(
                                Modifier.fillMaxWidth().background(palette.amber.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = palette.amberInk)
                                Text(
                                    stringResource(R.string.editor_scanned_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.ink,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { sourceUri?.let(onRunOcr) }) {
                                    Text(stringResource(R.string.editor_run_ocr), color = palette.amberInk)
                                }
                            }
                        } else {
                            Text(
                                stringResource(R.string.editor_tap_text_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                        }

                        // Page canvas
                        val aspect = (info.preview.width.toFloat() / info.preview.height.coerceAtLeast(1)).coerceIn(0.45f, 1.8f)
                        BoxWithConstraints(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .align(Alignment.CenterHorizontally),
                            contentAlignment = Alignment.Center,
                        ) {
                            val pageModifier = Modifier
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, palette.line, RoundedCornerShape(8.dp))
                                .background(Color.White)

                            Box(pageModifier) {
                                Image(
                                    bitmap = info.preview.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize(),
                                )

                                // Interactive gesture overlay
                                Canvas(
                                    Modifier.fillMaxSize()
                                        .pointerInput(activeTool, pageIndex, info.textRegions) {
                                            detectTapGestures { offset ->
                                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                                when (activeTool) {
                                                    PdfEditorTool.TEXT -> {
                                                        textDialogState = PdfEditElement.TextBox(
                                                            pageIndex = pageIndex,
                                                            x = (nx - 0.1f).coerceIn(0f, 0.7f),
                                                            y = (ny - 0.025f).coerceIn(0f, 0.9f),
                                                            text = "",
                                                        )
                                                    }
                                                    PdfEditorTool.SHAPE -> {
                                                        val item = PdfEditElement.ShapeItem(
                                                            pageIndex = pageIndex,
                                                            kind = selectedShape,
                                                            x = (nx - 0.12f).coerceIn(0f, 0.72f),
                                                            y = (ny - 0.06f).coerceIn(0f, 0.85f),
                                                        )
                                                        history = history.add(item)
                                                        selectedId = item.id
                                                        activeTool = PdfEditorTool.SELECT
                                                    }
                                                    PdfEditorTool.LINK -> {
                                                        linkDialogCoords = (nx - 0.12f).coerceIn(0f, 0.64f) to (ny - 0.03f).coerceIn(0f, 0.92f)
                                                    }
                                                    PdfEditorTool.SELECT -> {
                                                        val hit = info.textRegions.firstOrNull { r ->
                                                            nx in r.x..(r.x + r.width) && ny in r.y..(r.y + r.height)
                                                        }
                                                        if (hit != null) {
                                                            textDialogState = PdfEditElement.TextBox(
                                                                pageIndex = pageIndex,
                                                                x = hit.x,
                                                                y = hit.y,
                                                                width = (hit.width + 0.04f).coerceAtMost(1f - hit.x),
                                                                height = (hit.height + 0.015f).coerceAtLeast(0.04f),
                                                                text = hit.text,
                                                                fontSizePt = hit.fontSizePt,
                                                                coverOriginal = true,
                                                            )
                                                        } else {
                                                            selectedId = null
                                                        }
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                        }
                                        .pointerInput(activeTool, pageIndex) {
                                            if (activeTool == PdfEditorTool.DRAW) {
                                                detectDragGestures(
                                                    onDragStart = { start ->
                                                        activeStroke.clear()
                                                        activeStroke.add(PdfPoint(start.x / size.width, start.y / size.height))
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        activeStroke.add(
                                                            PdfPoint(
                                                                (change.position.x / size.width).coerceIn(0f, 1f),
                                                                (change.position.y / size.height).coerceIn(0f, 1f),
                                                            ),
                                                        )
                                                    },
                                                    onDragEnd = {
                                                        if (activeStroke.size >= 2) {
                                                            history = history.add(
                                                                PdfEditElement.InkStroke(
                                                                    pageIndex = pageIndex,
                                                                    points = activeStroke.toList(),
                                                                ),
                                                            )
                                                        }
                                                        activeStroke.clear()
                                                    },
                                                )
                                            }
                                        },
                                ) {
                                    // Draw subtle hint outlines around editable text regions
                                    if (activeTool == PdfEditorTool.SELECT) {
                                        info.textRegions.forEach { r ->
                                            drawRect(
                                                color = Color(0x283B82F6),
                                                topLeft = Offset(r.x * size.width, r.y * size.height),
                                                size = Size(r.width * size.width, r.height * size.height),
                                                style = Stroke(width = 1f),
                                            )
                                        }
                                    }
                                    // Draw committed ink strokes
                                    history.elements.filter { it.pageIndex == pageIndex }.forEach { el ->
                                        if (el is PdfEditElement.InkStroke && el.points.size >= 2) {
                                            val path = Path().apply {
                                                moveTo(el.points[0].x * size.width, el.points[0].y * size.height)
                                                for (i in 1 until el.points.size) {
                                                    lineTo(el.points[i].x * size.width, el.points[i].y * size.height)
                                                }
                                            }
                                            drawPath(path, Color(el.colorArgb), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        }
                                    }
                                    // Draw live ink stroke
                                    if (activeStroke.size >= 2) {
                                        val path = Path().apply {
                                            moveTo(activeStroke[0].x * size.width, activeStroke[0].y * size.height)
                                            for (i in 1 until activeStroke.size) {
                                                lineTo(activeStroke[i].x * size.width, activeStroke[i].y * size.height)
                                            }
                                        }
                                        drawPath(path, Color(0xFF1D4ED8), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }

                                // Interactive overlay boxes (Text, Image, Shape, Link)
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    val density = LocalDensity.current
                                    val fullW = with(density) { maxWidth.toPx() }
                                    val fullH = with(density) { maxHeight.toPx() }
                                    history.elements.filter { it.pageIndex == pageIndex && it !is PdfEditElement.InkStroke }.forEach { el ->
                                        val isSel = el.id == selectedId
                                        val (x, y, w, h) = when (el) {
                                            is PdfEditElement.TextBox -> listOf(el.x, el.y, el.width, el.height)
                                            is PdfEditElement.ImageItem -> listOf(el.x, el.y, el.width, el.height)
                                            is PdfEditElement.ShapeItem -> listOf(el.x, el.y, el.width, el.height)
                                            is PdfEditElement.LinkItem -> listOf(el.x, el.y, el.width, el.height)
                                            is PdfEditElement.InkStroke -> listOf(0f, 0f, 0f, 0f)
                                        }
                                        Box(
                                            Modifier
                                                .offset { IntOffset((x * fullW).roundToInt(), (y * fullH).roundToInt()) }
                                                .size(
                                                    width = with(density) { (w * fullW).coerceAtLeast(24f).toDp() },
                                                    height = with(density) { (h * fullH).coerceAtLeast(22f).toDp() },
                                                )
                                                .then(
                                                    if (isSel) Modifier.border(2.dp, palette.indigo, RoundedCornerShape(4.dp))
                                                    else Modifier.border(1.dp, Color.Transparent, RoundedCornerShape(4.dp)),
                                                )
                                                .pointerInput(el.id, fullW, fullH) {
                                                    detectTapGestures {
                                                        selectedId = el.id
                                                        if (el is PdfEditElement.TextBox) textDialogState = el
                                                    }
                                                }
                                                .pointerInput(el.id, fullW, fullH) {
                                                    detectDragGestures(
                                                        onDragStart = { selectedId = el.id },
                                                        onDrag = { change, drag ->
                                                            change.consume()
                                                            val dx = drag.x / fullW
                                                            val dy = drag.y / fullH
                                                            history = history.copy(
                                                                elements = history.elements.map { cur ->
                                                                    if (cur.id == el.id) cur.movedBy(dx, dy) else cur
                                                                },
                                                            )
                                                        },
                                                    )
                                                },
                                        ) {
                                            when (el) {
                                                is PdfEditElement.TextBox -> Box(
                                                    Modifier.fillMaxSize().background(if (el.coverOriginal) Color(el.coverColorArgb) else Color.Transparent),
                                                    contentAlignment = Alignment.CenterStart,
                                                ) {
                                                    Text(
                                                        el.text,
                                                        color = Color(el.colorArgb),
                                                        fontSize = el.fontSizePt.coerceIn(9f, 22f).sp,
                                                        lineHeight = (el.fontSizePt.coerceIn(9f, 22f) + 2f).sp,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 2.dp),
                                                    )
                                                }
                                                is PdfEditElement.ImageItem -> {
                                                    val bmp = remember(el.imagePath) { BitmapFactory.decodeFile(el.imagePath)?.asImageBitmap() }
                                                    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                                                }
                                                is PdfEditElement.ShapeItem -> Canvas(Modifier.fillMaxSize()) {
                                                    when (el.kind) {
                                                        PdfShapeKind.RECTANGLE -> drawRoundRect(Color(el.colorArgb), style = Stroke(width = 4f), cornerRadius = CornerRadius(2f))
                                                        PdfShapeKind.CIRCLE -> drawOval(Color(el.colorArgb), style = Stroke(width = 4f))
                                                        PdfShapeKind.LINE -> drawLine(Color(el.colorArgb), Offset.Zero, Offset(size.width, size.height), strokeWidth = 4f)
                                                        PdfShapeKind.HIGHLIGHT -> drawRect(Color(0x55FACC15))
                                                    }
                                                }
                                                is PdfEditElement.LinkItem -> Box(
                                                    Modifier.fillMaxSize().background(Color(0x262563EB)).border(1.dp, Color(0xFF2563EB), RoundedCornerShape(4.dp)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(el.url, color = Color(0xFF1D4ED8), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                                                }
                                                is PdfEditElement.InkStroke -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Page switcher & status
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { pageIndex-- }, enabled = pageIndex > 0) {
                                    Icon(Icons.Outlined.ChevronLeft, contentDescription = null)
                                }
                                Text(stringResource(R.string.editor_page_counter, pageIndex + 1, info.pageCount), style = MaterialTheme.typography.labelLarge)
                                IconButton(onClick = { pageIndex++ }, enabled = pageIndex < info.pageCount - 1) {
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                                }
                            }
                            if (selectedId != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { resizeSelected(history, selectedId!!, 0.85f)?.let { history = it } }) {
                                        Text(stringResource(R.string.editor_resize_smaller))
                                    }
                                    TextButton(onClick = { resizeSelected(history, selectedId!!, 1.18f)?.let { history = it } }) {
                                        Text(stringResource(R.string.editor_resize_larger))
                                    }
                                    IconButton(onClick = { history = history.remove(selectedId!!); selectedId = null }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.editor_delete), tint = palette.roseInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Status / OneSend handoff bar
        message?.let { text ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text, color = if (isError) palette.roseInk else palette.mintInk, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                savedOutputFile?.let { file ->
                    TextButton(onClick = {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                        launchOneSend(listOf(uri), false)
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.Send, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.editor_send_onesend))
                    }
                }
            }
        }

        // Shape sub-selector
        if (activeTool == PdfEditorTool.SHAPE) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    PdfShapeKind.RECTANGLE to R.string.editor_shape_rect,
                    PdfShapeKind.CIRCLE to R.string.editor_shape_circle,
                    PdfShapeKind.LINE to R.string.editor_shape_line,
                    PdfShapeKind.HIGHLIGHT to R.string.editor_shape_highlight,
                ).forEach { (kind, label) ->
                    FilterChip(selectedShape == kind, { selectedShape = kind }, { Text(stringResource(label)) })
                }
            }
        }

        // Bottom Editor Toolbar
        Row(
            Modifier.fillMaxWidth().studioGlass(palette, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EditorToolChip(Icons.Outlined.OpenWith, stringResource(R.string.editor_tool_select), activeTool == PdfEditorTool.SELECT) { activeTool = PdfEditorTool.SELECT }
            EditorToolChip(Icons.Outlined.TextFields, stringResource(R.string.editor_tool_text), activeTool == PdfEditorTool.TEXT) { activeTool = PdfEditorTool.TEXT }
            EditorToolChip(Icons.Outlined.AddPhotoAlternate, stringResource(R.string.editor_tool_image), false) { imagePicker.launch(arrayOf("image/*")) }
            EditorToolChip(Icons.Outlined.Draw, stringResource(R.string.editor_tool_draw), activeTool == PdfEditorTool.DRAW) { activeTool = PdfEditorTool.DRAW }
            EditorToolChip(Icons.Outlined.ShapeLine, stringResource(R.string.editor_tool_shape), activeTool == PdfEditorTool.SHAPE) { activeTool = PdfEditorTool.SHAPE }
            EditorToolChip(Icons.Outlined.Link, stringResource(R.string.editor_tool_link), activeTool == PdfEditorTool.LINK) { activeTool = PdfEditorTool.LINK }
        }
    }

    textDialogState?.let { editing ->
        var value by remember(editing) { mutableStateOf(editing.text) }
        var cover by remember(editing) { mutableStateOf(editing.coverOriginal) }
        AlertDialog(
            onDismissRequest = { textDialogState = null },
            title = { Text(stringResource(if (history.elements.any { it.id == editing.id }) R.string.editor_edit_text_title else R.string.editor_add_text_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        placeholder = { Text(stringResource(R.string.editor_text_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = cover, onCheckedChange = { cover = it })
                        Text(stringResource(R.string.editor_cover_original))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (value.isNotBlank()) {
                        val updated = editing.copy(text = value, coverOriginal = cover)
                        history = if (history.elements.any { it.id == editing.id }) history.replace(editing.id, updated)
                        else history.add(updated)
                        selectedId = updated.id
                        activeTool = PdfEditorTool.SELECT
                    }
                    textDialogState = null
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { textDialogState = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    linkDialogCoords?.let { (lx, ly) ->
        var urlText by remember { mutableStateOf("") }
        var invalid by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { linkDialogCoords = null },
            title = { Text(stringResource(R.string.editor_add_link_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it; invalid = false },
                        placeholder = { Text(stringResource(R.string.editor_link_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (invalid) Text(stringResource(R.string.editor_link_invalid), color = palette.roseInk, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val safe = sanitizePdfLink(urlText)
                    if (safe == null) {
                        invalid = true
                    } else {
                        val item = PdfEditElement.LinkItem(pageIndex = pageIndex, x = lx, y = ly, url = safe)
                        history = history.add(item)
                        selectedId = item.id
                        activeTool = PdfEditorTool.SELECT
                        linkDialogCoords = null
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { linkDialogCoords = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun EditorToolChip(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = studioPalette()
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.indigo.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) palette.indigo else palette.ink, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), color = if (selected) palette.indigo else palette.muted)
    }
}

private fun resizeSelected(history: PdfEditorHistory, id: String, factor: Float): PdfEditorHistory? {
    val item = history.elements.firstOrNull { it.id == id } ?: return null
    val updated = when (item) {
        is PdfEditElement.ImageItem -> item.copy(
            width = (item.width * factor).coerceIn(0.08f, 1f - item.x),
            height = (item.height * factor).coerceIn(0.06f, 1f - item.y),
        )
        is PdfEditElement.ShapeItem -> item.copy(
            width = (item.width * factor).coerceIn(0.06f, 1f - item.x),
            height = (item.height * factor).coerceIn(0.04f, 1f - item.y),
        )
        is PdfEditElement.TextBox -> item.copy(
            fontSizePt = (item.fontSizePt * factor).coerceIn(8f, 48f),
            width = (item.width * factor).coerceIn(0.12f, 1f - item.x),
            height = (item.height * factor).coerceIn(0.03f, 1f - item.y),
        )
        is PdfEditElement.LinkItem -> item.copy(
            width = (item.width * factor).coerceIn(0.10f, 1f - item.x),
            height = (item.height * factor).coerceIn(0.03f, 1f - item.y),
        )
        is PdfEditElement.InkStroke -> return null
    }
    return history.replace(id, updated)
}
