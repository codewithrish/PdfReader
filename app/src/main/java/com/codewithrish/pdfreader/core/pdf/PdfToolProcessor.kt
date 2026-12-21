package com.codewithrish.pdfreader.core.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import com.codewithrish.pdfreader.R
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDOutputIntent
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

internal class PdfToolProcessor(private val context: Context) {
    suspend fun run(
        tool: PdfTool,
        inputs: List<Uri>,
        options: PdfToolOptions,
        output: File,
        mergePasswords: Map<Uri, String> = emptyMap(),
        searchableScan: Boolean = false,
    ): Unit =
        withContext(Dispatchers.IO) {
            require(inputs.size in tool.minimumFiles..tool.maximumFiles) {
                "Choose between ${tool.minimumFiles} and ${tool.maximumFiles} files."
            }
            when (tool) {
                PdfTool.MERGE -> merge(inputs, output, mergePasswords)
                PdfTool.IMAGE -> imagesToPdf(inputs, output)
                PdfTool.SCAN -> if (searchableScan) {
                    val scan = File.createTempFile("scan-pages-", ".pdf", output.parentFile)
                    try {
                        imagesToPdf(inputs, scan)
                        PDDocument.load(scan).use { makeSearchable(context, it, output, requireText = false) }
                    } finally {
                        scan.delete()
                    }
                } else imagesToPdf(inputs, output)
                PdfTool.TEXT -> open(inputs.single()).use {
                    writeTextPdf(it.readLimitedText(), output)
                }
                PdfTool.EXCEL, PdfTool.WORD, PdfTool.SLIDES -> officeToPdf(tool, inputs.single(), output)
                PdfTool.HTML -> error("Open the HTML print preview to save a PDF.")
                PdfTool.COMPARE -> compare(inputs, output)
                PdfTool.VISUAL_COMPARE -> load(inputs[0]).use { first ->
                    load(inputs[1]).use { second ->
                        require(!first.isEncrypted && !second.isEncrypted) { "Unlock both PDFs before comparing." }
                        writeVisualComparison(first, second, output)
                    }
                }
                else -> load(inputs.single(), options.inputPassword).use { pdf ->
                    require(pdf.numberOfPages > 0) { "The PDF contains no pages." }
                    if (tool == PdfTool.UNLOCK) {
                        require(pdf.isEncrypted) { "This PDF has no password protection." }
                        require(pdf.currentAccessPermission.isOwnerPermission) { "Enter the PDF password to unlock it." }
                    } else if (pdf.isEncrypted) {
                        require(pdf.currentAccessPermission.isOwnerPermission) {
                            "Enter the PDF password to create an unlocked copy."
                        }
                    }
                    if (pdf.isEncrypted) pdf.isAllSecurityToBeRemoved = true
                    processPdf(tool, pdf, options, output)
                    if (tool == PdfTool.COMPRESS && !pdf.isEncrypted) {
                        val originalSize = context.contentResolver.openAssetFileDescriptor(inputs.single(), "r")
                            ?.use { it.length } ?: -1
                        if (originalSize > 0 && originalSize <= output.length()) {
                            open(inputs.single()).use { input -> output.outputStream().use { input.copyTo(it) } }
                        }
                    }
                }
            }
        }

    suspend fun compressToTarget(uri: Uri, password: String, targetKb: Int, output: File) =
        withContext(Dispatchers.IO) {
            require(targetKb in 1..100_000)
            val targetBytes = targetKb * 1000L
            val original = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1
            if (original in 1..targetBytes) {
                load(uri, password).use { pdf ->
                    require(pdf.numberOfPages > 0) { "The PDF contains no pages." }
                }
                open(uri).use { input -> output.outputStream().use { input.copyTo(it) } }
                if (output.length() in 1..targetBytes) return@withContext
            }
            for ((quality, pixels, grayscale) in listOf(
                Triple(0.75f, 1800, false),
                Triple(0.58f, 1350, false),
                Triple(0.47f, 1000, false),
                Triple(0.36f, 720, false),
                Triple(0.30f, 720, true),
            )) {
                currentCoroutineContext().ensureActive()
                load(uri, password).use { pdf ->
                    require(pdf.numberOfPages > 0) { "The PDF contains no pages." }
                    require(!pdf.isEncrypted) { "Choose an unprotected PDF to shrink its images." }
                    val visited = mutableSetOf<Any>()
                    for (page in pdf.pages) {
                        currentCoroutineContext().ensureActive()
                        compressImages(pdf, page.resources, visited, quality, pixels, grayscale)
                    }
                    pdf.save(output)
                }
                if (output.length() in 1..targetBytes) return@withContext
            }
            throw IllegalArgumentException(context.getString(R.string.tools_target_miss, targetKb))
        }

    private suspend fun processPdf(tool: PdfTool, pdf: PDDocument, options: PdfToolOptions, output: File) {
        val visualPages = if (tool == PdfTool.ORGANIZE) options.pageOrganization?.outputPages else null
        val pages = if (visualPages != null) {
            require(visualPages.isNotEmpty() && visualPages.all {
                it.sourceIndex in 0 until pdf.numberOfPages &&
                    it.rotationDegrees in 0..270 && it.rotationDegrees % 90 == 0
            }) { context.getString(R.string.organize_pick_valid_pages) }
            visualPages.map(PdfPageEdit::sourceIndex)
        } else if (tool.usesPages) {
            require(!tool.requiresPages || options.pages.isNotBlank()) { "Enter the page numbers first." }
            parsePages(options.pages, pdf.numberOfPages, allowDuplicates = tool == PdfTool.ORGANIZE)
        } else emptyList()

        if (tool in setOf(PdfTool.SPLIT, PdfTool.EXTRACT, PdfTool.ORGANIZE)) {
            pdf.documentCatalog.acroForm?.flatten()
        }

        when (tool) {
            PdfTool.SPLIT -> ZipOutputStream(output.outputStream().buffered()).use { zip ->
                for (index in pages) {
                    currentCoroutineContext().ensureActive()
                    zip.putNextEntry(ZipEntry("page-${index + 1}.pdf"))
                    newDocument().use { result ->
                        importPage(result, pdf.getPage(index))
                        result.save(object : FilterOutputStream(zip) {
                            override fun close() = flush()
                        })
                    }
                    zip.closeEntry()
                }
            }
            PdfTool.EXTRACT, PdfTool.ORGANIZE -> newDocument().use { result ->
                for ((position, index) in pages.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val page = importPage(result, pdf.getPage(index))
                    val extraRotation = visualPages?.get(position)?.rotationDegrees ?: 0
                    if (extraRotation != 0) page.rotation = (page.rotation + extraRotation) % 360
                }
                result.save(output)
            }
            PdfTool.DELETE -> {
                require(pages.size < pdf.numberOfPages) { "Keep at least one page in the PDF." }
                pages.sortedDescending().forEach(pdf::removePage)
                pdf.save(output)
            }
            PdfTool.ROTATE -> {
                require(options.angle in listOf(90, 180, 270)) { "Choose a valid rotation." }
                pages.forEach { index ->
                    pdf.getPage(index).apply { rotation = (rotation + options.angle) % 360 }
                }
                pdf.save(output)
            }
            PdfTool.NUMBER, PdfTool.WATERMARK, PdfTool.ADD_TEXT, PdfTool.SIGN -> {
                val hasDrawnSignature = tool == PdfTool.SIGN && !options.signatureImagePath.isNullOrBlank()
                if (tool.acceptsText && !hasDrawnSignature) {
                    require(options.text.isNotBlank() && options.text.length <= 200 && '\n' !in options.text) {
                        "Enter a single line of up to 200 characters."
                    }
                }
                pages.forEach { index ->
                    currentCoroutineContext().ensureActive()
                    val page = pdf.getPage(index)
                    when {
                        tool == PdfTool.WATERMARK -> stampWatermark(pdf, page, options)
                        hasDrawnSignature -> stampSignatureImage(pdf, page, options.signatureImagePath!!, options.position)
                        else -> stamp(
                            pdf, page,
                            if (tool == PdfTool.NUMBER) "${index + 1}" else options.text,
                            options.position,
                            watermark = false,
                            signature = tool == PdfTool.SIGN,
                        )
                    }
                }
                pdf.save(output)
            }
            PdfTool.CROP -> {
                val (left, top, right, bottom) = parseFourNumbers(options.margins)
                require(listOf(left, top, right, bottom).all { it >= 0 }) { "Margins must be zero or greater." }
                pages.forEach { index ->
                    val page = pdf.getPage(index)
                    val box = page.cropBox
                    require(left + right < box.width && top + bottom < box.height) {
                        "Margins leave no visible area on page ${index + 1}."
                    }
                    page.cropBox = PDRectangle(box.lowerLeftX + left, box.lowerLeftY + bottom,
                        box.width - left - right, box.height - top - bottom)
                }
                pdf.save(output)
            }
            PdfTool.FORM -> {
                val form = requireNotNull(pdf.documentCatalog.acroForm) { "This PDF has no interactive form." }
                val entries = options.text.lineSequence().filter { it.isNotBlank() }.toList()
                require(entries.isNotEmpty()) { "Enter one field=value pair per line." }
                entries.forEach { entry ->
                    val divider = entry.indexOf('=')
                    require(divider > 0) { "Use field=value on each line." }
                    val name = entry.substring(0, divider).trim()
                    val field = requireNotNull(form.getField(name)) { "Unknown form field: ${name.take(120)}." }
                    require(!field.isReadOnly) { "The field ${name.take(120)} is read-only." }
                    field.setValue(entry.substring(divider + 1))
                }
                pdf.save(output)
            }
            PdfTool.ADD_FIELD -> {
                addFormField(pdf, pages, options.text, options.region)
                pdf.save(output)
            }
            PdfTool.ARCHIVE -> archive(pdf, output)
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
            PdfTool.OCR -> makeSearchable(context, pdf, output)
            PdfTool.SUMMARY -> output.writeText(summarize(extractTextPages(pdf).joinToString("\n")))
            PdfTool.TRANSLATE -> writeTextPdf(
                translatePages(extractTextPages(pdf), options.sourceLanguage, options.targetLanguage),
                output,
            )
            PdfTool.JPG -> exportImages(pdf, pages, output)
            PdfTool.REDACT -> redact(pdf, pages.toSet(), options.region, output)
            PdfTool.COMPRESS -> {
                val visited = mutableSetOf<Any>()
                for (page in pdf.pages) {
                    currentCoroutineContext().ensureActive()
                    compressImages(pdf, page.resources, visited)
                }
                pdf.save(output)
            }
            PdfTool.TEXT_EXPORT, PdfTool.MARKDOWN, PdfTool.DOCX, PdfTool.XLSX ->
                exportText(tool, pdf, output)
            PdfTool.PPTX -> writePowerPoint(pdf, output)
            else -> error("This tool does not accept PDF input.")
        }
    }

    suspend fun findPage(uri: Uri, password: String, term: String, start: Int): Int? = withContext(Dispatchers.IO) {
        val query = normalizePdfSearchText(term)
        if (query.isBlank()) return@withContext null
        load(uri, password).use { document ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (offset in 0 until document.numberOfPages) {
                currentCoroutineContext().ensureActive()
                val target = (start + offset) % document.numberOfPages
                stripper.startPage = target + 1
                stripper.endPage = target + 1
                if (normalizePdfSearchText(stripper.getText(document)).contains(query, ignoreCase = true)) {
                    return@withContext target
                }
            }
            null
        }
    }

    suspend fun inspect(uri: Uri, password: String): PdfInspection = withContext(Dispatchers.IO) {
        load(uri, password).use { pdf ->
            PdfInspection(
                pdf.numberOfPages,
                pdf.documentCatalog.acroForm?.fieldTree?.map { it.fullyQualifiedName }.orEmpty(),
                encrypted = pdf.isEncrypted,
            )
        }
    }

    private suspend fun runWorkflow(pdf: PDDocument, options: PdfToolOptions, output: File) {
        val allowed = setOf(PdfTool.ROTATE, PdfTool.NUMBER, PdfTool.WATERMARK, PdfTool.COMPRESS, PdfTool.PROTECT)
        require(options.workflow.size >= 2 && options.workflow.all { it in allowed } &&
            options.workflow.distinct().size == options.workflow.size) { "Select at least two different workflow steps." }
        val steps = options.workflow.filterNot { it == PdfTool.PROTECT } + options.workflow.filter { it == PdfTool.PROTECT }
        val intermediate = mutableListOf<File>()
        var current = pdf
        try {
            for ((index, step) in steps.withIndex()) {
                currentCoroutineContext().ensureActive()
                val finalStep = index == steps.lastIndex
                val file = if (finalStep) output else File.createTempFile("workflow-", ".pdf", context.cacheDir)
                    .also(intermediate::add)
                processPdf(step, current, options, file)
                if (!finalStep) {
                    if (current !== pdf) current.close()
                    current = PDDocument.load(file, scratchSettings())
                }
            }
        } finally {
            if (current !== pdf) current.close()
            intermediate.forEach { it.delete() }
        }
    }

    private fun open(uri: Uri): InputStream =
        requireNotNull(context.contentResolver.openInputStream(uri)) { "Cannot open the selected file." }

    private fun load(uri: Uri, password: String = ""): PDDocument =
        open(uri).use { PDDocument.load(it, password, scratchSettings()) }

    private fun scratchSettings() = MemoryUsageSetting.setupMixed(16L * 1024 * 1024)
        .setTempDir(context.cacheDir)

    private fun newDocument() = PDDocument(scratchSettings())

    suspend fun inspectMergeInput(uri: Uri, password: String = ""): Int = withContext(Dispatchers.IO) {
        openMergeInput(uri, password).use { it.numberOfPages }
    }

    private fun openMergeInput(uri: Uri, password: String): PDDocument {
        val source = try {
            load(uri, password)
        } catch (incorrect: InvalidPasswordException) {
            throw MergeInputException(uri, MergeInputIssue.PASSWORD, incorrect)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw MergeInputException(uri, MergeInputIssue.UNAVAILABLE, error)
        }
        try {
            val permission = source.currentAccessPermission
            if (source.isEncrypted && !permission.isOwnerPermission && !permission.canAssembleDocument()) {
                throw MergeInputException(uri, MergeInputIssue.OWNER_PASSWORD)
            }
            if (source.numberOfPages == 0) throw MergeInputException(uri, MergeInputIssue.UNAVAILABLE)
            return source
        } catch (error: Exception) {
            source.close()
            throw error
        }
    }

    private suspend fun merge(inputs: List<Uri>, output: File, passwords: Map<Uri, String>) {
        val merger = PDFMergerUtility()
        newDocument().use { result ->
            for (uri in inputs) {
                currentCoroutineContext().ensureActive()
                openMergeInput(uri, passwords[uri].orEmpty()).use { source ->
                    try {
                        merger.appendDocument(result, source)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (invalid: Exception) {
                        throw MergeInputException(uri, MergeInputIssue.UNAVAILABLE, invalid)
                    }
                }
            }
            result.save(output)
        }
    }

    private suspend fun imagesToPdf(inputs: List<Uri>, output: File) {
        newDocument().use { result ->
            for (uri in inputs) {
                currentCoroutineContext().ensureActive()
                val bitmap = decodeImage(uri)
                try {
                    val size = if (bitmap.width > bitmap.height) {
                        PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                    } else PDRectangle.A4
                    addImagePage(result, bitmap, size, 24f, bitmap.hasAlpha())
                } finally {
                    bitmap.recycle()
                }
            }
            result.save(output)
        }
    }

    private fun decodeImage(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val scale = min(1f, 2400f / max(width, height))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSize(max(1, (width * scale).toInt()), max(1, (height * scale).toInt()))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image format." }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
        return open(uri).use {
            requireNotNull(BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })) {
                "Cannot decode the selected image."
            }
        }
    }

    private suspend fun officeToPdf(tool: PdfTool, uri: Uri, output: File) {
        val text = readOffice(tool, uri)
        currentCoroutineContext().ensureActive()
        writeTextPdf(text, output, landscape = tool == PdfTool.EXCEL || tool == PdfTool.SLIDES)
    }

    internal suspend fun readOffice(tool: PdfTool, uri: Uri, filename: String = ""): String =
        withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(uri)
            if (tool == PdfTool.EXCEL && (filename.endsWith(".csv", true) ||
                mime in setOf("text/csv", "application/csv", "text/comma-separated-values"))) {
                return@withContext open(uri).use { csvToText(it.readLimitedText()) }
            }
            val source = File.createTempFile("office-", ".data", context.cacheDir)
            try {
                open(uri).use { input ->
                    source.outputStream().use { destination -> input.copyBounded(destination, 100L * 1024 * 1024) }
                }
                val legacy = source.inputStream().use { it.read() } == 0xD0
                when {
                    tool == PdfTool.EXCEL && legacy -> readLegacyWorkbook(source)
                    tool == PdfTool.WORD && legacy -> readLegacyWord(source)
                    tool == PdfTool.SLIDES && legacy -> readLegacySlides(source)
                    else -> readOfficeText(tool, source)
                }
            } finally {
                source.delete()
            }
        }

    internal suspend fun readBook(uri: Uri): String = withContext(Dispatchers.IO) {
        val source = File.createTempFile("book-", ".epub", context.cacheDir)
        try {
            open(uri).use { input ->
                source.outputStream().use { destination -> input.copyBounded(destination, 100L * 1024 * 1024) }
            }
            readEpub(source)
        } finally {
            source.delete()
        }
    }

    suspend fun preview(uri: Uri, password: String, index: Int, maxSidePx: Float = 760f): Bitmap = withContext(Dispatchers.IO) {
        load(uri, password).use { pdf ->
            require(index in 0 until pdf.numberOfPages) { "That page does not exist." }
            val box = pdf.getPage(index).cropBox
            require(box.width > 0 && box.height > 0) { "This page cannot be displayed." }
            PDFRenderer(pdf).apply { isSubsamplingAllowed = maxSidePx < 760f }
                .renderImage(index, min(1f, maxSidePx / max(box.width, box.height)))
        }
    }

    private suspend fun archive(pdf: PDDocument, output: File) {
        val renderer = PDFRenderer(pdf)
        newDocument().use { result ->
            result.version = 1.4f
            // sRGB-v2-magic is CC0-1.0: https://github.com/saucecontrol/Compact-ICC-Profiles
            context.resources.openRawResource(R.raw.srgb_v2).use { profile ->
                val intent = PDOutputIntent(result, profile).apply {
                    info = "sRGB"
                    outputCondition = "sRGB"
                    outputConditionIdentifier = "sRGB IEC61966-2.1"
                    registryName = "http://www.color.org"
                }
                result.documentCatalog.addOutputIntent(intent)
            }
            result.documentCatalog.metadata = PDMetadata(result).apply {
                importXMPMetadata("""<?xpacket begin="﻿" id="W5M0MpCehiHzreSzNTczkc9d"?>
                    <x:xmpmeta xmlns:x="adobe:ns:meta/">
                      <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                        <rdf:Description rdf:about="" xmlns:pdfaid="http://www.aiim.org/pdfa/ns/id/">
                          <pdfaid:part>1</pdfaid:part><pdfaid:conformance>B</pdfaid:conformance>
                        </rdf:Description>
                      </rdf:RDF>
                    </x:xmpmeta>
                    <?xpacket end="w"?>""".trimIndent().toByteArray())
            }
            for (index in 0 until pdf.numberOfPages) {
                currentCoroutineContext().ensureActive()
                val bitmap = renderPage(renderer, pdf, index)
                try {
                    val page = pdf.getPage(index)
                    val box = page.cropBox
                    val size = if (page.rotation % 180 != 0) PDRectangle(box.height, box.width) else PDRectangle(box.width, box.height)
                    bitmap.setHasAlpha(false)
                    addImagePage(result, bitmap, size, 0f, false)
                } finally {
                    bitmap.recycle()
                }
            }
            result.save(output)
        }
    }

    private suspend fun exportImages(pdf: PDDocument, pages: List<Int>, output: File) {
        val renderer = PDFRenderer(pdf)
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            for (index in pages) {
                currentCoroutineContext().ensureActive()
                val bitmap = renderPage(renderer, pdf, index)
                try {
                    zip.putNextEntry(ZipEntry("page-${index + 1}.jpg"))
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, zip)) { "Cannot encode page ${index + 1}." }
                    zip.closeEntry()
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private suspend fun redact(pdf: PDDocument, pages: Set<Int>, region: String, output: File) {
        val (left, top, right, bottom) = parsePercentRegion(region)
        val renderer = PDFRenderer(pdf)
        newDocument().use { result ->
            for (index in 0 until pdf.numberOfPages) {
                currentCoroutineContext().ensureActive()
                val bitmap = renderPage(renderer, pdf, index)
                try {
                    if (index in pages) {
                        Canvas(bitmap).drawRect(
                            kotlin.math.floor(bitmap.width * left / 100),
                            kotlin.math.floor(bitmap.height * top / 100),
                            ceil(bitmap.width * right / 100),
                            ceil(bitmap.height * bottom / 100),
                            Paint().apply { color = Color.BLACK },
                        )
                    }
                    val box = pdf.getPage(index).cropBox
                    val rotated = pdf.getPage(index).rotation % 180 != 0
                    val size = if (rotated) PDRectangle(box.height, box.width) else PDRectangle(box.width, box.height)
                    addImagePage(result, bitmap, size, 0f, true)
                } finally {
                    bitmap.recycle()
                }
            }
            result.save(output)
        }
    }

    private suspend fun exportText(tool: PdfTool, pdf: PDDocument, output: File) {
        val text = extractTextPages(pdf)
        require(text.any(String::isNotBlank)) { "No selectable text found. This PDF may be a scan." }
        when (tool) {
            PdfTool.DOCX -> writeWord(text, output)
            PdfTool.XLSX -> writeExcel(text, output)
            PdfTool.MARKDOWN -> output.writeText(text.mapIndexed { i, page -> "## Page ${i + 1}\n\n$page" }.joinToString("\n\n"))
            else -> output.writeText(text.joinToString("\n\n"))
        }
    }

    private suspend fun compare(inputs: List<Uri>, output: File) {
        val (first, second) = inputs.map { uri ->
            load(uri).use {
                require(!it.isEncrypted) { "Unlock password-protected PDFs before comparing." }
                extractTextPages(it)
            }
        }
        require((first + second).any(String::isNotBlank)) { "Neither PDF contains selectable text." }
        output.bufferedWriter().use { writer ->
            writer.appendLine("PDF text comparison")
            writer.appendLine("First file: ${first.size} pages. Second file: ${second.size} pages.")
            for (page in 0 until max(first.size, second.size)) {
                val before = first.getOrNull(page)
                val after = second.getOrNull(page)
                if (before != after) {
                    writer.appendLine("\nPage ${page + 1}")
                    writer.appendLine("First file:\n${before ?: "(no page)"}")
                    writer.appendLine("Second file:\n${after ?: "(no page)"}")
                }
            }
            if (first == second) writer.appendLine("Extracted text is equal on every page.")
        }
    }
}

internal enum class MergeInputIssue { PASSWORD, OWNER_PASSWORD, UNAVAILABLE }

internal class MergeInputException(
    val uri: Uri,
    val issue: MergeInputIssue,
    cause: Throwable? = null,
) : java.io.IOException("An input PDF could not be included in the merge.", cause)

internal data class PdfInspection(val pageCount: Int, val fields: List<String>, val encrypted: Boolean)

private fun parseFourNumbers(text: String): List<Float> {
    val values = text.split(',').map { it.trim().toFloatOrNull() }
    require(values.size == 4 && values.all { it != null && it.isFinite() }) { "Enter four numbers separated by commas." }
    return values.filterNotNull()
}

private fun importPage(destination: PDDocument, source: PDPage): PDPage =
    destination.importPage(source).apply {
        resources = source.resources
        // Page backlinks and internal destinations can otherwise copy omitted pages into the result.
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

internal fun renderPage(renderer: PDFRenderer, pdf: PDDocument, index: Int): Bitmap {
    val page = pdf.getPage(index).cropBox
    require(page.width > 0 && page.height > 0 && page.width.isFinite() && page.height.isFinite()) {
        "Invalid page dimensions on page ${index + 1}."
    }
    return renderer.renderImage(index, min(2f, 2200f / max(page.width, page.height)))
}

private fun addImagePage(pdf: PDDocument, bitmap: Bitmap, size: PDRectangle, margin: Float, lossless: Boolean) {
    val page = PDPage(size)
    pdf.addPage(page)
    val image = if (lossless) LosslessFactory.createFromImage(pdf, bitmap) else JPEGFactory.createFromImage(pdf, bitmap, 0.92f)
    val scale = min((size.width - 2 * margin) / bitmap.width, (size.height - 2 * margin) / bitmap.height)
    val width = bitmap.width * scale
    val height = bitmap.height * scale
    PDPageContentStream(pdf, page).use {
        it.drawImage(image, (size.width - width) / 2, (size.height - height) / 2, width, height)
    }
}

private fun stamp(
    pdf: PDDocument, page: PDPage, text: String, position: StampPosition, watermark: Boolean, signature: Boolean,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (watermark) Color.argb(96, 110, 45, 45) else Color.BLACK
        textSize = if (watermark) 72f else 48f
        typeface = android.graphics.Typeface.create(
            if (signature) "cursive" else "sans-serif",
            if (watermark) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL,
        )
    }
    val bitmap = Bitmap.createBitmap(ceil(paint.measureText(text)).toInt().coerceAtLeast(1) + 8, 100, Bitmap.Config.ARGB_8888)
    try {
        Canvas(bitmap).drawText(text, 4f, 72f, paint)
        val box = page.cropBox
        val rotated = page.rotation % 180 != 0
        val visibleWidth = if (rotated) box.height else box.width
        val visibleHeight = if (rotated) box.width else box.height
        val margin = min(18f, min(visibleWidth, visibleHeight) / 8)
        val height = min(if (watermark) 64f else 32f, visibleHeight - 2 * margin)
        val width = min(visibleWidth - 2 * margin, height * bitmap.width / bitmap.height)
        val actualHeight = width * bitmap.height / bitmap.width
        val x = when (position) {
            StampPosition.TOP_LEFT, StampPosition.BOTTOM_LEFT -> margin
            StampPosition.TOP_RIGHT, StampPosition.BOTTOM_RIGHT -> visibleWidth - margin - width
            else -> (visibleWidth - width) / 2
        }
        val y = when (position) {
            StampPosition.TOP_LEFT, StampPosition.TOP_CENTER, StampPosition.TOP_RIGHT -> visibleHeight - margin - actualHeight
            StampPosition.CENTER -> (visibleHeight - actualHeight) / 2
            else -> margin
        }
        PDPageContentStream(pdf, page, AppendMode.APPEND, true, true).use { stream ->
            stream.transform(pageDisplayTransform(page))
            stream.drawImage(LosslessFactory.createFromImage(pdf, bitmap), x, y, width, actualHeight)
            if (signature) {
                val encodable = runCatching {
                    val font = PDType1Font.HELVETICA
                    val fontSize = (actualHeight * 0.55f).coerceAtLeast(1f)
                    val glyphWidth = font.getStringWidth(text) * fontSize / 1000f
                    if (glyphWidth > 0f) Triple(font, fontSize, glyphWidth) else null
                }.getOrNull()
                if (encodable != null) {
                    val (font, fontSize, glyphWidth) = encodable
                    stream.beginText()
                    stream.setRenderingMode(com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode.NEITHER)
                    stream.setFont(font, fontSize)
                    stream.setHorizontalScaling((100f * width / glyphWidth).coerceIn(10f, 1000f))
                    stream.newLineAtOffset(x, y + actualHeight * 0.25f)
                    stream.showText(text)
                    stream.endText()
                }
            }
        }
    } finally {
        bitmap.recycle()
    }
}

private fun stampWatermark(pdf: PDDocument, page: PDPage, options: PdfToolOptions) {
    val text = options.text.trim()
    require(text.isNotEmpty()) { "Enter watermark text." }
    val alpha = (options.watermarkOpacity.coerceIn(0.08f, 0.90f) * 255).toInt()
    val base = options.watermarkColorArgb
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
        textSize = options.watermarkSize.coerceIn(16, 120).toFloat() * 1.4f
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    }
    val box = page.cropBox
    val rotated = page.rotation % 180 != 0
    val visibleWidth = if (rotated) box.height else box.width
    val visibleHeight = if (rotated) box.width else box.height

    val scale = 2f
    val bmpW = (visibleWidth * scale).toInt().coerceIn(200, 1800)
    val bmpH = (visibleHeight * scale).toInt().coerceIn(200, 2200)
    val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        val textW = paint.measureText(text).coerceAtLeast(10f)
        paint.textSize *= (scale / 1.4f)
        val scaledTextW = paint.measureText(text).coerceAtLeast(10f)
        val angle = options.watermarkAngle.toFloat()
        when (options.watermarkStyle) {
            WatermarkStyle.DIAGONAL -> {
                canvas.save()
                canvas.translate(bmpW / 2f, bmpH / 2f)
                canvas.rotate(angle)
                canvas.drawText(text, -scaledTextW / 2f, paint.textSize / 3f, paint)
                canvas.restore()
            }
            WatermarkStyle.CENTER -> {
                canvas.save()
                canvas.translate(bmpW / 2f, bmpH / 2f)
                canvas.rotate(angle)
                canvas.drawText(text, -scaledTextW / 2f, paint.textSize / 3f, paint)
                canvas.restore()
            }
            WatermarkStyle.TILED -> {
                val stepX = max(scaledTextW * 1.45f, bmpW / 3f)
                val stepY = max(paint.textSize * 3.4f, bmpH / 5f)
                var y = -stepY
                while (y < bmpH + stepY) {
                    var x = -stepX
                    while (x < bmpW + stepX) {
                        canvas.save()
                        canvas.translate(x, y)
                        canvas.rotate(angle)
                        canvas.drawText(text, -scaledTextW / 2f, 0f, paint)
                        canvas.restore()
                        x += stepX
                    }
                    y += stepY
                }
            }
            WatermarkStyle.TOP_BANNER -> {
                canvas.save()
                canvas.translate(bmpW / 2f, bmpH * 0.12f)
                canvas.rotate(angle)
                val metrics = paint.fontMetrics
                canvas.drawText(text, -scaledTextW / 2f, -(metrics.ascent + metrics.descent) / 2f, paint)
                canvas.restore()
            }
            WatermarkStyle.BOTTOM_STAMP -> {
                canvas.save()
                canvas.translate(bmpW / 2f, bmpH * 0.88f)
                canvas.rotate(angle)
                val metrics = paint.fontMetrics
                canvas.drawText(text, -scaledTextW / 2f, -(metrics.ascent + metrics.descent) / 2f, paint)
                canvas.restore()
            }
        }
        // Keep textW used for readability
        if (textW > 0f) {
            PDPageContentStream(pdf, page, AppendMode.APPEND, true, true).use { stream ->
                stream.transform(pageDisplayTransform(page))
                stream.drawImage(LosslessFactory.createFromImage(pdf, bitmap), 0f, 0f, visibleWidth, visibleHeight)
            }
        }
    } finally {
        bitmap.recycle()
    }
}

private fun stampSignatureImage(
    pdf: PDDocument,
    page: PDPage,
    imagePath: String,
    position: StampPosition,
) {
    val file = File(imagePath)
    require(file.isFile) { "Saved signature file is unavailable. Draw and save it again." }
    val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "Could not read saved signature." }
    try {
        val box = page.cropBox
        val rotated = page.rotation % 180 != 0
        val visibleWidth = if (rotated) box.height else box.width
        val visibleHeight = if (rotated) box.width else box.height
        val margin = min(22f, min(visibleWidth, visibleHeight) / 8f)
        val targetW = min(180f, visibleWidth * 0.38f)
        val aspect = bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)
        val targetH = (targetW * aspect).coerceIn(28f, visibleHeight * 0.2f)
        val x = when (position) {
            StampPosition.TOP_LEFT, StampPosition.BOTTOM_LEFT -> margin
            StampPosition.TOP_RIGHT, StampPosition.BOTTOM_RIGHT -> visibleWidth - margin - targetW
            else -> (visibleWidth - targetW) / 2f
        }
        val y = when (position) {
            StampPosition.TOP_LEFT, StampPosition.TOP_CENTER, StampPosition.TOP_RIGHT -> visibleHeight - margin - targetH
            StampPosition.CENTER -> (visibleHeight - targetH) / 2f
            else -> margin
        }
        PDPageContentStream(pdf, page, AppendMode.APPEND, true, true).use { stream ->
            stream.transform(pageDisplayTransform(page))
            stream.drawImage(LosslessFactory.createFromImage(pdf, bitmap), x, y, targetW, targetH)
        }
    } finally {
        bitmap.recycle()
    }
}

private fun compressImages(
    pdf: PDDocument,
    resources: PDResources?,
    visited: MutableSet<Any>,
    quality: Float = .68f,
    maxPixels: Int = Int.MAX_VALUE,
    grayscale: Boolean = false,
) {
    if (resources == null || !visited.add(resources.cosObject)) return
    for (name in resources.xObjectNames.toList()) {
        when (val image = resources.getXObject(name)) {
            is PDFormXObject -> compressImages(pdf, image.resources, visited, quality, maxPixels, grayscale)
            is PDImageXObject -> {
                if (image.isStencil || image.colorKeyMask != null || image.mask != null || image.softMask != null) continue
                if (image.width.toLong() * image.height !in 250_000L..12_000_000L) continue
                val bitmap = image.image ?: continue
                val longest = max(bitmap.width, bitmap.height)
                val scaled = if (longest > maxPixels) {
                    val scale = maxPixels.toDouble() / longest
                    Bitmap.createScaledBitmap(bitmap, max(1, (bitmap.width * scale).toInt()), max(1, (bitmap.height * scale).toInt()), true)
                } else bitmap.copy(Bitmap.Config.ARGB_8888, grayscale) ?: continue
                val opaque = if (grayscale) {
                    val gray = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                    val paint = android.graphics.Paint().apply {
                        colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
                    }
                    android.graphics.Canvas(gray).drawBitmap(scaled, 0f, 0f, paint)
                    scaled.recycle()
                    gray
                } else scaled
                val candidate = try {
                    opaque.setHasAlpha(false)
                    JPEGFactory.createFromImage(pdf, opaque, quality)
                } finally {
                    opaque.recycle()
                }
                if (candidate.cosObject.getInt(COSName.LENGTH) < image.cosObject.getInt(COSName.LENGTH)) {
                    resources.put(name, candidate)
                }
            }
        }
    }
}

internal suspend fun extractTextPages(pdf: PDDocument): List<String> {
    val stripper = PDFTextStripper().apply { sortByPosition = true }
    var length = 0L
    return (1..pdf.numberOfPages).map { page ->
        currentCoroutineContext().ensureActive()
        stripper.startPage = page
        stripper.endPage = page
        stripper.getText(pdf).trim().also {
            length += it.length
            require(length <= 5_000_000) { "The extracted text is too large to export on this device." }
        }
    }
}


internal fun pageDisplayTransform(page: PDPage): Matrix {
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


internal fun parsePercentRegion(region: String): List<Float> {
    val (left, top, right, bottom) = parseFourNumbers(region)
    require(left >= 0 && top >= 0 && right <= 100 && bottom <= 100 && left < right && top < bottom) {
        "Enter a rectangle in percentages from the top left. The right and bottom edges must be larger."
    }
    return listOf(left, top, right, bottom)
}

private fun addFormField(pdf: PDDocument, pages: List<Int>, name: String, region: String) {
    require(pages.size == 1) { "Choose a single page for the new form field." }
    val fieldName = name.trim()
    require(fieldName.isNotEmpty() && fieldName.length <= 80 && '.' !in fieldName) {
        "Enter a field name up to 80 characters without periods."
    }
    val (left, top, right, bottom) = parsePercentRegion(region)
    val page = pdf.getPage(pages.single())
    require(page.rotation == 0) { "Choose an unrotated page for the form field." }
    val box = page.cropBox
    val form = pdf.documentCatalog.acroForm ?: PDAcroForm(pdf).also { pdf.documentCatalog.acroForm = it }
    require(form.getField(fieldName) == null) { "This form already has a field with that name." }
    val resources = form.defaultResources ?: PDResources().also { form.defaultResources = it }
    val font = resources.add(PDType1Font.HELVETICA)
    val field = PDTextField(form).apply {
        partialName = fieldName
        defaultAppearance = "/${font.name} 11 Tf 0 g"
    }
    field.widgets.single().apply {
        this.page = page
        rectangle = PDRectangle(
            box.lowerLeftX + box.width * left / 100,
            box.lowerLeftY + box.height * (100 - bottom) / 100,
            box.width * (right - left) / 100,
            box.height * (bottom - top) / 100,
        )
        isPrinted = true
        page.annotations.add(this)
    }
    form.fields.add(field)
    field.setValue("")
}
