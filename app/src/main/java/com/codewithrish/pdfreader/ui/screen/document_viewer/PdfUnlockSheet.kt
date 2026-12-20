package com.codewithrish.pdfreader.ui.screen.document_viewer

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.components.DocumentPasswordField
import com.codewithrish.pdfreader.ui.components.PasswordSheetHeading
import com.codewithrish.pdfreader.ui.screen.home.DocumentActionsViewModel
import com.codewithrish.pdfreader.ui.util.documentUri
import com.shockwave.pdfium.PdfPasswordException
import com.shockwave.pdfium.PdfiumCore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The password is passed once within the current activity. It never enters a route or saved state.
internal class PdfReadHandoff {
    private var credential: Pair<String, String>? = null

    fun set(uri: String, password: String) {
        credential = uri to password
    }

    fun take(uri: String): String? {
        val pending = credential
        credential = null
        return pending?.takeIf { it.first == uri }?.second
    }
}

internal val LocalPdfReadHandoff = staticCompositionLocalOf<PdfReadHandoff> { PdfReadHandoff() }

private enum class PasswordCheck { READABLE, LOCKED, UNAVAILABLE }

private suspend fun checkPdfPassword(context: Context, uri: Uri, password: String): PasswordCheck =
    withContext(Dispatchers.IO) {
        try {
            val core = PdfiumCore(context)
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return@withContext PasswordCheck.UNAVAILABLE
            val pdf = try {
                core.newDocument(descriptor, password)
            } catch (error: Exception) {
                descriptor.close()
                throw error
            }
            try {
                if (core.getPageCount(pdf) > 0) PasswordCheck.READABLE else PasswordCheck.UNAVAILABLE
            } finally {
                core.closeDocument(pdf)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: PdfPasswordException) {
            PasswordCheck.LOCKED
        } catch (_: Exception) {
            PasswordCheck.UNAVAILABLE
        }
    }

@Composable
internal fun PdfLibraryOpenGate(document: Document, onDismiss: () -> Unit, onOpen: (Document) -> Unit) {
    val context = LocalContext.current
    val actions: DocumentActionsViewModel = hiltViewModel()
    val handoff = LocalPdfReadHandoff.current
    val scope = rememberCoroutineScope()
    val uri = remember(document) { runCatching { context.documentUri(document) }.getOrNull() }
    var showPrompt by remember(document.id) { mutableStateOf(document.isLocked && uri != null) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var dismissed by remember { mutableStateOf(false) }

    LaunchedEffect(document.id, uri) {
        if (!showPrompt) {
            when (uri?.let { checkPdfPassword(context, it, "") }) {
                PasswordCheck.LOCKED -> {
                    actions.markPasswordProtected(document.id)
                    showPrompt = true
                }
                else -> onOpen(document)
            }
        }
    }

    if (showPrompt && uri != null) {
        PdfUnlockSheet(
            documentName = document.name,
            busy = checking,
            error = error,
            onEdit = { error = null },
            onDismiss = {
                dismissed = true
                onDismiss()
            },
            onSubmit = { password ->
                if (!checking) {
                    checking = true
                    scope.launch {
                        val result = checkPdfPassword(context, uri, password)
                        if (dismissed) return@launch
                        when (result) {
                            PasswordCheck.READABLE -> {
                                handoff.set(document.uri, password)
                                onOpen(document.copy(isLocked = true))
                            }
                            PasswordCheck.LOCKED -> error = "Incorrect password. Try again."
                            PasswordCheck.UNAVAILABLE -> error = "This PDF could not be opened."
                        }
                        checking = false
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PdfUnlockSheet(
    documentName: String,
    busy: Boolean,
    error: String?,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
    actionLabel: String = "Open PDF",
    explanation: String? = null,
) {
    var password by remember { mutableStateOf("") }
    val checking by rememberUpdatedState(busy)
    LaunchedEffect(error) {
        if (error != null) password = ""
    }

    fun submit() {
        if (!busy && password.isNotEmpty()) onSubmit(password)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !checking || it != SheetValue.Hidden },
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PasswordSheetHeading("Unlock PDF", documentName, "Cancel unlock", onDismiss, canDismiss = !busy)
            explanation?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            DocumentPasswordField(
                value = password,
                label = "PDF password",
                onChange = { if (!busy) { password = it; onEdit() } },
                error = error,
                onSubmit = ::submit,
            )
            Button(
                onClick = ::submit,
                enabled = !busy && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp).size(18.dp), strokeWidth = 2.dp)
                    Text("Checking password…")
                } else {
                    Text(actionLabel)
                }
            }
        }
    }
}
