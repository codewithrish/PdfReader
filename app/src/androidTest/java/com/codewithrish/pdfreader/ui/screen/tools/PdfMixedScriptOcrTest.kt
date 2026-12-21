package com.codewithrish.pdfreader.ui.screen.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.core.pdf.extractTextPages
import com.codewithrish.pdfreader.core.pdf.findSearchableLibraryPdfs
import com.codewithrish.pdfreader.core.pdf.publishSearchablePdf
import com.codewithrish.pdfreader.core.model.room.toDocument
import com.codewithrish.pdfreader.ui.screen.notes.NotesStore
import com.codewithrish.pdfreader.ui.screen.tools.workbench.savePdfOcrNote
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class PdfMixedScriptOcrTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = Files.createTempDirectory(context.cacheDir.toPath(), "mixed-ocr-test-").toFile()
    private val processor = PdfToolProcessor(context)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun searchableCopyKeepsMixedScriptAndExistingPdfText() = runBlocking {
        val source = File(directory, "original.pdf")
        val searchable = File(directory, "searchable.pdf")
        val summary = File(directory, "summary.txt")
        createMixedScriptPdf(source)
        val original = source.readBytes()

        processor.run(PdfTool.OCR, listOf(uri(source)), PdfToolOptions(), searchable)
        val pages = PDDocument.load(searchable).use { extractTextPages(it) }
        assertEquals(2, pages.size)
        assertTrue(pages[0].contains("APPLICATION"))
        assertTrue(pages[0].contains("नमस्ते"))
        assertTrue(pages[0].contains("DETAILS"))
        assertTrue(pages[1].contains("अपना नाम"))
        assertEquals(1, "EXISTING TITLE".toRegex().findAll(pages[1]).count())
        assertEquals(0, processor.findPage(uri(searchable), "", "नमस्ते", 0))
        assertEquals(1, processor.findPage(uri(searchable), "", "अपना नाम", 0))
        assertTrue(source.readBytes().contentEquals(original))

        processor.run(PdfTool.SUMMARY, listOf(uri(searchable)), PdfToolOptions(), summary)
        assertTrue(summary.readText().contains("नमस्ते"))

        val note = savePdfOcrNote(context, searchable)
        val store = NotesStore(context)
        try {
            val saved = requireNotNull(store.read(note.id))
            assertTrue(saved.matches("नमस्ते"))
            assertTrue(saved.matches("DETAILS"))
        } finally {
            store.delete(note)
        }
    }

    @Test
    fun savedLibraryCopyIsSearchableByItsHindiContents() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val source = File(directory, "ocr-library-source.pdf")
        val output = File(directory, "oneapp-ocr-search-test.pdf")
        createMixedScriptPdf(source)
        processor.run(PdfTool.OCR, listOf(uri(source)), PdfToolOptions(), output)
        val document = publishSearchablePdf(context, output).toDocument()
        try {
            assertEquals(setOf(document.id), findSearchableLibraryPdfs(context, listOf(document), "नमस्ते"))
            assertEquals(emptySet<Long>(), findSearchableLibraryPdfs(context, listOf(document), "absent search term"))
        } finally {
            context.contentResolver.delete(Uri.parse(document.uri), null, null)
        }
    }

    @Test
    fun blankPdfReportsNoReadableTextWithoutCreatingACopy() = runBlocking {
        val source = File(directory, "blank.pdf")
        val result = File(directory, "blank-ocr.pdf")
        PDDocument().use { pdf ->
            pdf.addPage(PDPage())
            pdf.save(source)
        }
        val failure = runCatching {
            processor.run(PdfTool.OCR, listOf(uri(source)), PdfToolOptions(), result)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(context.getString(R.string.ocr_no_text), failure?.message)
        assertFalse(result.exists())
    }

    private fun createMixedScriptPdf(target: File) {
        val hindi = Typeface.createFromAsset(context.assets, "ocr/NotoSansDevanagari-Regular.ttf")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 54f
        }
        val bitmap = Bitmap.createBitmap(1080, 380, Bitmap.Config.ARGB_8888)
        try {
            PDDocument().use { pdf ->
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                canvas.drawText("APPLICATION", 48f, 200f, paint)
                val hindiStart = 65f + paint.measureText("APPLICATION")
                paint.typeface = hindi
                canvas.drawText("नमस्ते", hindiStart, 200f, paint)
                val englishStart = hindiStart + paint.measureText("नमस्ते") + 22f
                paint.typeface = Typeface.DEFAULT
                canvas.drawText("DETAILS", englishStart, 200f, paint)
                val mixedImage = LosslessFactory.createFromImage(pdf, bitmap)
                val mixedPage = PDPage(PDRectangle(612f, 792f))
                pdf.addPage(mixedPage)
                PDPageContentStream(pdf, mixedPage).use { it.drawImage(mixedImage, 36f, 450f, 540f, 190f) }

                canvas.drawColor(Color.WHITE)
                paint.typeface = hindi
                canvas.drawText("अपना नाम लिखें", 48f, 200f, paint)
                val hindiImage = LosslessFactory.createFromImage(pdf, bitmap)
                val hybridPage = PDPage(PDRectangle(612f, 792f))
                pdf.addPage(hybridPage)
                PDPageContentStream(pdf, hybridPage).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 28f)
                    stream.newLineAtOffset(58f, 730f)
                    stream.showText("EXISTING TITLE")
                    stream.endText()
                    stream.drawImage(hindiImage, 36f, 450f, 540f, 190f)
                }
                pdf.save(target)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun uri(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
}
