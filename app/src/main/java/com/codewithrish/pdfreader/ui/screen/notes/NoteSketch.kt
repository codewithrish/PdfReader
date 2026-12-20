package com.codewithrish.pdfreader.ui.screen.notes

import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Paint
import android.graphics.Path as BitmapPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.io.File
import java.util.UUID

internal data class SketchPoint(val x: Float, val y: Float)

internal fun NotesStore.addSketch(note: Note, strokes: List<List<SketchPoint>>): String {
    val id = UUID.randomUUID().toString()
    val file: File = photo(note, id)
    file.parentFile?.mkdirs()
    val size = 720
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    try {
        val canvas = BitmapCanvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(33, 41, 62)
            strokeWidth = 8f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.filter { it.size >= 2 }.forEach { stroke ->
            val path = BitmapPath().apply {
                moveTo(stroke.first().x * size, stroke.first().y * size)
                stroke.drop(1).forEach { lineTo(it.x * size, it.y * size) }
            }
            canvas.drawPath(path, ink)
        }
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        return id
    } catch (error: Exception) {
        file.delete()
        throw error
    } finally {
        bitmap.recycle()
    }
}

@Composable
internal fun NoteSketch(onDismiss: () -> Unit, onSave: (List<List<SketchPoint>>) -> Unit) {
    val strokes = remember { mutableStateListOf<List<SketchPoint>>() }
    val active = remember { mutableStateListOf<SketchPoint>() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sketch", style = MaterialTheme.typography.titleLarge)
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White).pointerInput(Unit) {
                    fun point(offset: Offset) = SketchPoint(
                        (offset.x / size.width).coerceIn(0f, 1f),
                        (offset.y / size.height).coerceIn(0f, 1f),
                    )
                    detectDragGestures(
                        onDragStart = { active.clear(); active.add(point(it)) },
                        onDrag = { change, _ -> active.add(point(change.position)) },
                        onDragEnd = {
                            if (active.size > 1) strokes.add(active.toList())
                            active.clear()
                        },
                        onDragCancel = { active.clear() },
                    )
                }) {
                    (strokes.toList() + listOf(active.toList())).filter { it.size >= 2 }.forEach { stroke ->
                        val path = Path().apply {
                            moveTo(stroke.first().x * size.width, stroke.first().y * size.height)
                            stroke.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                        }
                        drawPath(path, Color(0xFF21293E), style = Stroke(size.width / 90f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = { strokes.removeAt(strokes.lastIndex) }, enabled = strokes.isNotEmpty()) { Text("Undo") }
                    Button(onClick = { onSave(strokes.toList()) }, enabled = strokes.isNotEmpty()) { Text("Save sketch") }
                }
            }
        }
    }
}
