package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.multiplatform.OfficeText
import com.codewithrish.pdfreader.multiplatform.PdfWorkspace
import com.codewithrish.pdfreader.multiplatform.PdfWorkspaceTool
import com.codewithrish.pdfreader.multiplatform.wrapTextLine
import kotlin.js.Promise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch

@JsModule("@cantoo/pdf-lib")
@JsNonModule
private external object PdfLibrary {
    val PDFDocument: dynamic
    val StandardFonts: dynamic
    fun degrees(angle: Int): dynamic
    fun rgb(r: Double, g: Double, b: Double): dynamic
}

internal external val document: dynamic
internal external val URL: dynamic

internal val pdfWorkspace = PdfWorkspace()
internal val officeHelper = OfficeText()

private var currentToolRef: PdfWorkspaceTool? = null
private val selectedToolFiles = mutableListOf<dynamic>()
private val selectedWorkflow = mutableListOf<String>()
private var toolPreviewPdf: dynamic = null
private var toolPreviewPage = 1
private var toolPreviewTotal = 0
private var toolResultUrl: String? = null
private var onToolPinToggled: ((String) -> List<String>)? = null
private var getPinnedTools: (() -> List<String>)? = null
private var onToolOpened: ((String) -> Unit)? = null

fun main() {
    val scope = MainScope()
    element("tools-search").placeholder = "Search ${pdfWorkspace.tools.size} PDF & Office tools"
    val posSelect = element("tool-position")
    pdfWorkspace.stampPositions.forEach { pos ->
        val opt = document.createElement("option")
        opt.value = pos.id
        opt.textContent = pos.label
        posSelect.appendChild(opt)
    }
    element("tool-back").onclick = {
        element("tool-workbench").hidden = true
        element("tools-directory").hidden = false
        clearToolResult()
        destroyPreviewPdf()
    }
    element("tools-search").oninput = { renderToolsDirectory() }
    element("tool-pin-btn").onclick = {
        val tool = currentToolRef
        if (tool != null) {
            val pinned = onToolPinToggled?.invoke(tool.id).orEmpty()
            element("tool-pin-btn").textContent = if (tool.id in pinned) "Unpin" else "Pin"
            renderToolsDirectory()
        }
    }
    element("files").onchange = {
        val picker = element("files")
        val count = picker.files.length as Int
        val tool = currentToolRef
        if (tool != null && !tool.multipleFiles) selectedToolFiles.clear()
        for (i in 0 until count) selectedToolFiles.add(picker.files.item(i))
        picker.value = ""
        clearToolResult()
        destroyPreviewPdf()
        refreshToolForm()
        if (tool?.id == PdfTool.HTML.name && selectedToolFiles.isNotEmpty()) loadLocalHtmlPreview(scope)
    }
    element("camera-file").onchange = {
        val picker = element("camera-file")
        val count = picker.files.length as Int
        for (i in 0 until count) selectedToolFiles.add(picker.files.item(i))
        picker.value = ""
        clearToolResult()
        refreshToolForm()
    }
    element("pages").oninput = { clearToolResult() }
    element("angle").onchange = { clearToolResult() }
    element("tool-region").oninput = { drawRegionOverlay(scope) }
    element("html-print-btn").onclick = {
        val frame = element("html-frame")
        runCatching { frame.contentWindow.focus(); frame.contentWindow.print() }
            .onFailure { element("status").textContent = "Use your browser's Print → Save as PDF." }
    }
    element("form-inspect-btn").onclick = {
        if (selectedToolFiles.isNotEmpty()) scope.launch {
            runCatching {
                val bytes = (selectedToolFiles.first().arrayBuffer() as Promise<dynamic>).await()
                val doc = (PdfLibrary.PDFDocument.load(bytes) as Promise<dynamic>).await()
                val fields = doc.getForm().getFields() as Array<dynamic>
                val names = fields.map { it.getName() as String }
                element("status").textContent = if (names.isEmpty()) "No form fields found." else "Fields: ${names.joinToString()}"
            }.onFailure {
                element("status").textContent = "Could not inspect interactive form fields."
            }
        }
    }
    element("tool-preview-page").onclick = { loadPreviewPage(scope, 1) }
    element("tool-prev-page").onclick = { if (toolPreviewPage > 1) loadPreviewPage(scope, toolPreviewPage - 1) }
    element("tool-next-page").onclick = { if (toolPreviewPage < toolPreviewTotal) loadPreviewPage(scope, toolPreviewPage + 1) }

    element("tool-form").onsubmit = { event: dynamic ->
        event.preventDefault()
        val tool = currentToolRef
        if (tool != null) executeTool(scope, tool)
        false
    }

    renderToolsDirectory()
    startPersonalWorkspace(
        onBindTools = { pinnedProvider, togglePin, onOpen ->
            getPinnedTools = pinnedProvider
            onToolPinToggled = togglePin
            onToolOpened = onOpen
            renderToolsDirectory()
        },
        onLaunchToolWithFiles = { toolId, files ->
            openToolWorkbench(toolId, files)
        },
    )
}

internal fun renderToolsDirectory() {
    val container = element("tools-groups")
    container.replaceChildren()
    val pinned = getPinnedTools?.invoke().orEmpty()
    val matches = pdfWorkspace.searchTools(element("tools-search").value as String)
    if (matches.isEmpty()) {
        val empty = document.createElement("p")
        empty.className = "muted"
        empty.textContent = "No tools match your search."
        container.appendChild(empty)
        return
    }
    val pinnedItems = matches.filter { it.id in pinned }
    if (pinnedItems.isNotEmpty()) appendToolGroup(container, "Pinned tools", pinnedItems, pinned)
    pdfWorkspace.groups.forEach { groupName ->
        val groupItems = matches.filter { it.groupLabel == groupName && it.id !in pinned }
        if (groupItems.isNotEmpty()) appendToolGroup(container, groupName, groupItems, pinned)
    }
}

private fun appendToolGroup(container: dynamic, title: String, tools: List<PdfWorkspaceTool>, pinned: List<String>) {
    val section = document.createElement("section")
    section.className = "stack-sm"
    val heading = document.createElement("h2")
    heading.textContent = title
    section.appendChild(heading)
    val grid = document.createElement("div")
    grid.className = "card-grid"
    tools.forEach { tool ->
        val card = document.createElement("article")
        card.className = "card"
        val name = document.createElement("strong")
        name.textContent = tool.label
        card.appendChild(name)
        val desc = document.createElement("p")
        desc.className = "muted"
        desc.textContent = tool.description
        card.appendChild(desc)
        val row = document.createElement("div")
        row.className = "row-actions"
        appendButton(row, "Open", "primary") { openToolWorkbench(tool.id, emptyList()) }
        appendButton(row, if (tool.id in pinned) "Unpin" else "Pin", "secondary") {
            onToolPinToggled?.invoke(tool.id)
            renderToolsDirectory()
        }
        card.appendChild(row)
        grid.appendChild(card)
    }
    section.appendChild(grid)
    container.appendChild(section)
}

internal fun openToolWorkbench(toolId: String, initialFiles: List<dynamic>) {
    val tool = pdfWorkspace.tool(toolId) ?: return
    currentToolRef = tool
    onToolOpened?.invoke(toolId)
    selectedToolFiles.clear()
    selectedToolFiles.addAll(initialFiles)
    selectedWorkflow.clear()
    destroyPreviewPdf()
    clearToolResult()
    element("tools-directory").hidden = true
    element("tool-workbench").hidden = false
    element("tool-title").textContent = tool.label
    element("tool-description").textContent = tool.description
    val pinned = getPinnedTools?.invoke().orEmpty()
    element("tool-pin-btn").textContent = if (tool.id in pinned) "Unpin" else "Pin"
    element("pages").value = ""
    element("tool-text").value = ""
    element("tool-form-text").value = ""
    element("tool-in-pass").value = ""
    element("tool-out-pass").value = ""
    element("status").textContent = ""
    val note = browserCapabilityNote(tool.id)
    element("tool-note").hidden = note == null
    element("tool-note").textContent = note.orEmpty()
    renderWorkflowChips()
    refreshToolForm()
}

private fun browserCapabilityNote(toolId: String): String? = when (toolId) {
    PdfTool.OCR.name ->
        "On-device OCR uses Android ML Kit or Apple Vision. Run this tool on Android, iOS, or macOS."
    PdfTool.TRANSLATE.name ->
        "On-device translation uses Android ML Kit or Apple Translation. Run this tool on Android, iOS, or macOS."
    else -> null
}

private fun renderWorkflowChips() {
    val wrap = element("workflow-steps")
    wrap.replaceChildren()
    pdfWorkspace.workflowStepIds.forEach { stepId ->
        val label = pdfWorkspace.tool(stepId)?.label ?: stepId
        val idx = selectedWorkflow.indexOf(stepId)
        val btn = document.createElement("button")
        btn.type = "button"
        btn.className = if (idx >= 0) "chip active" else "chip"
        btn.textContent = if (idx >= 0) "${idx + 1}. $label" else label
        btn.onclick = {
            if (idx >= 0) selectedWorkflow.removeAt(idx) else selectedWorkflow.add(stepId)
            renderWorkflowChips()
        }
        wrap.appendChild(btn)
    }
}

private fun refreshToolForm() {
    val tool = currentToolRef ?: return
    val isWorkflow = tool.isWorkflow
    val hasPages = tool.canSelectPages || isWorkflow
    element("files").multiple = tool.multipleFiles
    element("files").accept = tool.inputExtensions.joinToString(",")
    element("choose-label").textContent = if (tool.multipleFiles) "Choose files" else "Choose ${tool.inputExtension.drop(1).uppercase()} file"
    element("camera-label").hidden = !tool.supportsCameraCapture
    element("workflow-box").hidden = !isWorkflow
    element("page-label").hidden = !hasPages
    element("pages").required = tool.requiresSelection
    element("pages").placeholder = tool.pageHint
    element("angle-controls").hidden = !(tool.needsAngle || isWorkflow)
    val isForm = tool.id == PdfTool.FORM.name
    element("text-label").hidden = !((tool.acceptsText && !isForm) || isWorkflow)
    element("text-label-title").textContent = tool.textLabel
    element("tool-text").placeholder = tool.textHint
    element("form-text-label").hidden = !isForm
    element("form-inspect-btn").hidden = !isForm
    element("position-controls").hidden = !(tool.acceptsPosition || isWorkflow)
    element("margins-controls").hidden = !tool.acceptsMargins
    element("region-controls").hidden = !tool.acceptsRegion
    element("region-preview-box").hidden = !tool.acceptsRegion
    element("html-preview-box").hidden = tool.id != PdfTool.HTML.name
    element("input-pass-controls").hidden = !tool.acceptsInputPassword
    element("output-pass-controls").hidden = !(tool.acceptsOutputPassword || isWorkflow)
    element("lang-src-controls").hidden = !tool.acceptsLanguages
    element("lang-dst-controls").hidden = !tool.acceptsLanguages

    val list = element("selected")
    list.replaceChildren()
    selectedToolFiles.forEachIndexed { idx, file ->
        val li = document.createElement("li")
        li.textContent = "${file.name} "
        if (tool.multipleFiles && idx > 0) appendButton(li, "↑", "secondary") {
            val tmp = selectedToolFiles[idx - 1]; selectedToolFiles[idx - 1] = file; selectedToolFiles[idx] = tmp; refreshToolForm()
        }
        if (tool.multipleFiles && idx < selectedToolFiles.lastIndex) appendButton(li, "↓", "secondary") {
            val tmp = selectedToolFiles[idx + 1]; selectedToolFiles[idx + 1] = file; selectedToolFiles[idx] = tmp; refreshToolForm()
        }
        appendButton(li, "Remove", "secondary") { selectedToolFiles.removeAt(idx); refreshToolForm() }
        list.appendChild(li)
    }
    element("submit").textContent = "Create ${tool.outputExtension.uppercase()}"
    element("submit").disabled = selectedToolFiles.size !in tool.minimumFiles..tool.maximumFiles
}

private fun executeTool(scope: CoroutineScope, tool: PdfWorkspaceTool) {
    clearToolResult()
    val status = element("status")
    element("submit").disabled = true
    status.textContent = "Creating ${tool.outputExtension.uppercase()}…"
    scope.launch {
        try {
            pdfWorkspace.validateFileCount(tool, selectedToolFiles.size)
            val buffers = selectedToolFiles.map { (it.arrayBuffer() as Promise<dynamic>).await() }
            val selection = element("pages").value as String
            val angle = (element("angle").value as String).toInt()
            val textVal = if (tool.id == PdfTool.FORM.name) element("tool-form-text").value as String else element("tool-text").value as String
            val posVal = element("tool-position").value as String
            val marginsVal = element("tool-margins").value as String
            val regionVal = element("tool-region").value as String
            val inputPass = element("tool-in-pass").value as String
            val outputPass = element("tool-out-pass").value as String

            val output: dynamic = when (tool.id) {
                PdfTool.OCR.name, PdfTool.TRANSLATE.name ->
                    throw IllegalArgumentException(browserCapabilityNote(tool.id) ?: "Unavailable in browser.")
                PdfTool.TEXT_EXPORT.name -> officeHelper.requireText(extractPdfText(buffers.single(), inputPass).joinToString("\n\n"))
                PdfTool.MARKDOWN.name -> pdfWorkspace.toMarkdown(extractPdfText(buffers.single(), inputPass))
                PdfTool.SUMMARY.name -> pdfWorkspace.summarizeText(extractPdfText(buffers.single(), inputPass).joinToString("\n"))
                PdfTool.DOCX.name -> wordDocument(extractPdfText(buffers.single(), inputPass))
                PdfTool.XLSX.name -> excelDocument(extractPdfText(buffers.single(), inputPass))
                PdfTool.PPTX.name -> powerPointDocument(buffers.single())
                PdfTool.TEXT.name -> textPdf(decodeUtf8(buffers.single()).removePrefix("\uFEFF"))
                PdfTool.WORD.name -> textPdf(readWordDocument(buffers.single()))
                PdfTool.EXCEL.name -> textPdf(readSpreadsheetDocument(buffers.single(), selectedToolFiles.first().name as String), landscape = true)
                PdfTool.SLIDES.name -> textPdf(readSlidesDocument(buffers.single()), landscape = true)
                PdfTool.HTML.name -> textPdf(officeHelper.requireText(officeHelper.stripHtmlToText(decodeUtf8(buffers.single()).removePrefix("\uFEFF"))))
                PdfTool.IMAGE.name, PdfTool.SCAN.name -> imagesToPdfWeb(selectedToolFiles, buffers)
                PdfTool.SPLIT.name -> splitPdfZip(buffers.single(), selection, inputPass)
                PdfTool.JPG.name -> pdfToJpgZip(buffers.single(), selection)
                PdfTool.COMPRESS.name -> compressPdfWeb(buffers.single(), inputPass)
                PdfTool.ARCHIVE.name -> archivePdfWeb(buffers.single())
                PdfTool.REDACT.name -> redactPdfWeb(buffers.single(), selection, regionVal)
                PdfTool.COMPARE.name -> pdfWorkspace.compareTextPages(extractPdfText(buffers[0]), extractPdfText(buffers[1]))
                PdfTool.VISUAL_COMPARE.name -> visualCompareWeb(buffers[0], buffers[1])
                PdfTool.WORKFLOW.name -> runWorkflowWeb(buffers.single(), selection, angle, textVal, posVal, inputPass, outputPass)
                else -> editSingleOrMergePdf(tool, buffers, selection, angle, textVal, posVal, marginsVal, regionVal, inputPass, outputPass)
            }
            val url = URL.createObjectURL(outputBlob(output, tool.outputType)) as String
            toolResultUrl = url
            val dl = element("download")
            dl.href = url
            dl.download = "one-app-result.${tool.outputExtension}"
            dl.textContent = "Download ${tool.outputExtension.uppercase()}"
            dl.hidden = false
            status.textContent = "${tool.outputExtension.uppercase()} ready."
        } catch (err: IllegalArgumentException) {
            status.textContent = err.message ?: "Check your inputs and try again."
        } catch (_: Throwable) {
            status.textContent = "Could not create the output file."
        } finally {
            element("submit").disabled = selectedToolFiles.size !in tool.minimumFiles..tool.maximumFiles
        }
    }
}

private suspend fun editSingleOrMergePdf(
    tool: PdfWorkspaceTool,
    buffers: List<dynamic>,
    selection: String,
    angle: Int,
    text: String,
    posName: String,
    margins: String,
    region: String,
    inputPass: String = "",
    outputPass: String = "",
): dynamic {
    if (tool.multipleFiles) {
        val result = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        for (bytes in buffers) {
            val source = loadPdfLib(bytes, inputPass)
            val indices = (0 until (source.getPageCount() as Int)).toList().toTypedArray()
            val pages = (result.copyPages(source, indices) as Promise<Array<dynamic>>).await()
            pages.forEach { result.addPage(it) }
        }
        return (result.save() as Promise<dynamic>).await()
    }
    val source = loadPdfLib(buffers.single(), inputPass)
    val pageCount = source.getPageCount() as Int
    require(pageCount > 0) { "The PDF has no pages." }
    if (tool.id == PdfTool.PROTECT.name) {
        require(outputPass.isNotEmpty()) { "Enter a password for the new PDF." }
        source.encrypt(jsObj {
            it.userPassword = outputPass
            it.ownerPassword = outputPass
        })
        return (source.save() as Promise<dynamic>).await()
    }
    if (tool.id == PdfTool.UNLOCK.name) {
        val result = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        val indices = (0 until pageCount).toList().toTypedArray()
        val pages = (result.copyPages(source, indices) as Promise<Array<dynamic>>).await()
        pages.forEach { result.addPage(it) }
        return (result.save() as Promise<dynamic>).await()
    }
    if (tool.id == PdfTool.FORM.name) {
        val form = source.getForm()
        pdfWorkspace.parseFormEntries(text).forEach { entry ->
            val field = form.getTextField(entry.name)
            field.setText(entry.value)
        }
        return (source.save() as Promise<dynamic>).await()
    }
    if (tool.id == PdfTool.REPAIR.name) {
        return (source.save() as Promise<dynamic>).await()
    }
    val plan = pdfWorkspace.plan(tool.id, pageCount, selection)
    return when (tool.id) {
        PdfTool.ROTATE.name -> {
            pdfWorkspace.validateAngle(angle)
            plan.pagesToRotate.forEach { i ->
                val p = source.getPage(i)
                p.setRotation(PdfLibrary.degrees(((p.getRotation().angle as Int) + angle).mod(360)))
            }
            (source.save() as Promise<dynamic>).await()
        }
        PdfTool.NUMBER.name, PdfTool.WATERMARK.name, PdfTool.ADD_TEXT.name, PdfTool.SIGN.name -> {
            if (tool.acceptsText) pdfWorkspace.validateStampText(text)
            val font = (source.embedFont(if (tool.id == PdfTool.SIGN.name) PdfLibrary.StandardFonts.TimesRomanItalic else PdfLibrary.StandardFonts.HelveticaBold) as Promise<dynamic>).await()
            plan.pagesToRotate.forEach { i ->
                val page = source.getPage(i)
                val size = page.getSize()
                val label = if (tool.id == PdfTool.NUMBER.name) "${i + 1}" else text.trim()
                val fontSize = if (tool.id == PdfTool.WATERMARK.name) 48.0 else 18.0
                val textWidth = (font.widthOfTextAtSize(label, fontSize) as Number).toDouble()
                val rect = pdfWorkspace.stampRect(
                    (size.width as Number).toDouble(),
                    (size.height as Number).toDouble(),
                    textWidth / fontSize,
                    if (tool.id == PdfTool.WATERMARK.name) "CENTER" else posName,
                    tool.id == PdfTool.WATERMARK.name,
                )
                val opts = js("({})")
                opts.x = rect.x; opts.y = rect.y; opts.size = fontSize; opts.font = font
                opts.color = if (tool.id == PdfTool.WATERMARK.name) PdfLibrary.rgb(0.43, 0.18, 0.18) else PdfLibrary.rgb(0.0, 0.0, 0.0)
                if (tool.id == PdfTool.WATERMARK.name) opts.opacity = 0.35
                page.drawText(label, opts)
            }
            (source.save() as Promise<dynamic>).await()
        }
        PdfTool.CROP.name -> {
            val m = pdfWorkspace.parseMargins(margins)
            plan.pagesToRotate.forEach { i ->
                val page = source.getPage(i)
                val box = page.getCropBox()
                val w = (box.width as Number).toDouble()
                val h = (box.height as Number).toDouble()
                require(m.left + m.right < w && m.top + m.bottom < h) { "Margins leave no visible area on page ${i + 1}." }
                page.setCropBox((box.x as Number).toDouble() + m.left, (box.y as Number).toDouble() + m.bottom, w - m.left - m.right, h - m.top - m.bottom)
            }
            (source.save() as Promise<dynamic>).await()
        }
        PdfTool.ADD_FIELD.name -> {
            require(plan.pagesToRotate.size == 1) { "Choose a single page for the new form field." }
            val name = pdfWorkspace.validateFieldName(text)
            val r = pdfWorkspace.parsePercentRegion(region)
            val page = source.getPage(plan.pagesToRotate.single())
            val size = page.getSize()
            val pw = (size.width as Number).toDouble()
            val ph = (size.height as Number).toDouble()
            val field = source.getForm().createTextField(name)
            val opts = js("({})")
            opts.x = pw * r.left / 100.0
            opts.y = ph * (100.0 - r.bottom) / 100.0
            opts.width = pw * (r.right - r.left) / 100.0
            opts.height = ph * (r.bottom - r.top) / 100.0
            field.addToPage(page, opts)
            (source.save() as Promise<dynamic>).await()
        }
        else -> {
            val result = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
            val pages = (result.copyPages(source, plan.outputPages.toTypedArray()) as Promise<Array<dynamic>>).await()
            pages.forEach { result.addPage(it) }
            (result.save() as Promise<dynamic>).await()
        }
    }
}

private suspend fun splitPdfZip(bytes: dynamic, selection: String, inputPass: String = ""): dynamic {
    val source = loadPdfLib(bytes, inputPass)
    val plan = pdfWorkspace.plan(PdfTool.SPLIT.name, source.getPageCount() as Int, selection)
    val parts = mutableMapOf<String, dynamic>()
    for (idx in plan.pagesToRotate) {
        val doc = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        val copied = (doc.copyPages(source, arrayOf(idx)) as Promise<Array<dynamic>>).await()
        doc.addPage(copied[0])
        parts["page-${idx + 1}.pdf"] = (doc.save() as Promise<dynamic>).await()
    }
    return zipParts(parts)
}

private suspend fun pdfToJpgZip(bytes: dynamic, selection: String): dynamic {
    val task = openPdfJs(bytes)
    try {
        val pdf = (task.promise as Promise<dynamic>).await()
        val plan = pdfWorkspace.plan(PdfTool.JPG.name, pdf.numPages as Int, selection)
        val parts = mutableMapOf<String, dynamic>()
        for (idx in plan.pagesToRotate) {
            val canvas = renderPdfPageToCanvas(pdf, idx + 1)
            parts["page-${idx + 1}.jpg"] = canvasToBytes(canvas, "image/jpeg", 0.92)
        }
        return zipParts(parts)
    } finally {
        runCatching { (task.destroy() as Promise<dynamic>).await() }
    }
}

private suspend fun compressPdfWeb(bytes: dynamic, inputPass: String = ""): dynamic {
    val originalCopy = makeUint8Array(bytes).slice(0)
    val origLen = (originalCopy.length as Number).toInt()
    val task = openPdfJs(originalCopy.slice(0), inputPass)
    try {
        val src = (task.promise as Promise<dynamic>).await()
        val out = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        for (i in 1..(src.numPages as Int)) {
            val canvas = renderPdfPageToCanvas(src, i, 1200.0)
            val jpg = (out.embedJpg(canvasToBytes(canvas, "image/jpeg", 0.62)) as Promise<dynamic>).await()
            val w = (canvas.width as Number).toDouble()
            val h = (canvas.height as Number).toDouble()
            val page = out.addPage(arrayOf(w, h))
            page.drawImage(jpg, jsObj { it.x = 0; it.y = 0; it.width = w; it.height = h })
        }
        val compressed = (out.save() as Promise<dynamic>).await()
        val compLen = (makeUint8Array(compressed).length as Number).toInt()
        return if (compLen < origLen) compressed else originalCopy
    } finally {
        runCatching { (task.destroy() as Promise<dynamic>).await() }
    }
}

private suspend fun archivePdfWeb(bytes: dynamic): dynamic {
    val task = openPdfJs(bytes)
    try {
        val src = (task.promise as Promise<dynamic>).await()
        val out = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        out.setTitle("PDF/A archival copy")
        out.setSubject("Archived locally by One App")
        for (i in 1..(src.numPages as Int)) {
            val canvas = renderPdfPageToCanvas(src, i)
            val jpg = (out.embedJpg(canvasToBytes(canvas, "image/jpeg", 0.90)) as Promise<dynamic>).await()
            val w = (canvas.width as Number).toDouble()
            val h = (canvas.height as Number).toDouble()
            val page = out.addPage(arrayOf(w, h))
            page.drawImage(jpg, jsObj { it.x = 0; it.y = 0; it.width = w; it.height = h })
        }
        return (out.save() as Promise<dynamic>).await()
    } finally {
        runCatching { (task.destroy() as Promise<dynamic>).await() }
    }
}

private suspend fun redactPdfWeb(bytes: dynamic, selection: String, regionText: String): dynamic {
    val r = pdfWorkspace.parsePercentRegion(regionText)
    val task = openPdfJs(bytes)
    try {
        val src = (task.promise as Promise<dynamic>).await()
        val pageCount = src.numPages as Int
        val targetPages = pdfWorkspace.plan(PdfTool.REDACT.name, pageCount, selection).pagesToRotate.toSet()
        val out = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        for (i in 1..pageCount) {
            val canvas = renderPdfPageToCanvas(src, i)
            if ((i - 1) in targetPages) {
                val ctx = canvas.getContext("2d")
                val w = (canvas.width as Number).toDouble()
                val h = (canvas.height as Number).toDouble()
                ctx.fillStyle = "#000000"
                ctx.fillRect(w * r.left / 100.0, h * r.top / 100.0, w * (r.right - r.left) / 100.0, h * (r.bottom - r.top) / 100.0)
            }
            val png = (out.embedPng(canvasToBytes(canvas, "image/png", 1.0)) as Promise<dynamic>).await()
            val w = (canvas.width as Number).toDouble()
            val h = (canvas.height as Number).toDouble()
            val page = out.addPage(arrayOf(w, h))
            page.drawImage(png, jsObj { it.x = 0; it.y = 0; it.width = w; it.height = h })
        }
        return (out.save() as Promise<dynamic>).await()
    } finally {
        runCatching { (task.destroy() as Promise<dynamic>).await() }
    }
}

private suspend fun visualCompareWeb(firstBytes: dynamic, secondBytes: dynamic): dynamic {
    val t1 = openPdfJs(firstBytes); val t2 = openPdfJs(secondBytes)
    try {
        val p1 = (t1.promise as Promise<dynamic>).await()
        val p2 = (t2.promise as Promise<dynamic>).await()
        val count = maxOf(p1.numPages as Int, p2.numPages as Int)
        val out = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
        for (i in 1..count) {
            val left = if (i <= (p1.numPages as Int)) renderPdfPageToCanvas(p1, i, 720.0) else blankCanvas(540, 720)
            val right = if (i <= (p2.numPages as Int)) renderPdfPageToCanvas(p2, i, 720.0) else blankCanvas(540, 720)
            val combined = blankCanvas(1120, 780)
            val ctx = combined.getContext("2d")
            ctx.fillStyle = "#f0f3f6"; ctx.fillRect(0, 0, 1120, 780)
            ctx.fillStyle = "#1e293b"; ctx.font = "bold 18px sans-serif"
            ctx.fillText("Page $i · First file", 20, 28)
            ctx.fillText("Second file · visual diff", 570, 28)
            ctx.drawImage(left, 20, 44, 530, 710)
            ctx.drawImage(right, 570, 44, 530, 710)
            val d1 = left.getContext("2d").getImageData(0, 0, left.width, left.height).data
            val d2 = right.getContext("2d").getImageData(0, 0, right.width, right.height).data
            val minW = minOf(left.width as Int, right.width as Int)
            val minH = minOf(left.height as Int, right.height as Int)
            ctx.fillStyle = "rgba(255, 90, 65, 0.38)"
            var y = 0
            while (y < minH) {
                var x = 0
                while (x < minW) {
                    val idx = (y * (left.width as Int) + x) * 4
                    val idx2 = (y * (right.width as Int) + x) * 4
                    val diff = kotlin.math.abs((d1[idx] as Int) - (d2[idx2] as Int)) +
                        kotlin.math.abs((d1[idx + 1] as Int) - (d2[idx2 + 1] as Int)) +
                        kotlin.math.abs((d1[idx + 2] as Int) - (d2[idx2 + 2] as Int))
                    if (diff > 65) {
                        ctx.fillRect(570.0 + x * 530.0 / (right.width as Int), 44.0 + y * 710.0 / (right.height as Int), 14.0, 14.0)
                    }
                    x += 16
                }
                y += 16
            }
            val jpg = (out.embedJpg(canvasToBytes(combined, "image/jpeg", 0.88)) as Promise<dynamic>).await()
            val page = out.addPage(arrayOf(900, 626))
            page.drawImage(jpg, js("({ x: 0, y: 0, width: 900, height: 626 })"))
        }
        return (out.save() as Promise<dynamic>).await()
    } finally {
        runCatching { (t1.destroy() as Promise<dynamic>).await() }
        runCatching { (t2.destroy() as Promise<dynamic>).await() }
    }
}

private fun blankCanvas(w: Int, h: Int): dynamic {
    val c = document.createElement("canvas")
    c.width = w; c.height = h
    val ctx = c.getContext("2d")
    ctx.fillStyle = "#ffffff"; ctx.fillRect(0, 0, w, h)
    return c
}

private suspend fun runWorkflowWeb(
    bytes: dynamic,
    selection: String,
    angle: Int,
    text: String,
    pos: String,
    inputPass: String = "",
    outputPass: String = "",
): dynamic {
    val steps = pdfWorkspace.validateWorkflowSteps(selectedWorkflow)
    var current = bytes
    var pass = inputPass
    for (stepId in steps) {
        val stepTool = pdfWorkspace.tool(stepId) ?: continue
        current = editSingleOrMergePdf(stepTool, listOf(current), selection, angle, text, pos, "24,24,24,24", "10,20,70,35", pass, outputPass)
        pass = ""
    }
    return current
}

internal suspend fun imagesToPdfWeb(files: List<dynamic>, buffers: List<dynamic>): dynamic {
    val out = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
    files.forEachIndexed { idx, file ->
        val type = (file.type as? String).orEmpty().lowercase()
        val img = when {
            type == "image/png" -> (out.embedPng(buffers[idx]) as Promise<dynamic>).await()
            type == "image/jpeg" || type == "image/jpg" -> (out.embedJpg(buffers[idx]) as Promise<dynamic>).await()
            else -> {
                val url = URL.createObjectURL(file) as String
                try {
                    val htmlImg = loadHtmlImage(url)
                    val canvas = blankCanvas(htmlImg.naturalWidth as Int, htmlImg.naturalHeight as Int)
                    canvas.getContext("2d").drawImage(htmlImg, 0, 0)
                    (out.embedPng(canvasToBytes(canvas, "image/png", 1.0)) as Promise<dynamic>).await()
                } finally {
                    URL.revokeObjectURL(url)
                }
            }
        }
        val dims = img.scale(1.0)
        val iw = (dims.width as Number).toDouble()
        val ih = (dims.height as Number).toDouble()
        val landscape = iw > ih
        val pw = if (landscape) 842.0 else 595.0
        val ph = if (landscape) 595.0 else 842.0
        val scale = minOf((pw - 48.0) / iw, (ph - 48.0) / ih)
        val dw = iw * scale; val dh = ih * scale
        val page = out.addPage(arrayOf(pw, ph))
        page.drawImage(img, jsObj { it.x = (pw - dw) / 2.0; it.y = (ph - dh) / 2.0; it.width = dw; it.height = dh })
    }
    return (out.save() as Promise<dynamic>).await()
}

private suspend fun loadHtmlImage(url: String): dynamic = Promise<dynamic> { resolve, reject ->
    val img = js("new Image()")
    img.onload = { resolve(img) }
    img.onerror = { reject(IllegalArgumentException("Could not decode image.")) }
    img.src = url
}.await()

private suspend fun loadPdfLib(bytes: dynamic, password: String = ""): dynamic = try {
    val opts = if (password.isNotEmpty()) jsObj { it.password = password } else jsObj { }
    (PdfLibrary.PDFDocument.load(bytes, opts) as Promise<dynamic>).await()
} catch (_: Throwable) {
    throw IllegalArgumentException(
        if (password.isNotEmpty()) "Could not unlock this PDF. Check the password and try again."
        else "Choose a readable, unlocked PDF."
    )
}

internal suspend fun textPdf(text: String, landscape: Boolean = false): dynamic {
    officeHelper.requireText(text)
    val pdf = (PdfLibrary.PDFDocument.create() as Promise<dynamic>).await()
    val font = (pdf.embedFont(if (landscape) PdfLibrary.StandardFonts.Courier else PdfLibrary.StandardFonts.Helvetica) as Promise<dynamic>).await()
    val pw = if (landscape) 842.0 else 595.0
    val ph = if (landscape) 595.0 else 842.0
    val fontSize = if (landscape) 10.5 else 12.0
    val leading = if (landscape) 14.5 else 17.0
    val options = js("({})")
    options.font = font; options.size = fontSize; options.x = 42
    var page: dynamic = null
    var y = 0.0
    try {
        for (rawLine in text.lineSequence()) {
            val line = rawLine.replace("\t", "    ")
            for (part in wrapTextLine(line, pw - 84.0) { (font.widthOfTextAtSize(it, fontSize) as Number).toDouble() }) {
                if (page == null || y < 42.0) {
                    page = pdf.addPage(arrayOf(pw, ph))
                    y = ph - 42.0 - fontSize
                }
                options.y = y
                page.drawText(part, options)
                y -= leading
            }
        }
    } catch (_: Throwable) {
        throw IllegalArgumentException("This PDF font cannot represent some of the document's characters.")
    }
    return (pdf.save() as Promise<dynamic>).await()
}

private fun loadLocalHtmlPreview(scope: CoroutineScope) {
    scope.launch {
        runCatching {
            val bytes = (selectedToolFiles.first().arrayBuffer() as Promise<dynamic>).await()
            element("html-frame").srcdoc = decodeUtf8(bytes).removePrefix("\uFEFF")
        }
    }
}

private fun loadPreviewPage(scope: CoroutineScope, pageNumber: Int) {
    if (selectedToolFiles.isEmpty()) return
    scope.launch {
        runCatching {
            if (toolPreviewPdf == null) {
                val bytes = (selectedToolFiles.first().arrayBuffer() as Promise<dynamic>).await()
                val task = openPdfJs(bytes)
                toolPreviewPdf = (task.promise as Promise<dynamic>).await()
                toolPreviewTotal = toolPreviewPdf.numPages as Int
            }
            toolPreviewPage = pageNumber.coerceIn(1, toolPreviewTotal.coerceAtLeast(1))
            element("tool-preview-caption").textContent = "Page $toolPreviewPage of $toolPreviewTotal"
            drawRegionOverlay(scope)
        }
    }
}

private fun drawRegionOverlay(scope: CoroutineScope) {
    val pdf = toolPreviewPdf ?: return
    val tool = currentToolRef ?: return
    scope.launch {
        val rendered = renderPdfPageToCanvas(pdf, toolPreviewPage, 560.0)
        val target = element("tool-preview-canvas")
        target.width = rendered.width; target.height = rendered.height
        val ctx = target.getContext("2d")
        ctx.drawImage(rendered, 0, 0)
        runCatching { pdfWorkspace.parsePercentRegion(element("tool-region").value as String) }.getOrNull()?.let { r ->
            val w = (target.width as Number).toDouble()
            val h = (target.height as Number).toDouble()
            ctx.fillStyle = if (tool.id == PdfTool.REDACT.name) "rgba(0,0,0,0.88)" else "rgba(60,56,143,0.38)"
            ctx.fillRect(w * r.left / 100.0, h * r.top / 100.0, w * (r.right - r.left) / 100.0, h * (r.bottom - r.top) / 100.0)
        }
    }
}

private fun destroyPreviewPdf() {
    toolPreviewPdf = null; toolPreviewPage = 1; toolPreviewTotal = 0
    element("tool-preview-caption").textContent = ""
}

private fun clearToolResult() {
    toolResultUrl?.let { URL.revokeObjectURL(it) }
    toolResultUrl = null
    element("download").hidden = true
}

internal fun outputBlob(bytes: dynamic, contentType: String): dynamic = makeBlob(arrayOf(bytes), contentType)
