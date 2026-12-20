package com.codewithrish.pdfreader.core.pdf

import android.graphics.Bitmap
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val CONTENT_NS = "http://schemas.openxmlformats.org/package/2006/content-types"
private const val PACKAGE_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val OFFICE_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val SHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val SLIDE_NS = "http://schemas.openxmlformats.org/presentationml/2006/main"
private const val DRAW_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"

internal fun writeWord(pages: List<String>, output: File) = packageFile(output, "word/document.xml") {
    xml("[Content_Types].xml", contentTypes(
        listOf("/word/document.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml")
    ))
    xml("word/document.xml", buildString {
        append("<w:document xmlns:w=\"$WORD_NS\"><w:body>")
        pages.forEachIndexed { index, page ->
            if (index > 0) append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            page.lineSequence().forEach { line ->
                append("<w:p><w:r><w:t xml:space=\"preserve\">").append(escape(line)).append("</w:t></w:r></w:p>")
            }
        }
        append("</w:body></w:document>")
    })
}

internal fun writeExcel(pages: List<String>, output: File) = packageFile(output, "xl/workbook.xml") {
    xml("[Content_Types].xml", contentTypes(listOf(
        "/xl/workbook.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml",
        "/xl/worksheets/sheet1.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml",
    )))
    xml("xl/workbook.xml", """<workbook xmlns="$SHEET_NS" xmlns:r="$OFFICE_REL_NS"><sheets>
        <sheet name="PDF text" sheetId="1" r:id="rId1"/></sheets></workbook>""")
    xml("xl/_rels/workbook.xml.rels", relationships(listOf(Relation("worksheet", "worksheets/sheet1.xml"))))
    putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
    write("""<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="$SHEET_NS">
        <cols><col min="1" max="1" width="12" customWidth="1"/>
        <col min="2" max="2" width="100" customWidth="1"/></cols><sheetData>
        <row r="1"><c r="A1" t="inlineStr"><is><t>Page</t></is></c>
        <c r="B1" t="inlineStr"><is><t>Extracted text</t></is></c></row>""".toByteArray())
    var row = 2
    pages.forEachIndexed { index, page ->
        page.lineSequence().forEach { line ->
            require(row <= 1_048_576) { "The exported text exceeds the number of rows allowed in Excel." }
            require(line.length <= 32_767) { "An extracted line exceeds Excel’s cell size limit." }
            write("""<row r="$row"><c r="A$row"><v>${index + 1}</v></c>
                <c r="B$row" t="inlineStr"><is><t xml:space="preserve">${escape(line)}</t></is></c></row>""".toByteArray())
            row++
        }
    }
    write("</sheetData></worksheet>".toByteArray())
    closeEntry()
}

internal suspend fun writePowerPoint(pdf: PDDocument, output: File) {
    val renderer = PDFRenderer(pdf)
    val count = pdf.numberOfPages
    val slideWidth = 12_192_000
    val slideHeight = 6_858_000
    ZipOutputStream(output.outputStream().buffered()).use { zip ->
        zip.xml("_rels/.rels", relationships(listOf(Relation("officeDocument", "ppt/presentation.xml"))))
        val slideTypes = (1..count).map {
            "/ppt/slides/slide$it.xml" to "application/vnd.openxmlformats-officedocument.presentationml.slide+xml"
        }
        zip.xml("[Content_Types].xml", contentTypes(slideTypes + listOf(
            "/ppt/presentation.xml" to "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml",
            "/ppt/slideLayouts/slideLayout1.xml" to "application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml",
            "/ppt/slideMasters/slideMaster1.xml" to "application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml",
            "/ppt/theme/theme1.xml" to "application/vnd.openxmlformats-officedocument.theme+xml",
        ), jpeg = true))
        val ids = (1..count).joinToString("") { """<p:sldId id="${255 + it}" r:id="rId${it + 1}"/>""" }
        zip.xml("ppt/presentation.xml", """<p:presentation xmlns:p="$SLIDE_NS" xmlns:r="$OFFICE_REL_NS">
            <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
            <p:sldIdLst>$ids</p:sldIdLst><p:sldSz cx="$slideWidth" cy="$slideHeight"/>
            <p:notesSz cx="6858000" cy="9144000"/></p:presentation>""")
        zip.xml("ppt/_rels/presentation.xml.rels", relationships(
            listOf(Relation("slideMaster", "slideMasters/slideMaster1.xml")) +
                (1..count).map { Relation("slide", "slides/slide$it.xml") }
        ))
        zip.xml("ppt/slideMasters/slideMaster1.xml", """<p:sldMaster xmlns:p="$SLIDE_NS" xmlns:a="$DRAW_NS" xmlns:r="$OFFICE_REL_NS">
            <p:cSld><p:spTree>$groupShape</p:spTree></p:cSld>
            <p:clrMap accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5"
                accent6="accent6" bg1="lt1" bg2="lt2" tx1="dk1" tx2="dk2" hlink="hlink" folHlink="folHlink"/>
            <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
            </p:sldMaster>""")
        zip.xml("ppt/slideMasters/_rels/slideMaster1.xml.rels", relationships(listOf(
            Relation("slideLayout", "../slideLayouts/slideLayout1.xml"), Relation("theme", "../theme/theme1.xml"),
        )))
        zip.xml("ppt/slideLayouts/slideLayout1.xml", """<p:sldLayout xmlns:p="$SLIDE_NS" xmlns:a="$DRAW_NS" type="blank">
            <p:cSld name="Blank"><p:spTree>$groupShape</p:spTree></p:cSld>
            <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>""")
        zip.xml("ppt/slideLayouts/_rels/slideLayout1.xml.rels", relationships(listOf(
            Relation("slideMaster", "../slideMasters/slideMaster1.xml"),
        )))
        zip.xml("ppt/theme/theme1.xml", presentationTheme())
        for (number in 1..count) {
            currentCoroutineContext().ensureActive()
            val bitmap = renderPage(renderer, pdf, number - 1)
            try {
                val scale = minOf(slideWidth.toDouble() / bitmap.width, slideHeight.toDouble() / bitmap.height)
                val w = (bitmap.width * scale).toInt()
                val h = (bitmap.height * scale).toInt()
                val x = (slideWidth - w) / 2
                val y = (slideHeight - h) / 2
                zip.xml("ppt/slides/slide$number.xml", """<p:sld xmlns:p="$SLIDE_NS" xmlns:a="$DRAW_NS" xmlns:r="$OFFICE_REL_NS">
                    <p:cSld><p:spTree>$groupShape<p:pic>
                    <p:nvPicPr><p:cNvPr id="2" name="Page $number"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr>
                    <p:blipFill><a:blip r:embed="rId2"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
                    <p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$w" cy="$h"/></a:xfrm>
                    <a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr></p:pic></p:spTree></p:cSld>
                    <p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>""")
                zip.xml("ppt/slides/_rels/slide$number.xml.rels", relationships(listOf(
                    Relation("slideLayout", "../slideLayouts/slideLayout1.xml"),
                    Relation("image", "../media/page$number.jpg"),
                )))
                zip.putNextEntry(ZipEntry("ppt/media/page$number.jpg"))
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, zip)) { "Cannot encode page $number." }
                zip.closeEntry()
            } finally {
                bitmap.recycle()
            }
        }
    }
}

private data class Relation(val type: String, val path: String)

private fun relationships(items: List<Relation>) =
    """<Relationships xmlns="$PACKAGE_REL_NS">""" + items.mapIndexed { index, relation ->
        """<Relationship Id="rId${index + 1}" Type="$OFFICE_REL_NS/${relation.type}" Target="${relation.path}"/>"""
    }.joinToString("") + "</Relationships>"

private fun contentTypes(overrides: List<Pair<String, String>>, jpeg: Boolean = false) = buildString {
    append("""<Types xmlns="$CONTENT_NS">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>""")
    if (jpeg) append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
    overrides.forEach { (path, mime) -> append("""<Override PartName="$path" ContentType="$mime"/>""") }
    append("</Types>")
}

private fun packageFile(output: File, root: String, writeParts: ZipOutputStream.() -> Unit) {
    ZipOutputStream(output.outputStream().buffered()).use {
        it.xml("_rels/.rels", relationships(listOf(Relation("officeDocument", root))))
        it.writeParts()
    }
}

private fun ZipOutputStream.xml(path: String, content: String) {
    putNextEntry(ZipEntry(path))
    write(("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + content.trim()).toByteArray())
    closeEntry()
}

private fun escape(value: String) = buildString {
    value.forEach { char ->
        when (char) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            else -> if (char == '\t' || char == '\n' || char == '\r' || char in ' '..'\uFFFD') append(char)
        }
    }
}

private const val groupShape = """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
    <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/>
    <a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>"""

private fun presentationTheme(): String {
    val colors = mapOf("dk1" to "000000", "lt1" to "FFFFFF", "dk2" to "263238", "lt2" to "ECEFF1",
        "accent1" to "1565C0", "accent2" to "00897B", "accent3" to "6A1B9A", "accent4" to "C62828",
        "accent5" to "EF6C00", "accent6" to "455A64", "hlink" to "1565C0", "folHlink" to "6A1B9A")
        .entries.joinToString("") { (name, color) -> """<a:$name><a:srgbClr val="$color"/></a:$name>""" }
    val fill = """<a:solidFill><a:schemeClr val="phClr"/></a:solidFill>"""
    val line = """<a:ln w="9525">$fill<a:prstDash val="solid"/></a:ln>"""
    val font = """<a:latin typeface="Arial"/><a:ea typeface=""/><a:cs typeface=""/>"""
    return """<a:theme xmlns:a="$DRAW_NS" name="PDF Reader"><a:themeElements>
        <a:clrScheme name="PDF Reader">$colors</a:clrScheme>
        <a:fontScheme name="Arial"><a:majorFont>$font</a:majorFont><a:minorFont>$font</a:minorFont></a:fontScheme>
        <a:fmtScheme name="Simple"><a:fillStyleLst>${fill.repeat(3)}</a:fillStyleLst>
        <a:lnStyleLst>${line.repeat(3)}</a:lnStyleLst>
        <a:effectStyleLst>${"<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)}</a:effectStyleLst>
        <a:bgFillStyleLst>${fill.repeat(3)}</a:bgFillStyleLst></a:fmtScheme>
        </a:themeElements></a:theme>"""
}
