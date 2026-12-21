package com.codewithrish.pdfreader.multiplatform

import com.codewithrish.pdfreader.core.pdf.PdfTool
import kotlinx.serialization.Serializable

/** Shared document categorization matching Android's DocumentType. */
enum class WorkspaceDocumentType(val label: String, private vararg val formats: Pair<String, String>) {
    PDF("PDFs", "pdf" to "application/pdf"),
    WORD(
        "Word",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "odt" to "application/vnd.oasis.opendocument.text",
    ),
    EXCEL(
        "Spreadsheets",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet",
    ),
    PPT(
        "Slides",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "odp" to "application/vnd.oasis.opendocument.presentation",
    ),
    CSV(
        "Data files",
        "csv" to "text/csv",
        "tsv" to "text/tab-separated-values",
        "csv" to "application/csv",
        "csv" to "text/comma-separated-values",
    ),
    TXT(
        "Text",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "rtf" to "application/rtf",
        "rtf" to "text/rtf",
        "log" to "text/plain",
        "json" to "application/json",
        "xml" to "application/xml",
    ),
    HTML("Web pages", "html" to "text/html", "htm" to "text/html", "xhtml" to "application/xhtml+xml"),
    IMAGE(
        "Images",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "bmp" to "image/bmp",
    ),
    VIDEO(
        "Videos",
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "avi" to "video/x-msvideo",
        "3gp" to "video/3gpp",
        "ts" to "video/mp2t",
        "mpg" to "video/mpeg",
        "mpeg" to "video/mpeg",
        "flv" to "video/x-flv",
        "wmv" to "video/x-ms-wmv",
    ),
    EBOOK(
        "E-books",
        "epub" to "application/epub+zip",
        "mobi" to "application/x-mobipocket-ebook",
        "azw" to "application/vnd.amazon.ebook",
        "azw3" to "application/vnd.amazon.ebook",
    ),
    ARCHIVE(
        "Archives",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
    ),
    NONE("Other files");

    val mimeTypes: List<String> = formats.map { it.second }.distinct()
    val extensions: Set<String> = formats.map { it.first }.toSet()

    fun mimeFor(filename: String): String? {
        val extension = fileExtensionOf(filename)
        return formats.firstOrNull { it.first == extension }?.second ?: mimeTypes.firstOrNull()
    }

    companion object {
        val libraryExtensions: Set<String> = entries.flatMap { it.extensions }.toSet()

        fun from(filename: String, mime: String?): WorkspaceDocumentType {
            val extension = fileExtensionOf(filename)
            val normalizedMime = mime?.substringBefore(';')?.trim()?.lowercase()
            return entries.firstOrNull { extension in it.extensions }
                ?: entries.firstOrNull { normalizedMime == it.name.lowercase() || normalizedMime in it.mimeTypes }
                ?: when {
                    normalizedMime?.startsWith("video/") == true -> VIDEO
                    normalizedMime?.startsWith("image/") == true -> IMAGE
                    normalizedMime?.startsWith("text/") == true -> TXT
                    else -> NONE
                }
        }
    }
}

fun fileExtensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

enum class WorkspaceGallerySection(val label: String) {
    LIBRARY("Library"), VIDEOS("Videos"), ALBUMS("Albums"), FAVORITES("Favorites"),
}

enum class WorkspaceGallerySort(val label: String) {
    RECENT("Newest first"), OLDEST("Oldest first"), NAME("Name"),
}

enum class WorkspaceHomeShortcut(val id: String, val label: String) {
    GALLERY("gallery", "Gallery"),
    BOOKMARKS("bookmarks", "Bookmarks"),
    TOOLS("tools", "All tools"),
}

@Serializable
data class WorkspaceHomeAction(val id: String, val uses: Int = 1)

@Serializable
data class WorkspaceHomeUsage(
    val recent: List<String> = emptyList(),
    val actions: List<WorkspaceHomeAction> = emptyList(),
) {
    fun recordDocument(id: String): WorkspaceHomeUsage =
        copy(recent = (listOf(id) + recent.filterNot { it == id }).take(12))

    fun recordAction(id: String): WorkspaceHomeUsage {
        val count = (actions.firstOrNull { it.id == id }?.uses ?: 0).coerceAtMost(9999)
        return copy(actions = listOf(WorkspaceHomeAction(id, count + 1)) + actions.filterNot { it.id == id })
    }

    fun shortcuts(): List<String> {
        val available = WorkspaceHomeShortcut.entries.map { it.id } + PdfTool.entries.map(::toolShortcutId)
        val top = actions.sortedByDescending(WorkspaceHomeAction::uses).map(WorkspaceHomeAction::id)
            .filter { it in available }.take(3)
        return (top + WorkspaceHomeShortcut.entries.map { it.id }).distinct().take(6)
    }
}

fun toolShortcutId(tool: PdfTool): String = "tool:${tool.name}"

data class WorkspaceGuideItem(val toolId: String, val title: String, val detail: String)

val workspaceHomeGuide: List<WorkspaceGuideItem> = listOf(
    WorkspaceGuideItem(PdfTool.JPG.name, "Save PDF pages as photos", "Send selected pages to Gallery or bundle them in a ZIP."),
    WorkspaceGuideItem(PdfTool.IMAGE.name, "Make a PDF from photos", "Combine receipts, notes, or screenshots into one file."),
    WorkspaceGuideItem(PdfTool.COMPRESS.name, "Make a PDF easier to share", "Shrink large images before sending your document."),
)

@Serializable
data class WorkspaceAlbum(val name: String, val documentIds: List<String> = emptyList())

fun readPinnedToolIds(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    val valid = PdfTool.entries.map { it.name }.toSet()
    return raw.split(',').map(String::trim).filter { it in valid }.distinct()
}

fun togglePinnedToolId(pinned: List<String>, toolId: String): List<String> =
    if (toolId in pinned) pinned - toolId else pinned + toolId

fun formatFileSizeBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    val rounded = kotlin.math.round(value * 10.0) / 10.0
    val display = if (index == 0 || rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    return "$display ${units[index]}"
}
