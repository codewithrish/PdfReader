package com.codewithrish.pdfreader.ui.screen.document_viewer.viewer.pdf

import com.codewithrish.pdfreader.core.analytics.NonFatal
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.github.barteksc.pdfviewer.PDFView
import com.github.barteksc.pdfviewer.scroll.DefaultScrollHandle

internal data class PdfPageRequest(val pageIndex: Int, val sequence: Int)

@Composable
internal fun PdfViewerPdfium(
    uri: Uri,
    attempt: Int,
    password: String,
    request: PdfPageRequest?,
    onLoaded: (Int) -> Unit,
    onPageChanged: (Int) -> Unit,
    onError: (Throwable) -> Unit,
    onTap: () -> Unit,
    background: Color,
    modifier: Modifier = Modifier,
) {
    val onLatestLoaded = rememberUpdatedState(onLoaded)
    val onLatestPageChanged = rememberUpdatedState(onPageChanged)
    val onLatestError = rememberUpdatedState(onError)
    val onLatestTap = rememberUpdatedState(onTap)

    key(uri, attempt) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                PDFView(context, null).apply {
                    setBackgroundColor(background.toArgb())
                    fromUri(uri)
                        .password(password)
                        .scrollHandle(DefaultScrollHandle(context).apply {
                            contentDescription = "PDF page scroll handle"
                        })
                        .enableSwipe(true)
                        .enableDoubletap(true)
                        .spacing(10)
                        .onLoad { onLatestLoaded.value(it) }
                        .onPageChange { page, _ -> onLatestPageChanged.value(page) }
                        .onError {
                            NonFatal.report("pdf_render", it)
                            onLatestError.value(it)
                        }
                        .onTap {
                            onLatestTap.value()
                            false
                        }
                        .load()
                }
            },
            update = { viewer ->
                viewer.setBackgroundColor(background.toArgb())
                if (request != null && request.sequence != viewer.tag) {
                    viewer.tag = request.sequence
                    viewer.jumpTo(request.pageIndex, true)
                }
            },
            onRelease = { it.recycle() },
        )
    }
}
