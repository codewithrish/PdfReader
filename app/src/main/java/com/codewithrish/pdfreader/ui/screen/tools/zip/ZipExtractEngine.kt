package com.codewithrish.pdfreader.ui.screen.tools.zip

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val MAX_ZIP_ENTRIES = 10_000
internal const val MAX_ZIP_UNCOMPRESSED_BYTES = 1_024L * 1024L * 1024L // 1 GB safety cap

internal data class ZipPreview(
    val displayName: String,
    val baseFolderName: String,
    val entryCount: Int,
    val fileCount: Int,
    val uncompressedBytes: Long,
    val sampleEntries: List<String>,
    val sourceParentDir: File?,
)

internal data class ZipExtractResult(
    val extractedFiles: Int,
    val destinationLabel: String,
    val extractedInSourceFolder: Boolean,
    val outputDir: File? = null,
)

internal fun isZipFile(mimeType: String?, fileName: String?): Boolean {
    val mime = mimeType?.lowercase().orEmpty()
    val name = fileName?.lowercase().orEmpty()
    return mime == "application/zip" ||
        mime == "application/x-zip-compressed" ||
        mime == "application/x-zip" ||
        name.endsWith(".zip")
}

internal fun sanitizeZipEntryPath(rawName: String): String? {
    val normalized = rawName.replace('\\', '/').trimStart('/')
    if (normalized.isEmpty()) return null
    val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." }
    if (parts.isEmpty() || parts.any { it == ".." }) return null
    return parts.joinToString("/")
}

internal fun uniqueFolder(parent: File, baseName: String): File {
    val clean = baseName.ifBlank { "extracted" }.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
    var candidate = File(parent, clean)
    var index = 2
    while (candidate.exists()) {
        candidate = File(parent, "$clean ($index)")
        index++
    }
    return candidate
}

/**
 * Pure File-based ZIP extraction with Zip-Slip and Zip-Bomb guards.
 * Never modifies or deletes the source archive.
 */
internal fun extractZipToDirectory(
    sourceStream: InputStream,
    targetDir: File,
    onProgress: (extracted: Int) -> Unit = {},
): Int {
    if (!targetDir.isDirectory && !targetDir.mkdirs()) {
        throw IOException("Could not create destination folder.")
    }
    val canonicalRoot = targetDir.canonicalFile
    var totalEntries = 0
    var extractedFiles = 0
    var totalBytes = 0L
    val buffer = ByteArray(16 * 1024)

    ZipInputStream(sourceStream.buffered()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            totalEntries++
            if (totalEntries > MAX_ZIP_ENTRIES) {
                throw IOException("Archive contains too many entries.")
            }
            val safePath = sanitizeZipEntryPath(entry.name)
                ?: throw IOException("Archive contains an unsafe file path.")
            val destination = File(canonicalRoot, safePath).canonicalFile
            val rootPrefix = canonicalRoot.path + File.separator
            if (destination.path != canonicalRoot.path && !destination.path.startsWith(rootPrefix)) {
                throw IOException("Archive entry escapes destination folder.")
            }
            if (entry.isDirectory) {
                destination.mkdirs()
            } else {
                destination.parentFile?.let { parent ->
                    if (!parent.isDirectory && !parent.mkdirs()) {
                        throw IOException("Could not create subfolder.")
                    }
                }
                destination.outputStream().buffered().use { out ->
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_ZIP_UNCOMPRESSED_BYTES) {
                            throw IOException("Archive exceeds maximum extraction size.")
                        }
                        out.write(buffer, 0, read)
                    }
                }
                extractedFiles++
                onProgress(extractedFiles)
            }
            zip.closeEntry()
        }
    }
    return extractedFiles
}

internal object ZipExtractEngine {
    fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (col >= 0) {
                            val value = cursor.getString(col)
                            if (!value.isNullOrBlank()) return value
                        }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "archive.zip" } ?: "archive.zip"
    }

    /**
     * Resolves a writable local parent directory when the archive URI exposes its real folder
     * (e.g. file://, MediaStore Downloads/Documents, or ExternalStorageDocument).
     */
    fun resolveWritableSourceParent(context: Context, uri: Uri): File? {
        val candidate = when (uri.scheme) {
            "file" -> uri.path?.let(::File)?.parentFile
            "content" -> resolveContentParentFile(context, uri)
            else -> null
        }
        return candidate?.takeIf { it.isDirectory && it.canWrite() }
    }

    @Suppress("DEPRECATION")
    private fun resolveContentParentFile(context: Context, uri: Uri): File? {
        // 1. Direct MediaStore _DATA column when accessible (e.g. with MANAGE_EXTERNAL_STORAGE).
        runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (col >= 0) {
                        val path = cursor.getString(col)
                        if (!path.isNullOrBlank()) {
                            return File(path).parentFile
                        }
                    }
                }
            }
        }
        // 2. ExternalStorageProvider document id: primary:Download/foo/bar.zip
        if (DocumentsContract.isDocumentUri(context, uri) && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            val parts = docId.split(':', limit = 2)
            if (parts.size == 2 && parts[0].equals("primary", ignoreCase = true)) {
                val rel = parts[1].trimStart('/')
                val file = File(Environment.getExternalStorageDirectory(), rel)
                return file.parentFile
            }
        }
        return null
    }

    fun inspect(context: Context, uri: Uri): ZipPreview {
        val name = resolveDisplayName(context, uri)
        val base = name.substringBeforeLast('.').ifBlank { "extracted" }
        val parent = resolveWritableSourceParent(context, uri)
        val stream = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open ZIP file." }
        var entries = 0
        var files = 0
        var bytes = 0L
        val samples = mutableListOf<String>()
        stream.use { inp ->
            ZipInputStream(inp.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    val safe = sanitizeZipEntryPath(entry.name) ?: continue
                    if (!entry.isDirectory) {
                        files++
                        if (entry.size > 0) bytes += entry.size
                    }
                    if (samples.size < 20) samples += safe
                    zip.closeEntry()
                }
            }
        }
        return ZipPreview(
            displayName = name,
            baseFolderName = base,
            entryCount = entries,
            fileCount = files,
            uncompressedBytes = bytes,
            sampleEntries = samples,
            sourceParentDir = parent,
        )
    }

    suspend fun extractInPlaceOrDownloads(
        context: Context,
        uri: Uri,
        preview: ZipPreview,
        onProgress: (Int) -> Unit,
    ): ZipExtractResult {
        currentCoroutineContext().ensureActive()
        val sourceParent = preview.sourceParentDir
        if (sourceParent != null && sourceParent.canWrite()) {
            val targetDir = uniqueFolder(sourceParent, preview.baseFolderName)
            val stream = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open ZIP file." }
            val count = stream.use { extractZipToDirectory(it, targetDir, onProgress) }
            return ZipExtractResult(
                extractedFiles = count,
                destinationLabel = targetDir.absolutePath,
                extractedInSourceFolder = true,
                outputDir = targetDir,
            )
        }
        // Fallback when Android's content:// provider does not grant direct write access to the source folder.
        val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (downloadsRoot.canWrite()) {
            val appRoot = File(downloadsRoot, "OneApp").apply { mkdirs() }
            val targetDir = uniqueFolder(appRoot, preview.baseFolderName)
            val stream = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open ZIP file." }
            val count = stream.use { extractZipToDirectory(it, targetDir, onProgress) }
            return ZipExtractResult(
                extractedFiles = count,
                destinationLabel = targetDir.absolutePath,
                extractedInSourceFolder = false,
                outputDir = targetDir,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return extractViaMediaStoreDownloads(context, uri, preview.baseFolderName, onProgress)
        }
        throw IOException("Cannot write to Downloads folder. Use Choose folder instead.")
    }

    @Suppress("NewApi")
    private fun extractViaMediaStoreDownloads(
        context: Context,
        uri: Uri,
        baseName: String,
        onProgress: (Int) -> Unit,
    ): ZipExtractResult {
        val resolver = context.contentResolver
        val rootRel = "${Environment.DIRECTORY_DOWNLOADS}/OneApp/$baseName"
        val stream = requireNotNull(resolver.openInputStream(uri)) { "Could not open ZIP file." }
        var extracted = 0
        var totalBytes = 0L
        var totalEntries = 0
        val buffer = ByteArray(16 * 1024)
        stream.use { inp ->
            ZipInputStream(inp.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    totalEntries++
                    if (totalEntries > MAX_ZIP_ENTRIES) throw IOException("Archive contains too many entries.")
                    val safe = sanitizeZipEntryPath(entry.name) ?: throw IOException("Unsafe file path in archive.")
                    if (!entry.isDirectory) {
                        val subPath = safe.substringBeforeLast('/', "")
                        val fileName = safe.substringAfterLast('/')
                        val relPath = if (subPath.isEmpty()) rootRel else "$rootRel/$subPath"
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                        }
                        val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: throw IOException("Could not create extracted file.")
                        resolver.openOutputStream(outUri)?.buffered()?.use { out ->
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (totalBytes > MAX_ZIP_UNCOMPRESSED_BYTES) throw IOException("Archive exceeds max size.")
                                out.write(buffer, 0, read)
                            }
                        } ?: throw IOException("Could not write extracted file.")
                        extracted++
                        onProgress(extracted)
                    }
                    zip.closeEntry()
                }
            }
        }
        return ZipExtractResult(
            extractedFiles = extracted,
            destinationLabel = rootRel,
            extractedInSourceFolder = false,
            outputDir = null,
        )
    }

    suspend fun extractToTreeUri(
        context: Context,
        zipUri: Uri,
        treeUri: Uri,
        baseName: String,
        onProgress: (Int) -> Unit,
    ): ZipExtractResult {
        currentCoroutineContext().ensureActive()
        val resolver = context.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val targetFolderUri = DocumentsContract.createDocument(
            resolver,
            rootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            baseName,
        ) ?: throw IOException("Could not create folder inside selected location.")

        val createdDirs = mutableMapOf<String, Uri>("" to targetFolderUri)
        val stream = requireNotNull(resolver.openInputStream(zipUri)) { "Could not open ZIP file." }
        var extracted = 0
        var totalBytes = 0L
        var totalEntries = 0
        val buffer = ByteArray(16 * 1024)
        stream.use { inp ->
            ZipInputStream(inp.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    totalEntries++
                    if (totalEntries > MAX_ZIP_ENTRIES) throw IOException("Archive contains too many entries.")
                    val safe = sanitizeZipEntryPath(entry.name) ?: throw IOException("Unsafe file path in archive.")
                    val segments = safe.split('/')
                    var relFolder = ""
                    var parentUri = targetFolderUri
                    val limit = if (entry.isDirectory) segments.size else segments.size - 1
                    for (i in 0 until limit) {
                        val name = segments[i]
                        val nextRel = if (relFolder.isEmpty()) name else "$relFolder/$name"
                        parentUri = createdDirs[nextRel] ?: run {
                            val dir = DocumentsContract.createDocument(
                                resolver,
                                parentUri,
                                DocumentsContract.Document.MIME_TYPE_DIR,
                                name,
                            ) ?: throw IOException("Could not create subfolder.")
                            createdDirs[nextRel] = dir
                            dir
                        }
                        relFolder = nextRel
                    }
                    if (!entry.isDirectory) {
                        val fileName = segments.last()
                        val created = DocumentsContract.createDocument(
                            resolver,
                            parentUri,
                            "application/octet-stream",
                            fileName,
                        ) ?: throw IOException("Could not create file.")
                        resolver.openOutputStream(created)?.buffered()?.use { out ->
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (totalBytes > MAX_ZIP_UNCOMPRESSED_BYTES) throw IOException("Archive exceeds max size.")
                                out.write(buffer, 0, read)
                            }
                        } ?: throw IOException("Could not write file.")
                        extracted++
                        onProgress(extracted)
                    }
                    zip.closeEntry()
                }
            }
        }
        val label = rootDocId.substringAfter(':').ifBlank { "Selected folder" }
        return ZipExtractResult(
            extractedFiles = extracted,
            destinationLabel = "$label/$baseName",
            extractedInSourceFolder = false,
            outputDir = null,
        )
    }
}
