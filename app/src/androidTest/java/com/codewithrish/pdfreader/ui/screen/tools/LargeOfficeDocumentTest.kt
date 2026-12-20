package com.codewithrish.pdfreader.ui.screen.tools

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class LargeOfficeDocumentTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val directory = Files.createTempDirectory(context.cacheDir.toPath(), "office-regression-").toFile()
    private val processor = PdfToolProcessor(context)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun exportsLastRowWhenWorksheetXmlExceedsTwoMiB() = runBlocking {
        val workbook = File(directory, "large.xlsx")
        ZipOutputStream(workbook.outputStream()).use { zip ->
            fun part(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
            part("xl/workbook.xml", """<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                <sheets><sheet name="Generated" r:id="rId1"/></sheets></workbook>""")
            part("xl/_rels/workbook.xml.rels", """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""")
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write("<worksheet><sheetData>".toByteArray())
            val pad = " ".repeat(450)
            for (row in 1..5000) {
                zip.write("""<row r="$row"><c r="A$row" t="inlineStr"><is><t>Spreadsheet row $row</t></is></c>$pad</row>""".toByteArray())
            }
            zip.write("</sheetData></worksheet>".toByteArray())
            zip.closeEntry()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", workbook)
        val output = File(directory, "large.pdf")
        processor.run(PdfTool.EXCEL, listOf(uri), PdfToolOptions(), output)
        PDDocument.load(output).use { pdf ->
            assertTrue(pdf.numberOfPages > 1)
            val lastPage = PDFTextStripper().apply { startPage = pdf.numberOfPages }.getText(pdf)
            assertTrue(lastPage.contains("Spreadsheet row 5000"))
        }
    }

    @Test
    fun readsAndConvertsTheDownloadedOfficeSamples() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("officeSamples") == "true")
        val samples = listOf(
            "file_example_XLS_10.xls" to PdfTool.EXCEL,
            "file_example_XLS_5000.xls" to PdfTool.EXCEL,
            "file_example_XLSX_5000.xlsx" to PdfTool.EXCEL,
            "file-sample_500kB.doc" to PdfTool.WORD,
            "file-sample_500kB.docx" to PdfTool.WORD,
            "file-sample_1MB.docx" to PdfTool.WORD,
        )
        for ((index, sample) in samples.withIndex()) {
            val (name, tool) = sample
            val uri = indexedUri(name)
            val text = processor.readOffice(tool, uri, name)
            assertTrue("No readable content in $name", text.isNotBlank())
            val output = File(directory, "converted-$index.pdf")
            processor.run(tool, listOf(uri), PdfToolOptions(), output)
            PDDocument.load(output).use { pdf ->
                assertTrue("Empty export for $name", pdf.numberOfPages > 0)
                if ("5000" in name) assertTrue("Truncated export for $name", pdf.numberOfPages > 20)
            }
        }
    }

    private fun indexedUri(name: String): Uri {
        val collection = MediaStore.Files.getContentUri("external")
        val id = context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Files.FileColumns._ID),
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} = ?",
            arrayOf(name), null,
        )?.use {
            check(it.moveToFirst()) { "Sample not found in the emulator media index: $name" }
            it.getLong(0)
        } ?: error("The emulator media index is unavailable.")
        return ContentUris.withAppendedId(collection, id)
    }
}
