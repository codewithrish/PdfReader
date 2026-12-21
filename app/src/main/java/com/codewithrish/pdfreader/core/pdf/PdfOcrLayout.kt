package com.codewithrish.pdfreader.core.pdf

import java.text.Normalizer

private val pdfSearchSpacing = Regex("[\\s\\p{Z}]+")

internal data class OcrBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val isValid get() = width > 0f && height > 0f

    fun union(other: OcrBounds) = OcrBounds(
        minOf(left, other.left), minOf(top, other.top),
        maxOf(right, other.right), maxOf(bottom, other.bottom),
    )

    fun overlaps(other: OcrBounds): Boolean {
        val overlapWidth = minOf(right, other.right) - maxOf(left, other.left)
        val overlapHeight = minOf(bottom, other.bottom) - maxOf(top, other.top)
        return overlapWidth > 0f && overlapHeight > 0f &&
            overlapWidth * overlapHeight >= 0.35f * minOf(width * height, other.width * other.height)
    }

    fun sitsBeside(other: OcrBounds): Boolean {
        val overlapHeight = minOf(bottom, other.bottom) - maxOf(top, other.top)
        val horizontalGap = maxOf(left, other.left) - minOf(right, other.right)
        return overlapHeight >= 0.5f * minOf(height, other.height) &&
            horizontalGap <= 1.5f * maxOf(height, other.height)
    }
}

internal data class OcrWord(val text: String, val bounds: OcrBounds) {
    val hasDevanagari get() = text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.DEVANAGARI }
}

internal data class OcrLine(val words: List<OcrWord>) {
    val bounds get() = words.map(OcrWord::bounds).reduce(OcrBounds::union)
    val text get() = words.joinToString(" ", transform = OcrWord::text)
}

/** Keep Devanagari readings for Hindi words and Latin readings for Latin words on mixed lines. */
internal fun reconcileOcrLines(latin: List<OcrLine>, devanagari: List<OcrLine>): List<OcrLine> {
    val hindiRows = devanagari.filter { row -> row.words.any(OcrWord::hasDevanagari) }
    val hindiWords = hindiRows.map { it.words.toMutableList() }
    val latinRows = latin.mapNotNull { row ->
        val separateWords = row.words.filter { word ->
            val matchingRow = hindiRows.indexOfFirst { it.bounds.sitsBeside(word.bounds) }
            if (matchingRow < 0) {
                true
            } else {
                val overlapping = hindiWords[matchingRow].filter { it.bounds.overlaps(word.bounds) }
                if (overlapping.none(OcrWord::hasDevanagari)) {
                    hindiWords[matchingRow].removeAll(overlapping)
                    hindiWords[matchingRow].add(word)
                }
                false
            }
        }
        separateWords.takeIf { it.isNotEmpty() }?.let(::OcrLine)
    }
    return (latinRows + hindiWords.map { OcrLine(it.sortedBy { word -> word.bounds.left }) })
        .sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
}

internal fun normalizePdfSearchText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC).replace(pdfSearchSpacing, " ").trim()
