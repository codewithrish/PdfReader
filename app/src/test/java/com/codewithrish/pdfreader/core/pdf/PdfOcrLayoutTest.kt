package com.codewithrish.pdfreader.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfOcrLayoutTest {
    @Test
    fun mixedLineKeepsLatinWordsOnBothSidesOfRecognizedHindi() {
        val latin = listOf(OcrLine(listOf(
            word("Form", 0f, 30f),
            word("scrambled", 42f, 80f),
            word("Detail", 92f, 132f),
        )))
        val hindi = listOf(OcrLine(listOf(word("हिन्दी", 40f, 81f))))

        assertEquals(listOf("Form हिन्दी Detail"), reconcileOcrLines(latin, hindi).map(OcrLine::text))
    }

    @Test
    fun mixedLinePrefersLatinModelOverMisreadLatinFromDevanagariModel() {
        val latin = listOf(OcrLine(listOf(
            word("APPLICATION", 0f, 80f),
            word("नमस्ते_bad", 90f, 130f),
            word("DETAILS", 140f, 200f),
        )))
        val hindi = listOf(OcrLine(listOf(
            word("APPLICATION", 0f, 80f),
            word("नमस्ते", 90f, 130f),
            word("DETAlLS", 140f, 200f),
        )))

        assertEquals(listOf("APPLICATION नमस्ते DETAILS"), reconcileOcrLines(latin, hindi).map(OcrLine::text))
    }

    @Test
    fun separateRowsAndColumnsKeepTheirOwnText() {
        val latin = listOf(
            OcrLine(listOf(word("LEFT", 0f, 32f))),
            OcrLine(listOf(word("RIGHT", 250f, 290f))),
            OcrLine(listOf(word("NEXT", 0f, 32f, top = 26f))),
        )
        val devanagari = listOf(
            OcrLine(listOf(word("हिन्दी", 42f, 81f))),
            OcrLine(listOf(word("LEFI", 0f, 28f, top = 26f))),
        )

        assertEquals(listOf("LEFT हिन्दी", "RIGHT", "NEXT"), reconcileOcrLines(latin, devanagari).map(OcrLine::text))
    }

    @Test
    fun searchNormalizesCanonicalHindiAndLineBreaks() {
        assertEquals("क़लम Form", normalizePdfSearchText(" क़लम \n\tForm "))
    }

    private fun word(text: String, left: Float, right: Float, top: Float = 0f) =
        OcrWord(text, OcrBounds(left, top, right, top + 14f))
}
