package com.codewithrish.pdfreader.ui.screen.tools.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import com.codewithrish.pdfreader.core.pdf.pageDisplayTransform
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

internal data class PdfEditorPageInfo(
    val pageCount: Int,
    val preview: Bitmap,
    val textRegions: List<PdfTextRegion>,
    val hasSelectableText: Boolean,
)

internal object PdfEditorEngine {
    fun inspectAndRenderPage(
        context: Context,
        uri: Uri,
        password: String,
        pageIndex: Int,
        maxDimension: Int = 1400,
    ): PdfEditorPageInfo {
        val stream = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open PDF." }
        return stream.use { input ->
            PDDocument.load(input, password).use { pdf ->
                val count = pdf.numberOfPages
                require(count > 0) { "PDF has no pages." }
                val safeIndex = pageIndex.coerceIn(0, count - 1)
                val page = pdf.getPage(safeIndex)
                val box = page.cropBox
                val rotated = page.rotation % 180 != 0
                val visibleW = if (rotated) box.height else box.width
                val visibleH = if (rotated) box.width else box.height
                val scale = (maxDimension.toFloat() / max(visibleW, visibleH)).coerceIn(0.4f, 2.5f)
                val bitmap = PDFRenderer(pdf).renderImage(safeIndex, scale)

                val stripper = RegionTextStripper(visibleW, visibleH).apply {
                    startPage = safeIndex + 1
                    endPage = safeIndex + 1
                }
                val rawText = runCatching { stripper.getText(pdf) }.getOrDefault("")
                PdfEditorPageInfo(
                    pageCount = count,
                    preview = bitmap,
                    textRegions = stripper.regions.take(120),
                    hasSelectableText = rawText.isNotBlank(),
                )
            }
        }
    }

    fun exportEditedCopy(
        context: Context,
        sourceUri: Uri,
        password: String,
        elements: List<PdfEditElement>,
        outputFile: File,
    ) {
        val hindiTypeface = runCatching {
            Typeface.createFromAsset(context.assets, "ocr/NotoSansDevanagari-Regular.ttf")
        }.getOrNull()

        val stream = requireNotNull(context.contentResolver.openInputStream(sourceUri)) { "Could not open PDF." }
        stream.use { input ->
            PDDocument.load(input, password).use { pdf ->
                // Save edited copy unlocked only if caller provided password, keeping original untouched.
                if (pdf.isEncrypted) pdf.isAllSecurityToBeRemoved = true
                val byPage = elements.groupBy { it.pageIndex }
                for ((pageIndex, items) in byPage) {
                    if (pageIndex !in 0 until pdf.numberOfPages) continue
                    val page = pdf.getPage(pageIndex)
                    val box = page.cropBox
                    val rotated = page.rotation % 180 != 0
                    val visibleW = if (rotated) box.height else box.width
                    val visibleH = if (rotated) box.width else box.height

                    PDPageContentStream(pdf, page, AppendMode.APPEND, true, true).use { cs ->
                        cs.transform(pageDisplayTransform(page))
                        for (item in items) {
                            when (item) {
                                is PdfEditElement.TextBox -> drawTextBox(pdf, cs, item, visibleW, visibleH, hindiTypeface)
                                is PdfEditElement.ImageItem -> drawImage(pdf, cs, item, visibleW, visibleH)
                                is PdfEditElement.InkStroke -> drawInk(cs, item, visibleW, visibleH)
                                is PdfEditElement.ShapeItem -> drawShape(cs, item, visibleW, visibleH)
                                is PdfEditElement.LinkItem -> Unit // Written as annotation below
                            }
                        }
                    }

                    // Write genuine clickable URI link annotations
                    val links = items.filterIsInstance<PdfEditElement.LinkItem>()
                    if (links.isNotEmpty()) {
                        val annotations = page.annotations
                        for (link in links) {
                            val safeUrl = sanitizePdfLink(link.url) ?: continue
                            val rect = toPdfRect(box, page.rotation, link.x, link.y, link.width, link.height)
                            val annotation = PDAnnotationLink().apply {
                                rectangle = rect
                                borderStyle = PDBorderStyleDictionary().apply { width = 0f }
                                action = PDActionURI().apply { uri = safeUrl }
                            }
                            annotations.add(annotation)
                        }
                    }
                }
                outputFile.parentFile?.mkdirs()
                pdf.save(outputFile)
            }
        }
    }

    private fun drawTextBox(
        pdf: PDDocument,
        cs: PDPageContentStream,
        item: PdfEditElement.TextBox,
        visibleW: Float,
        visibleH: Float,
        hindiTypeface: Typeface?,
    ) {
        val x = item.x * visibleW
        val w = (item.width * visibleW).coerceAtLeast(16f)
        val h = (item.height * visibleH).coerceAtLeast(12f)
        val yTop = (1f - item.y) * visibleH
        val yBottom = yTop - h

        if (item.coverOriginal) {
            cs.saveGraphicsState()
            cs.setNonStrokingColor(
                Color.red(item.coverColorArgb),
                Color.green(item.coverColorArgb),
                Color.blue(item.coverColorArgb),
            )
            cs.addRect(x, yBottom, w, h)
            cs.fill()
            cs.restoreGraphicsState()
        }

        if (item.text.isBlank()) return

        // Use Android Canvas for full HarfBuzz Devanagari shaping, plus invisible selectable text layer for Latin.
        val hasDevanagari = item.text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.DEVANAGARI }
        val pxScale = 3f
        val bmpW = max(16, ceil(w * pxScale).toInt())
        val bmpH = max(16, ceil(h * pxScale).toInt())
        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.colorArgb
                textSize = (item.fontSizePt * pxScale).coerceIn(18f, bmpH * 0.85f)
                typeface = if (hasDevanagari && hindiTypeface != null) hindiTypeface else Typeface.SANS_SERIF
            }
            val canvas = Canvas(bitmap)
            val lines = item.text.split('\n')
            val lineStep = paint.fontSpacing.coerceAtLeast(paint.textSize * 1.15f)
            var baseline = (-paint.fontMetrics.ascent).coerceAtLeast(paint.textSize) + 2f
            for (line in lines) {
                canvas.drawText(line, 2f, baseline, paint)
                baseline += lineStep
            }
            cs.drawImage(LosslessFactory.createFromImage(pdf, bitmap), x, yBottom, w, h)
        } finally {
            bitmap.recycle()
        }

        // Embed invisible searchable text layer for encodable characters.
        val font = PDType1Font.HELVETICA
        val firstLine = buildString {
            for (ch in item.text.replace('\n', ' ')) {
                val s = ch.toString()
                if (runCatching { font.getStringWidth(s) }.isSuccess) append(s)
            }
        }.replace(Regex("\\s+"), " ").trim()
        val size = item.fontSizePt.coerceIn(6f, h * 0.85f)
        val glyphWidth = if (firstLine.isNotEmpty()) runCatching { font.getStringWidth(firstLine) * size / 1000f }.getOrNull() else null
        if (glyphWidth != null && glyphWidth > 0f) {
            cs.saveGraphicsState()
            cs.beginText()
            cs.setRenderingMode(RenderingMode.NEITHER)
            cs.setFont(font, size)
            cs.setHorizontalScaling((100f * w / glyphWidth).coerceIn(10f, 1000f))
            cs.newLineAtOffset(x, yBottom + h * 0.25f)
            cs.showText(firstLine)
            cs.endText()
            cs.restoreGraphicsState()
        }
    }

    private fun drawImage(
        pdf: PDDocument,
        cs: PDPageContentStream,
        item: PdfEditElement.ImageItem,
        visibleW: Float,
        visibleH: Float,
    ) {
        val file = File(item.imagePath)
        if (!file.isFile) return
        val x = item.x * visibleW
        val w = (item.width * visibleW).coerceAtLeast(8f)
        val h = (item.height * visibleH).coerceAtLeast(8f)
        val yBottom = (1f - item.y) * visibleH - h
        val image = runCatching { PDImageXObject.createFromFile(file.absolutePath, pdf) }.getOrNull()
            ?: BitmapFactory.decodeFile(file.absolutePath)?.let { bmp ->
                try {
                    LosslessFactory.createFromImage(pdf, bmp)
                } finally {
                    bmp.recycle()
                }
            } ?: return
        cs.drawImage(image, x, yBottom, w, h)
    }

    private fun drawInk(
        cs: PDPageContentStream,
        item: PdfEditElement.InkStroke,
        visibleW: Float,
        visibleH: Float,
    ) {
        if (item.points.size < 2) return
        cs.saveGraphicsState()
        cs.setStrokingColor(Color.red(item.colorArgb), Color.green(item.colorArgb), Color.blue(item.colorArgb))
        cs.setLineWidth(item.strokeWidthPt.coerceIn(0.8f, 20f))
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)
        val first = item.points.first()
        cs.moveTo(first.x * visibleW, (1f - first.y) * visibleH)
        for (i in 1 until item.points.size) {
            val pt = item.points[i]
            cs.lineTo(pt.x * visibleW, (1f - pt.y) * visibleH)
        }
        cs.stroke()
        cs.restoreGraphicsState()
    }

    private fun drawShape(
        cs: PDPageContentStream,
        item: PdfEditElement.ShapeItem,
        visibleW: Float,
        visibleH: Float,
    ) {
        val x = item.x * visibleW
        val w = (item.width * visibleW).coerceAtLeast(4f)
        val h = (item.height * visibleH).coerceAtLeast(4f)
        val yBottom = (1f - item.y) * visibleH - h
        cs.saveGraphicsState()
        val r = Color.red(item.colorArgb)
        val g = Color.green(item.colorArgb)
        val b = Color.blue(item.colorArgb)
        when (item.kind) {
            PdfShapeKind.RECTANGLE -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(item.strokeWidthPt)
                cs.addRect(x, yBottom, w, h)
                cs.stroke()
            }
            PdfShapeKind.HIGHLIGHT -> {
                cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f })
                cs.setNonStrokingColor(250, 204, 21)
                cs.addRect(x, yBottom, w, h)
                cs.fill()
            }
            PdfShapeKind.LINE -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(item.strokeWidthPt)
                cs.moveTo(x, yBottom + h)
                cs.lineTo(x + w, yBottom)
                cs.stroke()
            }
            PdfShapeKind.CIRCLE -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(item.strokeWidthPt)
                val rx = w / 2f
                val ry = h / 2f
                val cx = x + rx
                val cy = yBottom + ry
                val k = 0.5522848f
                cs.moveTo(cx + rx, cy)
                cs.curveTo(cx + rx, cy + ry * k, cx + rx * k, cy + ry, cx, cy + ry)
                cs.curveTo(cx - rx * k, cy + ry, cx - rx, cy + ry * k, cx - rx, cy)
                cs.curveTo(cx - rx, cy - ry * k, cx - rx * k, cy - ry, cx, cy - ry)
                cs.curveTo(cx + rx * k, cy - ry, cx + rx, cy - ry * k, cx + rx, cy)
                cs.stroke()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun toPdfRect(box: PDRectangle, rotation: Int, x: Float, y: Float, w: Float, h: Float): PDRectangle {
        val norm = ((rotation % 360) + 360) % 360
        return if (norm == 90 || norm == 270) {
            val llx = box.lowerLeftX + x * box.width
            val lly = box.lowerLeftY + (1f - y - h) * box.height
            PDRectangle(llx, lly, w * box.width, h * box.height)
        } else {
            val llx = box.lowerLeftX + x * box.width
            val lly = box.lowerLeftY + (1f - y - h) * box.height
            PDRectangle(llx, lly, w * box.width, h * box.height)
        }
    }

    private class RegionTextStripper(
        private val pageW: Float,
        private val pageH: Float,
    ) : PDFTextStripper() {
        val regions = mutableListOf<PdfTextRegion>()

        init {
            sortByPosition = true
        }

        override fun writeString(text: String, positions: MutableList<TextPosition>) {
            val trimmed = text.trim()
            if (trimmed.isNotEmpty() && positions.isNotEmpty() && pageW > 0f && pageH > 0f) {
                val left = positions.minOf { it.xDirAdj }
                val right = positions.maxOf { it.xDirAdj + it.widthDirAdj }
                val top = positions.minOf { it.yDirAdj - it.heightDir }
                val bottom = positions.maxOf { it.yDirAdj }
                val nx = (left / pageW).coerceIn(0f, 1f)
                val ny = (top / pageH).coerceIn(0f, 1f)
                val nw = ((right - left) / pageW).coerceIn(0.03f, 1f - nx)
                val nh = ((bottom - top) / pageH).coerceIn(0.02f, 1f - ny)
                val fontPt = positions.first().fontSizeInPt.takeIf { it in 4f..120f } ?: 12f
                regions += PdfTextRegion(trimmed, nx, ny, nw, nh, fontPt)
            }
            super.writeString(text, positions)
        }
    }
}
