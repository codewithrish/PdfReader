package com.codewithrish.pdfreader.ui.screen.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.components.DocumentPasswordField
import com.codewithrish.pdfreader.ui.components.PasswordSheetHeading

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProtectCopySheet(
    document: Document,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    viewModel: ProtectCopyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var ownerPassword by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let(viewModel::save)
    }
    val readyToSave = !state.checking && !state.busy && (
        state.prepared || (password.isNotBlank() && (!state.needsOwnerPassword || ownerPassword.isNotEmpty()))
    )

    LaunchedEffect(document.uri) { viewModel.open(document) }
    LaunchedEffect(state.pickDestination) {
        if (state.pickDestination) {
            // A cancelled picker leaves the encrypted copy available for another save attempt.
            password = ""
            ownerPassword = ""
            viewModel.destinationPickerOpened()
            try {
                picker.launch("${document.name.substringBeforeLast('.', document.name)}-protected.pdf")
            } catch (_: IllegalStateException) {
                viewModel.destinationPickerUnavailable()
            } catch (_: android.content.ActivityNotFoundException) {
                viewModel.destinationPickerUnavailable()
            }
        }
    }
    LaunchedEffect(state.saved) {
        if (state.saved) {
            viewModel.reset()
            onSaved()
        }
    }

    fun submit() {
        if (!readyToSave) return
        focus.clearFocus()
        keyboard?.hide()
        viewModel.prepare(password, ownerPassword)
    }

    fun dismiss() {
        if (!state.busy) {
            viewModel.reset()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = ::dismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !state.busy || it != androidx.compose.material3.SheetValue.Hidden },
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(start = 22.dp, end = 22.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PasswordSheetHeading("Protect PDF", document.name, "Close Protect PDF", ::dismiss, canDismiss = !state.busy)
                Text(
                    if (state.prepared) "Your protected copy is ready to save."
                    else "Set a password for the copy. The original stays unchanged.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.needsOwnerPassword && !state.prepared) {
                    DocumentPasswordField(
                        value = ownerPassword,
                        label = "Original PDF password",
                        onChange = { ownerPassword = it; viewModel.edited() },
                        enabled = !state.busy,
                    )
                }
                if (!state.prepared) {
                    DocumentPasswordField(
                        value = password,
                        label = "New PDF password",
                        onChange = { password = it; viewModel.edited() },
                        enabled = !state.busy,
                        onSubmit = ::submit,
                    )
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            Button(
                onClick = ::submit,
                enabled = readyToSave,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                if (state.busy) CircularProgressIndicator(
                    modifier = Modifier.padding(end = 8.dp).size(18.dp), strokeWidth = 2.dp,
                )
                Text(if (state.busy) "Working…" else "Save protected copy")
            }
        }
    }
}
