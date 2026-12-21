package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.multiplatform.PdfWorkspace
import org.apache.pdfbox.Loader
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DesktopParityTest {
    private val workspace = PdfWorkspace()

    @Test
    fun corePdfOfficeAndSecurityToolsWorkEndToEnd() {
        val dir = Files.createTempDirectory("oneapp-desktop-test-").toFile()
        try {
            val txt = File(dir, "sample.txt").apply {
                writeText("First office report.\nOne App keeps PDF documents private on this device.\nPDF documents support search and annotations.")
            }
            val pdf1 = File(dir, "one.pdf")
            writePdfTool(workspace.tool(PdfTool.TEXT.name)!!, listOf(txt), PdfToolOptions(), pdf1)
            assertTrue(pdf1.length() > 0)

            val docx = File(dir, "one.docx")
            writePdfTool(workspace.tool(PdfTool.DOCX.name)!!, listOf(pdf1), PdfToolOptions(), docx)
            val roundTripPdf = File(dir, "roundtrip.pdf")
            writePdfTool(workspace.tool(PdfTool.WORD.name)!!, listOf(docx), PdfToolOptions(), roundTripPdf)
            val extracted = Loader.loadPDF(roundTripPdf).use { extractPdfText(it).joinToString("\n") }
            assertTrue(extracted.contains("First office report"))

            val xlsx = File(dir, "one.xlsx")
            writePdfTool(workspace.tool(PdfTool.XLSX.name)!!, listOf(pdf1), PdfToolOptions(), xlsx)
            assertTrue(readSpreadsheetDocument(xlsx).contains("First office report"))

            val pptx = File(dir, "one.pptx")
            writePdfTool(workspace.tool(PdfTool.PPTX.name)!!, listOf(pdf1), PdfToolOptions(), pptx)
            ZipFile(pptx).use { zip -> assertTrue(zip.getEntry("ppt/media/page1.jpg") != null) }

            val md = File(dir, "one.md")
            writePdfTool(workspace.tool(PdfTool.MARKDOWN.name)!!, listOf(pdf1), PdfToolOptions(), md)
            assertTrue(md.readText().startsWith("## Page 1"))

            val summary = File(dir, "summary.txt")
            writePdfTool(workspace.tool(PdfTool.SUMMARY.name)!!, listOf(pdf1), PdfToolOptions(), summary)
            assertTrue(summary.readText().isNotBlank())

            val jpgZip = File(dir, "pages.zip")
            writePdfTool(workspace.tool(PdfTool.JPG.name)!!, listOf(pdf1), PdfToolOptions(), jpgZip)
            ZipFile(jpgZip).use { zip -> assertTrue(zip.getEntry("page-1.jpg") != null) }

            val splitZip = File(dir, "split.zip")
            writePdfTool(workspace.tool(PdfTool.SPLIT.name)!!, listOf(pdf1), PdfToolOptions(pages = "1"), splitZip)
            ZipFile(splitZip).use { zip -> assertTrue(zip.getEntry("page-1.pdf") != null) }

            val archive = File(dir, "archive.pdf")
            writePdfTool(workspace.tool(PdfTool.ARCHIVE.name)!!, listOf(pdf1), PdfToolOptions(), archive)
            assertTrue(archive.length() > 0)

            val fieldPdf = File(dir, "field.pdf")
            writePdfTool(
                workspace.tool(PdfTool.ADD_FIELD.name)!!, listOf(pdf1),
                PdfToolOptions(pages = "1", text = "author", region = "10, 10, 50, 20"), fieldPdf,
            )
            assertEquals(listOf("author"), inspectPdf(fieldPdf).fields)

            val filled = File(dir, "filled.pdf")
            writePdfTool(
                workspace.tool(PdfTool.FORM.name)!!, listOf(fieldPdf),
                PdfToolOptions(text = "author=One App"), filled,
            )
            assertTrue(filled.length() > 0)

            val protectedPdf = File(dir, "locked.pdf")
            writePdfTool(
                workspace.tool(PdfTool.PROTECT.name)!!, listOf(pdf1),
                PdfToolOptions(outputPassword = "secret"), protectedPdf,
            )
            assertTrue(inspectPdf(protectedPdf, "secret").encrypted)
            val unlocked = File(dir, "unlocked.pdf")
            writePdfTool(
                workspace.tool(PdfTool.UNLOCK.name)!!, listOf(protectedPdf),
                PdfToolOptions(inputPassword = "secret"), unlocked,
            )
            assertTrue(!inspectPdf(unlocked).encrypted)

            val redacted = File(dir, "redacted.pdf")
            writePdfTool(
                workspace.tool(PdfTool.REDACT.name)!!, listOf(pdf1),
                PdfToolOptions(pages = "1", region = "0, 0, 50, 20"), redacted,
            )
            assertTrue(redacted.length() > 0)

            val workflow = File(dir, "workflow.pdf")
            writePdfTool(
                workspace.tool(PdfTool.WORKFLOW.name)!!, listOf(pdf1),
                PdfToolOptions(
                    text = "CONFIDENTIAL", position = StampPosition.CENTER,
                    workflow = listOf(PdfTool.WATERMARK, PdfTool.NUMBER),
                ),
                workflow,
            )
            assertTrue(workflow.length() > 0)

            val csv = File(dir, "table.csv").apply { writeText("Name,Role\nAda,Engineer") }
            val csvPdf = File(dir, "table.pdf")
            writePdfTool(workspace.tool(PdfTool.EXCEL.name)!!, listOf(csv), PdfToolOptions(), csvPdf)
            assertTrue(csvPdf.length() > 0)

            val html = File(dir, "page.html").apply { writeText("<html><body><h1>Title</h1><p>Content</p></body></html>") }
            val htmlPdf = File(dir, "page.pdf")
            writePdfTool(workspace.tool(PdfTool.HTML.name)!!, listOf(html), PdfToolOptions(), htmlPdf)
            assertTrue(htmlPdf.length() > 0)

            val txt2 = File(dir, "sample2.txt").apply { writeText("Second office report.") }
            val pdf2 = File(dir, "two.pdf")
            writePdfTool(workspace.tool(PdfTool.TEXT.name)!!, listOf(txt2), PdfToolOptions(), pdf2)

            val diffTxt = File(dir, "diff.txt")
            writePdfTool(workspace.tool(PdfTool.COMPARE.name)!!, listOf(pdf1, pdf2), PdfToolOptions(), diffTxt)
            assertTrue(diffTxt.readText().contains("Page 1"))

            val diffPdf = File(dir, "diff.pdf")
            writePdfTool(workspace.tool(PdfTool.VISUAL_COMPARE.name)!!, listOf(pdf1, pdf2), PdfToolOptions(), diffPdf)
            assertTrue(diffPdf.length() > 0)

            val imgFile = File(dir, "dot.png")
            val img = BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB).apply {
                createGraphics().apply { color = Color.BLUE; fillRect(0, 0, 40, 40); dispose() }
            }
            ImageIO.write(img, "png", imgFile)
            val imgPdf = File(dir, "img.pdf")
            writePdfTool(workspace.tool(PdfTool.IMAGE.name)!!, listOf(imgFile), PdfToolOptions(), imgPdf)
            assertEquals(1, inspectPdf(imgPdf).pageCount)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun desktopVaultEncryptsListsFavoritesAndRejectsWrongPassphrase() {
        val dir = Files.createTempDirectory("oneapp-vault-test-").toFile()
        try {
            val imgFile = File(dir, "secret.png")
            ImageIO.write(BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB), "png", imgFile)
            val vault = DesktopVault(File(dir, "vault"))
            val pass = "correct horse".toCharArray()
            val session = vault.setup(pass)
            val saved = vault.copyIn(session, imgFile)
            assertEquals(1, vault.list(session).size)
            assertTrue(vault.read(session, saved.id).contentEquals(imgFile.readBytes()))
            assertTrue(vault.setFavorite(session, saved.id, true).single().favorite)
            session.close()
            assertFailsWith<IllegalStateException> { session.key() }

            assertFailsWith<IllegalArgumentException> { vault.unlock("wrong pass".toCharArray()) }

            val reopened = vault.unlock("correct horse".toCharArray())
            assertEquals(saved.id, vault.list(reopened).single().id)
            assertTrue(vault.delete(reopened, saved.id).isEmpty())
            reopened.close()
        } finally {
            dir.deleteRecursively()
        }
    }
}
