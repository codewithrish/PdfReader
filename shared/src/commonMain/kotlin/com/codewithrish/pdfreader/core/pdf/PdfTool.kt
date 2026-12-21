package com.codewithrish.pdfreader.core.pdf

enum class ToolGroup(val label: String) {
    ORGANIZE("Organize"), CONVERT("Convert"), EDIT("Edit"), SECURITY("Security"), OPTIMIZE("Optimize"), TEXT("Text and language")
}

enum class PdfTool(
    val label: String,
    val description: String,
    val group: ToolGroup,
    val inputTypes: List<String> = listOf("application/pdf"),
    val minimumFiles: Int = 1,
    val maximumFiles: Int = 1,
    val outputExtension: String = "pdf",
    val outputType: String = "application/pdf",
) {
    MERGE("Merge PDF", "Combine PDFs in the order shown.", ToolGroup.ORGANIZE, minimumFiles = 2, maximumFiles = 100),
    SPLIT("Split PDF", "Save each selected page as a separate PDF in one ZIP.", ToolGroup.ORGANIZE, outputExtension = "zip", outputType = "application/zip"),
    EXTRACT("Extract pages", "Save selected pages together in one PDF.", ToolGroup.ORGANIZE),
    DELETE("Delete pages", "Remove selected pages from a copy.", ToolGroup.ORGANIZE),
    ORGANIZE("Reorder pages", "Set the output page order. You can repeat pages.", ToolGroup.ORGANIZE),
    IMAGE("Images to PDF", "Create one page per image.", ToolGroup.CONVERT, listOf("image/*"), maximumFiles = 100),
    SCAN("Scan to PDF", "Capture document pages with the camera.", ToolGroup.CONVERT, listOf("image/*"), maximumFiles = 100),
    TEXT("Text to PDF", "Turn a UTF-8 text file into a paginated PDF.", ToolGroup.CONVERT, listOf("text/plain", "text/markdown")),
    EXCEL("Excel to PDF", "Export cell values from XLS, XLSX, ODS, or CSV.", ToolGroup.CONVERT,
        listOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "application/vnd.oasis.opendocument.spreadsheet", "text/csv", "application/csv", "text/comma-separated-values")),
    WORD("Word to PDF", "Export readable text from DOC, DOCX, or OpenDocument text.", ToolGroup.CONVERT,
        listOf("application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/vnd.oasis.opendocument.text")),
    SLIDES("PowerPoint to PDF", "Export slide text from PPT, PPTX, or OpenDocument slides.", ToolGroup.CONVERT,
        listOf("application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/vnd.oasis.opendocument.presentation")),
    HTML("HTML to PDF", "Print a local HTML file or a web page to PDF.", ToolGroup.CONVERT,
        listOf("text/html", "application/xhtml+xml")),
    JPG("PDF to JPG", "Save selected pages as JPEGs in Gallery or export them together in a ZIP.", ToolGroup.CONVERT,
        outputExtension = "zip", outputType = "application/zip"),
    TEXT_EXPORT("PDF to text", "Extract selectable text from a PDF.", ToolGroup.CONVERT,
        outputExtension = "txt", outputType = "text/plain"),
    MARKDOWN("PDF to Markdown", "Export selectable text with a heading for each page.", ToolGroup.CONVERT,
        outputExtension = "md", outputType = "text/markdown"),
    DOCX("PDF to Word", "Export selectable text to an editable DOCX.", ToolGroup.CONVERT, outputExtension = "docx",
        outputType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    PPTX("PDF to PowerPoint", "Export each PDF page as an image on its own slide.", ToolGroup.CONVERT, outputExtension = "pptx",
        outputType = "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    XLSX("PDF to Excel", "Export lines of selectable text by page into an XLSX workbook.", ToolGroup.CONVERT, outputExtension = "xlsx",
        outputType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ARCHIVE("PDF to PDF/A", "Create an image-only archival copy in PDF/A-1b format.", ToolGroup.CONVERT),
    ROTATE("Rotate pages", "Rotate selected pages in 90° increments.", ToolGroup.EDIT),
    NUMBER("Page numbers", "Add page numbers to a selection of pages.", ToolGroup.EDIT),
    WATERMARK("Watermark", "Place a translucent text watermark across each selected page.", ToolGroup.EDIT),
    ADD_TEXT("Add text", "Place text at a chosen position on selected pages.", ToolGroup.EDIT),
    CROP("Crop pages", "Trim margins by setting the visible page area.", ToolGroup.EDIT),
    FORM("Fill PDF form", "Fill named fields in an existing interactive PDF form.", ToolGroup.EDIT),
    ADD_FIELD("Add form field", "Place a fillable text field on a PDF page.", ToolGroup.EDIT),
    PROTECT("Protect PDF", "Encrypt a copy of the PDF with a password.", ToolGroup.SECURITY),
    UNLOCK("Unlock PDF", "Remove encryption using the document’s owner password.", ToolGroup.SECURITY),
    SIGN("Add signature", "Place a typed signature on a page.", ToolGroup.SECURITY),
    REDACT("Redact area", "Permanently cover an area in a new image-only PDF.", ToolGroup.SECURITY),
    COMPARE("Compare PDFs", "Compare selectable text page by page and export a report.", ToolGroup.SECURITY,
        minimumFiles = 2, maximumFiles = 2, outputExtension = "txt", outputType = "text/plain"),
    VISUAL_COMPARE("Compare visually", "See two PDFs side by side with visual differences marked.", ToolGroup.SECURITY,
        minimumFiles = 2, maximumFiles = 2),
    WORKFLOW("PDF workflow", "Combine multiple edits into a single PDF export.", ToolGroup.OPTIMIZE),
    COMPRESS("Compress PDF", "Set a maximum size in KB for the output PDF.", ToolGroup.OPTIMIZE),
    REPAIR("Recover PDF", "Rebuild a PDF that can still be opened and parsed.", ToolGroup.OPTIMIZE),
    OCR("Make searchable", "Recognize Latin-script text in scanned pages on this device.", ToolGroup.OPTIMIZE),
    SUMMARY("Summarize PDF", "Export key sentences from selectable text.", ToolGroup.TEXT,
        outputExtension = "txt", outputType = "text/plain"),
    TRANSLATE("Translate PDF", "Translate selectable text on-device into a new PDF.", ToolGroup.TEXT);

    val usesPages: Boolean
        get() = this in setOf(SPLIT, EXTRACT, DELETE, ORGANIZE, JPG, ROTATE, NUMBER, WATERMARK, ADD_TEXT, CROP, SIGN, REDACT, ADD_FIELD)

    val requiresPages: Boolean get() = this in setOf(DELETE, ORGANIZE, REDACT, SIGN, ADD_FIELD)
    val acceptsText: Boolean get() = this in setOf(WATERMARK, ADD_TEXT, SIGN, FORM, ADD_FIELD)
    val acceptsPosition: Boolean get() = this in setOf(NUMBER, ADD_TEXT, SIGN)
}

enum class WatermarkStyle(val label: String) {
    DIAGONAL("Diagonal"),
    CENTER("Center"),
    TILED("Tiled grid"),
    TOP_BANNER("Top banner"),
    BOTTOM_STAMP("Bottom stamp"),
}

data class PdfToolOptions(
    val pages: String = "",
    val text: String = "",
    val inputPassword: String = "",
    val outputPassword: String = "",
    val angle: Int = 90,
    val position: StampPosition = StampPosition.BOTTOM_CENTER,
    val margins: String = "24, 24, 24, 24",
    val region: String = "",
    val sourceLanguage: String = "en",
    val targetLanguage: String = "es",
    val workflow: List<PdfTool> = emptyList(),
    val pageOrganization: PdfPageOrganization? = null,
    val watermarkStyle: WatermarkStyle = WatermarkStyle.DIAGONAL,
    val watermarkAngle: Int = -35,
    val watermarkSize: Int = 44,
    val watermarkOpacity: Float = 0.28f,
    val watermarkColorArgb: Int = 0xFF6E2D2D.toInt(),
    val signatureImagePath: String? = null,
)

data class PdfPageEdit(val sourceIndex: Int, val rotationDegrees: Int = 0)

data class PdfPageOrganization(
    val pages: List<PdfPageEdit>,
    val extractMode: Boolean = false,
    val extractedIndices: Set<Int> = emptySet(),
) {
    val outputPages: List<PdfPageEdit>
        get() = if (extractMode) pages.filter { it.sourceIndex in extractedIndices } else pages

    fun move(from: Int, to: Int): PdfPageOrganization {
        if (from !in pages.indices || to !in pages.indices || from == to) return this
        return copy(pages = pages.toMutableList().apply {
            val page = removeAt(from)
            add(to, page)
        })
    }

    fun rotate(sourceIndex: Int): PdfPageOrganization = copy(
        pages = pages.map { page ->
            if (page.sourceIndex == sourceIndex) page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
            else page
        },
    )

    fun remove(sourceIndex: Int): PdfPageOrganization = if (pages.size <= 1) this else copy(
        pages = pages.filterNot { it.sourceIndex == sourceIndex },
        extractedIndices = extractedIndices - sourceIndex,
    )

    fun toggleExtracted(sourceIndex: Int): PdfPageOrganization {
        if (pages.none { it.sourceIndex == sourceIndex }) return this
        val indices = if (sourceIndex in extractedIndices) extractedIndices - sourceIndex else extractedIndices + sourceIndex
        return copy(extractedIndices = indices)
    }

    companion object {
        fun fromPageCount(count: Int): PdfPageOrganization =
            PdfPageOrganization(List(count) { PdfPageEdit(it) })
    }
}

enum class StampPosition(val label: String) {
    TOP_LEFT("Top left"), TOP_CENTER("Top center"), TOP_RIGHT("Top right"),
    CENTER("Center"), BOTTOM_LEFT("Bottom left"), BOTTOM_CENTER("Bottom center"), BOTTOM_RIGHT("Bottom right")
}
