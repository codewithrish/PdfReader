package com.codewithrish.pdfreader.ui.screen.workflows

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.AnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.UUID

internal data class WorkflowRun(
    val workflow: Workflow,
    val index: Int = 0,
    val input: Uri? = null,
    val output: File? = null,
    val busy: Boolean = false,
    val passwordRequired: Boolean = false,
    val error: String? = null,
    val exported: Boolean = false,
    val sessionId: UUID = UUID.randomUUID(),
) {
    val step get() = workflow.steps.getOrNull(index)
    val currentFile get() = output != null || input != null
}

internal class WorkflowViewModel(
    private val app: Application,
    private val analytics: AnalyticsHelper,
    private val store: WorkflowStore = WorkflowStore(app),
) : AndroidViewModel(app) {
    private val processor = PdfToolProcessor(app)
    private val mutableWorkflows = MutableStateFlow<List<Workflow>>(emptyList())
    val workflows = mutableWorkflows.asStateFlow()
    private val mutableRun = MutableStateFlow<WorkflowRun?>(null)
    val run = mutableRun.asStateFlow()
    private val mutableStoreError = MutableStateFlow(false)
    val storeError = mutableStoreError.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            try {
                mutableWorkflows.value = withContext(Dispatchers.IO, block = { store.load() })
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                NonFatal.report("workflow_load", error)
                mutableStoreError.value = true
            }
        }
    }

    fun save(workflow: Workflow, onSaved: () -> Unit) {
        if (workflow.validate() != null) return
        viewModelScope.launch {
            try {
                mutableWorkflows.value = withContext(Dispatchers.IO) {
                    store.save(workflow)
                    store.load()
                }
                mutableStoreError.value = false
                analytics.track(GrowthEvent.PDF_TOOL_COMPLETE, "tool" to "workflow_save")
                onSaved()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                NonFatal.report("workflow_save", error)
                mutableStoreError.value = true
            }
        }
    }

    fun start(workflow: Workflow) {
        if (workflow.validate() != null || mutableRun.value?.busy == true) return
        mutableRun.value = WorkflowRun(workflow)
        analytics.track(GrowthEvent.PDF_TOOL_OPEN, "tool" to "workflow")
    }

    fun startByName(name: String) {
        if (mutableRun.value != null) return
        viewModelScope.launch {
            try {
                val workflow = withContext(Dispatchers.IO) { store.find(name) }
                if (workflow != null) start(workflow)
                else mutableStoreError.value = true
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                NonFatal.report("workflow_lookup", error)
                mutableStoreError.value = true
            }
        }
    }

    fun choosePdf(uri: Uri) {
        val current = mutableRun.value ?: return
        if (current.busy || current.currentFile || current.step?.tool?.startsFile != false) return
        mutableRun.value = current.copy(input = uri, error = null)
        advance()
    }

    fun scan(uris: List<Uri>) {
        val current = mutableRun.value ?: return
        if (uris.isEmpty() || current.busy || current.step?.tool != WorkflowTool.SCAN) return
        advance(scanImages = uris)
    }

    fun completePack(file: File) {
        val current = mutableRun.value
        if (current == null || current.busy || current.step?.tool != WorkflowTool.FORM_PACK) {
            file.delete()
            return
        }
        mutableRun.value = current.copy(index = current.index + 1, output = file, error = null)
        markReadyIfFinished()
        advance()
    }

    fun advance(inputText: String = "", password: String = "", scanImages: List<Uri> = emptyList()) {
        if (mutableRun.value?.busy == true) return
        var text = inputText.trim()
        var inputPassword = password
        var images = scanImages
        job = viewModelScope.launch {
            while (true) {
                val current = mutableRun.value ?: break
                val step = current.step ?: break
                val tool = step.tool.pdfTool ?: break
                if (current.passwordRequired && inputPassword.isEmpty()) break
                val sources = if (step.tool == WorkflowTool.SCAN) {
                    if (images.isEmpty()) break
                    images
                } else {
                    listOf(current.output?.let(::uriFor) ?: current.input ?: break)
                }
                if (tool.acceptsText && text.isEmpty()) break
                val options = PdfToolOptions(
                    pages = step.pages.ifBlank { if (tool.requiresPages) "1" else "" },
                    text = text,
                    angle = step.angle,
                    inputPassword = inputPassword,
                )
                mutableRun.value = current.copy(busy = true, error = null)
                var stagedOutput: File? = null
                try {
                    val output = withContext(Dispatchers.IO) {
                        val directory = File(app.cacheDir, "workflows").apply { mkdirs() }
                        val result = Files.createTempDirectory(directory.toPath(), "step-").toFile()
                        val file = File(result, "one-app-workflow.${tool.outputExtension}")
                        try {
                            if (step.tool == WorkflowTool.COMPRESS) {
                                processor.compressToTarget(sources.single(), options.inputPassword, step.targetKb, file)
                            } else {
                                processor.run(tool, sources, options, file, searchableScan = step.searchable)
                            }
                            check(file.length() > 0L)
                            stagedOutput = file
                            file
                        } catch (error: Exception) {
                            result.deleteRecursively()
                            throw error
                        }
                    }
                    mutableRun.value = current.copy(index = current.index + 1, output = output,
                        busy = false, passwordRequired = false, error = null)
                    current.output?.delete()
                    markReadyIfFinished()
                    text = ""
                    inputPassword = ""
                    images = emptyList()
                } catch (error: CancellationException) {
                    stagedOutput?.delete()
                    mutableRun.update { live -> if (live?.sessionId == current.sessionId) current.copy(busy = false) else live }
                    throw error
                } catch (_: InvalidPasswordException) {
                    mutableRun.value = current.copy(busy = false, passwordRequired = true,
                        error = if (inputPassword.isEmpty()) null else app.getString(R.string.workflow_password_wrong))
                    break
                } catch (error: IllegalArgumentException) {
                    mutableRun.value = current.copy(busy = false,
                        error = app.getString(if (step.tool == WorkflowTool.COMPRESS) R.string.tools_target_miss else R.string.workflow_invalid_file, step.targetKb))
                    break
                } catch (error: Exception) {
                    NonFatal.report("workflow_step", error)
                    mutableRun.value = current.copy(busy = false, error = app.getString(R.string.workflow_failed))
                    break
                }
            }
        }
    }

    fun currentUri(): Uri? = mutableRun.value?.let { it.output?.let(::uriFor) ?: it.input }

    suspend fun preview(uri: Uri): Bitmap? = try {
        processor.preview(uri, "", 0)
    } catch (error: CancellationException) {
        throw error
    } catch (_: InvalidPasswordException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (error: Exception) {
        NonFatal.report("workflow_preview", error)
        null
    }

    fun saveCopy(destination: Uri) {
        val current = mutableRun.value ?: return
        val source = currentUri() ?: return
        if (current.busy || destination == source || destination == current.input) return
        job = viewModelScope.launch {
            mutableRun.value = current.copy(busy = true, error = null)
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(app.contentResolver.openInputStream(source)).use { input ->
                        requireNotNull(app.contentResolver.openOutputStream(destination, "wt")).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                mutableRun.value = current.copy(exported = true, error = null)
                analytics.track(GrowthEvent.PDF_TOOL_EXPORT, "destination" to "workflow")
            } catch (error: CancellationException) {
                mutableRun.update { live -> if (live?.sessionId == current.sessionId) current else live }
                throw error
            } catch (error: Exception) {
                NonFatal.report("workflow_export", error)
                mutableRun.value = current.copy(error = app.getString(R.string.workflow_failed))
            }
        }
    }

    fun reportUiError(@androidx.annotation.StringRes message: Int) {
        mutableRun.update { it?.copy(error = app.getString(message)) }
    }

    fun closeRun() {
        job?.cancel()
        mutableRun.value = null
    }

    private fun markReadyIfFinished() {
        val current = mutableRun.value ?: return
        if (current.step == null || current.step?.tool?.isHandoff == true) {
            analytics.track(GrowthEvent.PDF_TOOL_COMPLETE, "tool" to "workflow")
        }
    }

    private fun uriFor(file: File): Uri = FileProvider.getUriForFile(app, "${app.packageName}.provider", file)
}
