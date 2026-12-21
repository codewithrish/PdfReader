package com.codewithrish.pdfreader.ui.screen.tools.editor

import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfEditorExporterTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun exportsEditedCopyWithTextShapesInkAndLinkWithoutModifyingOriginal() {
        val dir = File(context.cacheDir, "editor-test").apply { mkdirs() }
        val source = File(dir, "source.pdf")
        val output = File(dir, "edited.pdf")
        try {
            PDDocument().use { pdf ->
                val page = PDPage()
                pdf.addPage(page)
                PDPageContentStream(pdf, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 18f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("Original heading")
                    cs.endText()
                }
                pdf.save(source)
            }
            val originalBytes = source.readBytes()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", source)

            val info = PdfEditorEngine.inspectAndRenderPage(context, uri, "", 0)
            try {
                assertEquals(1, info.pageCount)
                assertTrue(info.hasSelectableText)
                assertTrue(info.textRegions.any { it.text.contains("Original") })
            } finally {
                info.preview.recycle()
            }

            val elements = listOf(
                PdfEditElement.TextBox(pageIndex = 0, x = 0.1f, y = 0.2f, width = 0.5f, height = 0.08f, text = "Edited note नमस्ते", coverOriginal = true),
                PdfEditElement.ShapeItem(pageIndex = 0, kind = PdfShapeKind.RECTANGLE, x = 0.1f, y = 0.35f, width = 0.3f, height = 0.1f),
                PdfEditElement.InkStroke(pageIndex = 0, points = listOf(PdfPoint(0.1f, 0.5f), PdfPoint(0.4f, 0.55f))),
                PdfEditElement.LinkItem(pageIndex = 0, x = 0.1f, y = 0.65f, width = 0.4f, height = 0.06f, url = "https://example.com"),
            )
            PdfEditorEngine.exportEditedCopy(context, uri, "", elements, output)

            assertTrue(originalBytes.contentEquals(source.readBytes()))
            assertTrue(output.length() > 0L)
            PDDocument.load(output).use { pdf ->
                val text = PDFTextStripper().getText(pdf)
                assertTrue(text.contains("Edited note"))
                val links = pdf.getPage(0).annotations.filterIsInstance<PDAnnotationLink>()
                assertEquals(1, links.size)
                assertEquals("https://example.com", (links.first().action as PDActionURI).uri)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun blankPageReportsNoSelectableTextForOcrPrompt() {
        val dir = File(context.cacheDir, "editor-blank").apply { mkdirs() }
        val source = File(dir, "blank.pdf")
        try {
            PDDocument().use { pdf ->
                pdf.addPage(PDPage())
                pdf.save(source)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", source)
            val info = PdfEditorEngine.inspectAndRenderPage(context, uri, "", 0)
            try {
                assertFalse(info.hasSelectableText)
            } finally {
                info.preview.recycle()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
