package com.codewithrish.pdfreader.ui.screen.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool

@Composable
internal fun toolLabel(tool: PdfTool): String = stringResource(toolLabelResource(tool))

internal fun toolLabelResource(tool: PdfTool): Int = when (tool) {
    PdfTool.MERGE -> R.string.tool_label_merge
    PdfTool.SPLIT -> R.string.tool_label_split
    PdfTool.EXTRACT -> R.string.tool_label_extract
    PdfTool.DELETE -> R.string.tool_label_delete
    PdfTool.ORGANIZE -> R.string.tool_label_organize
    PdfTool.IMAGE -> R.string.tool_label_image
    PdfTool.SCAN -> R.string.tool_label_scan
    PdfTool.TEXT -> R.string.tool_label_text
    PdfTool.EXCEL -> R.string.tool_label_excel
    PdfTool.WORD -> R.string.tool_label_word
    PdfTool.SLIDES -> R.string.tool_label_slides
    PdfTool.HTML -> R.string.tool_label_html
    PdfTool.JPG -> R.string.tool_label_jpg
    PdfTool.TEXT_EXPORT -> R.string.tool_label_text_export
    PdfTool.MARKDOWN -> R.string.tool_label_markdown
    PdfTool.DOCX -> R.string.tool_label_docx
    PdfTool.PPTX -> R.string.tool_label_pptx
    PdfTool.XLSX -> R.string.tool_label_xlsx
    PdfTool.ARCHIVE -> R.string.tool_label_archive
    PdfTool.ROTATE -> R.string.tool_label_rotate
    PdfTool.NUMBER -> R.string.tool_label_number
    PdfTool.WATERMARK -> R.string.tool_label_watermark
    PdfTool.ADD_TEXT -> R.string.tool_label_add_text
    PdfTool.CROP -> R.string.tool_label_crop
    PdfTool.FORM -> R.string.tool_label_form
    PdfTool.ADD_FIELD -> R.string.tool_label_add_field
    PdfTool.PROTECT -> R.string.tool_label_protect
    PdfTool.UNLOCK -> R.string.tool_label_unlock
    PdfTool.SIGN -> R.string.tool_label_sign
    PdfTool.REDACT -> R.string.tool_label_redact
    PdfTool.COMPARE -> R.string.tool_label_compare
    PdfTool.VISUAL_COMPARE -> R.string.tool_label_visual_compare
    PdfTool.WORKFLOW -> R.string.tool_label_workflow
    PdfTool.COMPRESS -> R.string.tool_label_compress
    PdfTool.REPAIR -> R.string.tool_label_repair
    PdfTool.OCR -> R.string.tool_label_ocr
    PdfTool.SUMMARY -> R.string.tool_label_summary
    PdfTool.TRANSLATE -> R.string.tool_label_translate
}

@Composable
internal fun toolDescription(tool: PdfTool): String = stringResource(when (tool) {
    PdfTool.MERGE -> R.string.tool_detail_merge
    PdfTool.SPLIT -> R.string.tool_detail_split
    PdfTool.EXTRACT -> R.string.tool_detail_extract
    PdfTool.DELETE -> R.string.tool_detail_delete
    PdfTool.ORGANIZE -> R.string.tool_detail_organize
    PdfTool.IMAGE -> R.string.tool_detail_image
    PdfTool.SCAN -> R.string.tool_detail_scan
    PdfTool.TEXT -> R.string.tool_detail_text
    PdfTool.EXCEL -> R.string.tool_detail_excel
    PdfTool.WORD -> R.string.tool_detail_word
    PdfTool.SLIDES -> R.string.tool_detail_slides
    PdfTool.HTML -> R.string.tool_detail_html
    PdfTool.JPG -> R.string.tool_detail_jpg
    PdfTool.TEXT_EXPORT -> R.string.tool_detail_text_export
    PdfTool.MARKDOWN -> R.string.tool_detail_markdown
    PdfTool.DOCX -> R.string.tool_detail_docx
    PdfTool.PPTX -> R.string.tool_detail_pptx
    PdfTool.XLSX -> R.string.tool_detail_xlsx
    PdfTool.ARCHIVE -> R.string.tool_detail_archive
    PdfTool.ROTATE -> R.string.tool_detail_rotate
    PdfTool.NUMBER -> R.string.tool_detail_number
    PdfTool.WATERMARK -> R.string.tool_detail_watermark
    PdfTool.ADD_TEXT -> R.string.tool_detail_add_text
    PdfTool.CROP -> R.string.tool_detail_crop
    PdfTool.FORM -> R.string.tool_detail_form
    PdfTool.ADD_FIELD -> R.string.tool_detail_add_field
    PdfTool.PROTECT -> R.string.tool_detail_protect
    PdfTool.UNLOCK -> R.string.tool_detail_unlock
    PdfTool.SIGN -> R.string.tool_detail_sign
    PdfTool.REDACT -> R.string.tool_detail_redact
    PdfTool.COMPARE -> R.string.tool_detail_compare
    PdfTool.VISUAL_COMPARE -> R.string.tool_detail_visual_compare
    PdfTool.WORKFLOW -> R.string.tool_detail_workflow
    PdfTool.COMPRESS -> R.string.tool_detail_compress
    PdfTool.REPAIR -> R.string.tool_detail_repair
    PdfTool.OCR -> R.string.tool_detail_ocr
    PdfTool.SUMMARY -> R.string.tool_detail_summary
    PdfTool.TRANSLATE -> R.string.tool_detail_translate
})
