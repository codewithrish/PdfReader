package com.codewithrish.pdfreader.ui.screen.document_viewer

import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.stringResource
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.ui.screen.tools.toolTitle
import com.codewithrish.pdfreader.ui.util.shareDocument
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.ui.screen.document_viewer.viewer.pdf.PdfPageRequest
import com.codewithrish.pdfreader.ui.screen.document_viewer.viewer.pdf.PdfViewerPdfium
import com.codewithrish.pdfreader.ui.screen.home.DocumentActions
import com.codewithrish.pdfreader.ui.screen.home.DocumentActionsViewModel
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.util.documentUri
import com.shockwave.pdfium.PdfPasswordException
import kotlinx.coroutines.launch

private enum class ReaderStatus { OPENING, PASSWORD, READY, ERROR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewDocumentScreen(
    initialDocument: Document,
    goBack: () -> Unit,
    onTool: (PdfTool, Document) -> Unit,
) {
    val context = LocalContext.current
    val actions: DocumentActionsViewModel = hiltViewModel()
    val handoff = LocalPdfReadHandoff.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var document by rememberSaveable(initialDocument.id) { mutableStateOf(initialDocument) }
    val uri = remember(document.uri, document.path) { runCatching { context.documentUri(document) }.getOrNull() }
    var submittedPassword by remember(uri) { mutableStateOf(handoff.take(document.uri).orEmpty()) }
    var status by remember(uri) {
        mutableStateOf(when {
            uri == null -> ReaderStatus.ERROR
            document.isLocked && submittedPassword.isEmpty() -> ReaderStatus.PASSWORD
            else -> ReaderStatus.OPENING
        })
    }
    var openedPassword by remember(uri) { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var toolsVisible by rememberSaveable { mutableStateOf(false) }
    var searchTerm by rememberSaveable { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    val noMatchText = stringResource(R.string.viewer_no_matches)
    val searchFailedText = stringResource(R.string.viewer_search_failed)
    var rejected by remember(uri) { mutableStateOf(false) }
    var attempt by remember(uri) { mutableIntStateOf(0) }
    var pageCount by remember(uri) { mutableIntStateOf(0) }
    var page by rememberSaveable(uri) { mutableIntStateOf(0) }
    var request by remember(uri) { mutableStateOf<PdfPageRequest?>(null) }
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var menuVisible by rememberSaveable { mutableStateOf(false) }
    var jumpVisible by rememberSaveable { mutableStateOf(false) }
    val stage = MaterialTheme.colorScheme.surfaceContainerHigh
    val immersive = fullScreen && status == ReaderStatus.READY
    val window = LocalActivity.current?.window

    BackHandler(enabled = immersive) { fullScreen = false }
    DisposableEffect(window, immersive) {
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousBehavior = controller?.systemBarsBehavior
        if (immersive && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (immersive && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                previousBehavior?.let { controller.systemBarsBehavior = it }
            }
        }
    }

    fun requestPage(target: Int) {
        if (target in 0 until pageCount) request = PdfPageRequest(target, (request?.sequence ?: 0) + 1)
    }

    fun submit(password: String) {
        if (password.isEmpty()) return
        submittedPassword = password
        rejected = false
        request = null
        attempt++
        status = ReaderStatus.OPENING
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = stage,
        contentWindowInsets = if (immersive) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
        topBar = {
            if (!immersive) TopAppBar(
                title = {
                    Column {
                        Text(document.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                status == ReaderStatus.PASSWORD -> "Password protected"
                                pageCount > 0 -> "$pageCount pages"
                                else -> "PDF document"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = goBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (status == ReaderStatus.READY) {
                        IconButton(onClick = { searchVisible = true }) {
                            Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.viewer_search))
                        }
                        if (document.id >= 0) IconButton(onClick = {
                            actions.bookmark(document.id, !document.bookmarked)
                            document = document.copy(bookmarked = !document.bookmarked)
                        }) {
                            Icon(if (document.bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = stringResource(R.string.viewer_bookmark))
                        }
                        IconButton(onClick = {
                            try { context.shareDocument(document) }
                            catch (error: Exception) {
                                NonFatal.report("pdf_reader_share", error)
                            }
                        }) {
                            Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.viewer_share))
                        }
                        IconButton(onClick = { toolsVisible = true }) {
                            Icon(Icons.Outlined.GridView, contentDescription = stringResource(R.string.feature_tools))
                        }
                    }
                    if (document.id >= 0) IconButton(onClick = { menuVisible = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "PDF options")
                    }
                },
            )
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
            if (uri != null && status in listOf(ReaderStatus.OPENING, ReaderStatus.READY)) {
                val currentAttempt = attempt
                PdfViewerPdfium(
                    uri = uri,
                    attempt = currentAttempt,
                    password = submittedPassword,
                    request = request,
                    onLoaded = { count ->
                        if (attempt == currentAttempt) {
                            pageCount = count
                            status = if (count == 0) ReaderStatus.ERROR else ReaderStatus.READY
                            openedPassword = submittedPassword
                            submittedPassword = ""
                            if (page > 0) requestPage(page)
                        }
                    },
                    onPageChanged = { if (status == ReaderStatus.READY) page = it },
                    onError = { error ->
                        if (attempt == currentAttempt) {
                            if (error is PdfPasswordException) {
                                rejected = submittedPassword.isNotEmpty()
                                if (!document.isLocked) {
                                    document = document.copy(isLocked = true)
                                    if (document.id >= 0) actions.markPasswordProtected(document.id)
                                }
                                status = ReaderStatus.PASSWORD
                            } else {
                                status = ReaderStatus.ERROR
                            }
                            submittedPassword = ""
                        }
                    },
                    onTap = { if (status == ReaderStatus.READY) fullScreen = !fullScreen },
                    background = stage,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            AnimatedContent(
                targetState = status,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.fillMaxSize(),
                label = "PDF reader state",
            ) { state ->
                when (state) {
                    ReaderStatus.READY -> Unit
                    ReaderStatus.OPENING -> Box(
                        Modifier.fillMaxSize().background(stage),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                    ReaderStatus.PASSWORD -> Unit
                    ReaderStatus.ERROR -> Box(
                        Modifier.fillMaxSize().background(stage).padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
                            Column(
                                Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
                                Text("Could not open this PDF", style = MaterialTheme.typography.headlineSmall)
                                Text("Check that the file is still available, then try again.", textAlign = TextAlign.Center)
                                if (uri != null) {
                                    Button(onClick = { attempt++; status = ReaderStatus.OPENING }) { Text("Try again") }
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = status == ReaderStatus.READY && !immersive,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    tonalElevation = 3.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 5.dp)) {
                        IconButton(onClick = { requestPage(page - 1) }, enabled = page > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                        }
                        TextButton(onClick = { jumpVisible = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Page ${page + 1} of $pageCount")
                        }
                        IconButton(onClick = { requestPage(page + 1) }, enabled = page + 1 < pageCount) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                        }
                    }
                }
            }
        }
    }

    if (status == ReaderStatus.PASSWORD) {
        PdfUnlockSheet(
            documentName = document.name,
            busy = false,
            error = if (rejected) "Incorrect password. Try again." else null,
            onEdit = { rejected = false },
            onDismiss = goBack,
            onSubmit = ::submit,
        )
    }
    if (jumpVisible) {
        var target by rememberSaveable { mutableStateOf((page + 1).toString()) }
        val next = target.toIntOrNull()?.takeIf { it in 1..pageCount }
        AlertDialog(
            onDismissRequest = { jumpVisible = false },
            title = { Text("Go to page") },
            text = {
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it.filter(Char::isDigit).take(7) },
                    label = { Text("Page number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = { next?.let { requestPage(it - 1) }; jumpVisible = false }, enabled = next != null) {
                    Text("Go")
                }
            },
            dismissButton = { TextButton(onClick = { jumpVisible = false }) { Text("Cancel") } },
        )
    }
    if (searchVisible) {
        AlertDialog(
            onDismissRequest = { if (!finding) searchVisible = false },
            title = { Text(stringResource(R.string.viewer_search)) },
            text = {
                OutlinedTextField(
                    value = searchTerm, onValueChange = { searchTerm = it.take(200) },
                    label = { Text(stringResource(R.string.viewer_search)) },
                    singleLine = true, enabled = !finding,
                )
            },
            confirmButton = {
                TextButton(enabled = searchTerm.isNotBlank() && !finding, onClick = {
                    val input = uri ?: return@TextButton
                    val term = searchTerm.trim()
                    finding = true
                    scope.launch {
                        try {
                            val match = PdfToolProcessor(context).findPage(input, openedPassword, term, page)
                            searchVisible = false
                            if (match != null) requestPage(match) else snackbar.showSnackbar(noMatchText)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            NonFatal.report("pdf_reader_search", error)
                            searchVisible = false
                            snackbar.showSnackbar(searchFailedText)
                        } finally { finding = false }
                    }
                }) { Text(stringResource(R.string.viewer_search)) }
            },
            dismissButton = {
                TextButton(enabled = !finding, onClick = { searchVisible = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
    if (toolsVisible) {
        ModalBottomSheet(onDismissRequest = { toolsVisible = false }) {
            val launchOneSend = LocalOneSendLauncher.current
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text(stringResource(R.string.feature_tools), style = MaterialTheme.typography.titleLarge)
                if (uri != null) {
                    TextButton(onClick = { toolsVisible = false; launchOneSend(listOf(uri), false) }) {
                        Text(stringResource(R.string.onesend_send_via))
                    }
                }
                listOf(PdfTool.COMPRESS, PdfTool.SIGN, PdfTool.FORM, PdfTool.SPLIT,
                    PdfTool.EXTRACT, PdfTool.PROTECT, PdfTool.SUMMARY, PdfTool.TRANSLATE).forEach { tool ->
                    TextButton(onClick = { toolsVisible = false; onTool(tool, document) }) { Text(toolTitle(tool)) }
                }
                TextButton(onClick = { toolsVisible = false; fullScreen = true }) {
                    Icon(Icons.Outlined.Fullscreen, null)
                    Text(stringResource(R.string.viewer_fullscreen))
                }
            }
        }
    }
    if (menuVisible) {
        DocumentActions(
            document = document,
            onDismiss = { menuVisible = false },
            onBookmark = { id, bookmarked ->
                actions.bookmark(id, bookmarked)
                document = document.copy(bookmarked = bookmarked)
            },
            onChanged = { updated -> if (updated == null) goBack() else document = updated },
            onTool = onTool,
            onMessage = { message -> scope.launch { snackbar.showSnackbar(message) } },
        )
    }
    TrackScreenViewEvent(screenName = "Document View Screen")
}
