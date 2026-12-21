package com.codewithrish.pdfreader.core.pdf

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.DocumentEntity
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val searchPreferences = "searchable_library_pdfs"

@RequiresApi(Build.VERSION_CODES.Q)
internal suspend fun publishSearchablePdf(context: Context, file: File): DocumentEntity = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val media = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
        put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/One App")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val failure = context.getString(R.string.catalog_searchable_save_failed)
    val output = resolver.insert(media, values) ?: throw IOException(failure)
    try {
        val stream = resolver.openOutputStream(output) ?: throw IOException(failure)
        stream.use { destination -> file.inputStream().use { it.copyTo(destination) } }
        val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        if (resolver.update(output, ready, null, null) != 1) throw IOException(failure)
    } catch (error: Exception) {
        runCatching { resolver.delete(output, null, null) }
        throw error
    }
    val id = ContentUris.parseId(output)
    val size = file.length()
    context.getSharedPreferences(searchPreferences, Context.MODE_PRIVATE).edit().putLong(id.toString(), size).apply()
    DocumentEntity(
        id = id,
        uri = output.toString(),
        path = "",
        name = resolver.query(output, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: file.name,
        dateTime = System.currentTimeMillis(),
        mimeType = DocumentType.PDF.name,
        size = size,
        bookmarked = false,
        isLocked = false,
    )
}

internal suspend fun findSearchableLibraryPdfs(
    context: Context,
    documents: List<Document>,
    query: String,
): Set<Long> = withContext(Dispatchers.IO) {
    val markers = context.getSharedPreferences(searchPreferences, Context.MODE_PRIVATE)
    val processor by lazy { PdfToolProcessor(context) }
    buildSet {
        for (document in documents) {
            if (document.type != DocumentType.PDF || document.isLocked ||
                markers.getLong(document.id.toString(), -1) != document.size
            ) continue
            try {
                if (processor.findPage(Uri.parse(document.uri), "", query, 0) != null) add(document.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                // The user may have deleted a Library copy since the last media refresh.
            } catch (error: Exception) {
                NonFatal.report("searchable_library_find", error)
            }
        }
    }
}
