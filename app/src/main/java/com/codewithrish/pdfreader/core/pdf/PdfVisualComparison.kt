package com.codewithrish.pdfreader.core.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.math.abs
import kotlin.math.max

internal suspend fun writeVisualComparison(first: PDDocument, second: PDDocument, output: File) {
    val leftRenderer = PDFRenderer(first)
    val rightRenderer = PDFRenderer(second)
    val pageCount = max(first.numberOfPages, second.numberOfPages)
    require(pageCount > 0) { "The PDFs have no pages to compare." }
    PDDocument().use { result ->
        for (index in 0 until pageCount) {
            currentCoroutineContext().ensureActive()
            val left = comparisonPage(first, leftRenderer, index)
            val right = comparisonPage(second, rightRenderer, index)
            val combined = Bitmap.createBitmap(1500, 1040, Bitmap.Config.ARGB_8888)
            try {
                val differences = markDifferences(left, right)
                val canvas = Canvas(combined)
                canvas.drawColor(Color.rgb(240, 243, 246))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(30, 41, 59)
                    textSize = 27f
                }
                canvas.drawText("Page ${index + 1} · First file", 20f, 38f, paint)
                canvas.drawText("Second file · ${if (differences) "changes marked" else "no visual changes detected"}", 760f, 38f, paint)
                canvas.drawBitmap(left, 20f, 56f, null)
                canvas.drawBitmap(right, 760f, 56f, null)
                combined.setHasAlpha(false)
                val size = PDRectangle(900f, 624f)
                val page = PDPage(size)
                result.addPage(page)
                PDPageContentStream(result, page).use {
                    it.drawImage(JPEGFactory.createFromImage(result, combined, 0.88f), 0f, 0f, size.width, size.height)
                }
            } finally {
                left.recycle()
                right.recycle()
                combined.recycle()
            }
        }
        result.save(output)
    }
}

private fun comparisonPage(pdf: PDDocument, renderer: PDFRenderer, index: Int): Bitmap {
    val frame = Bitmap.createBitmap(720, 960, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(frame)
    canvas.drawColor(Color.WHITE)
    if (index >= pdf.numberOfPages) {
        canvas.drawText("No page", 30f, 50f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 32f })
        return frame
    }
    val src = renderPage(renderer, pdf, index)
    try {
        val scale = minOf(frame.width.toFloat() / src.width, frame.height.toFloat() / src.height)
        val w = (src.width * scale).toInt()
        val h = (src.height * scale).toInt()
        val x = (frame.width - w) / 2
        val y = (frame.height - h) / 2
        canvas.drawBitmap(src, null, Rect(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
        return frame
    } finally {
        src.recycle()
    }
}

private fun markDifferences(left: Bitmap, right: Bitmap): Boolean {
    val width = left.width
    val height = left.height
    val first = IntArray(width * height)
    val second = IntArray(width * height)
    left.getPixels(first, 0, width, 0, 0, width, height)
    right.getPixels(second, 0, width, 0, 0, width, height)
    val canvas = Canvas(right)
    val fill = Paint().apply { color = Color.argb(100, 255, 90, 65) }
    var marked = false
    val tileSize = 24
    for (top in 0 until height step tileSize) {
        val bottom = minOf(top + tileSize, height)
        for (x in 0 until width step tileSize) {
            val end = minOf(x + tileSize, width)
            var changes = 0
            for (y in top until bottom) {
                for (column in x until end) {
                    val index = y * width + column
                    if (colorDistance(first[index], second[index]) > 65) changes++
                }
            }
            if (changes >= 4) {
                canvas.drawRect(x.toFloat(), top.toFloat(), end.toFloat(), bottom.toFloat(), fill)
                marked = true
            }
        }
    }
    return marked
}

private fun colorDistance(a: Int, b: Int) =
    abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))
