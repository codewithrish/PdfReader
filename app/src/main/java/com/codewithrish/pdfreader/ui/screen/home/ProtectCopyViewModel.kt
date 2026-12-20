package com.codewithrish.pdfreader.ui.screen.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.ui.util.documentUri
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

internal data class ProtectCopyState(
    val checking: Boolean = true,
    val needsOwnerPassword: Boolean = false,
    val busy: Boolean = false,
    val prepared: Boolean = false,
    val pickDestination: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
internal class ProtectCopyViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val processor = PdfToolProcessor(context)
    private val mutableState = MutableStateFlow(ProtectCopyState())
    val state = mutableState.asStateFlow()
    private var document: Document? = null
    private var source: Uri? = null
    private var output: File? = null
    private var inspection: Job? = null

    fun open(document: Document) {
        if (this.document?.uri == document.uri) return
        reset()
        this.document = document
        mutableState.value = ProtectCopyState(needsOwnerPassword = document.isLocked)
        inspection = viewModelScope.launch {
            try {
                val uri = context.documentUri(document)
                source = uri
                val encrypted = processor.inspect(uri, "").encrypted
                mutableState.value = ProtectCopyState(checking = false, needsOwnerPassword = encrypted)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: InvalidPasswordException) {
                mutableState.value = ProtectCopyState(checking = false, needsOwnerPassword = true)
            } catch (_: Exception) {
                mutableState.value = ProtectCopyState(checking = false, error = "Could not read the original PDF.")
            }
        }
    }

    fun prepare(password: String, ownerPassword: String) {
        val current = state.value
        val uri = source ?: return
        if (current.checking || current.busy) return
        if (output != null) {
            mutableState.value = current.copy(pickDestination = true, error = null)
            return
        }
        if (password.isBlank()) return

        mutableState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            // Retain only the encrypted output while the Android file picker is open.
            val temporary = File(context.cacheDir, "protected-${java.util.UUID.randomUUID()}.pdf")
            try {
                processor.run(
                    PdfTool.PROTECT, listOf(uri),
                    PdfToolOptions(inputPassword = ownerPassword, outputPassword = password),
                    temporary,
                )
                output = temporary
                mutableState.value = state.value.copy(busy = false, prepared = true, pickDestination = true)
            } catch (cancelled: CancellationException) {
                temporary.delete()
                throw cancelled
            } catch (_: InvalidPasswordException) {
                temporary.delete()
                mutableState.value = state.value.copy(
                    busy = false,
                    needsOwnerPassword = true,
                    error = "Enter the original PDF’s correct owner password.",
                )
            } catch (invalid: IllegalArgumentException) {
                temporary.delete()
                mutableState.value = state.value.copy(busy = false, error = invalid.message ?: "Could not protect the PDF.")
            } catch (_: Exception) {
                temporary.delete()
                mutableState.value = state.value.copy(busy = false, error = "Could not protect the PDF.")
            }
        }
    }

    fun destinationPickerOpened() {
        mutableState.value = state.value.copy(pickDestination = false)
    }

    fun destinationPickerUnavailable() {
        mutableState.value = state.value.copy(error = "Could not open the Android file picker.")
    }

    fun save(destination: Uri) {
        val file = output ?: return
        if (state.value.busy) return
        if (destination == source) {
            mutableState.value = state.value.copy(error = "Choose a different file so the original stays unchanged.")
            return
        }
        mutableState.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val stream = requireNotNull(context.contentResolver.openOutputStream(destination, "wt"))
                    stream.use { target -> file.inputStream().use { it.copyTo(target) } }
                }
                discardOutput()
                mutableState.value = state.value.copy(busy = false, prepared = false, saved = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = state.value.copy(busy = false, error = "Could not save the protected copy. Choose another location.")
            }
        }
    }

    fun edited() {
        discardOutput()
        mutableState.value = state.value.copy(prepared = false, error = null)
    }

    fun reset() {
        inspection?.cancel()
        inspection = null
        discardOutput()
        document = null
        source = null
        mutableState.value = ProtectCopyState()
    }

    private fun discardOutput() {
        output?.delete()
        output = null
    }

    override fun onCleared() {
        discardOutput()
        super.onCleared()
    }
}
