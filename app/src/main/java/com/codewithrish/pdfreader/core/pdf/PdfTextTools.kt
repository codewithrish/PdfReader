package com.codewithrish.pdfreader.core.pdf

import android.content.Context
import com.codewithrish.pdfreader.R
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

internal suspend fun makeSearchable(context: Context, pdf: PDDocument, output: File, requireText: Boolean = true) {
    val renderer = PDFRenderer(pdf)
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val devanagariRecognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    val devanagariFont by lazy {
        context.assets.open("ocr/NotoSansDevanagari-Regular.ttf").use { PDType0Font.load(pdf, it, true) }
    }
    val stripper = NativeOcrTextStripper()
    var foundText = false
    try {
        for (index in 0 until pdf.numberOfPages) {
            currentCoroutineContext().ensureActive()
            stripper.bounds.clear()
            stripper.startPage = index + 1
            stripper.endPage = index + 1
            val page = pdf.getPage(index)
            val hasText = stripper.getText(pdf).isNotBlank()
            foundText = foundText || hasText
            if (hasText && !containsPageImage(page.resources, mutableSetOf())) continue
            val bitmap = renderPage(renderer, pdf, index)
            try {
                // Keep the bitmap alive until the asynchronous recognizer has finished with it.
                val input = InputImage.fromBitmap(bitmap, 0)
                val latinLines = withContext(NonCancellable) { recognizer.process(input).await() }.ocrLines()
                currentCoroutineContext().ensureActive()
                val devanagariLines = withContext(NonCancellable) { devanagariRecognizer.process(input).await() }.ocrLines()
                currentCoroutineContext().ensureActive()
                val box = page.cropBox
                val rotated = page.rotation % 180 != 0
                val width = if (rotated) box.height else box.width
                val height = if (rotated) box.width else box.height
                val sx = width / bitmap.width
                val sy = height / bitmap.height
                val lines = reconcileOcrLines(latinLines, devanagariLines).mapNotNull { line ->
                    val words = line.words.filterNot { word ->
                        val b = word.bounds
                        val pageBounds = OcrBounds(b.left * sx, b.top * sy, b.right * sx, b.bottom * sy)
                        stripper.bounds.any(pageBounds::overlaps)
                    }
                    words.takeIf { it.isNotEmpty() }?.let(::OcrLine)
                }
                if (lines.isEmpty()) continue
                PDPageContentStream(pdf, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                    stream.transform(pageDisplayTransform(page))
                    for (line in lines) {
                        currentCoroutineContext().ensureActive()
                        val bounds = line.bounds
                        val runs = fontRuns(line.text) { devanagariFont }
                        val size = (bounds.height * sy * 0.8f).coerceAtLeast(1f)
                        val glyphWidth = runs.sumOf { (font, text) -> font.getStringWidth(text).toDouble() } * size / 1000
                        if (glyphWidth <= 0.0) continue
                        stream.beginText()
                        stream.setRenderingMode(RenderingMode.NEITHER)
                        stream.setHorizontalScaling((100f * bounds.width * sx / glyphWidth).toFloat())
                        stream.newLineAtOffset(bounds.left * sx, height - bounds.bottom * sy + size * 0.18f)
                        for ((font, text) in runs) {
                            stream.setFont(font, size)
                            stream.showText(text)
                        }
                        stream.endText()
                        foundText = true
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
    } finally {
        recognizer.close()
        devanagariRecognizer.close()
    }
    require(foundText || !requireText) { context.getString(R.string.ocr_no_text) }
    pdf.save(output)
}

private fun Text.ocrLines(): List<OcrLine> = textBlocks.flatMap { block ->
    block.lines.mapNotNull { line ->
        val words = line.elements.mapNotNull word@{ element ->
            val rect = element.boundingBox ?: return@word null
            val bounds = OcrBounds(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat())
            val text = Normalizer.normalize(element.text.trim(), Normalizer.Form.NFC)
            if (bounds.isValid && text.isNotBlank()) OcrWord(text, bounds) else null
        }
        words.takeIf { it.isNotEmpty() }?.let(::OcrLine)
    }
}

private class NativeOcrTextStripper : PDFTextStripper() {
    val bounds = mutableListOf<OcrBounds>()

    init {
        sortByPosition = true
    }

    override fun writeString(text: String, positions: MutableList<TextPosition>) {
        if (text.isNotBlank()) {
            positions.asSequence()
                .map { OcrBounds(it.x, it.y - it.height, it.x + it.width, it.y) }
                .filter(OcrBounds::isValid)
                .reduceOrNull(OcrBounds::union)
                ?.let(bounds::add)
        }
        super.writeString(text, positions)
    }
}

private fun containsPageImage(resources: PDResources?, visited: MutableSet<Any>): Boolean {
    if (resources == null || !visited.add(resources.cosObject)) return false
    return resources.xObjectNames.any { name ->
        when (val xObject = resources.getXObject(name)) {
            is PDImageXObject -> true
            is PDFormXObject -> containsPageImage(xObject.resources, visited)
            else -> false
        }
    }
}

private fun fontRuns(text: String, devanagariFont: () -> PDFont): List<Pair<PDFont, String>> {
    val runs = mutableListOf<Pair<PDFont, StringBuilder>>()
    val latinFont = PDType1Font.HELVETICA
    for (codePoint in text.codePoints().toArray()) {
        val glyph = String(Character.toChars(codePoint))
        val font = when (Character.UnicodeScript.of(codePoint)) {
            Character.UnicodeScript.DEVANAGARI -> devanagariFont()
            Character.UnicodeScript.INHERITED -> runs.lastOrNull()?.first ?: latinFont
            else -> latinFont
        }
        val encodable = try {
            font.getStringWidth(glyph)
            glyph
        } catch (_: IllegalArgumentException) {
            " "
        }
        if (runs.lastOrNull()?.first != font) runs.add(font to StringBuilder())
        runs.last().second.append(encodable)
    }
    return runs.map { (font, content) -> font to content.toString() }
}

internal suspend fun translatePages(pages: List<String>, sourceTag: String, targetTag: String): String {
    val source = requireNotNull(TranslateLanguage.fromLanguageTag(sourceTag.trim().lowercase(Locale.ROOT))) {
        "Enter a supported source language code, such as en."
    }
    val target = requireNotNull(TranslateLanguage.fromLanguageTag(targetTag.trim().lowercase(Locale.ROOT))) {
        "Enter a supported target language code, such as es or hi."
    }
    require(source != target) { "Choose two different languages." }
    require(pages.any(String::isNotBlank)) { "No selectable text found. Make the PDF searchable first." }
    require(pages.sumOf(String::length) <= 150_000) { "Translate a shorter document or split it into parts first." }
    val translator = Translation.getClient(
        TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
    )
    return try {
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw IllegalStateException("The language model could not download. Connect to Wi-Fi and try again.")
        }
        val documents = mutableListOf<String>()
        for (page in pages) {
            if (page.isBlank()) continue
            val translated = mutableListOf<String>()
            var start = 0
            while (start < page.length) {
                currentCoroutineContext().ensureActive()
                val next = minOf(start + 2_500, page.length)
                var end = if (next < page.length) {
                    page.lastIndexOfAny(charArrayOf(' ', '\n'), next).takeIf { it > start } ?: next
                } else next
                if (end < page.length && page[end].isLowSurrogate()) end--
                val chunk = page.substring(start, end).trim()
                if (chunk.isNotEmpty()) translated += translator.translate(chunk).await()
                start = end
            }
            documents += translated.joinToString(" ")
        }
        documents.joinToString("\n\n")
    } finally {
        translator.close()
    }
}

internal fun summarize(text: String): String {
    require(text.isNotBlank()) { "No selectable text found. Make the PDF searchable first." }
    val iterator = BreakIterator.getSentenceInstance(Locale.getDefault()).apply { setText(text) }
    val sentences = buildList {
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            val sentence = text.substring(start, end).replace(Regex("\\s+"), " ").trim()
            if (sentence.isNotEmpty()) add(sentence)
            start = end
            end = iterator.next()
        }
    }
    val term = Regex("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}]{2,}")
    val stopWords = setOf("about", "also", "because", "been", "being", "could", "from", "have", "into",
        "more", "most", "other", "over", "some", "than", "that", "their", "them", "these", "they",
        "this", "those", "through", "under", "very", "were", "what", "when", "where", "which", "while",
        "will", "with", "would", "your")
    val tokens = sentences.map { sentence ->
        term.findAll(sentence.lowercase(Locale.ROOT)).map { it.value }.filterNot { it in stopWords }.toSet()
    }
    val frequency = tokens.flatten().groupingBy { it }.eachCount()
    val chosen = tokens.indices.sortedByDescending { index ->
        tokens[index].sumOf { frequency.getValue(it).coerceAtMost(12) }.toDouble() /
            kotlin.math.sqrt(tokens[index].size.coerceAtLeast(1).toDouble())
    }.filter { sentences[it].length <= 900 }.take(8).sorted()
    return if (chosen.isEmpty()) text.take(1800).trim() else chosen.joinToString("\n\n") { sentences[it] }
}
