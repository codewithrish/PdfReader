package com.codewithrish.pdfreader.core.pdf

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.BreakIterator
import java.util.Locale

internal suspend fun makeSearchable(pdf: PDDocument, output: File) {
    val renderer = PDFRenderer(pdf)
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val stripper = PDFTextStripper()
    var foundText = false
    try {
        for (index in 0 until pdf.numberOfPages) {
            currentCoroutineContext().ensureActive()
            stripper.startPage = index + 1
            stripper.endPage = index + 1
            if (stripper.getText(pdf).isNotBlank()) {
                foundText = true
                continue
            }
            val bitmap = renderPage(renderer, pdf, index)
            try {
                // Keep the bitmap alive until the asynchronous recognizer has finished with it.
                val recognized = withContext(NonCancellable) { recognizer.process(InputImage.fromBitmap(bitmap, 0)).await() }
                currentCoroutineContext().ensureActive()
                val page = pdf.getPage(index)
                val box = page.cropBox
                val rotated = page.rotation % 180 != 0
                val width = if (rotated) box.height else box.width
                val height = if (rotated) box.width else box.height
                val sx = width / bitmap.width
                val sy = height / bitmap.height
                PDPageContentStream(pdf, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                    stream.transform(pageDisplayTransform(page))
                    val font = PDType1Font.HELVETICA
                    for (line in recognized.textBlocks.flatMap { it.lines }) {
                        val bounds = line.boundingBox ?: continue
                        if (bounds.width() <= 0 || bounds.height() <= 0) continue
                        val text = buildString {
                            for (character in line.text) {
                                val supported = runCatching { font.getStringWidth(character.toString()) }.isSuccess
                                append(if (supported) character else ' ')
                            }
                        }.trim()
                        if (text.isBlank()) continue
                        val size = (bounds.height() * sy * 0.8f).coerceAtLeast(1f)
                        val glyphWidth = font.getStringWidth(text) * size / 1000
                        stream.beginText()
                        stream.setFont(font, size)
                        stream.setRenderingMode(RenderingMode.NEITHER)
                        if (glyphWidth > 0) stream.setHorizontalScaling(100f * bounds.width() * sx / glyphWidth)
                        stream.newLineAtOffset(bounds.left * sx, height - bounds.bottom * sy + size * 0.18f)
                        stream.showText(text)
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
    }
    require(foundText) { "No supported text could be recognized in this PDF." }
    pdf.save(output)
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
    val term = Regex("[\\p{L}\\p{N}]{4,}")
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
