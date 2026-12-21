package com.codewithrish.pdfreader.ui.screen.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.core.pdf.WatermarkStyle
import com.codewithrish.pdfreader.core.pdf.readOfficeText
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordAndWorkbenchToolsTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = Files.createTempDirectory(context.cacheDir.toPath(), "wb-test-").toFile()
    private val processor = PdfToolProcessor(context)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun wordToPdfHandlesLargeDocxWithEmbeddedMediaAndNestedXml() = runBlocking {
        val docx = File(directory, "sample-1mb.docx")
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Hello from a 1MB Word file.</w:t></w:r></w:p>
                <w:p><w:r><w:t>Nested <w:b>bold</w:b> text check.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val relsXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document2.xml"/>
            </Relationships>
        """.trimIndent()
        ZipOutputStream(docx.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(relsXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("word/document2.xml"))
            zip.write(documentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            // Stored ~1.05 MB media entry to mimic a real 1 MB DOCX
            zip.setLevel(0)
            zip.putNextEntry(ZipEntry("word/media/image1.bin"))
            zip.write(ByteArray(1_050_000) { (it % 251).toByte() })
            zip.closeEntry()
        }
        assertTrue(docx.length() >= 1_050_000L)

        val extracted = readOfficeText(PdfTool.WORD, docx)
        assertTrue("Expected paragraph text, got: $extracted", extracted.contains("Hello from a 1MB Word file."))
        assertTrue("Expected nested XML text, got: $extracted", extracted.contains("Nested bold text check."))

        val pdfOut = File(directory, "word-out.pdf")
        processor.run(PdfTool.WORD, listOf(uri(docx)), PdfToolOptions(), pdfOut)
        assertTrue(pdfOut.length() > 500L)
        PDDocument.load(pdfOut).use { doc ->
            val text = PDFTextStripper().getText(doc)
            assertTrue(text.contains("Hello from a 1MB Word file."))
        }
    }

    @Test
    fun wordToPdfFallsBackToZipStreamOnTrailingBytes() = runBlocking {
        val docx = File(directory, "trailing.docx")
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Recovered via ZipInputStream fallback.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        ZipOutputStream(docx.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        // Append trailing bytes that break strict ZipFile central directory lookup on some Android versions
        docx.appendBytes(ByteArray(256) { 0x42 })

        val extracted = readOfficeText(PdfTool.WORD, docx)
        assertTrue(extracted.contains("Recovered via ZipInputStream fallback."))
    }

    @Test
    fun watermarkSupportsAllFiveStyles() = runBlocking {
        val source = sourcePdf("Sample page for watermark verification")
        for (style in WatermarkStyle.entries) {
            val out = File(directory, "wm-${style.name.lowercase()}.pdf")
            processor.run(
                PdfTool.WATERMARK,
                listOf(uri(source)),
                PdfToolOptions(
                    text = "CONFIDENTIAL",
                    watermarkStyle = style,
                    watermarkAngle = if (style == WatermarkStyle.DIAGONAL) -35 else 0,
                    watermarkSize = 40,
                    watermarkOpacity = 0.30f,
                    watermarkColorArgb = 0xFF1E3A8A.toInt(),
                ),
                out,
            )
            assertTrue("Expected output for $style", out.length() > source.length())
            assertEquals(1, PDDocument.load(out).use { it.numberOfPages })
        }
    }

    @Test
    fun signPdfAcceptsDrawnSignatureImage() = runBlocking {
        val source = sourcePdf("Contract page")
        val sigFile = File(directory, "drawn-sig.png")
        val bmp = Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bmp).drawLine(
                20f, 90f, 280f, 30f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLUE
                    strokeWidth = 6f
                },
            )
            sigFile.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bmp.recycle()
        }

        val out = File(directory, "signed.pdf")
        processor.run(
            PdfTool.SIGN,
            listOf(uri(source)),
            PdfToolOptions(pages = "1", position = StampPosition.BOTTOM_RIGHT, signatureImagePath = sigFile.absolutePath),
            out,
        )
        assertTrue(out.length() > source.length())
        assertEquals(1, PDDocument.load(out).use { it.numberOfPages })
    }

    @Test
    fun unlockPdfReportsClearWrongPasswordAndUnlocksWithValidPassword() = runBlocking {
        val plain = sourcePdf("Secret document")
        val locked = File(directory, "locked.pdf")
        processor.run(PdfTool.PROTECT, listOf(uri(plain)), PdfToolOptions(outputPassword = "pass-123"), locked)

        val wrong = runCatching {
            processor.run(PdfTool.UNLOCK, listOf(uri(locked)), PdfToolOptions(inputPassword = "bad"), File(directory, "wrong.pdf"))
        }
        assertTrue(wrong.isFailure)
        val message = wrong.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected friendly password error, got: $message", message.contains("password", ignoreCase = true))

        val unlocked = File(directory, "unlocked.pdf")
        processor.run(PdfTool.UNLOCK, listOf(uri(locked)), PdfToolOptions(inputPassword = "pass-123"), unlocked)
        PDDocument.load(unlocked).use { doc ->
            assertFalse(doc.isEncrypted)
            assertTrue(PDFTextStripper().getText(doc).contains("Secret document"))
        }
    }

    private fun sourcePdf(text: String): File {
        val file = File(directory, "source-${System.nanoTime()}.pdf")
        PDDocument().use { doc ->
            val page = PDPage()
            doc.addPage(page)
            PDPageContentStream(doc, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(50f, 700f)
                stream.showText(text)
                stream.endText()
            }
            doc.save(file)
        }
        return file
    }

    private fun uri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
}
