package com.codewithrish.pdfreader

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.type
import com.codewithrish.pdfreader.ui.screen.document_viewer.navigateToViewDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.tracing.trace
import com.codewithrish.pdfreader.MainUiState.Loading
import com.codewithrish.pdfreader.core.analytics.AnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.data.util.TimeZoneMonitor
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.ui.LocalAppLocale
import com.codewithrish.pdfreader.core.ui.LocalTimeZone
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.navigation.wrapper.AnimationTransition
import com.codewithrish.pdfreader.navigation.wrapper.NavigationReveal
import com.codewithrish.pdfreader.ui.CwrApp
import com.codewithrish.pdfreader.ui.screen.notes.notesScreen
import com.codewithrish.pdfreader.ui.screen.notes.NotesRoute
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.screen.onesend.OneSendNavRoute
import com.codewithrish.pdfreader.ui.screen.onesend.oneSendDestination
import com.codewithrish.pdfreader.ui.screen.notes.NOTE_REMINDER_EXTRA
import com.codewithrish.pdfreader.ui.screen.reminders.OPEN_REMINDER_EXTRA
import com.codewithrish.pdfreader.ui.screen.reminders.RemindersRoute
import com.codewithrish.pdfreader.ui.screen.reminders.ReminderRepository
import com.codewithrish.pdfreader.ui.screen.reminders.remindersScreen
import com.codewithrish.pdfreader.ui.DashboardGraphRoute
import com.codewithrish.pdfreader.ui.rememberCwrAppState
import com.codewithrish.pdfreader.ui.screen.document_viewer.documentScreen
import com.codewithrish.pdfreader.ui.screen.gallery.galleryScreen
import com.codewithrish.pdfreader.ui.screen.gallery.player.videoScreen
import com.codewithrish.pdfreader.ui.screen.gallery.player.navigateToVideo
import com.codewithrish.pdfreader.ui.screen.gallery.privategallery.navigateToPrivateGallery
import com.codewithrish.pdfreader.ui.screen.gallery.privategallery.privateGalleryScreen
import com.codewithrish.pdfreader.ui.screen.document_viewer.LocalPdfReadHandoff
import com.codewithrish.pdfreader.ui.screen.document_viewer.PdfReadHandoff
import com.codewithrish.pdfreader.ui.screen.selection.selectDocumentScreen
import com.codewithrish.pdfreader.ui.screen.tools.editor.pdfEditorScreen
import com.codewithrish.pdfreader.ui.screen.tools.zip.isZipFile
import com.codewithrish.pdfreader.ui.screen.tools.zip.navigateToZipExtract
import com.codewithrish.pdfreader.ui.screen.tools.zip.zipExtractScreen
import com.codewithrish.pdfreader.ui.screen.tools.workbench.pdfToolScreen
import com.codewithrish.pdfreader.ui.screen.workflows.workflowScreen
import com.codewithrish.pdfreader.ui.screen.tools.workbench.navigateToPdfTool
import com.codewithrish.pdfreader.ui.screen.tools.ToolType
import com.codewithrish.pdfreader.ui.screen.tools.merge_pdf.mergePdfScreen
import com.codewithrish.pdfreader.ui.screen.tools.merge_pdf.navigateToMergePdf
import com.codewithrish.pdfreader.ui.screen.tools.split_pdf.navigateToSplitPdf
import com.codewithrish.pdfreader.ui.screen.tools.split_pdf.splitPdfScreen
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import com.codewithrish.pdfreader.ui.util.isSystemInDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * [MainViewModel]
 */

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var analyticsHelper: AnalyticsHelper

    @Inject
    lateinit var timeZoneMonitor: TimeZoneMonitor

    @Inject internal lateinit var reminderRepository: ReminderRepository

    private val viewModel: MainViewModel by viewModels()

    private var reminderNote by mutableStateOf<String?>(null)
    private var taskReminder by mutableStateOf<String?>(null)
    private var incomingPdf by mutableStateOf<Uri?>(null)
    private var incomingMultiple by mutableStateOf<List<Uri>>(emptyList())

    @Suppress("DEPRECATION")
    private fun inputFile(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        else -> null
    }?.takeIf { it.scheme == "content" || it.scheme == "file" }

    @Suppress("DEPRECATION")
    private fun inputFiles(intent: Intent): List<Uri> {
        if (intent.action != Intent.ACTION_SEND_MULTIPLE) return emptyList()
        return intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            .orEmpty()
            .filter { it.scheme == "content" || it.scheme == "file" }
    }

    private fun readIncomingDocument(uri: Uri, intentMime: String?): Document {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.take(180).orEmpty().ifBlank { "File" }
        var size = 0L
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }
                            ?.let(cursor::getString)?.take(180)?.ifBlank { name } ?: name
                        size = cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }
                            ?.let(cursor::getLong)?.coerceAtLeast(0) ?: size
                    }
                }
            }
        }
        val resolvedMime = runCatching { contentResolver.getType(uri) }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: intentMime?.takeIf { it.isNotBlank() && it != "*/*" && !it.endsWith("/*") }
            ?: name.substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() }
                ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            ?: "application/octet-stream"
        return Document(
            id = -1, path = "", uri = uri.toString(), name = name, dateTime = 0,
            mimeType = resolvedMime, size = size, bookmarked = false, isLocked = false,
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingPdf = inputFile(intent)
        incomingMultiple = inputFiles(intent)
        reminderNote = intent.getStringExtra(NOTE_REMINDER_EXTRA)
        taskReminder = intent.getStringExtra(OPEN_REMINDER_EXTRA)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            incomingPdf = inputFile(intent)
            incomingMultiple = inputFiles(intent)
            reminderNote = intent.getStringExtra(NOTE_REMINDER_EXTRA)
            taskReminder = intent.getStringExtra(OPEN_REMINDER_EXTRA)
        }
        lifecycleScope.launch {
            try {
                reminderRepository.reschedule()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                NonFatal.report("reminder_startup_schedule", error)
            }
        }

        // We keep this as a mutable state, so that we can track changes inside the composition.
        // This allows us to react to dark/light mode changes.
        var themeSettings by mutableStateOf(
            ThemeSettings(
                darkTheme = true,
                androidTheme = Loading.shouldUseAndroidTheme,
                disableDynamicTheming = Loading.shouldDisableDynamicTheming,
            ),
        )

        var currentAppLanguage by mutableStateOf(Loading.currentAppLanguage)
        var initialThemeReady = false

        // Update the uiState
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    isSystemInDarkTheme(),
                    viewModel.uiState.filterIsInstance<MainUiState.Success>(),
                ) { systemDark, uiState ->
                    ThemeSettings(
                        darkTheme = uiState.shouldUseDarkTheme(systemDark),
                        androidTheme = uiState.shouldUseAndroidTheme,
                        disableDynamicTheming = uiState.shouldDisableDynamicTheming,
                    ) to uiState.currentAppLanguage
                }
                    .onEach { (theme, language) ->
                        themeSettings = theme
                        currentAppLanguage = language
                        initialThemeReady = true
                    }
                    .map { it.first.darkTheme }
                    .distinctUntilChanged()
                    .collect { darkTheme ->
                        trace("cwrEdgeToEdge") {
                            enableEdgeToEdge(
                                statusBarStyle = SystemBarStyle.auto(
                                    lightScrim = android.graphics.Color.TRANSPARENT,
                                    darkScrim = android.graphics.Color.TRANSPARENT,
                                ) { darkTheme },
                                navigationBarStyle = SystemBarStyle.auto(
                                    lightScrim = lightScrim,
                                    darkScrim = darkScrim,
                                ) { darkTheme },
                            )
                        }
                    }
            }
        }

        splashScreen.setKeepOnScreenCondition { !initialThemeReady }

        setContent {
            val appState = rememberCwrAppState(
                timeZoneMonitor = timeZoneMonitor
            )

            val currentTimeZone by appState.currentTimeZone.collectAsStateWithLifecycle()

            val rootNavController = rememberNavController()

            val context = LocalContext.current
            setAppLanguage(context, currentAppLanguage)

            CompositionLocalProvider(
                LocalAnalyticsHelper provides analyticsHelper,
                LocalTimeZone provides currentTimeZone,
                LocalAppLocale provides Locale(currentAppLanguage),
                LocalPdfReadHandoff provides remember { PdfReadHandoff() },
                LocalOneSendLauncher provides remember(rootNavController) {
                    { uris: List<Uri>, receive: Boolean ->
                        rootNavController.navigate(
                            OneSendNavRoute(
                                startOnReceive = receive,
                                initialUris = uris.map(Uri::toString),
                            ),
                        ) { launchSingleTop = true }
                    }
                },
            ) {
                PdfReaderTheme(
                    darkTheme = themeSettings.darkTheme,
                    androidTheme = themeSettings.androidTheme,
                    disableDynamicTheming = themeSettings.disableDynamicTheming,
                ) {
                    LaunchedEffect(incomingPdf) {
                        incomingPdf?.let { uri ->
                            try {
                                val document = withContext(Dispatchers.IO) { readIncomingDocument(uri, intent?.type) }
                                when {
                                    isZipFile(document.mimeType, document.name) -> rootNavController.navigateToZipExtract(uri)
                                    document.type == DocumentType.VIDEO -> rootNavController.navigateToVideo(document)
                                    else -> rootNavController.navigateToViewDocument(document) { launchSingleTop = true }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                NonFatal.report("incoming_file", error)
                            } finally {
                                if (incomingPdf == uri) incomingPdf = null
                            }
                        }
                    }
                    LaunchedEffect(incomingMultiple) {
                        if (incomingMultiple.isNotEmpty()) {
                            val uris = incomingMultiple
                            incomingMultiple = emptyList()
                            try {
                                val docs = withContext(Dispatchers.IO) { uris.map { readIncomingDocument(it, intent?.type) } }
                                when {
                                    docs.all { it.type == DocumentType.IMAGE } -> rootNavController.navigateToPdfTool(PdfTool.IMAGE, uris)
                                    docs.all { it.type == DocumentType.PDF } -> rootNavController.navigateToPdfTool(PdfTool.MERGE, uris)
                                    docs.first().type == DocumentType.VIDEO -> rootNavController.navigateToVideo(docs.first())
                                    else -> rootNavController.navigateToViewDocument(docs.first()) { launchSingleTop = true }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                NonFatal.report("incoming_files", error)
                            }
                        }
                    }
                    LaunchedEffect(reminderNote) {
                        reminderNote?.let { id ->
                            rootNavController.navigate(NotesRoute(id)) { launchSingleTop = true }
                            reminderNote = null
                        }
                    }
                    LaunchedEffect(taskReminder) {
                        taskReminder?.let { id ->
                            rootNavController.navigate(RemindersRoute(id))
                            taskReminder = null
                        }
                    }
                    NavigationReveal(rootNavController) {
                        NavHost(
                            navController = rootNavController,
                            startDestination = DashboardGraphRoute,
                            predictivePopEnterTransition = AnimationTransition.predictiveEnter,
                            predictivePopExitTransition = AnimationTransition.predictiveExit,
                        ) {
                            animatedComposable<DashboardGraphRoute>() {
                                CwrApp(rootNavController, appState)
                            }
                            documentScreen(
                                goBack = rootNavController::navigateUp,
                                onTool = { tool, document ->
                                    rootNavController.navigateToPdfTool(tool, Uri.parse(document.uri))
                                },
                            )
                            // Select File
                            selectDocumentScreen(
                                goBack = rootNavController::navigateUp,
                                goToToolScreen = rootNavController::navigateToTool
                            )
                            notesScreen(onBack = { rootNavController.navigateUp() })
                            remindersScreen(onBack = { rootNavController.navigateUp() })
                            oneSendDestination(onBack = { rootNavController.navigateUp() })
                            privateGalleryScreen(goBack = rootNavController::navigateUp)
                            videoScreen(goBack = rootNavController::navigateUp)
                            galleryScreen(
                                onVideo = rootNavController::navigateToVideo,
                                onPrivateGallery = rootNavController::navigateToPrivateGallery,
                                goBack = rootNavController::navigateUp,
                                onCreatePdf = { sources -> rootNavController.navigateToPdfTool(PdfTool.IMAGE, sources) },
                            )
                            pdfToolScreen(goBack = rootNavController::navigateUp)
                            pdfEditorScreen(
                                onBack = rootNavController::navigateUp,
                                onRunOcr = { uri -> rootNavController.navigateToPdfTool(PdfTool.OCR, uri) },
                            )
                            zipExtractScreen(onBack = rootNavController::navigateUp)
                            workflowScreen(rootNavController)
                            // Tools Screen
                            splitPdfScreen(goBack = rootNavController::navigateUp)
                            mergePdfScreen(goBack = rootNavController::navigateUp)
                        }
                    }
                }
            }
        }
    }
}

fun NavController.navigateToTool(toolType: ToolType, document: Document? = null, selectedDocumentIds: List<Long>? = null) {
    when (toolType) {
        ToolType.SPLIT_PDF -> {
            document?.let {
                navigateToSplitPdf(document.id)
            }
        }
        ToolType.MERGE_PDF -> {
            selectedDocumentIds?.let {
                navigateToMergePdf(selectedDocumentIds)
            }
        }
        ToolType.IMAGE_TO_PDF -> {}
        ToolType.DEFAULT -> {}
    }
}

/**
 * Class for the system theme settings.
 * This wrapping class allows us to combine all the changes and prevent unnecessary recompositions.
 */
data class ThemeSettings(
    val darkTheme: Boolean,
    val androidTheme: Boolean,
    val disableDynamicTheming: Boolean,
)


private val lightScrim = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val darkScrim = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

fun setAppLanguage(context: Context, languageCode: String) {
    val locale = Locale(languageCode)
    Locale.setDefault(locale)

    val config = Configuration(context.resources.configuration)
    config.setLocale(locale)
    context.resources.updateConfiguration(config, context.resources.displayMetrics)
}
