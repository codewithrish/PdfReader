package com.codewithrish.pdfreader.multiplatform

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.core.pdf.ToolGroup
import com.codewithrish.pdfreader.core.pdf.parsePages
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class StampRect(val x: Double, val y: Double, val width: Double, val height: Double)

data class PercentRegion(val left: Double, val top: Double, val right: Double, val bottom: Double)

data class MarginValues(val left: Double, val top: Double, val right: Double, val bottom: Double)

data class FormFieldEntry(val name: String, val value: String)

/** Complete multiplatform catalog and shared validation/geometry rules for all PDF tools. */
class PdfWorkspace {
    val tools: List<PdfWorkspaceTool> = PdfTool.entries.map(::PdfWorkspaceTool)
    val groups: List<String> = ToolGroup.entries.map { it.label }
    val workflowStepIds: List<String> = listOf(
        PdfTool.ROTATE, PdfTool.NUMBER, PdfTool.WATERMARK, PdfTool.COMPRESS, PdfTool.PROTECT,
    ).map { it.name }

    fun tool(id: String): PdfWorkspaceTool? = tools.firstOrNull { it.id == id }

    fun searchTools(query: String): List<PdfWorkspaceTool> {
        val term = query.trim()
        if (term.isEmpty()) return tools
        return tools.filter {
            it.label.contains(term, ignoreCase = true) ||
                it.description.contains(term, ignoreCase = true) ||
                it.groupLabel.contains(term, ignoreCase = true)
        }
    }

    @Throws(IllegalArgumentException::class)
    fun plan(toolId: String, pageCount: Int, selection: String): PdfPagePlan {
        val tool = tools.firstOrNull {
            it.id == toolId && (it.canSelectPages || it.isWorkflow)
        } ?: throw IllegalArgumentException("Choose a page editing tool.")
        require(pageCount > 0) { "The PDF has no pages." }
        require(selection.isNotBlank() || !tool.requiresSelection) { "Enter the page numbers first." }

        val selected = parsePages(selection, pageCount, allowDuplicates = toolId == PdfTool.ORGANIZE.name)
        val pages = when (toolId) {
            PdfTool.DELETE.name -> {
                val removed = selected.toSet()
                (0 until pageCount).filterNot { it in removed }
            }
            PdfTool.ROTATE.name, PdfTool.NUMBER.name, PdfTool.WATERMARK.name,
            PdfTool.ADD_TEXT.name, PdfTool.CROP.name, PdfTool.SIGN.name,
            PdfTool.REDACT.name, PdfTool.ADD_FIELD.name, PdfTool.WORKFLOW.name,
            -> (0 until pageCount).toList()
            else -> selected
        }
        require(pages.isNotEmpty()) { "The result must contain at least one page." }
        val target = if (tool.needsAngle || tool.canSelectPages || tool.isWorkflow) selected else emptyList()
        return PdfPagePlan(pages, target)
    }

    @Throws(IllegalArgumentException::class)
    fun validateFileCount(tool: PdfWorkspaceTool, count: Int) {
        require(count in tool.minimumFiles..tool.maximumFiles) {
            when {
                tool.minimumFiles == 2 && tool.maximumFiles == 2 -> "Choose exactly two PDFs."
                tool.multipleFiles -> "Choose between ${tool.minimumFiles} and ${tool.maximumFiles} files."
                else -> "Choose one file."
            }
        }
    }

    @Throws(IllegalArgumentException::class)
    fun validateAngle(angle: Int) {
        require(angle in listOf(90, 180, 270)) { "Choose a rotation of 90°, 180°, or 270°." }
    }

    @Throws(IllegalArgumentException::class)
    fun validateStampText(text: String): String {
        val cleaned = text.trim()
        require(cleaned.isNotEmpty() && cleaned.length <= 200 && '\n' !in cleaned) {
            "Enter a single line of up to 200 characters."
        }
        return cleaned
    }

    @Throws(IllegalArgumentException::class)
    fun parseMargins(text: String): MarginValues {
        val values = parseFourNumbers(text)
        require(values.all { it >= 0.0 }) { "Margins must be zero or greater." }
        return MarginValues(values[0], values[1], values[2], values[3])
    }

    @Throws(IllegalArgumentException::class)
    fun parsePercentRegion(region: String): PercentRegion {
        val (left, top, right, bottom) = parseFourNumbers(region)
        require(left >= 0.0 && top >= 0.0 && right <= 100.0 && bottom <= 100.0 && left < right && top < bottom) {
            "Enter a rectangle in percentages from the top left. The right and bottom edges must be larger."
        }
        return PercentRegion(left, top, right, bottom)
    }

    @Throws(IllegalArgumentException::class)
    fun parseFormEntries(text: String): List<FormFieldEntry> {
        val entries = text.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        require(entries.isNotEmpty()) { "Enter one field=value pair per line." }
        return entries.map { entry ->
            val divider = entry.indexOf('=')
            require(divider > 0) { "Use field=value on each line." }
            FormFieldEntry(entry.substring(0, divider).trim(), entry.substring(divider + 1))
        }
    }

    @Throws(IllegalArgumentException::class)
    fun validateFieldName(name: String): String {
        val fieldName = name.trim()
        require(fieldName.isNotEmpty() && fieldName.length <= 80 && '.' !in fieldName) {
            "Enter a field name up to 80 characters without periods."
        }
        return fieldName
    }

    @Throws(IllegalArgumentException::class)
    fun validateWorkflowSteps(stepIds: List<String>): List<String> {
        val allowed = workflowStepIds.toSet()
        require(stepIds.size >= 2 && stepIds.all { it in allowed } && stepIds.distinct().size == stepIds.size) {
            "Select at least two different workflow steps."
        }
        return stepIds.filterNot { it == PdfTool.PROTECT.name } + stepIds.filter { it == PdfTool.PROTECT.name }
    }

    @Throws(IllegalArgumentException::class)
    fun validateLanguagePair(source: String, target: String): Pair<String, String> {
        val s = source.trim().lowercase()
        val t = target.trim().lowercase()
        require(s.isNotEmpty() && t.isNotEmpty()) { "Enter source and target language codes." }
        require(s != t) { "Choose two different languages." }
        return s to t
    }

    fun stampRect(
        visibleWidth: Double,
        visibleHeight: Double,
        aspectRatio: Double,
        positionName: String,
        watermark: Boolean,
    ): StampRect {
        val position = StampPosition.entries.firstOrNull { it.name == positionName } ?: StampPosition.BOTTOM_CENTER
        val safeAspect = if (aspectRatio.isFinite() && aspectRatio > 0.0) aspectRatio else 3.0
        val margin = min(18.0, min(visibleWidth, visibleHeight) / 8.0)
        val targetHeight = min(if (watermark) 64.0 else 32.0, (visibleHeight - 2 * margin).coerceAtLeast(1.0))
        val width = min((visibleWidth - 2 * margin).coerceAtLeast(1.0), targetHeight * safeAspect)
        val height = width / safeAspect
        val x = when (position) {
            StampPosition.TOP_LEFT, StampPosition.BOTTOM_LEFT -> margin
            StampPosition.TOP_RIGHT, StampPosition.BOTTOM_RIGHT -> visibleWidth - margin - width
            else -> (visibleWidth - width) / 2.0
        }
        val y = when (position) {
            StampPosition.TOP_LEFT, StampPosition.TOP_CENTER, StampPosition.TOP_RIGHT -> visibleHeight - margin - height
            StampPosition.CENTER -> (visibleHeight - height) / 2.0
            else -> margin
        }
        return StampRect(x, y, width, height)
    }

    fun toMarkdown(pages: List<String>): String =
        pages.mapIndexed { index, page -> "## Page ${index + 1}\n\n$page" }.joinToString("\n\n")

    @Throws(IllegalArgumentException::class)
    fun compareTextPages(first: List<String>, second: List<String>): String {
        require((first + second).any(String::isNotBlank)) { "Neither PDF contains selectable text." }
        return buildString {
            appendLine("PDF text comparison")
            appendLine("First file: ${first.size} pages. Second file: ${second.size} pages.")
            for (page in 0 until max(first.size, second.size)) {
                val before = first.getOrNull(page)
                val after = second.getOrNull(page)
                if (before != after) {
                    appendLine("\nPage ${page + 1}")
                    appendLine("First file:\n${before ?: "(no page)"}")
                    appendLine("Second file:\n${after ?: "(no page)"}")
                }
            }
            if (first == second) appendLine("Extracted text is equal on every page.")
        }
    }

    @Throws(IllegalArgumentException::class)
    fun summarizeText(text: String): String {
        require(text.isNotBlank()) { "No selectable text found. Make the PDF searchable first." }
        val sentences = text
            .split(Regex("(?<=[.!?])\\s+|\\n{2,}"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter(String::isNotEmpty)
        if (sentences.isEmpty()) return text.take(1800).trim()
        val term = Regex("[\\p{L}\\p{N}]{4,}")
        val stopWords = setOf(
            "about", "also", "because", "been", "being", "could", "from", "have", "into",
            "more", "most", "other", "over", "some", "than", "that", "their", "them", "these", "they",
            "this", "those", "through", "under", "very", "were", "what", "when", "where", "which", "while",
            "will", "with", "would", "your",
        )
        val tokens = sentences.map { sentence ->
            term.findAll(sentence.lowercase()).map { it.value }.filterNot { it in stopWords }.toSet()
        }
        val frequency = mutableMapOf<String, Int>()
        tokens.forEach { set -> set.forEach { word -> frequency[word] = (frequency[word] ?: 0) + 1 } }
        val chosen = tokens.indices.sortedByDescending { index ->
            tokens[index].sumOf { (frequency[it] ?: 0).coerceAtMost(12) }.toDouble() /
                sqrt(tokens[index].size.coerceAtLeast(1).toDouble())
        }.filter { sentences[it].length <= 900 }.take(8).sorted()
        return if (chosen.isEmpty()) text.take(1800).trim() else chosen.joinToString("\n\n") { sentences[it] }
    }

    val stampPositions: List<WorkspaceStampPosition> =
        StampPosition.entries.map { WorkspaceStampPosition(it.name, it.label) }

    private fun parseFourNumbers(text: String): List<Double> {
        val values = text.split(',').map { it.trim().toDoubleOrNull() }
        require(values.size == 4 && values.all { it != null && it.isFinite() }) {
            "Enter four numbers separated by commas."
        }
        return values.filterNotNull()
    }
}

data class WorkspaceStampPosition(val id: String, val label: String)

class PdfWorkspaceTool internal constructor(tool: PdfTool) {
    val id: String = tool.name
    val label: String = tool.label
    val description: String = tool.description
    val groupId: String = tool.group.name
    val groupLabel: String = tool.group.label
    val needsAngle: Boolean = tool == PdfTool.ROTATE
    val canSelectPages: Boolean = tool.usesPages
    val requiresSelection: Boolean = tool.requiresPages
    val acceptsText: Boolean = tool.acceptsText
    val acceptsPosition: Boolean = tool.acceptsPosition
    val acceptsMargins: Boolean = tool == PdfTool.CROP
    val acceptsRegion: Boolean = tool == PdfTool.REDACT || tool == PdfTool.ADD_FIELD
    val acceptsInputPassword: Boolean = tool.maximumFiles == 1 && tool.inputTypes == listOf("application/pdf")
    val acceptsOutputPassword: Boolean = tool == PdfTool.PROTECT
    val acceptsLanguages: Boolean = tool == PdfTool.TRANSLATE
    val isWorkflow: Boolean = tool == PdfTool.WORKFLOW
    val supportsCameraCapture: Boolean = tool == PdfTool.SCAN
    val supportsUrlPrint: Boolean = tool == PdfTool.HTML
    val inputTypes: List<String> = tool.inputTypes
    val inputExtensions: List<String> = when (tool) {
        PdfTool.IMAGE, PdfTool.SCAN -> listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")
        PdfTool.TEXT -> listOf(".txt", ".md")
        PdfTool.EXCEL -> listOf(".xlsx", ".xls", ".ods", ".csv", ".tsv")
        PdfTool.WORD -> listOf(".docx", ".doc", ".odt")
        PdfTool.SLIDES -> listOf(".pptx", ".ppt", ".odp")
        PdfTool.HTML -> listOf(".html", ".htm", ".xhtml")
        else -> listOf(".pdf")
    }
    val inputExtension: String = inputExtensions.first()
    val outputExtension: String = tool.outputExtension
    val outputType: String = tool.outputType
    val multipleFiles: Boolean = tool.maximumFiles > 1
    val minimumFiles: Int = tool.minimumFiles
    val maximumFiles: Int = tool.maximumFiles
    val textLabel: String = when (tool) {
        PdfTool.FORM -> "Field values"
        PdfTool.SIGN -> "Signature text"
        PdfTool.WATERMARK, PdfTool.WORKFLOW -> "Watermark text"
        PdfTool.ADD_FIELD -> "Field name"
        else -> "Text to add"
    }
    val textHint: String = when (tool) {
        PdfTool.FORM -> "Enter one field=value pair per line."
        PdfTool.ADD_FIELD -> "Up to 80 characters, no periods."
        else -> "Single line, up to 200 characters."
    }
    val pageHint: String = when (tool) {
        PdfTool.DELETE -> "Pages to remove, e.g. 2, 4-6"
        PdfTool.ORGANIZE -> "New page order, e.g. 3, 1-2, 1"
        PdfTool.ADD_FIELD -> "Single page number, e.g. 1"
        else -> "Pages, e.g. 1, 3-5. Leave blank for all pages."
    }
}

data class PdfPagePlan(val outputPages: List<Int>, val pagesToRotate: List<Int>) {
    val outputPageCount: Int get() = outputPages.size

    fun sourcePageAt(outputIndex: Int): Int = outputPages[outputIndex]
    fun rotates(sourcePage: Int): Boolean = sourcePage in pagesToRotate
}
