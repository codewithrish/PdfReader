package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.multiplatform.PdfWorkspace
import org.apache.pdfbox.Loader
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class All38ToolsFixtureTest {
    private val workspace = PdfWorkspace()
    private val fixturesDir = File("/Users/codewithrish/.gemini/antigravity/brain/248f8f6b-24f2-42f5-bc73-e726eaaf7287/scratch/fixtures")

    @Test
    fun exercisesAll38ToolsWithRealAndSyntheticFixtures() {
        val samplePdf = File(fixturesDir, "c4611_sample_explain.pdf")
        val smallPdf = File(fixturesDir, "pdf-test.pdf")
        val pdf500 = File(fixturesDir, "500-KB.pdf")
        val pdf1mb = File(fixturesDir, "1-MB.pdf")
        if (!samplePdf.isFile || !smallPdf.isFile) {
            println("SKIP All38ToolsFixtureTest: fixtures missing at ${fixturesDir.absolutePath}")
            return
        }

        val outDir = Files.createTempDirectory("oneapp-all38-desktop-").toFile()
        val report = mutableListOf<String>()
        fun checkTool(tool: PdfTool, inputs: List<File>, opts: PdfToolOptions = PdfToolOptions(), verify: (File) -> String = { "bytes=${it.length()}" }): File {
            val out = File(outDir, "${tool.name.lowercase()}.${tool.outputExtension}")
            writePdfTool(workspace.tool(tool.name)!!, inputs, opts, out)
            assertTrue(out.isFile && out.length() > 0, "${tool.name} produced empty file")
            val detail = verify(out)
            report += "PASS ${tool.name} ($detail)"
            return out
        }
        fun assertPdf(file: File, expectedMinPages: Int = 1): String {
            Loader.loadPDF(file).use { doc ->
                assertTrue(doc.numberOfPages >= expectedMinPages, "Expected >= $expectedMinPages pages in ${file.name}")
                return "pages=${doc.numberOfPages}, bytes=${file.length()}"
            }
        }
        fun assertZip(file: File, prefix: String): String {
            ZipFile(file).use { zip ->
                val count = zip.entries().asSequence().count { it.name.startsWith(prefix) }
                assertTrue(count > 0, "Expected entries starting with '$prefix' in ${file.name}")
                return "entries=$count, bytes=${file.length()}"
            }
        }

        try {
            val samplePdf = File(fixturesDir, "500-KB.pdf")
            val smallPdf = File(fixturesDir, "1-MB.pdf")
            val encryptedFixture = File(fixturesDir, "c4611_sample_explain.pdf")
            val pdf500 = File(fixturesDir, "500-KB.pdf")
            val pdf1mb = File(fixturesDir, "1-MB.pdf")
            val textFile = File(fixturesDir, "sample.txt")
            val htmlFile = File(fixturesDir, "sample.html")
            val csvFile = File(fixturesDir, "sample.csv")
            val pngFile = File(fixturesDir, "sample.png")
            val jpgFile = File(fixturesDir, "sample.jpg")

            val samplePages = Loader.loadPDF(samplePdf).use { it.numberOfPages }
            val smallPages = Loader.loadPDF(smallPdf).use { it.numberOfPages }
            val pptxFile = File(fixturesDir, "sample.pptx")
            val textPdf = checkTool(PdfTool.TEXT, listOf(textFile)) { assertPdf(it, 1) }

            checkTool(PdfTool.MERGE, listOf(samplePdf, textPdf)) { assertPdf(it, samplePages + 1) }
            checkTool(PdfTool.SPLIT, listOf(samplePdf), PdfToolOptions(pages = if (samplePages >= 2) "1-2" else "1")) { assertZip(it, "page-") }
            checkTool(PdfTool.EXTRACT, listOf(samplePdf), PdfToolOptions(pages = "1")) { assertPdf(it, 1) }
            checkTool(PdfTool.DELETE, listOf(if (samplePages >= 2) samplePdf else smallPdf), PdfToolOptions(pages = "1")) {
                assertPdf(it, 1)
            }
            checkTool(PdfTool.ORGANIZE, listOf(samplePdf), PdfToolOptions(pages = if (samplePages >= 2) "2,1" else "1,1")) { assertPdf(it, 2) }
            checkTool(PdfTool.IMAGE, listOf(pngFile, jpgFile)) { assertPdf(it, 2) }
            checkTool(PdfTool.SCAN, listOf(pngFile)) { assertPdf(it, 1) }
            val docx = checkTool(PdfTool.DOCX, listOf(textPdf)) { assertZip(it, "word/") }
            val xlsx = checkTool(PdfTool.XLSX, listOf(textPdf)) { assertZip(it, "xl/") }
            val pptx = checkTool(PdfTool.PPTX, listOf(textPdf)) { assertZip(it, "ppt/") }
            checkTool(PdfTool.WORD, listOf(docx)) { assertPdf(it, 1) }
            checkTool(PdfTool.EXCEL, listOf(xlsx)) { assertPdf(it, 1) }
            checkTool(PdfTool.EXCEL, listOf(csvFile)) { assertPdf(it, 1) }
            checkTool(PdfTool.SLIDES, listOf(pptxFile)) { assertPdf(it, 1) }
            val htmlPdf = checkTool(PdfTool.HTML, listOf(htmlFile)) { assertPdf(it, 1) }
            checkTool(PdfTool.JPG, listOf(textPdf), PdfToolOptions(pages = "1")) { assertZip(it, "page-") }
            checkTool(PdfTool.TEXT_EXPORT, listOf(textPdf)) { f -> assertTrue(f.readText().isNotBlank()); "chars=${f.length()}" }
            checkTool(PdfTool.MARKDOWN, listOf(textPdf)) { f -> assertTrue(f.readText().startsWith("## Page 1")); "chars=${f.length()}" }
            checkTool(PdfTool.ARCHIVE, listOf(textPdf)) { assertPdf(it, 1) }
            checkTool(PdfTool.ROTATE, listOf(samplePdf), PdfToolOptions(pages = "1", angle = 90)) { f ->
                Loader.loadPDF(f).use { doc -> assertEquals(90, doc.getPage(0).rotation) }
                assertPdf(f, samplePages)
            }
            checkTool(PdfTool.NUMBER, listOf(samplePdf), PdfToolOptions(pages = "1")) { assertPdf(it, samplePages) }
            checkTool(PdfTool.WATERMARK, listOf(samplePdf), PdfToolOptions(pages = "1", text = "DRAFT")) { assertPdf(it, samplePages) }
            checkTool(PdfTool.ADD_TEXT, listOf(samplePdf), PdfToolOptions(pages = "1", text = "Reviewed", position = StampPosition.TOP_LEFT)) { assertPdf(it, samplePages) }
            checkTool(PdfTool.CROP, listOf(samplePdf), PdfToolOptions(pages = "1", margins = "18,18,18,18")) { assertPdf(it, samplePages) }
            val fieldPdf = checkTool(PdfTool.ADD_FIELD, listOf(textPdf), PdfToolOptions(pages = "1", text = "reviewer", region = "10,10,55,22")) { f ->
                assertEquals(listOf("reviewer"), inspectPdf(f).fields)
                assertPdf(f, 1)
            }
            checkTool(PdfTool.FORM, listOf(fieldPdf), PdfToolOptions(text = "reviewer=One App QA")) { assertPdf(it, 1) }
            val locked = checkTool(PdfTool.PROTECT, listOf(textPdf), PdfToolOptions(outputPassword = "qa-test-pass")) { f ->
                assertTrue(inspectPdf(f, "qa-test-pass").encrypted)
                "encrypted=true, bytes=${f.length()}"
            }
            checkTool(PdfTool.UNLOCK, listOf(locked), PdfToolOptions(inputPassword = "qa-test-pass")) { f ->
                assertTrue(!inspectPdf(f).encrypted)
                assertPdf(f, 1)
            }
            checkTool(PdfTool.SIGN, listOf(textPdf), PdfToolOptions(pages = "1", text = "Test Signer")) { assertPdf(it, 1) }
            checkTool(PdfTool.REDACT, listOf(textPdf), PdfToolOptions(pages = "1", region = "10,10,60,25")) { assertPdf(it, 1) }
            checkTool(PdfTool.COMPARE, listOf(textPdf, htmlPdf)) { f -> assertTrue(f.readText().contains("Page 1")); "chars=${f.length()}" }
            checkTool(PdfTool.VISUAL_COMPARE, listOf(pdf500, pdf1mb)) { assertPdf(it, 1) }
            checkTool(
                PdfTool.WORKFLOW,
                listOf(textPdf),
                PdfToolOptions(
                    pages = "1",
                    angle = 90,
                    text = "SAMPLE",
                    outputPassword = "wf-pass",
                    workflow = listOf(PdfTool.ROTATE, PdfTool.WATERMARK, PdfTool.NUMBER, PdfTool.PROTECT),
                ),
            ) { f ->
                assertTrue(inspectPdf(f, "wf-pass").encrypted)
                "encrypted=true, bytes=${f.length()}"
            }
            checkTool(PdfTool.COMPRESS, listOf(pdf500)) { assertPdf(it, 1) }
            checkTool(PdfTool.REPAIR, listOf(samplePdf)) { assertPdf(it, samplePages) }
            checkTool(PdfTool.SUMMARY, listOf(textPdf)) { f -> assertTrue(f.readText().isNotBlank()); "chars=${f.length()}" }
            assertTrue(smallPages >= 1)
            // Confirm owner-encrypted real-world sample PDF is honestly refused without owner password
            val encAttempt = runCatching {
                writePdfTool(workspace.tool(PdfTool.ROTATE.name)!!, listOf(encryptedFixture), PdfToolOptions(pages = "1"), File(outDir, "enc.pdf"))
            }
            assertTrue(encAttempt.isFailure, "Expected encrypted fixture to require password")
            report += "ENCRYPTED_GUARD c4611_sample_explain.pdf: ${encAttempt.exceptionOrNull()?.message}"

            for (honestUnsupported in listOf(PdfTool.OCR, PdfTool.TRANSLATE)) {
                val res = runCatching {
                    writePdfTool(
                        workspace.tool(honestUnsupported.name)!!,
                        listOf(smallPdf),
                        PdfToolOptions(),
                        File(outDir, "${honestUnsupported.name.lowercase()}.pdf"),
                    )
                }
                assertTrue(res.isFailure, "Expected honest unsupported error for ${honestUnsupported.name}")
                report += "HONEST_UNSUPPORTED ${honestUnsupported.name}: ${res.exceptionOrNull()?.message}"
            }

            assertEquals(38, PdfTool.entries.size)
            println("=== DESKTOP ALL 38 TOOLS MATRIX ===")
            report.forEach(::println)
        } finally {
            outDir.deleteRecursively()
        }
    }
}
