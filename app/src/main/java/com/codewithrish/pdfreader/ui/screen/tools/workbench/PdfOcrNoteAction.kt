package com.codewithrish.pdfreader.ui.screen.tools.workbench

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.extractTextPages
import com.codewithrish.pdfreader.ui.screen.notes.Note
import com.codewithrish.pdfreader.ui.screen.notes.NotesStore
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Composable
internal fun PdfOcrNoteAction(saved: Boolean, enabled: Boolean, onSave: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    if (saved) {
        Text(stringResource(R.string.ocr_note_saved), style = MaterialTheme.typography.bodySmall)
    } else {
        TextButton(enabled = enabled, onClick = { confirming = true }) {
            Text(stringResource(R.string.ocr_note_save))
        }
    }
    if (confirming && !saved) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.ocr_note_confirm)) },
            text = { Text(stringResource(R.string.ocr_note_confirm_body)) },
            confirmButton = {
                TextButton(enabled = enabled, onClick = {
                    confirming = false
                    onSave()
                }) { Text(stringResource(R.string.ocr_note_save)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

internal suspend fun savePdfOcrNote(context: Context, file: File): Note = withContext(Dispatchers.IO) {
    val text = PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir)).use {
        extractTextPages(it).filter(String::isNotBlank).joinToString("\n\n")
    }
    require(text.isNotBlank()) { context.getString(R.string.ocr_no_text) }
    require(text.length <= 100_000) { context.getString(R.string.ocr_note_too_large) }
    Note(id = UUID.randomUUID().toString(), title = file.nameWithoutExtension.take(160), body = text)
        .also(NotesStore(context)::save)
}
