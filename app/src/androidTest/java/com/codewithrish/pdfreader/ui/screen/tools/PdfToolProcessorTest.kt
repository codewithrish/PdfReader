package com.codewithrish.pdfreader.ui.screen.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.content.ContentUris
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codewithrish.pdfreader.core.pdf.MergeInputException
import com.codewithrish.pdfreader.core.pdf.MergeInputIssue
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.core.pdf.parsePages
import com.codewithrish.pdfreader.ui.screen.gallery.saveJpegsToGallery
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class PdfToolProcessorTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = Files.createTempDirectory(context.cacheDir.toPath(), "tool-test-").toFile()
    private val processor = PdfToolProcessor(context)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun exactCompressionKeepsSourceAndRejectsAnUnreachableTarget() = runBlocking {
        val source = sourcePdf(*Array(60) { "Page ${it + 1}" })
        val original = source.readBytes()
        val result = File(directory, "compressed.pdf")
        processor.compressToTarget(uri(source), "", 100, result)
        assertTrue(result.length() in 1..100_000)
        assertEquals(60, PDDocument.load(result).use { it.numberOfPages })
        assertTrue(original.contentEquals(source.readBytes()))
        val failure = runCatching { processor.compressToTarget(uri(source), "", 1, result) }
        assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        assertTrue(original.contentEquals(source.readBytes()))
    }

    @Test
    fun photoResizeProducesExactDimensionsAndStaysUnderTarget() {
        val image = File(directory, "photo.png")
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.rgb(18, 99, 179))
            image.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
        val original = image.readBytes()
        val resized = resizeFormImage(context, uri(image), 300, 400, 10, false)
        assertTrue(resized.size in 1..10_000)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(resized, 0, resized.size, bounds)
        assertEquals(300, bounds.outWidth)
        assertEquals(400, bounds.outHeight)
        assertTrue(original.contentEquals(image.readBytes()))
    }

    @Test
    fun mergeSplitAndReorderKeepAllExpectedPages() = runBlocking {
        val first = sourcePdf("first", "second", "third")
        val second = sourcePdf("fourth")
        val merged = runTool(PdfTool.MERGE, first, second)
        assertEquals(listOf("first", "second", "third", "fourth"), pageText(merged))

        val split = runTool(PdfTool.SPLIT, merged, options = PdfToolOptions(pages = "2,4"))
        ZipFile(split).use { zip ->
            assertEquals(2, zip.size())
            zip.getInputStream(zip.getEntry("page-4.pdf")).use { input ->
                PDDocument.load(input).use { assertEquals("fourth", PDFTextStripper().getText(it).trim()) }
            }
        }

        val organized = runTool(PdfTool.ORGANIZE, first, options = PdfToolOptions(pages = "3-1,2"))
        assertEquals(listOf("third", "second", "first", "second"), pageText(organized))
        assertEquals(listOf(2, 1, 0), parsePages("3-1,2", 3))
    }

    @Test
    fun selectedPdfPagesArePublishedAsReadableGalleryImages() = runBlocking {
        org.junit.Assume.assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val source = sourcePdf("first", "second", "third")
        val archive = File(directory, "${directory.name}-jpg.zip")
        val pictures = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val resolver = context.contentResolver
        fun exportedRows(): List<Pair<Uri, String>> = resolver.query(
            pictures,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
            "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
            arrayOf("${directory.name}-page-%"),
            null,
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentUris.withAppendedId(pictures, cursor.getLong(0)) to cursor.getString(1))
            }
        }.orEmpty()

        try {
            processor.run(PdfTool.JPG, listOf(uri(source)), PdfToolOptions(pages = "1,3"), archive)
            assertEquals(2, context.saveJpegsToGallery(archive))
            val rows = exportedRows()
            assertEquals(setOf("${directory.name}-page-1.jpg", "${directory.name}-page-3.jpg"), rows.map { it.second }.toSet())
            rows.forEach { (uri, _) ->
                val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                assertTrue(bitmap != null && bitmap.width > 0)
                bitmap?.recycle()
            }
        } finally {
            exportedRows().forEach { (uri, _) -> resolver.delete(uri, null, null) }
        }
    }

    @Test
    fun mergeIdentifiesEachLockedSourceAndKeepsTheSelectedPageOrder() = runBlocking {
        val first = sourcePdf("locked first")
        val second = sourcePdf("locked second", "locked third")
        val plain = sourcePdf("plain")
        val firstLocked = File(directory, "locked-a.pdf")
        val secondLocked = File(directory, "locked-b.pdf")
        processor.run(PdfTool.PROTECT, listOf(uri(first)), PdfToolOptions(outputPassword = "first-test"), firstLocked)
        processor.run(PdfTool.PROTECT, listOf(uri(second)), PdfToolOptions(outputPassword = "second-test"), secondLocked)
        val firstUri = uri(firstLocked)
        val secondUri = uri(secondLocked)
        val merged = File(directory, "mixed.pdf")
        val selection = listOf(secondUri, uri(plain), firstUri)

        val wrong = runCatching { processor.inspectMergeInput(firstUri, "wrong") }.exceptionOrNull() as MergeInputException
        assertEquals(firstUri, wrong.uri)
        assertEquals(MergeInputIssue.PASSWORD, wrong.issue)
        assertEquals(1, processor.inspectMergeInput(firstUri, "first-test"))

        val missing = runCatching {
            processor.run(PdfTool.MERGE, selection, PdfToolOptions(), merged, mapOf(secondUri to "second-test"))
        }.exceptionOrNull() as MergeInputException
        assertEquals(firstUri, missing.uri)
        assertFalse(merged.exists())

        processor.run(
            PdfTool.MERGE, selection, PdfToolOptions(), merged,
            mapOf(firstUri to "first-test", secondUri to "second-test"),
        )
        assertEquals(listOf("locked second", "locked third", "plain", "locked first"), pageText(merged))
        assertTrue(runCatching { PDDocument.load(firstLocked).close() }.exceptionOrNull() is InvalidPasswordException)
        assertTrue(runCatching { PDDocument.load(secondLocked).close() }.exceptionOrNull() is InvalidPasswordException)
    }

    @Test
    fun mergeRequiresTheOwnerPasswordWhenAFileRestrictsAssembly() = runBlocking {
        val plain = sourcePdf("assembly restricted")
        val locked = File(directory, "restricted.pdf")
        PDDocument.load(plain).use { pdf ->
            val permissions = AccessPermission().apply { setCanAssembleDocument(false) }
            pdf.protect(StandardProtectionPolicy("owner-pass", "reader-pass", permissions).apply { encryptionKeyLength = 128 })
            pdf.save(locked)
        }

        val issue = runCatching {
            processor.inspectMergeInput(uri(locked), "reader-pass")
        }.exceptionOrNull() as MergeInputException
        assertEquals(MergeInputIssue.OWNER_PASSWORD, issue.issue)
        assertEquals(1, processor.inspectMergeInput(uri(locked), "owner-pass"))
    }

    @Test
    fun pageEditsAndPasswordProtectionProduceReadableFiles() = runBlocking {
        val source = sourcePdf("first", "second")
        val deleted = runTool(PdfTool.DELETE, source, options = PdfToolOptions(pages = "1"))
        assertEquals(listOf("second"), pageText(deleted))
        val rotated = runTool(PdfTool.ROTATE, source, options = PdfToolOptions(pages = "2", angle = 270))
        PDDocument.load(rotated).use {
            assertEquals(0, it.getPage(0).rotation)
            assertEquals(270, it.getPage(1).rotation)
        }
        val protected = runTool(PdfTool.PROTECT, source, options = PdfToolOptions(outputPassword = "example-test"))
        assertTrue(runCatching { PDDocument.load(protected).close() }.exceptionOrNull() is InvalidPasswordException)
        val unlocked = runTool(PdfTool.UNLOCK, protected, options = PdfToolOptions(inputPassword = "example-test"))
        PDDocument.load(unlocked).use { assertFalse(it.isEncrypted) }
        assertEquals(listOf("first", "second"), pageText(unlocked))
    }

    @Test
    fun redactionDiscardsTheSourceTextLayerAndFormsCanBeFilled() = runBlocking {
        val source = sourcePdf("sample secret")
        val redacted = runTool(PdfTool.REDACT, source, options = PdfToolOptions(pages = "1", region = "5, 5, 90, 50"))
        assertEquals(listOf(""), pageText(redacted))

        val withField = runTool(PdfTool.ADD_FIELD, source,
            options = PdfToolOptions(pages = "1", text = "customer", region = "15, 20, 70, 27"))
        val filled = runTool(PdfTool.FORM, withField, options = PdfToolOptions(text = "customer=Sample name"))
        PDDocument.load(filled).use {
            assertEquals("Sample name", it.documentCatalog.acroForm.getField("customer").valueAsString)
        }
    }

    @Test
    fun textSpreadsheetAndImageConversionReturnReadableDocuments() = runBlocking {
        val txt = File(directory, "example.txt").apply { writeText("Document text\nSecond line") }
        assertTrue(pageText(runTool(PdfTool.TEXT, txt)).single().contains("Second line"))
        val expectedWordLines = listOf("first example: office, shuffle & café", "second example")
        val source = sourcePdf(*expectedWordLines.toTypedArray())
        val spreadsheet = runTool(PdfTool.XLSX, source)
        val fromExcel = runTool(PdfTool.EXCEL, spreadsheet)
        assertTrue(pageText(fromExcel).single().contains("second example"))

        val word = runTool(PdfTool.DOCX, source)
        val wordLines = processor.readOffice(PdfTool.WORD, uri(word)).lineSequence().filter(String::isNotBlank).toList()
        assertEquals("Extracted Word text", expectedWordLines, wordLines)
        val fromWord = runTool(PdfTool.WORD, word)
        val pdfLines = pageText(fromWord).single().lineSequence().filter(String::isNotBlank).toList()
        assertEquals("Round-tripped PDF text", expectedWordLines, pdfLines)

        val slides = runTool(PdfTool.PPTX, source)
        ZipFile(slides).use {
            assertTrue(it.getEntry("ppt/slides/slide2.xml") != null)
            assertTrue(it.getEntry("ppt/media/page2.jpg").size > 0)
        }

        val image = File(directory, "image.png")
        val bitmap = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.BLUE)
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        val imagePdf = runTool(PdfTool.IMAGE, image)
        PDDocument.load(imagePdf).use { assertEquals(1, it.numberOfPages) }
    }

    @Test
    fun legacyExcelWorkbookExportsCellValues() = runBlocking {
        val input = File(directory, "workbook.xls")
        val workbook = jxl.Workbook.createWorkbook(input)
        try {
            workbook.createSheet("Sample sheet", 0).apply {
                addCell(jxl.write.Label(0, 0, "Reference"))
                addCell(jxl.write.Number(1, 0, 42.0))
            }
            workbook.write()
        } finally {
            workbook.close()
        }
        val output = runTool(PdfTool.EXCEL, input)
        assertTrue(pageText(output).single().contains("Reference"))
        assertTrue(pageText(output).single().contains("42"))
    }

    @Test
    fun workflowCombinesEditsAndProtectsTheResultLast() = runBlocking {
        val source = sourcePdf("workflow page")
        val result = runTool(PdfTool.WORKFLOW, source, options = PdfToolOptions(
            angle = 90,
            outputPassword = "workflow-test",
            workflow = listOf(PdfTool.PROTECT, PdfTool.ROTATE, PdfTool.NUMBER),
        ))
        PDDocument.load(result, "workflow-test").use {
            assertTrue(it.isEncrypted)
            assertEquals(90, it.getPage(0).rotation)
        }
        val comparison = runTool(PdfTool.VISUAL_COMPARE, source, sourcePdf("different page"))
        PDDocument.load(comparison).use { assertEquals(1, it.numberOfPages) }
        val summary = runTool(PdfTool.SUMMARY, source)
        assertTrue(summary.readText().contains("workflow page"))
    }

    @Test
    fun ocrAddsSearchableTextToAnImageOnlyPdf() = runBlocking {
        val image = File(directory, "page.png")
        val bitmap = Bitmap.createBitmap(1000, 1400, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.drawText("SAMPLE TEXT", 114f, 210f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 86f
            })
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        val scanned = runTool(PdfTool.IMAGE, image)
        assertEquals(listOf(""), pageText(scanned))
        val searchable = runTool(PdfTool.OCR, scanned)
        assertTrue(pageText(searchable).single().contains("SAMPLE TEXT"))
    }

    @Test
    fun archivalExportHasPdfAIdentificationAndOutputIntent() = runBlocking {
        val result = runTool(PdfTool.ARCHIVE, sourcePdf("archive"))
        PDDocument.load(result).use {
            assertEquals(1, it.numberOfPages)
            assertEquals(1, it.documentCatalog.outputIntents.size)
            val metadata = it.documentCatalog.metadata.toByteArray().decodeToString()
            assertTrue(metadata.contains("<pdfaid:part>1</pdfaid:part>"))
        }
        result.copyTo(File(context.cacheDir, "pdfreader-archive-validation.pdf"), overwrite = true)
        Unit
    }

    private fun sourcePdf(vararg pages: String): File {
        val file = File.createTempFile("source-", ".pdf", directory)
        PDDocument().use { document ->
            pages.forEach { text ->
                val page = PDPage()
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(48f, 730f)
                    stream.showText(text)
                    stream.endText()
                }
            }
            document.save(file)
        }
        return file
    }

    private suspend fun runTool(tool: PdfTool, vararg inputs: File, options: PdfToolOptions = PdfToolOptions()): File {
        val result = File(directory, "${tool.name.lowercase()}.${tool.outputExtension}")
        processor.run(tool, inputs.map(::uri), options, result)
        assertTrue(result.length() > 0)
        return result
    }

    private fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)

    private fun pageText(file: File): List<String> = PDDocument.load(file).use { pdf ->
        (1..pdf.numberOfPages).map { page ->
            PDFTextStripper().apply { startPage = page; endPage = page }.getText(pdf).trim()
        }
    }
}
