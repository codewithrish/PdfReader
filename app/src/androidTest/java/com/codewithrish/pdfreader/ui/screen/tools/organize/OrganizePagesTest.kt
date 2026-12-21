package com.codewithrish.pdfreader.ui.screen.tools.organize

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfPageEdit
import com.codewithrish.pdfreader.core.pdf.PdfPageOrganization
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class OrganizePagesTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = Files.createTempDirectory(context.cacheDir.toPath(), "organize-test-").toFile()

    @After
    fun removeFixtures() {
        folder.deleteRecursively()
    }

    @Test
    fun movesRotatesRemovesAndSelectsPagesFromThePreviewStrip() {
        val source = uri(makeSource())
        var edited: PdfPageOrganization? = null
        compose.setContent {
            var selection: PdfPageOrganization? by remember { mutableStateOf(null) }
            PdfReaderTheme {
                OrganizePagesPanel(source, "", 3, selection, true) {
                    selection = it
                    edited = it
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.organize_source_page, 2)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.organize_move_earlier)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.organize_rotate_page)).performClick()
        compose.onNodeWithText(context.getString(R.string.organize_source_page, 1)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.organize_remove_page)).performClick()
        compose.onNodeWithText(context.getString(R.string.organize_extract_pages)).performClick()
        compose.onNodeWithText(context.getString(R.string.organize_source_page, 2)).performClick()
        compose.onNodeWithText(context.getString(R.string.organize_output_page_count, 1, 3)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(PdfPageEdit(1, 90)), edited?.outputPages) }
    }

    @Test
    fun exportsRotationsRelativeToTheSourceAndKeepsTheSourceBytes() = runBlocking {
        val source = makeSource()
        val original = source.readBytes()
        val copy = File(folder, "copy.pdf")
        val selection = PdfPageOrganization.fromPageCount(3).move(2, 0).rotate(2).remove(1)
        val options = PdfToolOptions(pageOrganization = selection)
        PdfToolProcessor(context).run(PdfTool.ORGANIZE, listOf(uri(source)), options, copy)
        PDDocument.load(copy).use { document ->
            assertEquals(2, document.numberOfPages)
            assertEquals(180, document.getPage(0).rotation)
            assertEquals(0, document.getPage(1).rotation)
            assertEquals(listOf("Third", "First"), (1..2).map { number ->
                PDFTextStripper().apply { startPage = number; endPage = number }.getText(document).trim()
            })
        }
        assertTrue(original.contentEquals(source.readBytes()))

        val extract = selection.copy(extractMode = true, extractedIndices = setOf(2))
        PdfToolProcessor(context).run(PdfTool.ORGANIZE, listOf(uri(source)), options.copy(pageOrganization = extract), copy)
        PDDocument.load(copy).use { document ->
            assertEquals(1, document.numberOfPages)
            assertEquals(180, document.getPage(0).rotation)
            assertEquals("Third", PDFTextStripper().getText(document).trim())
        }
        assertTrue(original.contentEquals(source.readBytes()))
    }

    private fun makeSource(): File = File(folder, "source.pdf").also { file ->
        PDDocument().use { document ->
            listOf("First", "Second", "Third").forEachIndexed { index, pageText ->
                val page = PDPage().apply { if (index == 2) rotation = 90 }
                document.addPage(page)
                PDPageContentStream(document, page).use {
                    it.beginText()
                    it.setFont(PDType1Font.HELVETICA, 16f)
                    it.newLineAtOffset(72f, 720f)
                    it.showText(pageText)
                    it.endText()
                }
            }
            document.save(file)
        }
    }

    private fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
}
