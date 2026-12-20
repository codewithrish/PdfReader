package com.codewithrish.pdfreader.core.data.repository

import com.codewithrish.pdfreader.core.analytics.NonFatal
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import com.codewithrish.pdfreader.core.model.room.DocumentEntity
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

interface FileRepository {
    suspend fun loadAllFilesToDatabase(mediaOnly: Boolean = false)
    suspend fun checkFileExists(uri: String): Boolean
//    suspend fun checkIfPdfIsPasswordProtected(uri: String): Boolean
}

internal class FileRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentsRepository: DocumentsRepository,
) : FileRepository {

    override suspend fun loadAllFilesToDatabase(mediaOnly: Boolean) {
        withContext(Dispatchers.IO) {
            getAllMediaFilesCursor(mediaOnly)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val collection = mediaCollection()

                val batch = ArrayList<DocumentEntity>(256)
                while (cursor.moveToNext()) {
                    ensureActive()
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getStringOrNull(nameColumn) ?: continue
                    val type = DocumentType.from(name, cursor.getStringOrNull(mimeColumn))
                    if (type == DocumentType.NONE || mediaOnly && type !in galleryTypes) continue
                    batch.add(
                        DocumentEntity(
                            id = id,
                            path = cursor.getStringOrNull(pathColumn).orEmpty(),
                            uri = ContentUris.withAppendedId(collection, id).toString(),
                            name = name,
                            dateTime = (cursor.getLongOrNull(dateColumn) ?: 0L) * 1000,
                            mimeType = type.name,
                            size = cursor.getLongOrNull(sizeColumn) ?: 0L,
                            bookmarked = false,
                            isLocked = false,
                        )
                    )
                    if (batch.size == 256) {
                        documentsRepository.insertDocuments(batch)
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) documentsRepository.insertDocuments(batch)
            }
        }
    }

    override suspend fun checkFileExists(uri: String): Boolean {
        return withContext(Dispatchers.IO) {
            doesFileExist(context, Uri.parse(uri))
        }
    }

    @SuppressLint("Recycle")
    private suspend fun getAllMediaFilesCursor(mediaOnly: Boolean): Cursor? {
        return withContext(Dispatchers.IO) {
            val projections = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATE_MODIFIED,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE
            )
            val types = if (mediaOnly) galleryTypes else DocumentType.entries
            val mimeTypes = types.flatMap { it.mimeTypes }.distinct()
            val extensions = types.flatMap { it.extensions }.distinct()
            val mimeColumn = MediaStore.Files.FileColumns.MIME_TYPE
            val nameColumn = MediaStore.Files.FileColumns.DISPLAY_NAME
            val extensionChecks = extensions.joinToString(" OR ") { "$nameColumn LIKE ?" }
            val selection = "($mimeColumn IN (${mimeTypes.joinToString { "?" }}) OR $extensionChecks)"
            val arguments = mimeTypes + extensions.map { "%.$it" }
            context.contentResolver.query(
                mediaCollection(), projections, selection, arguments.toTypedArray(),
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            )
        }
    }

    private fun mediaCollection(): Uri =
        MediaStore.Files.getContentUri(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.VOLUME_EXTERNAL else "external")

    // Function to detect whether file exists or not
    private suspend fun doesFileExist(context: Context, uri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                when (uri.scheme) {
                    "file" -> {
                        val file = File(uri.path ?: return@withContext false)
                        file.exists()
                    }
                    "content" -> {
                        try {
                            val fileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
                            fileDescriptor?.use {
                                true
                            } == true
                        } catch (e: Exception) {
                            NonFatal.report("file_repository", e)
                            false
                        }
                    }
                    else -> false
                }
            } catch (e: Exception) {
                NonFatal.report("file_repository", e)
                false
            }
        }
    }
}

private val galleryTypes = listOf(DocumentType.IMAGE, DocumentType.VIDEO)
