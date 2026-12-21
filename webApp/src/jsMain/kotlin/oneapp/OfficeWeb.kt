package oneapp

import com.codewithrish.pdfreader.multiplatform.OfficePart
import com.codewithrish.pdfreader.multiplatform.OfficeText
import com.codewithrish.pdfreader.multiplatform.SlideImageSize
import kotlin.js.Promise
import kotlinx.coroutines.await

@JsModule("pdfjs-dist/legacy/build/pdf.mjs")
@JsNonModule
private external object PdfJs {
    val GlobalWorkerOptions: dynamic
    fun getDocument(options: dynamic): dynamic
}

@JsModule("fflate")
@JsNonModule
private external object Zip {
    fun strToU8(text: String): dynamic
    fun zipSync(parts: dynamic): dynamic
    fun unzipSync(data: dynamic, options: dynamic): dynamic
}

private val office = OfficeText()

internal fun zipParts(parts: Map<String, dynamic>): dynamic {
    val obj = js("({})")
    parts.forEach { (path, value) -> obj[path] = value }
    return Zip.zipSync(obj)
}

internal fun utf8U8(text: String): dynamic = Zip.strToU8(text)

internal fun unzipAll(bytes: dynamic, maxBytesPerFile: Int = office.maximumExpandedPartBytes): dynamic {
    val options = js("({})")
    options.filter = { file: dynamic ->
        val size = (file.originalSize as? Number)?.toInt() ?: 0
        size in 0..maxBytesPerFile
    }
    return Zip.unzipSync(makeUint8Array(bytes), options)
}

internal suspend fun openPdfJs(bytes: dynamic, password: String = ""): dynamic {
    PdfJs.GlobalWorkerOptions.workerSrc = "./pdf.worker.mjs"
    val options = js("({})")
    options.data = makeUint8Array(bytes)
    options.isEvalSupported = false
    options.useSystemFonts = true
    options.disableFontFace = true
    if (password.isNotEmpty()) options.password = password
    return PdfJs.getDocument(options)
}

internal suspend fun extractPdfText(bytes: dynamic, password: String = ""): List<String> {
    val task = openPdfJs(bytes, password)
    try {
        val pdf = (task.promise as Promise<dynamic>).await()
        return (1..(pdf.numPages as Int)).map { index ->
            val page = (pdf.getPage(index) as Promise<dynamic>).await()
            val content = (page.getTextContent() as Promise<dynamic>).await()
            buildString {
                val items = content.items
                for (itemIndex in 0 until (items.length as Int)) {
                    val item = items[itemIndex]
                    val text = item.str as? String ?: continue
                    if (text.isNotEmpty()) {
                        if (isNotEmpty() && !last().isWhitespace() && !text.first().isWhitespace()) append(' ')
                        append(text)
                    }
                    if (item.hasEOL == true) appendLine()
                }
            }.trim()
        }
    } catch (_: Throwable) {
        throw IllegalArgumentException("Choose a readable PDF with selectable text.")
    } finally {
        runCatching { (task.destroy() as Promise<dynamic>).await() }
    }
}

internal suspend fun renderPdfPageToCanvas(pdf: dynamic, pageNumber: Int, maxDim: Double = 1400.0): dynamic {
    val page = (pdf.getPage(pageNumber) as Promise<dynamic>).await()
    val base = page.getViewport(js("{ scale: 1 }"))
    val scale = minOf(2.0, maxDim / maxOf((base.width as Number).toDouble(), (base.height as Number).toDouble()).coerceAtLeast(1.0))
    val viewport = page.getViewport(jsObj { it.scale = scale })
    val canvas = document.createElement("canvas")
    canvas.width = mathCeil(viewport.width)
    canvas.height = mathCeil(viewport.height)
    val ctx = canvas.getContext("2d")
    ctx.fillStyle = "#ffffff"
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    val task = page.render(jsObj { it.canvasContext = ctx; it.viewport = viewport })
    (task.promise as Promise<dynamic>).await()
    return canvas
}

internal suspend fun canvasToBytes(canvas: dynamic, mime: String, quality: Double = 0.90): dynamic =
    Promise<dynamic> { resolve, reject ->
        canvas.toBlob({ blob: dynamic ->
            if (blob == null) reject(IllegalStateException("Could not encode image."))
            else (blob.arrayBuffer() as Promise<dynamic>).then({ buf: dynamic ->
                resolve(makeUint8Array(buf))
            }, reject)
        }, mime, quality)
    }.await()

internal fun wordDocument(pages: List<String>): dynamic = packageOfficeParts(office.wordParts(pages))
internal fun excelDocument(pages: List<String>): dynamic = packageOfficeParts(office.excelParts(pages))

internal suspend fun powerPointDocument(bytes: dynamic): dynamic {
    val task = openPdfJs(bytes)
    try {
        val pdf = (task.promise as Promise<dynamic>).await()
        val count = pdf.numPages as Int
        val sizes = mutableListOf<SlideImageSize>()
        val parts = mutableMapOf<String, dynamic>()
        for (i in 1..count) {
            val canvas = renderPdfPageToCanvas(pdf, i, 1280.0)
            sizes += SlideImageSize((canvas.width as Number).toInt(), (canvas.height as Number).toInt())
            parts["ppt/media/page$i.jpg"] = canvasToBytes(canvas, "image/jpeg", 0.88)
        }
        office.powerPointParts(sizes).forEach { parts[it.path] = Zip.strToU8(it.xml) }
        return zipParts(parts)
    } finally {
        runCatching { (task.destroy() as Promise<dynamic>).await() }
    }
}

internal fun packageOfficeParts(parts: List<OfficePart>): dynamic {
    val obj = js("({})")
    parts.forEach { part -> obj[part.path] = Zip.strToU8(part.xml) }
    return Zip.zipSync(obj)
}

internal fun readWordDocument(bytes: dynamic): String {
    val files = unzipAll(bytes)
    if (files["content.xml"] != null && files["META-INF/manifest.xml"] != null) {
        return readOpenDocumentXml(decodeUtf8(files["content.xml"]))
    }
    val part = files[office.documentPart] ?: throw IllegalArgumentException("Legacy .doc files aren't supported in browsers. Use .docx or .odt, or convert on Android/Desktop.")
    val xml = decodeUtf8(part)
    return office.requireText(readWordXml(xml))
}

internal fun readSpreadsheetDocument(bytes: dynamic, fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    if (ext == "csv" || ext == "tsv") {
        val delimiter = if (ext == "tsv") '\t' else ','
        return office.requireText(office.csvToText(decodeUtf8(bytes).removePrefix("\uFEFF"), delimiter))
    }
    val files = unzipAll(bytes)
    if (files["content.xml"] != null && files["META-INF/manifest.xml"] != null) {
        return readOpenDocumentXml(decodeUtf8(files["content.xml"]))
    }
    if (files["xl/workbook.xml"] == null) {
        throw IllegalArgumentException("Legacy .xls files aren't supported in browsers. Use .xlsx, .ods, or .csv, or convert on Android/Desktop.")
    }
    val sharedStrings = mutableListOf<String>()
    files["xl/sharedStrings.xml"]?.let { ssBytes ->
        val doc = parseSafeXml(decodeUtf8(ssBytes))
        val sis = doc.getElementsByTagName("*")
        for (i in 0 until (sis.length as Int)) {
            val node = sis.item(i)
            if (node.localName == "si") {
                val ts = node.getElementsByTagName("*")
                val sb = StringBuilder()
                for (j in 0 until (ts.length as Int)) {
                    val c = ts.item(j)
                    if (c.localName == "t") sb.append(c.textContent as String)
                }
                sharedStrings += sb.toString()
            }
        }
    }
    val rels = readRelationshipsMap(files, "xl/workbook.xml")
    val wbDoc = parseSafeXml(decodeUtf8(files["xl/workbook.xml"]))
    val all = wbDoc.getElementsByTagName("*")
    val out = StringBuilder()
    for (i in 0 until (all.length as Int)) {
        val sheet = all.item(i)
        if (sheet.localName != "sheet") continue
        val name = sheet.getAttribute("name") as? String ?: "Sheet"
        val rId = sheet.getAttributeNS(office.officeRelNamespace, "id") as? String
            ?: sheet.getAttribute("r:id") as? String ?: continue
        val target = rels[rId] ?: continue
        val path = office.resolveArchivePart("xl", target)
        val sheetBytes = files[path] ?: continue
        out.appendLine(name)
        val sheetDoc = parseSafeXml(decodeUtf8(sheetBytes))
        val rows = sheetDoc.getElementsByTagName("*")
        for (r in 0 until (rows.length as Int)) {
            val row = rows.item(r)
            if (row.localName != "row") continue
            var prevCol = 0
            val cells = row.getElementsByTagName("*")
            for (c in 0 until (cells.length as Int)) {
                val cell = cells.item(c)
                if (cell.localName != "c") continue
                val type = cell.getAttribute("t") as? String
                val ref = cell.getAttribute("r") as? String ?: ""
                val col = office.excelColumnIndex(ref).takeIf { it > prevCol } ?: (prevCol + 1)
                val targetTag = if (type == "inlineStr") "t" else "v"
                val children = cell.getElementsByTagName("*")
                val raw = buildString {
                    for (k in 0 until (children.length as Int)) {
                        val el = children.item(k)
                        if (el.localName == targetTag) append(el.textContent as String)
                    }
                }
                val value = when (type) {
                    "s" -> raw.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty()
                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                    else -> raw
                }
                if (col - prevCol > 1 || col > 50) out.append("  ").append(ref).append(": ")
                else if (prevCol > 0) out.append("  |  ")
                out.append(value.replace('\n', ' '))
                prevCol = col
            }
            out.appendLine()
        }
        out.appendLine()
    }
    return office.requireText(out.toString())
}

internal fun readSlidesDocument(bytes: dynamic): String {
    val files = unzipAll(bytes)
    if (files["content.xml"] != null && files["META-INF/manifest.xml"] != null) {
        return readOpenDocumentXml(decodeUtf8(files["content.xml"]))
    }
    if (files["ppt/presentation.xml"] == null) {
        throw IllegalArgumentException("Legacy .ppt files aren't supported in browsers. Use .pptx or .odp, or convert on Android/Desktop.")
    }
    val rels = readRelationshipsMap(files, "ppt/presentation.xml")
    val pres = parseSafeXml(decodeUtf8(files["ppt/presentation.xml"]))
    val nodes = pres.getElementsByTagName("*")
    val slidePaths = mutableListOf<String>()
    for (i in 0 until (nodes.length as Int)) {
        val node = nodes.item(i)
        if (node.localName == "sldId") {
            val rId = node.getAttributeNS(office.officeRelNamespace, "id") as? String
                ?: node.getAttribute("r:id") as? String ?: continue
            rels[rId]?.let { slidePaths += office.resolveArchivePart("ppt", it) }
        }
    }
    return office.requireText(slidePaths.mapIndexed { idx, path ->
        val raw = files[path] ?: return@mapIndexed ""
        "Slide ${idx + 1}\n\n${readWordXml(decodeUtf8(raw))}"
    }.filter(String::isNotBlank).joinToString("\n\n"))
}

internal fun readEpubDocument(bytes: dynamic): String {
    val files = unzipAll(bytes)
    val container = files["META-INF/container.xml"] ?: throw IllegalArgumentException("No readable EPUB container.")
    val doc = parseSafeXml(decodeUtf8(container))
    val all = doc.getElementsByTagName("*")
    var opf: String? = null
    for (i in 0 until (all.length as Int)) {
        val n = all.item(i)
        if (n.localName == "rootfile" && opf == null) opf = n.getAttribute("full-path") as? String
    }
    val opfPath = opf ?: throw IllegalArgumentException("No readable EPUB package.")
    val dir = opfPath.substringBeforeLast('/', "")
    val opfBytes = files[opfPath] ?: throw IllegalArgumentException("EPUB package missing.")
    val opfDoc = parseSafeXml(decodeUtf8(opfBytes))
    val items = opfDoc.getElementsByTagName("*")
    val manifest = mutableMapOf<String, String>()
    val spine = mutableListOf<String>()
    for (i in 0 until (items.length as Int)) {
        val n = items.item(i)
        if (n.localName == "item") {
            val id = n.getAttribute("id") as? String
            val href = n.getAttribute("href") as? String
            val mime = n.getAttribute("media-type") as? String
            if (id != null && href != null && mime in setOf("application/xhtml+xml", "text/html")) {
                manifest[id] = office.resolveArchivePart(dir, decodeUriPath(href))
            }
        } else if (n.localName == "itemref") {
            (n.getAttribute("idref") as? String)?.let(spine::add)
        }
    }
    return office.requireText(spine.mapNotNull { manifest[it] }.mapNotNull { path ->
        val raw = files[path]
        if (raw != null) office.stripHtmlToText(decodeUtf8(raw)) else null
    }.joinToString("\n\n"))
}

internal fun listZipEntries(bytes: dynamic): String {
    val files = unzipAll(bytes)
    val keys = makeObjectKeys(files)
    return keys.sorted().joinToString("\n")
}

private fun readRelationshipsMap(files: dynamic, path: String): Map<String, String> {
    val dir = path.substringBeforeLast('/')
    val file = path.substringAfterLast('/')
    val relBytes = files["$dir/_rels/$file.rels"] ?: return emptyMap()
    val doc = parseSafeXml(decodeUtf8(relBytes))
    val nodes = doc.getElementsByTagName("*")
    val map = mutableMapOf<String, String>()
    for (i in 0 until (nodes.length as Int)) {
        val n = nodes.item(i)
        if (n.localName == "Relationship" && n.getAttribute("TargetMode") != "External") {
            val id = n.getAttribute("Id") as? String
            val target = n.getAttribute("Target") as? String
            if (id != null && target != null) map[id] = target
        }
    }
    return map
}

private fun readWordXml(xml: String): String {
    val parsed = parseSafeXml(xml)
    val elements = parsed.getElementsByTagName("*")
    return buildString {
        for (index in 0 until (elements.length as Int)) {
            val paragraph = elements.item(index)
            if (paragraph.localName != "p") continue
            val children = paragraph.getElementsByTagName("*")
            for (childIndex in 0 until (children.length as Int)) {
                val el = children.item(childIndex)
                when (el.localName) {
                    "t" -> append(el.textContent as String)
                    "tab" -> append('\t')
                    "br", "cr" -> appendLine()
                }
            }
            appendLine()
        }
    }
}

private fun readOpenDocumentXml(xml: String): String {
    val parsed = parseSafeXml(xml)
    val elements = parsed.getElementsByTagName("*")
    return office.requireText(buildString {
        for (index in 0 until (elements.length as Int)) {
            val el = elements.item(index)
            if (el.localName == "p" || el.localName == "h") {
                appendLine(el.textContent as String)
            }
        }
    })
}

private fun parseSafeXml(xml: String): dynamic {
    require(!xml.contains("<!DOCTYPE", ignoreCase = true)) { "The document contains an unsupported XML declaration." }
    val parsed = parseXmlString(xml)
    require(parsed.querySelector("parsererror") == null) { "The document contains invalid XML." }
    return parsed
}

internal fun decodeUtf8(bytes: dynamic): String = decodeUtf8Fatal(bytes)
