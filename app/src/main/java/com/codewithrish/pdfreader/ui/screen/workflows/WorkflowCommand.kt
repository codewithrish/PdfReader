package com.codewithrish.pdfreader.ui.screen.workflows

import java.util.Locale

internal sealed interface WorkflowCommand {
    data class Run(val name: String) : WorkflowCommand
    data class Create(val draft: Workflow) : WorkflowCommand
    data object Invalid : WorkflowCommand
}

private val runPrefix = Regex("^(?:run workflow|वर्कफ़्लो चलाओ|वर्कफ़्लो चलाएँ)\\s+", RegexOption.IGNORE_CASE)
private val createPrefix = Regex("^(?:create workflow|वर्कफ़्लो बनाओ|वर्कफ़्लो बनाएँ)\\s+", RegexOption.IGNORE_CASE)
private val stepSeparator = Regex("\\s*(?:→|->|,|\\bthen\\b|फिर)\\s*", RegexOption.IGNORE_CASE)
private val targetSize = Regex("([\\p{Nd}]{1,6})\\s*(?:kb|केबी)?", RegexOption.IGNORE_CASE)
private val spokenNameSeparator = Regex("\\s+(?:with|जिसमें)\\s+", RegexOption.IGNORE_CASE)

internal fun parseWorkflowCommand(text: String): WorkflowCommand? {
    val command = text.trim()
    if (runPrefix.containsMatchIn(command)) {
        return WorkflowCommand.Run(command.replaceFirst(runPrefix, "").trim())
    }
    if (!createPrefix.containsMatchIn(command)) return null
    val body = command.replaceFirst(createPrefix, "").removePrefix("named ").trim()
    val separator = body.indexOfFirst { it == ':' || it == '：' }
    val namedParts = if (separator >= 0) listOf(body.take(separator), body.substring(separator + 1))
        else body.split(spokenNameSeparator, limit = 2)
    if (namedParts.size != 2) return WorkflowCommand.Invalid
    val name = namedParts[0].trim()
    val parts = namedParts[1].split(stepSeparator)
    if (parts.size !in 1..MAX_WORKFLOW_STEPS) return WorkflowCommand.Invalid
    val steps = parts.map { raw ->
        val part = raw.trim().lowercase(Locale.ROOT)
        when {
            part.startsWith("compress") || part.contains("कंप्रेस") -> {
                val size = targetSize.find(part)?.groupValues?.get(1)
                    ?.map { Character.digit(it, 10) }?.fold(0) { current, digit -> current * 10 + digit }
                WorkflowStep(WorkflowTool.COMPRESS, targetKb = size ?: 100)
            }
            part == "scan" || part == "scan to pdf" || part == "स्कैन" -> WorkflowStep(WorkflowTool.SCAN)
            part == "sign" || part == "sign pdf" || part == "हस्ताक्षर" -> WorkflowStep(WorkflowTool.SIGN)
            part == "ocr" || part == "make searchable" || part == "ओसीआर" -> WorkflowStep(WorkflowTool.OCR)
            part == "share" || part == "शेयर" -> WorkflowStep(WorkflowTool.SHARE)
            part == "onesend" || part == "one send" || part == "send" || part == "भेजो" -> WorkflowStep(WorkflowTool.ONESEND)
            part == "watermark" || part == "वॉटरमार्क" -> WorkflowStep(WorkflowTool.WATERMARK)
            part == "page numbers" || part == "पेज नंबर" -> WorkflowStep(WorkflowTool.PAGE_NUMBERS)
            part == "rotate" || part == "घुमाएँ" -> WorkflowStep(WorkflowTool.ROTATE)
            part == "form pack" || part == "फ़ॉर्म पैक" -> WorkflowStep(WorkflowTool.FORM_PACK)
            else -> return WorkflowCommand.Invalid
        }
    }
    val draft = Workflow(name = name, steps = steps)
    return if (draft.validate() == null) WorkflowCommand.Create(draft) else WorkflowCommand.Invalid
}
