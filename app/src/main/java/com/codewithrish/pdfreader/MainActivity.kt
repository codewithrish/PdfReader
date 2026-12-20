package com.codewithrish.pdfreader

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.net.Uri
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
import com.codewithrish.pdfreader.ui.screen.tools.workbench.pdfToolScreen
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminderNote = intent.getStringExtra(NOTE_REMINDER_EXTRA)
        taskReminder = intent.getStringExtra(OPEN_REMINDER_EXTRA)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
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
            ) {
                PdfReaderTheme(
                    darkTheme = themeSettings.darkTheme,
                    androidTheme = themeSettings.androidTheme,
                    disableDynamicTheming = themeSettings.disableDynamicTheming,
                ) {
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
                            privateGalleryScreen(goBack = rootNavController::navigateUp)
                            videoScreen(goBack = rootNavController::navigateUp)
                            galleryScreen(
                                onVideo = rootNavController::navigateToVideo,
                                onPrivateGallery = rootNavController::navigateToPrivateGallery,
                                goBack = rootNavController::navigateUp,
                                onCreatePdf = { sources -> rootNavController.navigateToPdfTool(PdfTool.IMAGE, sources) },
                            )
                            pdfToolScreen(goBack = rootNavController::navigateUp)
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