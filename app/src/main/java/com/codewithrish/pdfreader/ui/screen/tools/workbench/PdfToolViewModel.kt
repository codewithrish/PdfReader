package com.codewithrish.pdfreader.ui.screen.tools.workbench

import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.analytics.AnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.NonFatal
import android.content.Context
import com.codewithrish.pdfreader.R
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.core.pdf.PdfInspection
import com.codewithrish.pdfreader.core.pdf.MergeInputException
import com.codewithrish.pdfreader.core.pdf.MergeInputIssue
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.core.pdf.publishSearchablePdf
import com.codewithrish.pdfreader.core.pdf.readLimitedText
import com.codewithrish.pdfreader.ui.screen.gallery.saveJpegsToGallery
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import javax.inject.Inject

internal sealed interface MergeAccess {
    data object Checking : MergeAccess
    data class Ready(val pages: Int, val unlocked: Boolean = false) : MergeAccess
    data class Locked(val ownerRequired: Boolean = false) : MergeAccess
    data object Unavailable : MergeAccess
}

internal data class ToolInput(
    val uri: Uri,
    val label: String,
    val size: String?,
    val mergeAccess: MergeAccess? = null,
)
internal data class ToolOutput(
    val file: File,
    val size: String,
    val galleryCount: Int = 0,
    val ocrNoteSaved: Boolean = false,
    val searchable: Boolean = false,
    val searchableCopySaved: Boolean = false,
)
internal data class ToolState(
    val inputs: List<ToolInput> = emptyList(),
    val options: PdfToolOptions = PdfToolOptions(),
    val inspection: PdfInspection? = null,
    val output: ToolOutput? = null,
    val html: String? = null,
    val preview: Bitmap? = null,
    val previewPage: Int = 1,
    val busy: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
    val mergeUnlockError: String? = null,
    val sourceLocked: Boolean = false,
)

@HiltViewModel
internal class PdfToolViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val analytics: AnalyticsHelper,
    private val documentsRepository: DocumentsRepository,
) : ViewModel() {
    private val processor = PdfToolProcessor(context)
    private val mutableState = MutableStateFlow(ToolState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    // Credentials belong to one merge session and are never part of observable or saved UI state.
    private val mergePasswords = mutableMapOf<Uri, String>()

    private var initialInputHandled = false

    fun seedInputs(tool: PdfTool, uris: List<Uri>) {
        if (initialInputHandled || uris.isEmpty()) return
        initialInputHandled = true
        addInputs(tool, uris)
    }

    fun addInputs(tool: PdfTool, uris: List<Uri>) {
        if (uris.isEmpty()) return
        work {
            val original = state.value.inputs
            val selected = if (tool.maximumFiles == 1) uris.take(1) else (original.map { it.uri } + uris).distinct()
            require(selected.size <= tool.maximumFiles) { "Select at most ${tool.maximumFiles} files." }
            val inputs = withContext(Dispatchers.IO) {
                val existing = original.associateBy { it.uri }
                selected.map { uri ->
                    if (tool == PdfTool.MERGE) {
                        existing[uri] ?: readMergeInput(uri).copy(mergeAccess = MergeAccess.Checking)
                    } else readInput(uri)
                }
            }
            mutableState.update { it.copy(inputs = inputs, options = it.options.copy(inputPassword = "", pageOrganization = null), inspection = null, sourceLocked = false, html = null, preview = null, previewPage = 1, output = null, saved = false) }
            if (tool == PdfTool.MERGE) {
                for (input in inputs.filter { it.mergeAccess == MergeAccess.Checking }) {
                    inspectMergeInput(input.uri)
                }
            }
            if (tool == PdfTool.HTML) {
                val html = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(inputs.single().uri)) {
                        "Cannot open the selected HTML file."
                    }.use { it.readLimitedText() }
                }
                mutableState.update { it.copy(html = html) }
            }
            if (tool.maximumFiles == 1 && tool.inputTypes == listOf("application/pdf")) {
                try {
                    val inspection = processor.inspect(inputs.single().uri, state.value.options.inputPassword)
                    mutableState.update { it.copy(inspection = inspection) }
                } catch (_: InvalidPasswordException) {
                    mutableState.update { it.copy(sourceLocked = true, error = context.getString(R.string.tools_pdf_locked)) }
                }
            }
        }
    }

    fun moveInput(index: Int, delta: Int) {
        mutableState.update {
            if (it.busy || index + delta !in it.inputs.indices || index !in it.inputs.indices) return@update it
            val reordered = it.inputs.toMutableList()
            reordered.add(index + delta, reordered.removeAt(index))
            it.copy(inputs = reordered, output = null, saved = false, error = null)
        }
    }

    fun removeInput(index: Int) {
        mutableState.update {
            if (it.busy || index !in it.inputs.indices) return@update it
            mergePasswords.remove(it.inputs[index].uri)
            it.copy(
                inputs = it.inputs.filterIndexed { i, _ -> i != index },
                options = it.options.copy(pageOrganization = null),
                inspection = null, sourceLocked = false, output = null, html = null, preview = null, previewPage = 1, saved = false, error = null,
            )
        }
    }

    fun clearMergeUnlockError() {
        mutableState.update { it.copy(mergeUnlockError = null) }
    }

    fun unlockMergeInput(uri: Uri, password: String) = work {
        if (state.value.inputs.none { it.uri == uri && it.mergeAccess is MergeAccess.Locked }) return@work
        clearMergeUnlockError()
        inspectMergeInput(uri, password)
    }

    private suspend fun inspectMergeInput(uri: Uri, password: String = "") {
        try {
            val pages = processor.inspectMergeInput(uri, password)
            if (password.isNotEmpty()) mergePasswords[uri] = password
            updateMergeAccess(uri, MergeAccess.Ready(pages, unlocked = password.isNotEmpty()))
        } catch (error: MergeInputException) {
            updateMergeAccess(uri, error.issue.toMergeAccess())
            if (password.isNotEmpty()) {
                val message = when (error.issue) {
                    MergeInputIssue.PASSWORD -> "Incorrect password. Try again."
                    MergeInputIssue.OWNER_PASSWORD -> "This PDF restricts page assembly. Enter its owner password."
                    MergeInputIssue.UNAVAILABLE -> "This PDF could not be read."
                }
                mutableState.update { it.copy(mergeUnlockError = message) }
            }
        }
    }

    private fun updateMergeAccess(uri: Uri, access: MergeAccess) {
        mutableState.update { state ->
            state.copy(inputs = state.inputs.map { if (it.uri == uri) it.copy(mergeAccess = access) else it })
        }
    }

    private fun MergeInputIssue.toMergeAccess(): MergeAccess = when (this) {
        MergeInputIssue.PASSWORD -> MergeAccess.Locked()
        MergeInputIssue.OWNER_PASSWORD -> MergeAccess.Locked(ownerRequired = true)
        MergeInputIssue.UNAVAILABLE -> MergeAccess.Unavailable
    }

    fun clearResult() {
        mutableState.update { if (it.busy) it else it.copy(output = null, saved = false, error = null) }
    }

    fun changeOptions(edit: (PdfToolOptions) -> PdfToolOptions) {
        mutableState.update { current ->
            if (current.busy) return@update current
            val updated = edit(current.options)
            if (current.options.pageOrganization != null && updated.inputPassword != current.options.inputPassword) {
                current.copy(
                    options = updated.copy(pageOrganization = null), inspection = null, sourceLocked = true,
                    output = null, saved = false, error = null,
                )
            } else {
                current.copy(options = updated, output = null, saved = false, error = null)
            }
        }
    }

    fun inspect() = work {
        val input = state.value.inputs.singleOrNull() ?: return@work
        val inspection = processor.inspect(input.uri, state.value.options.inputPassword)
        mutableState.update { it.copy(inspection = inspection, sourceLocked = false) }
    }

    fun preview(page: Int) = work {
        val request = state.value
        val input = request.inputs.singleOrNull() ?: return@work
        val bitmap = processor.preview(input.uri, request.options.inputPassword, page - 1)
        mutableState.update { it.copy(preview = bitmap, previewPage = page) }
    }

    fun generate(tool: PdfTool, saveImages: Boolean = false, targetKb: Int? = null, searchableScan: Boolean = false) = work {
        val request = state.value
        if (tool == PdfTool.MERGE && (request.inputs.size < tool.minimumFiles ||
            request.inputs.any { it.mergeAccess !is MergeAccess.Ready })) return@work
        val passwords = if (tool == PdfTool.MERGE) mergePasswords.toMap() else emptyMap()
        mutableState.update { it.copy(output = null, saved = false) }
        val output = withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "pdf-tools").apply { mkdirs() }
            val jobDirectory = Files.createTempDirectory(directory.toPath(), "result-").toFile()
            val base = request.inputs.firstOrNull()?.label.orEmpty().substringBeforeLast('.')
                .replace(Regex("[^\\p{L}\\p{M}\\p{N} ._-]"), "_").trim(' ', '.').take(48).ifEmpty { "document" }
            val output = File(jobDirectory, "$base-${tool.name.lowercase()}.${tool.outputExtension}")
            try {
                if (tool == PdfTool.COMPRESS && targetKb != null) {
                    processor.compressToTarget(request.inputs.single().uri, request.options.inputPassword, targetKb, output)
                } else {
                    processor.run(tool, request.inputs.map { it.uri }, request.options, output, passwords, searchableScan)
                }
                check(output.length() > 0) { "The operation produced an empty file." }
                ToolOutput(
                    output, Formatter.formatFileSize(context, output.length()),
                    searchable = tool == PdfTool.OCR || tool == PdfTool.SCAN && searchableScan,
                )
            } catch (error: Exception) {
                jobDirectory.deleteRecursively()
                throw error
            }
        }
        mutableState.update { it.copy(output = output) }
        analytics.track(GrowthEvent.PDF_TOOL_COMPLETE, "tool" to tool.name.lowercase())
        if (saveImages && tool == PdfTool.JPG) publishImages(output)
    }

    fun saveOcrNote() = work {
        val output = state.value.output ?: return@work
        if (output.ocrNoteSaved) return@work
        savePdfOcrNote(context, output.file)
        mutableState.update { it.copy(output = output.copy(ocrNoteSaved = true)) }
        analytics.track(GrowthEvent.NOTE_CREATE, "source" to "ocr")
    }

    fun saveSearchablePdfToLibrary() = work {
        val output = state.value.output ?: return@work
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !output.searchable || output.searchableCopySaved) return@work
        val document = publishSearchablePdf(context, output.file)
        mutableState.update { it.copy(output = output.copy(searchableCopySaved = true)) }
        documentsRepository.insertDocument(document)
        analytics.track(GrowthEvent.PDF_TOOL_EXPORT, "format" to "pdf", "destination" to "library")
    }

    fun saveImagesToGallery() = work {
        val output = state.value.output ?: return@work
        if (output.galleryCount == 0) publishImages(output)
    }

    private suspend fun publishImages(output: ToolOutput) {
        val count = context.saveJpegsToGallery(output.file)
        mutableState.update { it.copy(output = output.copy(galleryCount = count)) }
        analytics.track(GrowthEvent.PDF_TOOL_EXPORT, "format" to "jpg", "destination" to "gallery")
    }

    fun save(uri: Uri) = work {
        val output = state.value.output ?: return@work
        withContext(Dispatchers.IO) {
            val target = requireNotNull(context.contentResolver.openOutputStream(uri, "wt")) {
                "Cannot write to the selected destination."
            }
            target.use { stream -> output.file.inputStream().use { it.copyTo(stream) } }
        }
        mutableState.update { it.copy(saved = true) }
        analytics.track(GrowthEvent.PDF_TOOL_EXPORT, "format" to output.file.extension)
    }

    fun cancel() {
        if (state.value.busy) job?.cancel()
    }

    fun showError(message: String) {
        mutableState.update { it.copy(error = message) }
    }

    private fun work(block: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, error = null) }
        job = viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (input: MergeInputException) {
                mergePasswords.remove(input.uri)
                updateMergeAccess(input.uri, input.issue.toMergeAccess())
                showError("Check the marked file before merging again.")
            } catch (_: InvalidPasswordException) {
                showError("The PDF is locked or the password is incorrect.")
            } catch (error: IllegalArgumentException) {
                showError(error.message ?: "Check the selected files and options.")
            } catch (error: IllegalStateException) {
                NonFatal.report("pdf_tool_state", error)
                showError(error.message ?: "Could not finish the operation.")
            } catch (_: SecurityException) {
                showError("File access expired. Choose the source or destination again.")
            } catch (error: java.util.zip.ZipException) {
                NonFatal.report("pdf_tool_zip", error)
                showError("This Office file looks corrupted or uses an unsupported archive format.")
            } catch (error: java.io.FileNotFoundException) {
                NonFatal.report("pdf_tool_missing", error)
                showError("File access expired. Please select the file again.")
            } catch (error: IOException) {
                NonFatal.report("pdf_tool_io", error)
                showError("Could not read or write the document. Check the file and available storage.")
            } catch (error: Exception) {
                NonFatal.report("pdf_tool_processing", error)
                showError("This file could not be processed. Check its format and try again.")
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    override fun onCleared() {
        mergePasswords.clear()
        super.onCleared()
    }

    private fun readMergeInput(uri: Uri): ToolInput = try {
        readInput(uri)
    } catch (_: SecurityException) {
        ToolInput(uri, uri.lastPathSegment ?: "Selected PDF", null)
    } catch (_: IllegalArgumentException) {
        ToolInput(uri, uri.lastPathSegment ?: "Selected PDF", null)
    }

    private fun readInput(uri: Uri): ToolInput {
        if (uri.scheme == "content" && uri.authority == "${context.packageName}.provider" &&
            uri.lastPathSegment?.startsWith("capture-") == true) {
            return ToolInput(uri, "Camera page", null)
        }
        return context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
            ToolInput(
                uri,
                if (nameColumn >= 0) cursor.getString(nameColumn) ?: "Selected file" else "Selected file",
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                    Formatter.formatFileSize(context, cursor.getLong(sizeColumn))
                } else null,
            )
        } ?: ToolInput(uri, "Selected file", null)
    }
}
