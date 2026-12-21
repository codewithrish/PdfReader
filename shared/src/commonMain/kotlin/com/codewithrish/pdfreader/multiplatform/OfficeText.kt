package com.codewithrish.pdfreader.multiplatform

/** ZIP container adapters package these parts using each platform's archive library. */
class OfficePart(val path: String, val xml: String)

data class SlideImageSize(val width: Int, val height: Int)

private const val CONTENT_NS = "http://schemas.openxmlformats.org/package/2006/content-types"
private const val PACKAGE_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val OFFICE_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val SHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val SLIDE_NS = "http://schemas.openxmlformats.org/presentationml/2006/main"
private const val DRAW_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"

private const val GROUP_SHAPE = """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
    <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/>
    <a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>"""

private val SCRIPT_STYLE_REGEX = Regex("<(script|style)[^>]*>[\\s\\S]*?</\\1>", setOf(RegexOption.IGNORE_CASE))
private val BR_REGEX = Regex("<br\\s*/?>", setOf(RegexOption.IGNORE_CASE))
private val BLOCK_CLOSE_REGEX = Regex("</(p|div|h[1-6]|li|tr|blockquote|section|article)>", setOf(RegexOption.IGNORE_CASE))
private val CELL_CLOSE_REGEX = Regex("</(td|th)>", setOf(RegexOption.IGNORE_CASE))
private val TAG_REGEX = Regex("<[^>]+>")

class OfficeText {
    val documentPart: String = "word/document.xml"
    val wordNamespace: String = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    val officeRelNamespace: String = OFFICE_REL_NS
    val maximumExpandedPartBytes: Int = 48 * 1024 * 1024
    val maximumDocumentCharacters: Int = 4_000_000

    @Throws(IllegalArgumentException::class)
    fun wordParts(pages: List<String>): List<OfficePart> {
        require(pages.any(String::isNotBlank)) { "No selectable text found. This PDF may be a scan." }
        val types = contentTypes(
            listOf("/$documentPart" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"),
        )
        val relationships = relationships(listOf("officeDocument" to documentPart))
        val text = buildString {
            append("<w:document xmlns:w=\"$wordNamespace\"><w:body>")
            pages.forEachIndexed { index, page ->
                if (index > 0) append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
                page.lineSequence().forEach { line ->
                    append("<w:p><w:r><w:t xml:space=\"preserve\">")
                    line.forEach { character ->
                        when (character) {
                            '&' -> append("&amp;")
                            '<' -> append("&lt;")
                            '>' -> append("&gt;")
                            '\t' -> append("</w:t><w:tab/><w:t xml:space=\"preserve\">")
                            else -> if (character >= ' ' && character != '\uFFFE' && character != '\uFFFF') append(character)
                        }
                    }
                    append("</w:t></w:r></w:p>")
                }
            }
            append("</w:body></w:document>")
        }
        require(text.encodeToByteArray().size <= maximumExpandedPartBytes) { "The extracted text is too large to export." }
        return listOf(
            OfficePart("[Content_Types].xml", types),
            OfficePart("_rels/.rels", relationships),
            OfficePart(documentPart, text),
        )
    }

    @Throws(IllegalArgumentException::class)
    fun excelParts(pages: List<String>): List<OfficePart> {
        require(pages.any(String::isNotBlank)) { "No selectable text found. This PDF may be a scan." }
        val types = contentTypes(
            listOf(
                "/xl/workbook.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml",
                "/xl/worksheets/sheet1.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml",
            ),
        )
        val rootRels = relationships(listOf("officeDocument" to "xl/workbook.xml"))
        val workbook = """<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns="$SHEET_NS" xmlns:r="$OFFICE_REL_NS"><sheets><sheet name="PDF text" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val workbookRels = relationships(listOf("worksheet" to "worksheets/sheet1.xml"))
        val sheet = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="$SHEET_NS">""")
            append("""<cols><col min="1" max="1" width="12" customWidth="1"/><col min="2" max="2" width="100" customWidth="1"/></cols><sheetData>""")
            append("""<row r="1"><c r="A1" t="inlineStr"><is><t>Page</t></is></c><c r="B1" t="inlineStr"><is><t>Extracted text</t></is></c></row>""")
            var row = 2
            pages.forEachIndexed { index, page ->
                page.lineSequence().forEach { line ->
                    require(row <= 1_048_576) { "The exported text exceeds the number of rows allowed in Excel." }
                    require(line.length <= 32_767) { "An extracted line exceeds Excel's cell size limit." }
                    append("""<row r="$row"><c r="A$row"><v>${index + 1}</v></c>""")
                    append("""<c r="B$row" t="inlineStr"><is><t xml:space="preserve">${escapeXml(line)}</t></is></c></row>""")
                    row++
                }
            }
            append("</sheetData></worksheet>")
        }
        return listOf(
            OfficePart("[Content_Types].xml", types),
            OfficePart("_rels/.rels", rootRels),
            OfficePart("xl/workbook.xml", workbook),
            OfficePart("xl/_rels/workbook.xml.rels", workbookRels),
            OfficePart("xl/worksheets/sheet1.xml", sheet),
        )
    }

    /** Generates all OOXML XML parts for a PPTX deck; host adds JPEG images at ppt/media/page{n}.jpg. */
    @Throws(IllegalArgumentException::class)
    fun powerPointParts(imageSizes: List<SlideImageSize>): List<OfficePart> {
        require(imageSizes.isNotEmpty()) { "The PDF has no pages." }
        val count = imageSizes.size
        val slideWidth = 12_192_000
        val slideHeight = 6_858_000
        val parts = mutableListOf<OfficePart>()
        parts += OfficePart("_rels/.rels", relationships(listOf("officeDocument" to "ppt/presentation.xml")))
        val slideTypes = (1..count).map {
            "/ppt/slides/slide$it.xml" to "application/vnd.openxmlformats-officedocument.presentationml.slide+xml"
        }
        parts += OfficePart(
            "[Content_Types].xml",
            contentTypes(
                slideTypes + listOf(
                    "/ppt/presentation.xml" to "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml",
                    "/ppt/slideLayouts/slideLayout1.xml" to "application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml",
                    "/ppt/slideMasters/slideMaster1.xml" to "application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml",
                    "/ppt/theme/theme1.xml" to "application/vnd.openxmlformats-officedocument.theme+xml",
                ),
                jpeg = true,
            ),
        )
        val ids = (1..count).joinToString("") { """<p:sldId id="${255 + it}" r:id="rId${it + 1}"/>""" }
        parts += OfficePart(
            "ppt/presentation.xml",
            """<?xml version="1.0" encoding="UTF-8"?>
<p:presentation xmlns:p="$SLIDE_NS" xmlns:r="$OFFICE_REL_NS">
<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
<p:sldIdLst>$ids</p:sldIdLst><p:sldSz cx="$slideWidth" cy="$slideHeight"/>
<p:notesSz cx="6858000" cy="9144000"/></p:presentation>""",
        )
        parts += OfficePart(
            "ppt/_rels/presentation.xml.rels",
            relationships(
                listOf("slideMaster" to "slideMasters/slideMaster1.xml") +
                    (1..count).map { "slide" to "slides/slide$it.xml" },
            ),
        )
        parts += OfficePart(
            "ppt/slideMasters/slideMaster1.xml",
            """<?xml version="1.0" encoding="UTF-8"?>
<p:sldMaster xmlns:p="$SLIDE_NS" xmlns:a="$DRAW_NS" xmlns:r="$OFFICE_REL_NS">
<p:cSld><p:spTree>$GROUP_SHAPE</p:spTree></p:cSld>
<p:clrMap accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" bg1="lt1" bg2="lt2" tx1="dk1" tx2="dk2" hlink="hlink" folHlink="folHlink"/>
<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>""",
        )
        parts += OfficePart(
            "ppt/slideMasters/_rels/slideMaster1.xml.rels",
            relationships(listOf("slideLayout" to "../slideLayouts/slideLayout1.xml", "theme" to "../theme/theme1.xml")),
        )
        parts += OfficePart(
            "ppt/slideLayouts/slideLayout1.xml",
            """<?xml version="1.0" encoding="UTF-8"?>
<p:sldLayout xmlns:p="$SLIDE_NS" xmlns:a="$DRAW_NS" type="blank">
<p:cSld name="Blank"><p:spTree>$GROUP_SHAPE</p:spTree></p:cSld>
<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>""",
        )
        parts += OfficePart(
            "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
            relationships(listOf("slideMaster" to "../slideMasters/slideMaster1.xml")),
        )
        parts += OfficePart("ppt/theme/theme1.xml", presentationTheme())
        imageSizes.forEachIndexed { index, size ->
            val number = index + 1
            val safeW = size.width.coerceAtLeast(1)
            val safeH = size.height.coerceAtLeast(1)
            val scale = minOf(slideWidth.toDouble() / safeW, slideHeight.toDouble() / safeH)
            val w = (safeW * scale).toInt()
            val h = (safeH * scale).toInt()
            val x = (slideWidth - w) / 2
            val y = (slideHeight - h) / 2
            parts += OfficePart(
                "ppt/slides/slide$number.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<p:sld xmlns:p="$SLIDE_NS" xmlns:a="$DRAW_NS" xmlns:r="$OFFICE_REL_NS">
<p:cSld><p:spTree>$GROUP_SHAPE<p:pic>
<p:nvPicPr><p:cNvPr id="2" name="Page $number"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr>
<p:blipFill><a:blip r:embed="rId2"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$w" cy="$h"/></a:xfrm>
<a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr></p:pic></p:spTree></p:cSld>
<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>""",
            )
            parts += OfficePart(
                "ppt/slides/_rels/slide$number.xml.rels",
                relationships(listOf("slideLayout" to "../slideLayouts/slideLayout1.xml", "image" to "../media/page$number.jpg")),
            )
        }
        return parts
    }

    fun archiveXmpMetadata(): String = """<?xpacket begin="﻿" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/">
  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
    <rdf:Description rdf:about="" xmlns:pdfaid="http://www.aiim.org/pdfa/ns/id/">
      <pdfaid:part>1</pdfaid:part><pdfaid:conformance>B</pdfaid:conformance>
    </rdf:Description>
  </rdf:RDF>
</x:xmpmeta>
<?xpacket end="w"?>"""

    @Throws(IllegalArgumentException::class)
    fun requireText(text: String): String {
        require(text.isNotBlank()) { "No readable text found in the selected document." }
        return text
    }

    fun acceptsWordNamespace(namespace: String?): Boolean =
        namespace == wordNamespace || namespace == "http://purl.oclc.org/ooxml/wordprocessingml/main"

    fun acceptsOfficeRelNamespace(namespace: String?): Boolean =
        namespace == OFFICE_REL_NS || namespace == "http://purl.oclc.org/ooxml/officeDocument/relationships"

    @Throws(IllegalArgumentException::class)
    fun resolveArchivePart(directory: String, target: String): String {
        val cleanDir = directory.trim('/')
        val combined = when {
            target.startsWith('/') -> target.drop(1)
            cleanDir.isEmpty() -> target
            else -> "$cleanDir/$target"
        }
        val segments = mutableListOf<String>()
        for (segment in combined.split('/')) {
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

    fun excelColumnIndex(reference: String): Int =
        reference.takeWhile { it in 'A'..'Z' }.fold(0) { n, c ->
            (n * 26 + c.code - 'A'.code + 1).coerceAtMost(16_384)
        }

    @Throws(IllegalArgumentException::class)
    fun csvToText(text: String, delimiter: Char = ','): String {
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

    fun stripHtmlToText(html: String): String {
        val withoutScripts = html
            .replace(SCRIPT_STYLE_REGEX, "")
            .replace(BR_REGEX, "\n")
            .replace(BLOCK_CLOSE_REGEX, "\n")
            .replace(CELL_CLOSE_REGEX, "  |  ")
            .replace(TAG_REGEX, "")
        return decodeHtmlEntities(withoutScripts)
            .lineSequence()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun escapeXml(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> if (char == '\t' || char == '\n' || char == '\r' || char in ' '..'\uFFFD') append(char)
            }
        }
    }

    private fun decodeHtmlEntities(value: String): String =
        value.replace(Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")) { match ->
            val entity = match.groupValues[1]
            when {
                entity.startsWith("#x", ignoreCase = true) ->
                    entity.drop(2).toIntOrNull(16)?.let { code -> code.toChar().toString() } ?: match.value
                entity.startsWith("#") ->
                    entity.drop(1).toIntOrNull()?.let { code -> code.toChar().toString() } ?: match.value
                else -> when (entity.lowercase()) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    "mdash" -> "—"
                    "ndash" -> "–"
                    "hellip" -> "…"
                    else -> match.value
                }
            }
        }

    private fun relationships(items: List<Pair<String, String>>): String =
        """<?xml version="1.0" encoding="UTF-8"?>""" +
            """<Relationships xmlns="$PACKAGE_REL_NS">""" +
            items.mapIndexed { index, (type, target) ->
                """<Relationship Id="rId${index + 1}" Type="$OFFICE_REL_NS/$type" Target="$target"/>"""
            }.joinToString("") + "</Relationships>"

    private fun contentTypes(overrides: List<Pair<String, String>>, jpeg: Boolean = false): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="$CONTENT_NS">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        if (jpeg) append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        overrides.forEach { (path, mime) -> append("""<Override PartName="$path" ContentType="$mime"/>""") }
        append("</Types>")
    }

    private fun presentationTheme(): String {
        val colors = mapOf(
            "dk1" to "000000", "lt1" to "FFFFFF", "dk2" to "263238", "lt2" to "ECEFF1",
            "accent1" to "1565C0", "accent2" to "00897B", "accent3" to "6A1B9A", "accent4" to "C62828",
            "accent5" to "EF6C00", "accent6" to "455A64", "hlink" to "1565C0", "folHlink" to "6A1B9A",
        ).entries.joinToString("") { (name, color) -> """<a:$name><a:srgbClr val="$color"/></a:$name>""" }
        val fill = """<a:solidFill><a:schemeClr val="phClr"/></a:solidFill>"""
        val line = """<a:ln w="9525">$fill<a:prstDash val="solid"/></a:ln>"""
        val font = """<a:latin typeface="Arial"/><a:ea typeface=""/><a:cs typeface=""/>"""
        return """<?xml version="1.0" encoding="UTF-8"?><a:theme xmlns:a="$DRAW_NS" name="PDF Reader"><a:themeElements>
<a:clrScheme name="PDF Reader">$colors</a:clrScheme>
<a:fontScheme name="Arial"><a:majorFont>$font</a:majorFont><a:minorFont>$font</a:minorFont></a:fontScheme>
<a:fmtScheme name="Simple"><a:fillStyleLst>${fill.repeat(3)}</a:fillStyleLst>
<a:lnStyleLst>${line.repeat(3)}</a:lnStyleLst>
<a:effectStyleLst>${"<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)}</a:effectStyle>
<a:bgFillStyleLst>${fill.repeat(3)}</a:bgFillStyleLst></a:fmtScheme>
</a:themeElements></a:theme>"""
    }
}

/** Break a long line at whitespace when possible while retaining all non-whitespace characters. */
fun wrapTextLine(line: String, available: Double, widthOf: (String) -> Double): Sequence<String> = sequence {
    if (line.isEmpty()) {
        yield("")
        return@sequence
    }
    var start = 0
    while (start < line.length) {
        var end = start
        var space = -1
        while (end < line.length) {
            val character = if (line[end].isHighSurrogate() && line.getOrNull(end + 1)?.isLowSurrogate() == true) 2 else 1
            if (end > start && widthOf(line.substring(start, end + character)) > available) break
            if (line[end].isWhitespace()) space = end
            end += character
        }
        if (end < line.length && space > start) end = space + 1
        yield(line.substring(start, end).trimEnd())
        start = end
    }
}
