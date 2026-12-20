package com.codewithrish.pdfreader.ui.screen.tools.workbench

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import kotlinx.coroutines.CancellationException

@Composable
internal fun PdfOutputPreview(uri: Uri, password: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val processor = remember(context) { PdfToolProcessor(context) }
    var page by remember(uri) { mutableIntStateOf(1) }
    val count by produceState(0, uri, password) {
        try {
            value = processor.inspect(uri, password).pageCount
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            value = -1
        }
    }
    val rendered by produceState<Result<Bitmap>?>(null, uri, password, page) {
        value = null
        try {
            value = Result.success(processor.preview(uri, password, page - 1))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            value = Result.failure(error)
        }
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("PDF preview", style = MaterialTheme.typography.titleLarge)
                val bitmap = rendered?.getOrNull()
                when {
                    count < 0 || rendered?.isFailure == true ->
                        Text("Could not display this preview. The generated file can still be saved.")
                    bitmap != null ->
                        Image(bitmap.asImageBitmap(), "Page $page", Modifier.fillMaxWidth().heightIn(max = 450.dp))
                    else -> CircularProgressIndicator()
                }
                if (count > 0) {
                    Text("Page $page of $count")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { page-- }, enabled = page > 1) { Text("Previous") }
                        OutlinedButton(onClick = { page++ }, enabled = page < count) { Text("Next") }
                    }
                }
                TextButton(onClick = onClose) { Text("Close preview") }
            }
        }
    }
}
