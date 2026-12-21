package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.multiplatform.OfficeText
import com.codewithrish.pdfreader.multiplatform.PdfWorkspace
import com.codewithrish.pdfreader.multiplatform.PdfWorkspaceTool
import org.apache.pdfbox.Loader
import org.apache.pdfbox.cos.COSDictionary
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode
import org.apache.pdfbox.pdmodel.PDResources
import org.apache.pdfbox.pdmodel.common.PDMetadata
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.util.Matrix
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.io.FilterOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

internal data class DesktopPdfInspection(
    val pageCount: Int,
    val fields: List<String>,
    val encrypted: Boolean,
)

private val sharedWorkspace = PdfWorkspace()
private val sharedOffice = OfficeText()

internal fun inspectPdf(file: File, password: String = ""): DesktopPdfInspection =
    loadPdfDocument(file, password, allowEncrypted = true).use { pdf ->
        DesktopPdfInspection(
            pageCount = pdf.numberOfPages,
            fields = pdf.documentCatalog.acroForm?.fieldTree?.map { it.fullyQualifiedName }.orEmpty(),
            encrypted = pdf.isEncrypted,
        )
    }

internal fun renderPdfPreview(file: File, password: String, pageIndex: Int): BufferedImage =
    loadPdfDocument(file, password, allowEncrypted = true).use { pdf ->
        require(pageIndex in 0 until pdf.numberOfPages) { "That page does not exist." }
        renderPdfPage(PDFRenderer(pdf), pdf, pageIndex, maxPixels = 760f)
    }

internal fun writePdfTool(
    tool: PdfWorkspaceTool,
    inputs: List<File>,
    options: PdfToolOptions,
    output: File,
    mergePasswords: Map<File, String> = emptyMap(),
) {
    sharedWorkspace.validateFileCount(tool, inputs.size)
    val enumTool = PdfTool.valueOf(tool.id)
    when (enumTool) {
        PdfTool.MERGE -> mergePdfs(inputs, output, mergePasswords)
        PdfTool.IMAGE, PdfTool.SCAN -> imagesToPdf(inputs, output)
        PdfTool.TEXT -> writeTextPdf(inputs.single().readText().removePrefix("\uFEFF"), output)
        PdfTool.WORD -> writeTextPdf(readWordDocument(inputs.single()), output)
        PdfTool.EXCEL -> writeTextPdf(readSpreadsheetDocument(inputs.single()), output, landscape = true)
        PdfTool.SLIDES -> writeTextPdf(readSlidesDocument(inputs.single()), output, landscape = true)
        PdfTool.HTML -> {
            val text = sharedOffice.stripHtmlToText(inputs.single().readText().removePrefix("\uFEFF"))
            writeTextPdf(sharedOffice.requireText(text), output)
        }
        PdfTool.COMPARE -> comparePdfs(inputs, output)
        PdfTool.VISUAL_COMPARE -> {
            loadPdfDocument(inputs[0]).use { first ->
                loadPdfDocument(inputs[1]).use { second ->
                    writeVisualComparisonPdf(first, second, output)
                }
            }
        }
        PdfTool.OCR -> throw IllegalArgumentException(
            "On-device OCR currently uses Android ML Kit or Apple Vision. Run this tool on Android, iOS, or macOS.",
        )
        PdfTool.TRANSLATE -> {
            sharedWorkspace.validateLanguagePair(options.sourceLanguage, options.targetLanguage)
            throw IllegalArgumentException(
                "On-device translation uses Android ML Kit or Apple Translation. Run this tool on Android, iOS, or macOS.",
            )
        }
        else -> {
            val allowEncrypted = enumTool == PdfTool.UNLOCK || options.inputPassword.isNotEmpty()
            loadPdfDocument(inputs.single(), options.inputPassword, allowEncrypted = allowEncrypted).use { pdf ->
                require(pdf.numberOfPages > 0) { "The PDF contains no pages." }
                if (enumTool == PdfTool.UNLOCK) {
                    require(pdf.isEncrypted) { "This PDF has no password protection." }
                    require(pdf.currentAccessPermission.isOwnerPermission) { "Enter the PDF owner password." }
                } else if (pdf.isEncrypted) {
                    require(pdf.currentAccessPermission.isOwnerPermission) { "Enter the PDF owner password to create a copy." }
                }
                if (pdf.isEncrypted) pdf.isAllSecurityToBeRemoved = true
                processSinglePdf(enumTool, pdf, options, output)
                if (enumTool == PdfTool.COMPRESS && !pdf.isEncrypted) {
                    if (inputs.single().length() in 1..output.length()) {
                        inputs.single().copyTo(output, overwrite = true)
                    }
                }
            }
        }
    }
}

private fun processSinglePdf(tool: PdfTool, pdf: PDDocument, options: PdfToolOptions, output: File) {
    val pages = if (tool.usesPages) {
        sharedWorkspace.plan(tool.name, pdf.numberOfPages, options.pages).let { plan ->
            if (tool == PdfTool.DELETE) plan.outputPages else plan.pagesToRotate
        }
    } else emptyList()

    if (tool in setOf(PdfTool.SPLIT, PdfTool.EXTRACT, PdfTool.ORGANIZE)) {
        pdf.documentCatalog.acroForm?.flatten()
    }

    when (tool) {
        PdfTool.SPLIT -> ZipOutputStream(output.outputStream().buffered()).use { zip ->
            for (index in pages) {
                zip.putNextEntry(ZipEntry("page-${index + 1}.pdf"))
                PDDocument().use { result ->
                    importPdfPage(result, pdf.getPage(index))
                    result.save(object : FilterOutputStream(zip) {
                        override fun close() = flush()
                    })
                }
                zip.closeEntry()
            }
        }
        PdfTool.EXTRACT, PdfTool.ORGANIZE -> PDDocument().use { result ->
            pages.forEach { index -> importPdfPage(result, pdf.getPage(index)) }
            result.save(output)
        }
        PdfTool.DELETE -> {
            val keep = pages.toSet()
            val toRemove = (0 until pdf.numberOfPages).filterNot { it in keep }
            require(toRemove.size < pdf.numberOfPages) { "Keep at least one page in the PDF." }
            toRemove.sortedDescending().forEach(pdf::removePage)
            pdf.save(output)
        }
        PdfTool.ROTATE -> {
            sharedWorkspace.validateAngle(options.angle)
            pages.forEach { index ->
                pdf.getPage(index).apply { rotation = (rotation + options.angle).mod(360) }
            }
            pdf.save(output)
        }
        PdfTool.NUMBER, PdfTool.WATERMARK, PdfTool.ADD_TEXT, PdfTool.SIGN -> {
            if (tool.acceptsText) sharedWorkspace.validateStampText(options.text)
            pages.forEach { index ->
                stampPage(
                    pdf, pdf.getPage(index),
                    if (tool == PdfTool.NUMBER) "${index + 1}" else options.text.trim(),
                    if (tool == PdfTool.WATERMARK) StampPosition.CENTER else options.position,
                    watermark = tool == PdfTool.WATERMARK,
                    signature = tool == PdfTool.SIGN,
                )
            }
            pdf.save(output)
        }
        PdfTool.CROP -> {
            val m = sharedWorkspace.parseMargins(options.margins)
            pages.forEach { index ->
                val page = pdf.getPage(index)
                val box = page.cropBox
                require(m.left + m.right < box.width && m.top + m.bottom < box.height) {
                    "Margins leave no visible area on page ${index + 1}."
                }
                page.cropBox = PDRectangle(
                    (box.lowerLeftX + m.left).toFloat(),
                    (box.lowerLeftY + m.bottom).toFloat(),
                    (box.width - m.left - m.right).toFloat(),
                    (box.height - m.top - m.bottom).toFloat(),
                )
            }
            pdf.save(output)
        }
        PdfTool.FORM -> {
            val form = requireNotNull(pdf.documentCatalog.acroForm) { "This PDF has no interactive form." }
            for (entry in sharedWorkspace.parseFormEntries(options.text)) {
                val field = requireNotNull(form.getField(entry.name)) { "Unknown form field: ${entry.name.take(120)}." }
                require(!field.isReadOnly) { "The field ${entry.name.take(120)} is read-only." }
                field.setValue(entry.value)
            }
            pdf.save(output)
        }
        PdfTool.ADD_FIELD -> {
            addFormField(pdf, pages, options.text, options.region)
            pdf.save(output)
        }
        PdfTool.ARCHIVE -> archivePdf(pdf, output)
        PdfTool.WORKFLOW -> runWorkflow(pdf, options, output)
        PdfTool.PROTECT -> {
            require(options.outputPassword.isNotBlank()) { "Enter a password for the new PDF." }
            pdf.isAllSecurityToBeRemoved = false
            val policy = StandardProtectionPolicy(options.outputPassword, options.outputPassword, AccessPermission()).apply {
                encryptionKeyLength = 256
            }
            pdf.protect(policy)
            pdf.save(output)
        }
        PdfTool.UNLOCK, PdfTool.REPAIR -> pdf.save(output)
        PdfTool.SUMMARY -> output.writeText(sharedWorkspace.summarizeText(extractPdfText(pdf).joinToString("\n")))
        PdfTool.JPG -> exportJpegZip(pdf, pages, output)
        PdfTool.REDACT -> redactPdf(pdf, pages.toSet(), options.region, output)
        PdfTool.COMPRESS -> {
            val visited = mutableSetOf<Any>()
            for (page in pdf.pages) compressImages(pdf, page.resources, visited)
            pdf.save(output)
        }
        PdfTool.TEXT_EXPORT -> output.writeText(sharedOffice.requireText(extractPdfText(pdf).joinToString("\n\n")))
        PdfTool.MARKDOWN -> output.writeText(sharedWorkspace.toMarkdown(extractPdfText(pdf)))
        PdfTool.DOCX -> writeWordDocument(extractPdfText(pdf), output)
        PdfTool.XLSX -> writeExcelDocument(extractPdfText(pdf), output)
        PdfTool.PPTX -> writePowerPointDocument(pdf, output)
        else -> throw IllegalArgumentException("This tool does not accept PDF input.")
    }
}

private fun runWorkflow(pdf: PDDocument, options: PdfToolOptions, output: File) {
    val ordered = sharedWorkspace.validateWorkflowSteps(options.workflow.map { it.name })
    val intermediate = mutableListOf<File>()
    var current = pdf
    try {
        for ((index, stepId) in ordered.withIndex()) {
            val isLast = index == ordered.lastIndex
            val file = if (isLast) output else Files.createTempFile("oneapp-wf-", ".pdf").toFile().also(intermediate::add)
            processSinglePdf(PdfTool.valueOf(stepId), current, options, file)
            if (!isLast) {
                if (current !== pdf) current.close()
                current = Loader.loadPDF(file)
            }
        }
    } finally {
        if (current !== pdf) current.close()
        intermediate.forEach { it.delete() }
    }
}

private fun mergePdfs(inputs: List<File>, output: File, passwords: Map<File, String>) {
    val merger = PDFMergerUtility()
    PDDocument().use { result ->
        inputs.forEach { file ->
            val pw = passwords[file].orEmpty()
            loadPdfDocument(file, pw, allowEncrypted = pw.isNotEmpty()).use { source ->
                if (source.isEncrypted && !source.currentAccessPermission.isOwnerPermission && !source.currentAccessPermission.canAssembleDocument()) {
                    throw IllegalArgumentException("Enter the owner password for ${file.name}.")
                }
                merger.appendDocument(result, source)
            }
        }
        require(result.numberOfPages > 0) { "The PDF has no pages." }
        result.save(output)
    }
}

private fun imagesToPdf(inputs: List<File>, output: File) {
    PDDocument().use { result ->
        inputs.forEach { file ->
            val image = requireNotNull(ImageIO.read(file)) { "Unsupported image format: ${file.name}." }
            val size = if (image.width > image.height) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
            addImagePage(result, image, size, 24f, image.colorModel.hasAlpha())
        }
        result.save(output)
    }
}

private fun archivePdf(pdf: PDDocument, output: File) {
    val renderer = PDFRenderer(pdf)
    PDDocument().use { result ->
        result.version = 1.4f
        val profile = PdfWorkspace::class.java.getResourceAsStream("/srgb_v2.icc")
        if (profile != null) {
            profile.use { stream ->
                val intent = PDOutputIntent(result, stream).apply {
                    info = "sRGB"
                    outputCondition = "sRGB"
                    outputConditionIdentifier = "sRGB IEC61966-2.1"
                    registryName = "http://www.color.org"
                }
                result.documentCatalog.addOutputIntent(intent)
            }
        }
        result.documentCatalog.metadata = PDMetadata(result).apply {
            importXMPMetadata(sharedOffice.archiveXmpMetadata().toByteArray(Charsets.UTF_8))
        }
        for (index in 0 until pdf.numberOfPages) {
            val image = renderPdfPage(renderer, pdf, index)
            val page = pdf.getPage(index)
            val box = page.cropBox
            val size = if (page.rotation % 180 != 0) PDRectangle(box.height, box.width) else PDRectangle(box.width, box.height)
            addImagePage(result, image, size, 0f, lossless = false)
        }
        result.save(output)
    }
}

private fun exportJpegZip(pdf: PDDocument, pages: List<Int>, output: File) {
    val renderer = PDFRenderer(pdf)
    ZipOutputStream(output.outputStream().buffered()).use { zip ->
        for (index in pages) {
            val image = renderPdfPage(renderer, pdf, index)
            zip.putNextEntry(ZipEntry("page-${index + 1}.jpg"))
            zip.write(encodeJpeg(image, 0.92f))
            zip.closeEntry()
        }
    }
}

private fun redactPdf(pdf: PDDocument, pages: Set<Int>, regionText: String, output: File) {
    val region = sharedWorkspace.parsePercentRegion(regionText)
    val renderer = PDFRenderer(pdf)
    PDDocument().use { result ->
        for (index in 0 until pdf.numberOfPages) {
            val image = renderPdfPage(renderer, pdf, index)
            if (index in pages) {
                val g = image.createGraphics()
                g.color = Color.BLACK
                g.fillRect(
                    floor(image.width * region.left / 100.0).toInt(),
                    floor(image.height * region.top / 100.0).toInt(),
                    (ceil(image.width * region.right / 100.0) - floor(image.width * region.left / 100.0)).toInt(),
                    (ceil(image.height * region.bottom / 100.0) - floor(image.height * region.top / 100.0)).toInt(),
                )
                g.dispose()
            }
            val page = pdf.getPage(index)
            val box = page.cropBox
            val size = if (page.rotation % 180 != 0) PDRectangle(box.height, box.width) else PDRectangle(box.width, box.height)
            addImagePage(result, image, size, 0f, lossless = true)
        }
        result.save(output)
    }
}

private fun comparePdfs(inputs: List<File>, output: File) {
    val (first, second) = inputs.map { file ->
        loadPdfDocument(file).use(::extractPdfText)
    }
    output.writeText(sharedWorkspace.compareTextPages(first, second))
}

private fun addImagePage(pdf: PDDocument, image: BufferedImage, size: PDRectangle, margin: Float, lossless: Boolean) {
    val page = PDPage(size)
    pdf.addPage(page)
    val xObject = if (lossless) LosslessFactory.createFromImage(pdf, image)
    else JPEGFactory.createFromImage(pdf, toRgb(image), 0.92f)
    val scale = min((size.width - 2 * margin) / image.width, (size.height - 2 * margin) / image.height)
    val w = image.width * scale
    val h = image.height * scale
    PDPageContentStream(pdf, page).use { stream ->
        stream.drawImage(xObject, (size.width - w) / 2, (size.height - h) / 2, w, h)
    }
}

private fun toRgb(image: BufferedImage): BufferedImage =
    if (image.type == BufferedImage.TYPE_INT_RGB) image
    else BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB).also {
        val g = it.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, it.width, it.height)
        g.drawImage(image, 0, 0, null)
        g.dispose()
    }

private fun stampPage(
    pdf: PDDocument,
    page: PDPage,
    text: String,
    position: StampPosition,
    watermark: Boolean,
    signature: Boolean,
) {
    val font = Font(
        if (signature) "Serif" else "SansSerif",
        when {
            watermark -> Font.BOLD
            signature -> Font.ITALIC
            else -> Font.PLAIN
        },
        if (watermark) 72 else 48,
    )
    val scratch = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics()
    scratch.font = font
    val width = scratch.fontMetrics.stringWidth(text).coerceAtLeast(1) + 12
    scratch.dispose()
    val stamp = BufferedImage(width, 100, BufferedImage.TYPE_INT_ARGB)
    val g = stamp.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.font = font
    g.color = if (watermark) Color(110, 45, 45, 96) else Color.BLACK
    g.drawString(text, 6, 72)
    g.dispose()

    val box = page.cropBox
    val rotated = page.rotation % 180 != 0
    val visibleWidth = if (rotated) box.height else box.width
    val visibleHeight = if (rotated) box.width else box.height
    val rect = sharedWorkspace.stampRect(
        visibleWidth.toDouble(),
        visibleHeight.toDouble(),
        stamp.width.toDouble() / stamp.height.toDouble(),
        position.name,
        watermark,
    )
    PDPageContentStream(pdf, page, AppendMode.APPEND, true, true).use { stream ->
        stream.transform(pageDisplayTransform(page))
        stream.drawImage(
            LosslessFactory.createFromImage(pdf, stamp),
            rect.x.toFloat(), rect.y.toFloat(), rect.width.toFloat(), rect.height.toFloat(),
        )
    }
}

private fun compressImages(pdf: PDDocument, resources: PDResources?, visited: MutableSet<Any>) {
    if (resources == null || !visited.add(resources.cosObject)) return
    for (name in resources.xObjectNames.toList()) {
        when (val obj = resources.getXObject(name)) {
            is PDFormXObject -> compressImages(pdf, obj.resources, visited)
            is PDImageXObject -> {
                if (obj.isStencil || obj.colorKeyMask != null || obj.mask != null || obj.softMask != null) continue
                if (obj.width.toLong() * obj.height !in 250_000L..12_000_000L) continue
                val image = obj.image ?: continue
                val candidate = JPEGFactory.createFromImage(pdf, toRgb(image), 0.68f)
                if (candidate.cosObject.getInt(COSName.LENGTH) < obj.cosObject.getInt(COSName.LENGTH)) {
                    resources.put(name, candidate)
                }
            }
        }
    }
}

private fun addFormField(pdf: PDDocument, pages: List<Int>, name: String, regionText: String) {
    require(pages.size == 1) { "Choose a single page for the new form field." }
    val fieldName = sharedWorkspace.validateFieldName(name)
    val region = sharedWorkspace.parsePercentRegion(regionText)
    val page = pdf.getPage(pages.single())
    require(page.rotation == 0) { "Choose an unrotated page for the form field." }
    val box = page.cropBox
    val form = pdf.documentCatalog.acroForm ?: PDAcroForm(pdf).also { pdf.documentCatalog.acroForm = it }
    require(form.getField(fieldName) == null) { "This form already has a field with that name." }
    val resources = form.defaultResources ?: PDResources().also { form.defaultResources = it }
    val fontName = resources.add(PDType1Font(Standard14Fonts.FontName.HELVETICA))
    val field = PDTextField(form).apply {
        partialName = fieldName
        defaultAppearance = "/${fontName.name} 11 Tf 0 g"
    }
    field.widgets.single().apply {
        this.page = page
        rectangle = PDRectangle(
            (box.lowerLeftX + box.width * region.left / 100.0).toFloat(),
            (box.lowerLeftY + box.height * (100.0 - region.bottom) / 100.0).toFloat(),
            (box.width * (region.right - region.left) / 100.0).toFloat(),
            (box.height * (region.bottom - region.top) / 100.0).toFloat(),
        )
        isPrinted = true
        page.annotations.add(this)
    }
    form.fields.add(field)
    field.setValue("")
}

private fun importPdfPage(destination: PDDocument, source: PDPage) {
    destination.importPage(source).apply {
        resources = source.resources
        annotations = source.annotations.map { annotation ->
            val dictionary = COSDictionary(annotation.cosObject)
            dictionary.removeItem(COSName.P)
            dictionary.removeItem(COSName.AA)
            if (annotation is PDAnnotationLink) {
                dictionary.removeItem(COSName.DEST)
                if (annotation.action is PDActionGoTo) dictionary.removeItem(COSName.A)
            }
            PDAnnotation.createAnnotation(dictionary)
        }
    }
}

private fun pageDisplayTransform(page: PDPage): Matrix {
    val box = page.cropBox
    val x = box.lowerLeftX
    val y = box.lowerLeftY
    return when (page.rotation) {
        90 -> Matrix(0f, 1f, -1f, 0f, x + box.width, y)
        180 -> Matrix(-1f, 0f, 0f, -1f, x + box.width, y + box.height)
        270 -> Matrix(0f, -1f, 1f, 0f, x, y + box.height)
        else -> Matrix.getTranslateInstance(x, y)
    }
}

private fun loadPdfDocument(file: File, password: String = "", allowEncrypted: Boolean = false): PDDocument {
    val doc = try {
        if (password.isEmpty()) Loader.loadPDF(file) else Loader.loadPDF(file, password)
    } catch (_: InvalidPasswordException) {
        throw IllegalArgumentException("Incorrect password or encrypted PDF.")
    }
    if (doc.isEncrypted && !allowEncrypted) {
        doc.close()
        throw IllegalArgumentException("Choose an unlocked PDF or enter its owner password.")
    }
    return doc
}
