package oneapp

import com.codewithrish.pdfreader.multiplatform.OfficePart
import com.codewithrish.pdfreader.multiplatform.OfficeText
import com.codewithrish.pdfreader.multiplatform.SlideImageSize
import com.codewithrish.pdfreader.multiplatform.wrapTextLine
import jxl.Workbook
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.poi.hslf.usermodel.HSLFSlideShow
import org.apache.poi.hwpf.extractor.WordExtractor
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamReader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val office = OfficeText()

internal fun extractPdfText(source: PDDocument): List<String> {
    require(source.numberOfPages > 0) { "The PDF has no pages." }
    val reader = PDFTextStripper().apply { sortByPosition = true }
    var length = 0L
    return (1..source.numberOfPages).map { page ->
        reader.startPage = page
        reader.endPage = page
        reader.getText(source).trim().also {
            length += it.length
            require(length <= 5_000_000L) { "The extracted text is too large to export." }
        }
    }
}

internal fun writeWordDocument(pages: List<String>, output: File) =
    writeOfficeParts(office.wordParts(pages), output)

internal fun writeExcelDocument(pages: List<String>, output: File) =
    writeOfficeParts(office.excelParts(pages), output)

internal fun writePowerPointDocument(pdf: PDDocument, output: File) {
    val renderer = PDFRenderer(pdf)
    val count = pdf.numberOfPages
    require(count > 0) { "The PDF has no pages." }
    val images = mutableListOf<ByteArray>()
    val sizes = mutableListOf<SlideImageSize>()
    for (index in 0 until count) {
        val image = renderPdfPage(renderer, pdf, index)
        images += encodeJpeg(image, 0.90f)
        sizes += SlideImageSize(image.width, image.height)
    }
    ZipOutputStream(output.outputStream().buffered()).use { archive ->
        for (part in office.powerPointParts(sizes)) {
            archive.putNextEntry(ZipEntry(part.path))
            archive.write(part.xml.encodeToByteArray())
            archive.closeEntry()
        }
        images.forEachIndexed { index, bytes ->
            archive.putNextEntry(ZipEntry("ppt/media/page${index + 1}.jpg"))
            archive.write(bytes)
            archive.closeEntry()
        }
    }
}

private fun writeOfficeParts(parts: List<OfficePart>, output: File) {
    ZipOutputStream(output.outputStream().buffered()).use { archive ->
        for (part in parts) {
            archive.putNextEntry(ZipEntry(part.path))
            archive.write(part.xml.encodeToByteArray())
            archive.closeEntry()
        }
    }
}

internal fun readWordDocument(source: File): String =
    if (isOleCompound(source)) {
        source.inputStream().buffered().use { input ->
            WordExtractor(input).use { office.requireText(it.paragraphText.joinToString("\n")) }
        }
    } else {
        ZipFile(source).use { zip ->
            if (zip.getEntry("content.xml") != null && zip.getEntry("META-INF/manifest.xml") != null) {
                office.requireText(zip.withStax("content.xml", ::readOpenDocumentText))
            } else {
                office.requireText(zip.withStax(office.documentPart, ::readWordParagraphs))
            }
        }
    }

internal fun readSpreadsheetDocument(source: File): String {
    val ext = source.extension.lowercase()
    if (ext == "csv" || ext == "tsv") {
        val delimiter = if (ext == "tsv") '\t' else ','
        return office.requireText(office.csvToText(source.readText().removePrefix("\uFEFF"), delimiter))
    }
    if (isOleCompound(source)) {
        val workbook = Workbook.getWorkbook(source)
        return try {
            office.requireText(buildString {
                workbook.sheets.forEach { sheet ->
                    appendLine(sheet.name)
                    for (row in 0 until sheet.rows) {
                        appendLine(sheet.getRow(row).joinToString("  |  ") { cell -> cell.contents.replace('\n', ' ') })
                        require(length <= office.maximumDocumentCharacters) { "The workbook contains too much text to export." }
                    }
                    appendLine()
                }
            })
        } finally {
            workbook.close()
        }
    }
    return ZipFile(source).use { zip ->
        if (zip.getEntry("content.xml") != null && zip.getEntry("META-INF/manifest.xml") != null) {
            office.requireText(zip.withStax("content.xml", ::readOpenDocumentText))
        } else {
            office.requireText(readXlsxWorkbook(zip))
        }
    }
}

internal fun readSlidesDocument(source: File): String {
    if (isOleCompound(source)) {
        return source.inputStream().buffered().use { input ->
            HSLFSlideShow(input).use { show ->
                office.requireText(show.slides.mapIndexed { index, slide ->
                    val text = slide.textParagraphs.flatten().joinToString("\n") { paragraph ->
                        paragraph.textRuns.joinToString("") { it.rawText }
                    }
                    "Slide ${index + 1}\n$text"
                }.joinToString("\n\n"))
            }
        }
    }
    return ZipFile(source).use { zip ->
        if (zip.getEntry("content.xml") != null && zip.getEntry("META-INF/manifest.xml") != null) {
            office.requireText(zip.withStax("content.xml", ::readOpenDocumentText))
        } else {
            val ordered = zip.readOrderedParts("ppt/presentation.xml", "sldId")
            require(ordered.isNotEmpty()) { "This presentation contains no slides." }
            office.requireText(ordered.mapIndexed { index, path ->
                "Slide ${index + 1}\n\n${zip.withStax(path, ::readWordParagraphs)}"
            }.joinToString("\n\n"))
        }
    }
}

internal fun readEpubDocument(source: File): String = ZipFile(source).use { zip ->
    var packagePath: String? = null
    zip.withStax("META-INF/container.xml") { reader ->
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT && reader.localName == "rootfile" && packagePath == null) {
                packagePath = reader.getAttributeValue(null, "full-path")
            }
        }
    }
    val opf = requireNotNull(packagePath) { "The e-book has no readable package." }
    val directory = opf.substringBeforeLast('/', "")
    val manifest = mutableMapOf<String, String>()
    val spine = mutableListOf<String>()
    zip.withStax(opf) { reader ->
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT) {
                when (reader.localName) {
                    "item" -> {
                        val id = reader.getAttributeValue(null, "id")
                        val href = reader.getAttributeValue(null, "href")
                        val mime = reader.getAttributeValue(null, "media-type")
                        if (id != null && href != null && mime in setOf("application/xhtml+xml", "text/html")) {
                            val decoded = java.net.URLDecoder.decode(href.substringBefore('#'), Charsets.UTF_8)
                            manifest[id] = office.resolveArchivePart(directory, decoded)
                        }
                    }
                    "itemref" -> reader.getAttributeValue(null, "idref")?.let(spine::add)
                }
            }
        }
    }
    office.requireText(buildString {
        for (chapter in spine.mapNotNull(manifest::get)) {
            val entry = zip.getEntry(chapter) ?: continue
            val html = zip.getInputStream(entry).use { it.readNBytes(4 * 1024 * 1024).decodeToString() }
            appendLine(office.stripHtmlToText(html))
            appendLine()
            require(length <= office.maximumDocumentCharacters) { "The e-book contains too much text to display." }
        }
    })
}

internal fun listArchiveContents(source: File): List<String> = ZipFile(source).use { zip ->
    zip.entries().asSequence().take(500).map { entry ->
        val size = if (entry.isDirectory) "folder" else "${entry.size.coerceAtLeast(0)} B"
        "${entry.name} ($size)"
    }.toList()
}

private fun isOleCompound(source: File): Boolean =
    source.inputStream().use { it.read() == 0xD0 }

private fun <T> ZipFile.withStax(path: String, block: (XMLStreamReader) -> T): T {
    val entry = requireNotNull(getEntry(path)) { "This file is missing a required Office document part: $path." }
    require(entry.size <= office.maximumExpandedPartBytes.toLong()) { "An expanded Office file part exceeds 48 MB." }
    val xml = getInputStream(entry).use { it.readNBytes(office.maximumExpandedPartBytes + 1) }
    require(xml.size <= office.maximumExpandedPartBytes) { "An expanded Office file part exceeds 48 MB." }
    val factory = XMLInputFactory.newFactory().apply {
        setProperty(XMLInputFactory.SUPPORT_DTD, false)
        setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
    }
    val reader = factory.createXMLStreamReader(xml.inputStream())
    return try {
        block(reader)
    } finally {
        reader.close()
    }
}

private fun ZipFile.readOrderedParts(path: String, tag: String): List<String> {
    val directory = path.substringBeforeLast('/')
    val rels = readRelationships(path)
    val result = mutableListOf<String>()
    withStax(path) { reader ->
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT && reader.localName == tag) {
                val id = reader.getAttributeValue(office.officeRelNamespace, "id")
                    ?: reader.getAttributeValue("http://purl.oclc.org/ooxml/officeDocument/relationships", "id")
                id?.let(rels::get)?.let { result += office.resolveArchivePart(directory, it) }
            }
        }
    }
    return result
}

private fun ZipFile.readRelationships(path: String): Map<String, String> {
    val file = path.substringAfterLast('/')
    val directory = path.substringBeforeLast('/')
    val result = mutableMapOf<String, String>()
    withStax("$directory/_rels/$file.rels") { reader ->
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT && reader.localName == "Relationship") {
                if (reader.getAttributeValue(null, "TargetMode") != "External") {
                    val id = reader.getAttributeValue(null, "Id")
                    val target = reader.getAttributeValue(null, "Target")
                    if (id != null && target != null) result[id] = target
                }
            }
        }
    }
    return result
}

private fun readWordParagraphs(reader: XMLStreamReader): String = buildString {
    while (reader.hasNext()) {
        when (reader.next()) {
            XMLStreamConstants.START_ELEMENT -> when (reader.localName) {
                "t" -> append(reader.elementText)
                "tab" -> append('\t')
                "br", "cr" -> appendLine()
            }
            XMLStreamConstants.END_ELEMENT -> if (reader.localName == "p") appendLine()
            XMLStreamConstants.DTD -> throw IllegalArgumentException("The document contains an unsupported XML declaration.")
        }
    }
}

private fun readOpenDocumentText(reader: XMLStreamReader): String = buildString {
    var paragraphDepth = -1
    var depth = 0
    while (reader.hasNext()) {
        when (reader.next()) {
            XMLStreamConstants.START_ELEMENT -> {
                depth++
                when (reader.localName) {
                    "p", "h" -> if (paragraphDepth == -1) paragraphDepth = depth
                    "tab" -> if (paragraphDepth >= 0) append('\t')
                    "line-break" -> if (paragraphDepth >= 0) appendLine()
                }
            }
            XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> if (paragraphDepth >= 0) append(reader.text)
            XMLStreamConstants.END_ELEMENT -> {
                if (depth == paragraphDepth) {
                    appendLine()
                    paragraphDepth = -1
                }
                depth--
            }
        }
        require(length <= office.maximumDocumentCharacters) { "The OpenDocument file contains too much text." }
    }
}

private fun readXlsxWorkbook(zip: ZipFile): String {
    val sharedStrings = mutableListOf<String>()
    if (zip.getEntry("xl/sharedStrings.xml") != null) {
        zip.withStax("xl/sharedStrings.xml") { reader ->
            var inSi = false
            val current = StringBuilder()
            while (reader.hasNext()) {
                when (reader.next()) {
                    XMLStreamConstants.START_ELEMENT -> when (reader.localName) {
                        "si" -> { inSi = true; current.clear() }
                        "t" -> if (inSi) current.append(reader.elementText)
                    }
                    XMLStreamConstants.END_ELEMENT -> if (reader.localName == "si") {
                        sharedStrings += current.toString()
                        inSi = false
                    }
                }
            }
        }
    }
    val rels = zip.readRelationships("xl/workbook.xml")
    val sheets = mutableListOf<Pair<String, String>>()
    zip.withStax("xl/workbook.xml") { reader ->
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT && reader.localName == "sheet") {
                val name = reader.getAttributeValue(null, "name") ?: "Sheet"
                val rId = reader.getAttributeValue(office.officeRelNamespace, "id")
                    ?: reader.getAttributeValue("http://purl.oclc.org/ooxml/officeDocument/relationships", "id")
                rId?.let(rels::get)?.let { sheets += name to office.resolveArchivePart("xl", it) }
            }
        }
    }
    val output = StringBuilder()
    for ((name, path) in sheets) {
        output.appendLine(name)
        zip.withStax(path) { reader ->
            var previousColumn = 0
            var cellType: String? = null
            var cellRef = ""
            var readingValue = false
            val cellText = StringBuilder()
            while (reader.hasNext()) {
                when (reader.next()) {
                    XMLStreamConstants.START_ELEMENT -> when (reader.localName) {
                        "row" -> previousColumn = 0
                        "c" -> {
                            cellType = reader.getAttributeValue(null, "t")
                            cellRef = reader.getAttributeValue(null, "r").orEmpty()
                            cellText.clear()
                        }
                        "v", "t" -> readingValue = true
                    }
                    XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> if (readingValue) cellText.append(reader.text)
                    XMLStreamConstants.END_ELEMENT -> when (reader.localName) {
                        "v", "t" -> readingValue = false
                        "c" -> {
                            val col = office.excelColumnIndex(cellRef).takeIf { it > previousColumn } ?: (previousColumn + 1)
                            val raw = cellText.toString()
                            val value = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty()
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> raw
                            }
                            if (col - previousColumn > 1 || col > 50) output.append("  ").append(cellRef).append(": ")
                            else if (previousColumn > 0) output.append("  |  ")
                            output.append(value.replace('\n', ' '))
                            previousColumn = col
                            require(output.length <= office.maximumDocumentCharacters) { "The workbook contains too much text." }
                        }
                        "row" -> output.appendLine()
                    }
                }
            }
        }
        output.appendLine()
    }
    return output.toString()
}

internal fun writeTextPdf(text: String, output: File, landscape: Boolean = false) {
    office.requireText(text)
    val font = PDType1Font(if (landscape) Standard14Fonts.FontName.COURIER else Standard14Fonts.FontName.HELVETICA)
    val fontSize = if (landscape) 10.5f else 12f
    val leading = if (landscape) 14.5f else 17f
    val pageRect = if (landscape) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
    val margin = 42f
    val usableWidth = (pageRect.width - 2 * margin).toDouble()
    val linesPerPage = ((pageRect.height - 2 * margin) / leading).toInt().coerceAtLeast(1)
    val lines = text.lineSequence().flatMap { line ->
        wrapTextLine(line.replace("\t", "    "), usableWidth) { segment ->
            val safe = sanitizeForType1(font, segment)
            font.getStringWidth(safe) * fontSize / 1000.0
        }
    }.chunked(linesPerPage)
    PDDocument().use { pdf ->
        for (pageLines in lines) {
            val page = PDPage(pageRect)
            pdf.addPage(page)
            PDPageContentStream(pdf, page).use { stream ->
                stream.beginText()
                stream.setFont(font, fontSize)
                stream.setLeading(leading)
                stream.newLineAtOffset(margin, pageRect.height - margin - fontSize)
                pageLines.forEach { line ->
                    stream.showText(sanitizeForType1(font, line))
                    stream.newLine()
                }
                stream.endText()
            }
        }
        pdf.save(output)
    }
}

private fun sanitizeForType1(font: PDType1Font, text: String): String = buildString {
    for (ch in text) {
        val ok = runCatching { font.encode(ch.toString()) }.isSuccess
        append(if (ok) ch else if (ch == '\u2014' || ch == '\u2013') '-' else if (ch == '\u2018' || ch == '\u2019') '\'' else if (ch == '\u201C' || ch == '\u201D') '"' else '?')
    }
}

internal fun renderPdfPage(renderer: PDFRenderer, pdf: PDDocument, index: Int, maxPixels: Float = 2200f): BufferedImage {
    val box = pdf.getPage(index).cropBox
    require(box.width > 0 && box.height > 0 && box.width.isFinite() && box.height.isFinite()) {
        "Invalid page dimensions on page ${index + 1}."
    }
    return renderer.renderImage(index, min(2f, maxPixels / max(box.width, box.height)))
}

internal fun encodeJpeg(image: BufferedImage, quality: Float = 0.90f): ByteArray {
    val rgb = if (image.type == BufferedImage.TYPE_INT_RGB) image else BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB).also {
        val g = it.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, it.width, it.height)
        g.drawImage(image, 0, 0, null)
        g.dispose()
    }
    val out = ByteArrayOutputStream()
    val writer = ImageIO.getImageWritersByFormatName("jpg").next()
    try {
        val param = writer.defaultWriteParam.apply {
            compressionMode = ImageWriteParam.MODE_EXPLICIT
            compressionQuality = quality.coerceIn(0.1f, 1.0f)
        }
        MemoryCacheImageOutputStream(out).use { stream ->
            writer.output = stream
            writer.write(null, IIOImage(rgb, null, null), param)
        }
    } finally {
        writer.dispose()
    }
    return out.toByteArray()
}

internal fun writeVisualComparisonPdf(first: PDDocument, second: PDDocument, output: File) {
    val leftRenderer = PDFRenderer(first)
    val rightRenderer = PDFRenderer(second)
    val pageCount = max(first.numberOfPages, second.numberOfPages)
    require(pageCount > 0) { "The PDFs have no pages to compare." }
    PDDocument().use { result ->
        for (index in 0 until pageCount) {
            val left = renderComparisonFrame(first, leftRenderer, index)
            val right = renderComparisonFrame(second, rightRenderer, index)
            val diffs = markVisualDifferences(left, right)
            val combined = BufferedImage(1500, 1040, BufferedImage.TYPE_INT_RGB)
            val g = combined.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = Color(240, 243, 246)
            g.fillRect(0, 0, combined.width, combined.height)
            g.color = Color(30, 41, 59)
            g.font = Font("SansSerif", Font.BOLD, 24)
            g.drawString("Page ${index + 1} · First file", 20, 38)
            g.drawString("Second file · ${if (diffs) "changes marked" else "no visual changes detected"}", 760, 38)
            g.drawImage(left, 20, 56, null)
            g.drawImage(right, 760, 56, null)
            g.dispose()
            val size = PDRectangle(900f, 624f)
            val page = PDPage(size)
            result.addPage(page)
            PDPageContentStream(result, page).use { stream ->
                stream.drawImage(JPEGFactory.createFromImage(result, combined, 0.88f), 0f, 0f, size.width, size.height)
            }
        }
        result.save(output)
    }
}

private fun renderComparisonFrame(pdf: PDDocument, renderer: PDFRenderer, index: Int): BufferedImage {
    val frame = BufferedImage(720, 960, BufferedImage.TYPE_INT_RGB)
    val g = frame.createGraphics()
    g.color = Color.WHITE
    g.fillRect(0, 0, frame.width, frame.height)
    if (index >= pdf.numberOfPages) {
        g.color = Color.DARK_GRAY
        g.font = Font("SansSerif", Font.PLAIN, 30)
        g.drawString("No page", 30, 60)
        g.dispose()
        return frame
    }
    val src = renderPdfPage(renderer, pdf, index, maxPixels = 1000f)
    val scale = min(frame.width.toFloat() / src.width, frame.height.toFloat() / src.height)
    val w = (src.width * scale).toInt()
    val h = (src.height * scale).toInt()
    val x = (frame.width - w) / 2
    val y = (frame.height - h) / 2
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.drawImage(src, x, y, w, h, null)
    g.dispose()
    return frame
}

private fun markVisualDifferences(left: BufferedImage, right: BufferedImage): Boolean {
    val g = right.createGraphics()
    g.color = Color(255, 90, 65, 100)
    var marked = false
    val tile = 24
    for (top in 0 until left.height step tile) {
        val bottom = min(top + tile, left.height)
        for (x in 0 until left.width step tile) {
            val end = min(x + tile, left.width)
            var changes = 0
            for (y in top until bottom) {
                for (col in x until end) {
                    val a = left.getRGB(col, y)
                    val b = right.getRGB(col, y)
                    val diff = abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) +
                        abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) +
                        abs((a and 0xFF) - (b and 0xFF))
                    if (diff > 65) changes++
                }
            }
            if (changes >= 4) {
                g.fillRect(x, top, end - x, bottom - top)
                marked = true
            }
        }
    }
    g.dispose()
    return marked
}
