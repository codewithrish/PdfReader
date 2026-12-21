package com.codewithrish.pdfreader.ui.screen.workflows

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.annotation.StringRes
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.Locale

internal const val MAX_WORKFLOW_STEPS = 12

@Serializable
internal enum class WorkflowTool(@param:StringRes val label: Int, val pdfTool: PdfTool? = null) {
    SCAN(R.string.workflow_scan, PdfTool.SCAN),
    COMPRESS(R.string.workflow_compress, PdfTool.COMPRESS),
    SIGN(R.string.workflow_sign, PdfTool.SIGN),
    OCR(R.string.workflow_ocr, PdfTool.OCR),
    WATERMARK(R.string.workflow_watermark, PdfTool.WATERMARK),
    PAGE_NUMBERS(R.string.workflow_page_numbers, PdfTool.NUMBER),
    ROTATE(R.string.workflow_rotate, PdfTool.ROTATE),
    FORM_PACK(R.string.workflow_exam),
    ONESEND(R.string.workflow_onesend),
    SHARE(R.string.workflow_share);

    val startsFile get() = this == SCAN || this == FORM_PACK
    val isHandoff get() = this == ONESEND || this == SHARE
}

@Serializable
internal data class WorkflowStep(
    val tool: WorkflowTool,
    val targetKb: Int = 100,
    val angle: Int = 90,
    val pages: String = "",
    val searchable: Boolean = true,
)

@Serializable
internal data class Workflow(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val steps: List<WorkflowStep> = emptyList(),
) {
    fun validate(): WorkflowValidation? {
        if (name.isBlank() || name.length > 80) return WorkflowValidation.NAME
        if (steps.size !in 1..MAX_WORKFLOW_STEPS) return WorkflowValidation.STEPS
        if (steps.withIndex().any { (i, step) ->
            step.tool.startsFile && i != 0 || step.tool.isHandoff && i != steps.lastIndex
        }) return WorkflowValidation.ORDER
        if (steps.first().tool == WorkflowTool.FORM_PACK && steps.drop(1).any { !it.tool.isHandoff }) {
            return WorkflowValidation.ZIP
        }
        if (steps.any {
            it.tool == WorkflowTool.COMPRESS && it.targetKb !in 1..100_000 ||
                it.tool == WorkflowTool.ROTATE && it.angle !in listOf(90, 180, 270)
        }) return WorkflowValidation.SETTINGS
        return null
    }
}

internal enum class WorkflowValidation(@param:StringRes val message: Int) {
    NAME(R.string.workflow_invalid_name),
    STEPS(R.string.workflow_invalid_steps),
    ORDER(R.string.workflow_invalid_order),
    ZIP(R.string.workflow_invalid_zip),
    SETTINGS(R.string.workflow_invalid_settings),
}

internal enum class WorkflowPreset(@param:StringRes val title: Int, val id: String, vararg val tools: WorkflowTool) {
    EXAM(R.string.workflow_exam, "preset-exam", WorkflowTool.FORM_PACK, WorkflowTool.SHARE),
    SCAN(R.string.workflow_scan_send, "preset-scan-send", WorkflowTool.SCAN, WorkflowTool.ONESEND),
    COMPRESS(R.string.workflow_compress_share, "preset-compress-share", WorkflowTool.COMPRESS, WorkflowTool.SHARE);

    fun workflow(name: String) = Workflow(id, name, tools.map(::WorkflowStep))
}

internal class WorkflowStore(
    private val context: Context,
    private val preferences: SharedPreferences = context.getSharedPreferences("saved_workflows", Context.MODE_PRIVATE),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<Workflow> {
        val stored = preferences.getString("items", null) ?: return emptyList()
        return json.decodeFromString<List<Workflow>>(stored).filter { it.validate() == null }
    }

    fun save(workflow: Workflow) {
        require(workflow.validate() == null)
        val current = load()
        val index = current.indexOfFirst { it.id == workflow.id }
        val updated = if (index < 0) current + workflow else current.toMutableList().also { it[index] = workflow }
        preferences.edit().putString("items", json.encodeToString(updated)).apply()
    }

    fun find(name: String): Workflow? {
        fun String.matchesName() = trim().replace(Regex("\\s+"), " ").equals(
            name.trim().replace(Regex("\\s+"), " "), ignoreCase = true,
        )
        load().firstOrNull { it.name.matchesName() }?.let { return it }
        for (language in listOf("en", "hi")) {
            val configuration = Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language))
            }
            val localized = context.createConfigurationContext(configuration)
            WorkflowPreset.entries.firstOrNull { localized.getString(it.title).matchesName() }?.let { preset ->
                return preset.workflow(context.getString(preset.title))
            }
        }
        return null
    }
}
