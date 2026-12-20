package com.codewithrish.pdfreader.ui.screen.gallery

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.codewithrish.pdfreader.core.analytics.NonFatal
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private val mutableGalleryExportRevision = MutableStateFlow(0)
internal val galleryExportRevision = mutableGalleryExportRevision.asStateFlow()

private const val EXPORT_FOLDER = "One App"
private const val JPEG_MIME = "image/jpeg"

internal suspend fun Context.saveJpegsToGallery(archive: File): Int = withContext(Dispatchers.IO) {
    val destinations = mutableListOf<GalleryImage>()
    var complete = false
    try {
        ZipFile(archive).use { zip ->
            val pages = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.matches(Regex("page-[1-9][0-9]*\\.jpg")) }.toList()
            check(pages.isNotEmpty()) { "This output contains no JPEG pages." }
            val base = archive.nameWithoutExtension.removeSuffix("-jpg")
            for (page in pages) {
                ensureActive()
                val destination = createGalleryImage("$base-${page.name}")
                destinations += destination
                zip.getInputStream(page).use { source ->
                    destination.open().use { target -> source.copyCancellable(target) }
                }
            }
        }
        for (destination in destinations) {
            ensureActive()
            destination.publish()
        }
        complete = true
        mutableGalleryExportRevision.update { it + 1 }
        destinations.size
    } finally {
        if (!complete) destinations.asReversed().forEach { destination ->
            runCatching { destination.delete() }.onFailure { NonFatal.report("gallery_export_cleanup", it) }
        }
    }
}

private suspend fun InputStream.copyCancellable(output: OutputStream) {
    val buffer = ByteArray(32 * 1024)
    val coroutine = currentCoroutineContext()
    while (true) {
        coroutine.ensureActive()
        val count = read(buffer)
        if (count < 0) return
        output.write(buffer, 0, count)
    }
}

private interface GalleryImage {
    fun open(): OutputStream
    suspend fun publish()
    fun delete()
}

private fun Context.createGalleryImage(name: String): GalleryImage {
    val resolver = contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, JPEG_MIME)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$EXPORT_FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }) ?: throw IOException("Could not create a Gallery image.")
        return object : GalleryImage {
            override fun open() = resolver.openOutputStream(uri) ?: throw IOException("Could not write the Gallery image.")
            override suspend fun publish() {
                val updated = resolver.update(uri, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null)
                if (updated != 1) throw IOException("Could not publish the Gallery image.")
            }
            override fun delete() { resolver.delete(uri, null, null) }
        }
    }

    @Suppress("DEPRECATION")
    val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), EXPORT_FOLDER)
    if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Could not create the Pictures folder.")
    val file = File.createTempFile("${name.removeSuffix(".jpg")}-", ".jpg", folder)
    return object : GalleryImage {
        private var indexedUri: Uri? = null
        override fun open() = file.outputStream()
        override suspend fun publish() {
            indexedUri = suspendCancellableCoroutine { continuation ->
                MediaScannerConnection.scanFile(this@createGalleryImage, arrayOf(file.path), arrayOf(JPEG_MIME)) { _, uri ->
                    continuation.resume(uri)
                }
            }
            if (indexedUri == null) throw IOException("Could not index the Gallery image.")
        }
        override fun delete() {
            file.delete()
            indexedUri?.let { resolver.delete(it, null, null) }
        }
    }
}
