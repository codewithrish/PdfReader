package com.codewithrish.pdfreader.ui.screen.home

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.util.documentUri
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

internal sealed interface FileOperation {
    data class Rename(val document: Document, val name: String) : FileOperation
    data class Delete(val document: Document) : FileOperation
    data class Copy(val document: Document, val destination: Uri) : FileOperation
}

internal sealed interface FileActionState {
    data object Idle : FileActionState
    data object Busy : FileActionState
    data class Complete(val document: Document?, val message: String, val copied: Boolean = false) : FileActionState
    data class Permission(val sender: IntentSender, val operation: FileOperation, val systemDeletes: Boolean) : FileActionState
    data class Error(val message: String) : FileActionState
}

@HiltViewModel
internal class DocumentActionsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documents: DocumentsRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow<FileActionState>(FileActionState.Idle)
    val state = mutableState.asStateFlow()

    fun clear() { mutableState.value = FileActionState.Idle }

    fun markPasswordProtected(id: Long) {
        viewModelScope.launch { documents.markPasswordProtected(id) }
    }

    fun bookmark(id: Long, bookmarked: Boolean) {
        viewModelScope.launch { documents.updateBookmarkStatus(id, bookmarked) }
    }

    fun rename(document: Document, typedName: String) {
        val requestedName = runCatching { renameWithExtension(document.name, typedName) }.getOrElse {
            mutableState.value = FileActionState.Error(it.message ?: "Enter a valid file name.")
            return
        }
        if (requestedName == document.name) {
            mutableState.value = FileActionState.Complete(document, "File name unchanged.")
        } else {
            runOperation(FileOperation.Rename(document, requestedName))
        }
    }

    fun delete(document: Document) = runOperation(FileOperation.Delete(document))

    fun copy(document: Document, destination: Uri) = runOperation(FileOperation.Copy(document, destination))

    fun permissionResult(approved: Boolean, request: FileActionState.Permission) {
        if (!approved) {
            mutableState.value = FileActionState.Error("Android didn’t grant permission to change this file.")
            return
        }
        if (request.systemDeletes && request.operation is FileOperation.Delete) {
            mutableState.value = FileActionState.Busy
            viewModelScope.launch {
                try {
                    documents.delete(request.operation.document.id)
                    mutableState.value = FileActionState.Complete(null, "File deleted.")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableState.value = FileActionState.Error("The file was deleted, but the library could not refresh.")
                }
            }
        } else {
            runOperation(request.operation, retry = true)
        }
    }

    private fun runOperation(operation: FileOperation, retry: Boolean = false) {
        if (mutableState.value == FileActionState.Busy) return
        mutableState.value = FileActionState.Busy
        viewModelScope.launch {
            mutableState.value = withContext(Dispatchers.IO) {
                try {
                    when (operation) {
                        is FileOperation.Rename -> FileActionState.Complete(renameFile(operation), "File renamed.")
                        is FileOperation.Delete -> {
                            deleteFile(operation.document)
                            FileActionState.Complete(null, "File deleted.")
                        }
                        is FileOperation.Copy -> {
                            copyFile(operation.document, operation.destination)
                            FileActionState.Complete(operation.document, "Copy saved.", copied = true)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (security: SecurityException) {
                    if (retry) FileActionState.Error("Android did not allow this file change.")
                    else permissionRequest(operation, security)
                } catch (invalid: IllegalArgumentException) {
                    FileActionState.Error(invalid.message ?: "This file change is unavailable.")
                } catch (_: Exception) {
                    FileActionState.Error("The file could not be changed. Check that it is still available.")
                }
            }
        }
    }

    private suspend fun renameFile(operation: FileOperation.Rename): Document {
        val original = operation.document
        val resolver = context.contentResolver
        val uri = context.documentUri(original)
        val name = operation.name
        val newUri = if (DocumentsContract.isDocumentUri(context, uri)) {
            requireNotNull(DocumentsContract.renameDocument(resolver, uri, name)) {
                "This provider does not support renaming the file."
            }
        } else {
            val updated = resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            }, null, null)
            require(updated == 1) { "This file could not be renamed." }
            uri
        }

        return withContext(NonCancellable) {
            val storedName = readColumn(newUri, OpenableColumns.DISPLAY_NAME) ?: name
            val storedPath = readColumn(newUri, MediaStore.MediaColumns.DATA)
                ?: original.path.takeIf { it.isNotBlank() }?.let { File(it).parentFile?.resolve(storedName)?.path }
                ?: ""
            documents.updateFileLocation(original.id, storedName, storedPath, newUri.toString())
            original.copy(name = storedName, path = storedPath, uri = newUri.toString())
        }
    }

    private fun readColumn(uri: Uri, name: String): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(name), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private suspend fun deleteFile(document: Document) {
        val resolver = context.contentResolver
        val uri = context.documentUri(document)
        val deleted = if (DocumentsContract.isDocumentUri(context, uri)) {
            DocumentsContract.deleteDocument(resolver, uri)
        } else resolver.delete(uri, null, null) == 1
        require(deleted) { "This file could not be deleted." }
        withContext(NonCancellable) { documents.delete(document.id) }
    }

    private fun copyFile(document: Document, destination: Uri) {
        val resolver = context.contentResolver
        val original = context.documentUri(document)
        require(original != destination) { "Choose a different destination for the copy." }
        requireNotNull(resolver.openInputStream(original)) { "The original file could not be opened." }.use { input ->
            requireNotNull(resolver.openOutputStream(destination, "wt")) { "The destination could not be opened." }.use { output ->
                input.copyTo(output)
            }
        }
    }

    private fun permissionRequest(operation: FileOperation, exception: SecurityException): FileActionState {
        if (operation is FileOperation.Copy) return FileActionState.Error("The file or destination is no longer accessible.")
        if (Build.VERSION.SDK_INT >= 29 && exception is RecoverableSecurityException) {
            return FileActionState.Permission(exception.userAction.actionIntent.intentSender, operation, systemDeletes = false)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            val document = when (operation) {
                is FileOperation.Delete -> operation.document
                is FileOperation.Rename -> operation.document
                is FileOperation.Copy -> error("Handled above")
            }
            val uri = context.documentUri(document)
            if (uri.authority == MediaStore.AUTHORITY) {
                val request = runCatching {
                    if (operation is FileOperation.Delete) MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                    else MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                }.getOrNull()
                if (request != null) return FileActionState.Permission(request.intentSender, operation, operation is FileOperation.Delete)
            }
        }
        return FileActionState.Error("This provider did not allow the requested file change.")
    }
}

internal fun renameWithExtension(original: String, typed: String): String {
    val extension = original.substringAfterLast('.', "").takeIf { original.indexOf('.') > 0 && it.isNotEmpty() }.orEmpty()
    val trimmed = typed.trim()
    val base = if (extension.isNotEmpty() && trimmed.endsWith(".$extension", ignoreCase = true)) {
        trimmed.dropLast(extension.length + 1).trimEnd()
    } else trimmed
    require(base.isNotBlank() && !base.startsWith('.') && !base.endsWith('.') &&
        base.none { it in "\\/:*?\"<>|" || it.isISOControl() }) { "Enter a name without path separators or reserved characters." }
    val complete = if (extension.isEmpty()) base else "$base.$extension"
    require(complete.toByteArray(Charsets.UTF_8).size <= 255) { "The file name is too long." }
    return complete
}
