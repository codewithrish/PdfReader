package com.codewithrish.pdfreader.core.pdf

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Xml
import androidx.core.text.HtmlCompat
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.poi.hwpf.extractor.WordExtractor
import org.apache.poi.hslf.usermodel.HSLFSlideShow

private const val MAX_OFFICE_XML_BYTES = 48L * 1024 * 1024
private const val MAX_DOCUMENT_CHARACTERS = 4_000_000
private const val PDF_LAYOUT_CHARACTERS = 24_000

internal fun InputStream.copyBounded(destination: OutputStream, limit: Long) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        require(total <= limit) { "The selected file exceeds the size limit for this tool." }
        destination.write(buffer, 0, count)
    }
}

internal fun InputStream.readLimitedText(): String {
    val bytes = java.io.ByteArrayOutputStream()
    copyBounded(bytes, 2 * 1024 * 1024L)
    return bytes.toString(Charsets.UTF_8.name()).removePrefix("\uFEFF")
}

internal suspend fun writeTextPdf(text: String, output: File, landscape: Boolean = false) {
    require(text.isNotBlank()) { "No text found in the selected file." }
    require(text.length <= MAX_DOCUMENT_CHARACTERS) { "The document contains too much text to lay out on this device." }
    val width = if (landscape) 842 else 595
    val height = if (landscape) 595 else 842
    val margin = 42
    val availableHeight = height - 2 * margin
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 12f
        typeface = if (landscape) Typeface.MONOSPACE else Typeface.DEFAULT
        // Some system fonts emit optional ligatures with no usable Unicode mapping in the PDF.
        fontFeatureSettings = "'liga' 0, 'clig' 0"
    }
    val pdf = PdfDocument()
    try {
        var number = 1
        var start = 0
        while (start < text.length) {
            currentCoroutineContext().ensureActive()
            val limit = minOf(start + PDF_LAYOUT_CHARACTERS, text.length)
            val lastBreak = if (limit < text.length) text.lastIndexOf('\n', limit - 1) else -1
            var finish = if (lastBreak > start + PDF_LAYOUT_CHARACTERS / 2) lastBreak + 1 else limit
            if (finish < text.length && text[finish].isLowSurrogate()) finish--
            val layout = StaticLayout.Builder.obtain(text, start, finish, paint, width - 2 * margin)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setIncludePad(false)
                .build()
            var firstLine = 0
            while (firstLine < layout.lineCount) {
                currentCoroutineContext().ensureActive()
                val top = layout.getLineTop(firstLine)
                var end = firstLine + 1
                while (end < layout.lineCount && layout.getLineBottom(end) - top <= availableHeight) end++
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, number++).create())
                val canvas = page.canvas
                canvas.save()
                canvas.clipRect(margin, margin, width - margin, margin + layout.getLineBottom(end - 1) - top)
                canvas.translate(margin.toFloat(), (margin - top).toFloat())
                layout.draw(canvas)
                canvas.restore()
                pdf.finishPage(page)
                firstLine = end
            }
            start = finish
        }
        output.outputStream().use(pdf::writeTo)
    } finally {
        pdf.close()
    }
}

internal fun csvToText(text: String, delimiter: Char = ','): String {
    val result = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        when (val character = text[i]) {
            '"' -> if (quoted && text.getOrNull(i + 1) == '"') {
                result.append('"')
                i++
            } else {
                quoted = !quoted
            }
            delimiter -> if (quoted) result.append(delimiter) else result.append("  |  ")
            '\n' -> result.append(if (quoted) " " else "\n")
            '\r' -> if (text.getOrNull(i + 1) != '\n') result.append(if (quoted) ' ' else '\n')
            else -> result.append(character)
        }
        i++
    }
    require(!quoted) { "The CSV contains an unclosed quoted value." }
    return result.toString()
}

internal fun readOfficeText(tool: PdfTool, source: File): String {
    val fromZipFile = runCatching {
        ZipFile(source).use { zip ->
            if (zip.getEntry("content.xml") != null && zip.getEntry("META-INF/manifest.xml") != null) {
                return@use zip.withXml("content.xml", ::readOpenDocument)
            }
            when (tool) {
                PdfTool.WORD -> {
                    val docEntry = findWordDocumentPath(zip)
                        ?: error("This Word file is missing its document content.")
                    zip.withXml(docEntry, ::readParagraphs)
                }
                PdfTool.SLIDES -> {
                    val ordered = zip.readOrderedParts("ppt/presentation.xml", "sldId")
                    require(ordered.isNotEmpty()) { "This presentation contains no slides." }
                    ordered.mapIndexed { index, path ->
                        "Slide ${index + 1}\n\n${zip.withXml(path, ::readParagraphs)}"
                    }.joinToString("\n\n")
                }
                PdfTool.EXCEL -> readWorkbook(zip)
                else -> error("Unsupported Office file type.")
            }
        }
    }
    if (fromZipFile.isSuccess) return fromZipFile.getOrThrow()
    // Fallback for non-strict ZIPs (e.g. downloaded DOCX archives with trailing bytes or ZIP64 headers).
    if (tool == PdfTool.WORD) {
        val fallback = runCatching { readWordViaZipStream(source) }.getOrNull()
        if (fallback != null) return fallback
    }
    throw fromZipFile.exceptionOrNull()!!
}

private fun findWordDocumentPath(zip: ZipFile): String? {
    zip.getEntry("word/document.xml")?.let { return it.name }
    val relsEntry = zip.getEntry("_rels/.rels")
    if (relsEntry != null) {
        val target = runCatching {
            zip.withXml(relsEntry.name) { parser ->
                var found: String? = null
                parser.eachStart("Relationship") {
                    val type = getAttributeValue(null, "Type").orEmpty()
                    if (type.endsWith("/officeDocument") && getAttributeValue(null, "TargetMode") != "External") {
                        found = getAttributeValue(null, "Target")?.trimStart('/')
                    }
                }
                found
            }
        }.getOrNull()
        if (target != null && zip.getEntry(target) != null) return target
    }
    val entries = zip.entries()
    while (entries.hasMoreElements()) {
        val name = entries.nextElement().name
        if (name.equals("word/document.xml", ignoreCase = true) ||
            (name.startsWith("word/document", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true))
        ) return name
    }
    return null
}

private fun readWordViaZipStream(source: File): String? {
    source.inputStream().buffered().use { inp ->
        ZipInputStream(inp).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (name.equals("word/document.xml", ignoreCase = true) ||
                    (name.startsWith("word/document", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true))
                ) {
                    val limited = object : FilterInputStream(zis) {
                        private var consumed = 0L
                        override fun read(): Int = super.read().also {
                            if (it >= 0) require(++consumed <= MAX_OFFICE_XML_BYTES) { "An expanded Office file part exceeds 48 MB." }
                        }
                        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { c ->
                            if (c > 0) {
                                consumed += c
                                require(consumed <= MAX_OFFICE_XML_BYTES) { "An expanded Office file part exceeds 48 MB." }
                            }
                        }
                    }
                    val parser = Xml.newPullParser().apply {
                        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                        runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
                        setInput(limited, null)
                    }
                    return readParagraphs(parser)
                }
                zis.closeEntry()
            }
        }
    }
    return null
}

private const val OFFICE_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

private fun ZipFile.readOrderedParts(path: String, tag: String): List<String> {
    val directory = path.substringBeforeLast('/')
    val relationships = relationships(path)
    val result = mutableListOf<String>()
    withXml(path) { parser ->
        parser.eachStart(tag) {
            getAttributeValue(OFFICE_REL_NS, "id")?.let { id ->
                relationships[id]?.let { result.add(resolvePart(directory, it)) }
            }
        }
    }
    return result
}

private fun ZipFile.relationships(path: String): Map<String, String> {
    val file = path.substringAfterLast('/')
    val directory = path.substringBeforeLast('/')
    val result = mutableMapOf<String, String>()
    withXml("$directory/_rels/$file.rels") { parser ->
        parser.eachStart("Relationship") {
            if (getAttributeValue(null, "TargetMode") != "External") {
                val id = getAttributeValue(null, "Id")
                val target = getAttributeValue(null, "Target")
                if (id != null && target != null) result[id] = target
            }
        }
    }
    return result
}

private fun resolvePart(directory: String, target: String): String {
    val path = if (target.startsWith('/')) target.drop(1) else "$directory/$target"
    val segments = mutableListOf<String>()
    for (segment in path.split('/')) {
        when (segment) {
            "", "." -> Unit
            ".." -> {
                require(segments.isNotEmpty()) { "Invalid Office document path." }
                segments.removeAt(segments.lastIndex)
            }
            else -> segments.add(segment)
        }
    }
    return segments.joinToString("/")
}

private fun <T> ZipFile.withXml(path: String, parse: (XmlPullParser) -> T): T {
    val entry = requireNotNull(getEntry(path)) { "This file is missing a required Office document part." }
    require(entry.size <= MAX_OFFICE_XML_BYTES) { "An expanded Office file part exceeds 48 MB." }
    val checkLimit = { size: Long ->
        require(size <= MAX_OFFICE_XML_BYTES) { "An expanded Office file part exceeds 48 MB." }
    }
    return getInputStream(entry).use { input ->
        val limited = object : FilterInputStream(input) {
            private var consumed = 0L

            override fun read(): Int = super.read().also {
                if (it >= 0) checkLimit(++consumed)
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, length).also { count ->
                    if (count > 0) {
                        consumed += count
                        checkLimit(consumed)
                    }
                }

            override fun skip(count: Long): Long = super.skip(count).also {
                consumed += it
                checkLimit(consumed)
            }
        }
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            setInput(limited, null)
        }
        parse(parser)
    }
}

private fun XmlPullParser.eachStart(tag: String, onStart: XmlPullParser.() -> Unit) {
    while (eventType != XmlPullParser.END_DOCUMENT) {
        if (eventType == XmlPullParser.START_TAG && name == tag) onStart()
        next()
    }
}

private fun readParagraphs(parser: XmlPullParser): String = buildString {
    with(parser) {
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                when (name) {
                    "t" -> append(readElementTextSafe())
                    "tab" -> append('\t')
                    "br" -> appendLine()
                }
            } else if (eventType == XmlPullParser.END_TAG && name == "p") {
                appendLine()
            }
            if (length > MAX_DOCUMENT_CHARACTERS) {
                error("The document contains too much text to lay out on this device.")
            }
            next()
        }
    }
}

private fun XmlPullParser.readElementTextSafe(): String {
    val startDepth = depth
    val sb = StringBuilder()
    next()
    while (eventType != XmlPullParser.END_DOCUMENT && !(eventType == XmlPullParser.END_TAG && depth == startDepth)) {
        if (eventType == XmlPullParser.TEXT) sb.append(text)
        next()
    }
    return sb.toString()
}

private fun readWorkbook(zip: ZipFile): String {
    val sharedStrings = mutableListOf<String>()
    if (zip.getEntry("xl/sharedStrings.xml") != null) {
        zip.withXml("xl/sharedStrings.xml") { parser ->
            parser.eachStart("si") { sharedStrings.add(readNestedText("t")) }
        }
    }
    val parts = zip.relationships("xl/workbook.xml")
    val output = StringBuilder()
    zip.withXml("xl/workbook.xml") { workbook ->
        workbook.eachStart("sheet") {
            val name = getAttributeValue(null, "name") ?: "Sheet"
            val target = parts[getAttributeValue(OFFICE_REL_NS, "id")] ?: return@eachStart
            output.appendLine(name)
            zip.withXml(resolvePart("xl", target)) { parser ->
                parser.eachStart("row") {
                    val rowDepth = depth
                    var previousColumn = 0
                    next()
                    while (!(eventType == XmlPullParser.END_TAG && depth == rowDepth)) {
                        if (eventType == XmlPullParser.END_DOCUMENT) break
                        if (eventType == XmlPullParser.START_TAG && this.name == "c") {
                            val type = getAttributeValue(null, "t")
                            val reference = getAttributeValue(null, "r") ?: ""
                            val column = reference.takeWhile { it in 'A'..'Z' }.fold(0) { n, c ->
                                (n * 26 + c.code - 'A'.code + 1).coerceAtMost(16_384)
                            }.takeIf { it > previousColumn } ?: (previousColumn + 1)
                            val raw = readNestedText(if (type == "inlineStr") "t" else "v")
                            val value = when (type) {
                                "s" -> raw.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty()
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> raw
                            }
                            if (column - previousColumn > 1 || column > 50) {
                                output.append("  ").append(reference).append(": ")
                            } else if (previousColumn > 0) {
                                output.append("  |  ")
                            }
                            output.append(value.replace('\n', ' '))
                            previousColumn = column
                            require(output.length <= MAX_DOCUMENT_CHARACTERS) { "The workbook contains too much text to export." }
                        }
                        next()
                    }
                    output.appendLine()
                }
            }
            output.appendLine()
        }
    }
    return output.toString()
}

private fun XmlPullParser.readNestedText(tag: String): String {
    val rootDepth = depth
    return buildString {
        next()
        while (!(eventType == XmlPullParser.END_TAG && depth == rootDepth)) {
            if (eventType == XmlPullParser.END_DOCUMENT) break
            if (eventType == XmlPullParser.START_TAG && name == tag) append(nextText())
            next()
        }
    }
}


internal fun readLegacyWorkbook(source: File): String {
    val workbook = jxl.Workbook.getWorkbook(source)
    try {
        return buildString {
            workbook.sheets.forEach { sheet ->
                appendLine(sheet.name)
                for (row in 0 until sheet.rows) {
                    appendLine(sheet.getRow(row).joinToString("  |  ") { cell ->
                        cell.contents.replace('\n', ' ')
                    })
                    require(length <= MAX_DOCUMENT_CHARACTERS) { "The workbook contains too much text to export." }
                }
                appendLine()
            }
        }
    } finally {
        workbook.close()
    }
}

internal fun readLegacyWord(source: File): String =
    source.inputStream().buffered().use { input ->
        WordExtractor(input).use { it.paragraphText.joinToString("\n") }
    }


internal fun readLegacySlides(source: File): String = source.inputStream().buffered().use { input ->
    HSLFSlideShow(input).use { show ->
        show.slides.mapIndexed { index, slide ->
            val text = slide.textParagraphs.flatten().joinToString("\n") { paragraph ->
                paragraph.textRuns.joinToString("") { it.rawText }
            }
            "Slide ${index + 1}\n$text"
        }.joinToString("\n\n")
    }
}

private fun readOpenDocument(parser: XmlPullParser): String = buildString {
    var paragraphDepth = -1
    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        when (parser.eventType) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "p", "h" -> if (paragraphDepth == -1) paragraphDepth = parser.depth
                "tab" -> if (paragraphDepth >= 0) append('\t')
                "line-break" -> if (paragraphDepth >= 0) appendLine()
            }
            XmlPullParser.TEXT -> if (paragraphDepth >= 0) append(parser.text)
            XmlPullParser.END_TAG -> if (parser.depth == paragraphDepth) {
                appendLine()
                paragraphDepth = -1
            }
        }
        require(length <= MAX_DOCUMENT_CHARACTERS) { "The OpenDocument file contains too much text to display." }
        parser.next()
    }
}

internal fun readEpub(source: File): String = ZipFile(source).use { zip ->
    var packagePath: String? = null
    zip.withXml("META-INF/container.xml") { parser ->
        parser.eachStart("rootfile") {
            if (packagePath == null) packagePath = getAttributeValue(null, "full-path")
        }
    }
    val path = requireNotNull(packagePath) { "The e-book has no readable package." }
    val directory = path.substringBeforeLast('/', "")
    val manifest = mutableMapOf<String, String>()
    val spine = mutableListOf<String>()
    zip.withXml(path) { parser ->
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "item" -> {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        val mime = parser.getAttributeValue(null, "media-type")
                        if (id != null && href != null && mime in setOf("application/xhtml+xml", "text/html")) {
                            manifest[id] = resolvePart(directory, android.net.Uri.decode(href.substringBefore('#')))
                        }
                    }
                    "itemref" -> parser.getAttributeValue(null, "idref")?.let(spine::add)
                }
            }
            parser.next()
        }
    }
    buildString {
        for (chapterPath in spine.mapNotNull(manifest::get)) {
            val entry = zip.getEntry(chapterPath) ?: continue
            zip.getInputStream(entry).use { input ->
                appendLine(HtmlCompat.fromHtml(input.readLimitedText(), HtmlCompat.FROM_HTML_MODE_COMPACT).toString())
            }
            appendLine()
            require(length <= MAX_DOCUMENT_CHARACTERS) { "The e-book contains too much text to display." }
        }
    }
}
