package com.codewithrish.pdfreader.ui.screen.home

import com.codewithrish.pdfreader.core.model.home.Document
import java.util.Locale

enum class DocumentType(val label: String, private vararg val formats: Pair<String, String>) {
    PDF("PDFs", "pdf" to "application/pdf"),
    WORD("Word", "doc" to "application/msword", "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "odt" to "application/vnd.oasis.opendocument.text"),
    EXCEL("Spreadsheets", "xls" to "application/vnd.ms-excel", "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet"),
    PPT("Slides", "ppt" to "application/vnd.ms-powerpoint", "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "odp" to "application/vnd.oasis.opendocument.presentation"),
    CSV("Data files", "csv" to "text/csv", "tsv" to "text/tab-separated-values", "csv" to "application/csv",
        "csv" to "text/comma-separated-values"),
    TXT("Text", "txt" to "text/plain", "md" to "text/markdown", "rtf" to "application/rtf", "rtf" to "text/rtf",
        "log" to "text/plain", "json" to "application/json", "xml" to "application/xml"),
    HTML("Web pages", "html" to "text/html", "htm" to "text/html", "xhtml" to "application/xhtml+xml"),
    IMAGE("Images", "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "webp" to "image/webp",
        "gif" to "image/gif", "heic" to "image/heic", "heif" to "image/heif", "bmp" to "image/bmp"),
    VIDEO("Videos", "mp4" to "video/mp4", "m4v" to "video/mp4", "mkv" to "video/x-matroska",
        "webm" to "video/webm", "mov" to "video/quicktime", "avi" to "video/x-msvideo",
        "3gp" to "video/3gpp", "ts" to "video/mp2t", "mpg" to "video/mpeg", "mpeg" to "video/mpeg",
        "flv" to "video/x-flv", "wmv" to "video/x-ms-wmv"),
    EBOOK("E-books", "epub" to "application/epub+zip", "mobi" to "application/x-mobipocket-ebook",
        "azw" to "application/vnd.amazon.ebook", "azw3" to "application/vnd.amazon.ebook"),
    ARCHIVE("Archives", "zip" to "application/zip", "rar" to "application/vnd.rar", "7z" to "application/x-7z-compressed"),
    NONE("Other files");

    val mimeTypes = formats.map { it.second }.distinct()
    internal val extensions = formats.map { it.first }.toSet()

    fun mimeFor(filename: String): String? {
        val extension = extensionOf(filename)
        return formats.firstOrNull { it.first == extension }?.second ?: mimeTypes.firstOrNull()
    }

    companion object {
        val libraryExtensions: Set<String> = entries.flatMap { it.extensions }.toSet()

        fun from(filename: String, mime: String?): DocumentType {
            val extension = extensionOf(filename)
            val normalizedMime = mime?.substringBefore(';')?.trim()
            return entries.firstOrNull { extension in it.extensions }
                ?: entries.firstOrNull { normalizedMime == it.name || normalizedMime in it.mimeTypes }
                ?: if (normalizedMime?.startsWith("video/") == true) VIDEO else NONE
        }
    }
}

internal fun extensionOf(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

internal val Document.type: DocumentType get() = DocumentType.from(name, mimeType)

internal val Document.modifiedMillis: Long
    get() = if (dateTime in 1..9_999_999_999L) dateTime * 1000 else dateTime
