package com.codewithrish.pdfreader.ui.screen.tools

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool

internal enum class ToolShortcutAction(
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
) {
    RESIZE(R.string.form_resize, R.drawable.ic_tool_crop),
    FORM_PACK(R.string.form_pack, R.drawable.ic_tool_archive),
    ONE_SEND(R.string.catalog_one_send, R.drawable.ic_tool_file_output),
    EDIT_PDF(R.string.editor_title, R.drawable.ic_tool_square_pen),
    EXTRACT_ZIP(R.string.zip_title, R.drawable.ic_tool_archive),
}

internal data class CatalogTool(
    val pdf: PdfTool? = null,
    val action: ToolShortcutAction? = null,
    @StringRes val title: Int? = null,
    val isNew: Boolean = false,
) {
    val id: String get() = pdf?.name ?: requireNotNull(action).name
}

internal enum class CatalogSection(@StringRes val title: Int, val tools: List<CatalogTool>) {
    DAILY(R.string.catalog_daily, listOf(
        CatalogTool(PdfTool.COMPRESS, title = R.string.catalog_compress_kb),
        CatalogTool(action = ToolShortcutAction.RESIZE, title = R.string.catalog_photo_resize),
        CatalogTool(PdfTool.MERGE),
        CatalogTool(PdfTool.SCAN),
        CatalogTool(action = ToolShortcutAction.FORM_PACK),
        CatalogTool(action = ToolShortcutAction.ONE_SEND),
    )),
    ORGANIZE(R.string.catalog_organize, listOf(
        CatalogTool(PdfTool.MERGE),
        CatalogTool(PdfTool.SPLIT),
        CatalogTool(PdfTool.ORGANIZE, title = R.string.catalog_organize_pages, isNew = true),
        CatalogTool(PdfTool.EXTRACT),
        CatalogTool(PdfTool.DELETE, title = R.string.catalog_remove_pages),
        CatalogTool(PdfTool.ROTATE, title = R.string.catalog_rotate),
        CatalogTool(action = ToolShortcutAction.EXTRACT_ZIP, isNew = true),
    )),
    CONVERT_TO(R.string.catalog_convert_to, listOf(
        CatalogTool(PdfTool.IMAGE, title = R.string.catalog_jpg_to_pdf),
        CatalogTool(PdfTool.WORD),
        CatalogTool(PdfTool.EXCEL),
        CatalogTool(PdfTool.SLIDES),
        CatalogTool(PdfTool.HTML),
        CatalogTool(PdfTool.TEXT),
    )),
    CONVERT_FROM(R.string.catalog_convert_from, listOf(
        CatalogTool(PdfTool.JPG),
        CatalogTool(PdfTool.DOCX),
        CatalogTool(PdfTool.XLSX),
        CatalogTool(PdfTool.PPTX),
        CatalogTool(PdfTool.TEXT_EXPORT),
        CatalogTool(PdfTool.MARKDOWN),
        CatalogTool(PdfTool.ARCHIVE),
    )),
    EDIT(R.string.catalog_edit, listOf(
        CatalogTool(action = ToolShortcutAction.EDIT_PDF, isNew = true),
        CatalogTool(PdfTool.ADD_TEXT),
        CatalogTool(PdfTool.WATERMARK),
        CatalogTool(PdfTool.NUMBER),
        CatalogTool(PdfTool.CROP, title = R.string.catalog_crop),
        CatalogTool(PdfTool.SIGN, title = R.string.catalog_sign),
        CatalogTool(PdfTool.FORM),
        CatalogTool(PdfTool.ADD_FIELD),
    )),
    SECURITY(R.string.tools_group_security, listOf(
        CatalogTool(PdfTool.PROTECT),
        CatalogTool(PdfTool.UNLOCK),
        CatalogTool(PdfTool.REDACT, title = R.string.catalog_redact),
        CatalogTool(PdfTool.COMPARE),
        CatalogTool(PdfTool.VISUAL_COMPARE),
    )),
    OPTIMIZE(R.string.tools_group_optimize, listOf(
        CatalogTool(PdfTool.COMPRESS),
        CatalogTool(PdfTool.REPAIR, title = R.string.catalog_repair),
        CatalogTool(PdfTool.OCR, isNew = true),
    )),
    KAJU(R.string.catalog_kaju, listOf(
        CatalogTool(PdfTool.SUMMARY),
        CatalogTool(PdfTool.TRANSLATE),
        CatalogTool(PdfTool.WORKFLOW, title = R.string.catalog_workflow, isNew = true),
    ));
}

internal fun catalogToolsBySection(
    pinnedIds: Set<String>,
    matches: ((CatalogTool) -> Boolean)? = null,
): Map<CatalogSection, List<CatalogTool>> {
    val seen = mutableSetOf<String>()
    return CatalogSection.entries.associateWith { section ->
        val tools = if (section == CatalogSection.DAILY) {
            section.tools + CatalogSection.entries.drop(1).flatMap { it.tools }.filter { it.id in pinnedIds }
        } else {
            section.tools
        }
        if (matches == null) tools.distinctBy(CatalogTool::id)
        else tools.filter { matches(it) && seen.add(it.id) }
    }
}
