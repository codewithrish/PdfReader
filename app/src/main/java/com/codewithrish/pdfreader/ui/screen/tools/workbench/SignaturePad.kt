package com.codewithrish.pdfreader.ui.screen.tools.workbench

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.ui.theme.rememberStudioHaptics
import com.codewithrish.pdfreader.ui.theme.studioBackdrop
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.io.File
import java.util.UUID

private val SignatureColors = listOf(
    0xFF111827.toInt(), // Black ink
    0xFF1E3A8A.toInt(), // Navy ink
    0xFF1D4ED8.toInt(), // Royal blue
)

internal data class SavedSignature(val file: File)

internal object SignatureStore {
    private fun folder(context: Context): File = File(context.filesDir, "signatures").apply { mkdirs() }

    fun load(context: Context): List<SavedSignature> = folder(context)
        .listFiles()
        .orEmpty()
        .filter { it.isFile && it.extension.equals("png", ignoreCase = true) && it.length() > 0L }
        .sortedByDescending(File::lastModified)
        .map(::SavedSignature)

    fun saveStrokes(context: Context, strokes: List<List<Offset>>, colorArgb: Int): File {
        val width = 720
        val height = 280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = AndroidCanvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorArgb
                style = Paint.Style.STROKE
                strokeWidth = 9f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (stroke in strokes) {
                if (stroke.size < 2) continue
                val path = AndroidPath().apply {
                    moveTo(stroke[0].x * width, stroke[0].y * height)
                    for (i in 1 until stroke.size) {
                        lineTo(stroke[i].x * width, stroke[i].y * height)
                    }
                }
                canvas.drawPath(path, paint)
            }
            val file = File(folder(context), "sig-${UUID.randomUUID()}.png")
            file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            return file
        } finally {
            bitmap.recycle()
        }
    }

    fun delete(signature: SavedSignature) {
        runCatching { signature.file.delete() }
    }
}

@Composable
internal fun SignaturePadSection(
    selectedPath: String?,
    enabled: Boolean,
    onSelectPath: (String?) -> Unit,
    onSavedMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val palette = studioPalette()
    val haptics = rememberStudioHaptics()
    var saved by remember { mutableStateOf<List<SavedSignature>>(emptyList()) }
    var inkColor by remember { mutableIntStateOf(SignatureColors.first()) }
    var fullScreenOpen by rememberSaveable { mutableStateOf(false) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val currentStroke = remember { mutableStateListOf<Offset>() }
    val savedToast = stringResource(R.string.sign_saved_toast)

    fun saveCurrentSignature() {
        val file = SignatureStore.saveStrokes(context, strokes.toList(), inkColor)
        saved = SignatureStore.load(context)
        onSelectPath(file.absolutePath)
        strokes.clear()
        currentStroke.clear()
        fullScreenOpen = false
        haptics.confirm()
        onSavedMessage(savedToast)
    }

    LaunchedEffect(context) {
        saved = SignatureStore.load(context)
        if (selectedPath == null && saved.isNotEmpty()) {
            onSelectPath(saved.first().file.absolutePath)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Saved signatures gallery
        if (saved.isNotEmpty()) {
            Text(stringResource(R.string.sign_saved_title), style = MaterialTheme.typography.labelLarge, color = palette.ink)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                saved.forEach { sig ->
                    val isSelected = selectedPath == sig.file.absolutePath
                    val bmp = remember(sig.file.absolutePath, sig.file.lastModified()) {
                        BitmapFactory.decodeFile(sig.file.absolutePath)?.asImageBitmap()
                    }
                    Box(
                        Modifier
                            .size(width = 132.dp, height = 58.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) palette.amberInk else palette.line, RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled) {
                                haptics.select()
                                onSelectPath(sig.file.absolutePath)
                            },
                    ) {
                        if (bmp != null) {
                            Image(bmp, contentDescription = stringResource(R.string.sign_saved_title), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                SignatureStore.delete(sig)
                                val updated = SignatureStore.load(context)
                                saved = updated
                                if (selectedPath == sig.file.absolutePath) {
                                    onSelectPath(updated.firstOrNull()?.file?.absolutePath)
                                }
                            },
                            modifier = Modifier.align(Alignment.TopEnd).size(24.dp),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.sign_delete), tint = Color(0xFF475569), modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        Text(stringResource(R.string.sign_draw_hint), style = MaterialTheme.typography.labelLarge, color = palette.ink)

        // Ink color selector
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SignatureColors.forEach { colorArgb ->
                val active = inkColor == colorArgb
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(if (active) 2.5.dp else 1.dp, if (active) palette.amberInk else Color.White.copy(alpha = 0.6f), CircleShape)
                        .clickable(enabled = enabled) {
                            haptics.select()
                            inkColor = colorArgb
                        },
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    if (strokes.isNotEmpty()) {
                        haptics.tap()
                        strokes.removeAt(strokes.lastIndex)
                    }
                },
                enabled = enabled && strokes.isNotEmpty(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.editor_undo))
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    strokes.clear()
                    currentStroke.clear()
                },
                enabled = enabled && strokes.isNotEmpty(),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.sign_clear))
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    fullScreenOpen = true
                },
                enabled = enabled,
            ) {
                Icon(Icons.Outlined.OpenInFull, contentDescription = stringResource(R.string.sign_expand_fullscreen))
            }
        }

        // Drawing canvas
        SignatureDrawingCanvas(
            modifier = Modifier.fillMaxWidth().height(144.dp),
            enabled = enabled,
            inkColor = inkColor,
            strokes = strokes,
            currentStroke = currentStroke,
            strokeWidthPx = 7f,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = ::saveCurrentSignature,
                enabled = enabled && strokes.isNotEmpty(),
            ) {
                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.sign_save_button))
            }
            if (selectedPath != null) {
                OutlinedButton(onClick = { haptics.tap(); onSelectPath(null) }, enabled = enabled) {
                    Text(stringResource(R.string.sign_clear_selection))
                }
            }
        }
    }

    if (fullScreenOpen) {
        Dialog(
            onDismissRequest = { fullScreenOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().background(studioBackdrop(palette)),
                color = Color.Transparent,
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(R.string.sign_mode_draw),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.ink,
                        )
                        IconButton(onClick = { haptics.tap(); fullScreenOpen = false }) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.sign_close_fullscreen),
                                tint = palette.ink,
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.sign_fullscreen_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SignatureColors.forEach { colorArgb ->
                            val active = inkColor == colorArgb
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorArgb))
                                    .border(if (active) 2.5.dp else 1.dp, if (active) palette.amberInk else Color.White.copy(alpha = 0.6f), CircleShape)
                                    .clickable {
                                        haptics.select()
                                        inkColor = colorArgb
                                    },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                if (strokes.isNotEmpty()) {
                                    haptics.tap()
                                    strokes.removeAt(strokes.lastIndex)
                                }
                            },
                            enabled = strokes.isNotEmpty(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.editor_undo), tint = palette.ink)
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                strokes.clear()
                                currentStroke.clear()
                            },
                            enabled = strokes.isNotEmpty(),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.sign_clear), tint = palette.ink)
                        }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        SignatureDrawingCanvas(
                            modifier = Modifier.fillMaxWidth().aspectRatio(1.45f),
                            enabled = true,
                            inkColor = inkColor,
                            strokes = strokes,
                            currentStroke = currentStroke,
                            strokeWidthPx = 10f,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { haptics.tap(); fullScreenOpen = false },
                        ) {
                            Text(stringResource(android.R.string.cancel))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = ::saveCurrentSignature,
                            enabled = strokes.isNotEmpty(),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sign_save_button))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignatureDrawingCanvas(
    modifier: Modifier,
    enabled: Boolean,
    inkColor: Int,
    strokes: SnapshotStateList<List<Offset>>,
    currentStroke: SnapshotStateList<Offset>,
    strokeWidthPx: Float,
) {
    val view = LocalView.current
    val palette = studioPalette()
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .border(1.dp, palette.line, RoundedCornerShape(14.dp)),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        currentStroke.clear()
                        currentStroke.add(
                            Offset(
                                (down.position.x / size.width).coerceIn(0f, 1f),
                                (down.position.y / size.height).coerceIn(0f, 1f),
                            ),
                        )
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                    currentStroke.add(
                                        Offset(
                                            (change.position.x / size.width).coerceIn(0f, 1f),
                                            (change.position.y / size.height).coerceIn(0f, 1f),
                                        ),
                                    )
                                }
                            }
                        } finally {
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                            if (currentStroke.size >= 2) {
                                strokes.add(currentStroke.toList())
                            }
                            currentStroke.clear()
                        }
                    }
                },
        ) {
            drawLine(
                color = Color(0xFFE2E8F0),
                start = Offset(24f, size.height * 0.78f),
                end = Offset(size.width - 24f, size.height * 0.78f),
                strokeWidth = 2f,
            )
            val strokeStyle = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            strokes.forEach { pts ->
                if (pts.size >= 2) {
                    val path = Path().apply {
                        moveTo(pts[0].x * size.width, pts[0].y * size.height)
                        for (i in 1 until pts.size) lineTo(pts[i].x * size.width, pts[i].y * size.height)
                    }
                    drawPath(path, Color(inkColor), style = strokeStyle)
                }
            }
            if (currentStroke.size >= 2) {
                val path = Path().apply {
                    moveTo(currentStroke[0].x * size.width, currentStroke[0].y * size.height)
                    for (i in 1 until currentStroke.size) lineTo(currentStroke[i].x * size.width, currentStroke[i].y * size.height)
                }
                drawPath(path, Color(inkColor), style = strokeStyle)
            }
        }
        if (strokes.isEmpty() && currentStroke.isEmpty()) {
            Text(
                stringResource(R.string.sign_placeholder),
                color = Color(0xFF94A3B8),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}
