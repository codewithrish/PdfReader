package com.codewithrish.pdfreader.ui.screen.gallery

import com.codewithrish.pdfreader.core.analytics.NonFatal
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.codewithrish.pdfreader.core.pdf.copyBounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

internal suspend fun Context.importMedia(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
    var copied = 0
    for (source in uris.distinct()) {
        ensureActive()
        try {
            importMediaItem(source)
            copied++
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            NonFatal.report("gallery_import", error)
            // Other selected photos can still be imported if this source is unavailable.
        }
    }
    copied
}

private suspend fun Context.importMediaItem(source: Uri) {
    val resolver = contentResolver
    val name = resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
    val safeName = name.orEmpty().substringAfterLast('/').substringAfterLast('\\').take(140)
    val extension = safeName.substringAfterLast('.', "").lowercase()
    val mime = resolver.getType(source) ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    val video = mime?.startsWith("video/") == true
    require(video || mime?.startsWith("image/") == true)
    val kind = if (video) "Video" else "Photo"
    val folderName = if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
    val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val suffix = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: if (video) "mp4" else "jpg"
    val displayName = safeName.ifBlank { "$kind.$suffix" }
    val sizeLimit = if (video) 2L * 1024 * 1024 * 1024 else 100L * 1024 * 1024
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val destination = checkNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "$folderName/PdfReader")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }))
        var complete = false
        try {
            checkNotNull(resolver.openInputStream(source)).use { input ->
                checkNotNull(resolver.openOutputStream(destination)).use { input.copyBounded(it, sizeLimit) }
            }
            complete = resolver.update(destination, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1
            check(complete)
        } finally {
            if (!complete) resolver.delete(destination, null, null)
        }
    } else {
        @Suppress("DEPRECATION")
        val folder = File(Environment.getExternalStoragePublicDirectory(folderName), "PdfReader")
        check(folder.isDirectory || folder.mkdirs())
        val extensionForMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
        val prefix = displayName.substringBeforeLast('.').take(60).padEnd(3, '_')
        val destination = File.createTempFile("$prefix-", ".$extensionForMime", folder)
        var complete = false
        try {
            checkNotNull(resolver.openInputStream(source)).use { input ->
                destination.outputStream().use { input.copyBounded(it, sizeLimit) }
            }
            complete = suspendCancellableCoroutine { callback ->
                MediaScannerConnection.scanFile(this, arrayOf(destination.path), arrayOf(mime)) { _, indexed ->
                    callback.resume(indexed != null)
                }
            }
            check(complete)
        } finally {
            if (!complete) destination.delete()
        }
    }
}
