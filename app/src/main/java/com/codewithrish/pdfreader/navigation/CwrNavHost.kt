package com.codewithrish.pdfreader.navigation

import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import android.net.Uri
import com.codewithrish.pdfreader.navigation.wrapper.AnimationTransition
import com.codewithrish.pdfreader.navigation.wrapper.DockTabTransition
import com.codewithrish.pdfreader.navigation.wrapper.NavigationReveal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import com.codewithrish.pdfreader.ui.screen.notes.NotesRoute
import com.codewithrish.pdfreader.ui.screen.onesend.OneSendNavRoute
import com.codewithrish.pdfreader.ui.screen.reminders.RemindersRoute
import androidx.navigation.compose.NavHost
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.CwrAppState
import com.codewithrish.pdfreader.ui.screen.gallery.navigateToGallery
import com.codewithrish.pdfreader.ui.screen.document_viewer.PdfLibraryOpenGate
import com.codewithrish.pdfreader.ui.screen.bookmark.BookmarksRoute
import com.codewithrish.pdfreader.ui.screen.gallery.galleryTab
import com.codewithrish.pdfreader.ui.screen.gallery.player.navigateToVideo
import com.codewithrish.pdfreader.ui.screen.gallery.privategallery.navigateToPrivateGallery
import com.codewithrish.pdfreader.ui.screen.home.HomeShortcut
import com.codewithrish.pdfreader.ui.screen.home.HomeUsageStore
import com.codewithrish.pdfreader.ui.screen.home.toolShortcut
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.screen.document_viewer.navigateToViewDocument
import com.codewithrish.pdfreader.ui.screen.home.HomeGraph
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.type
import com.codewithrish.pdfreader.ui.screen.home.homeSection
import com.codewithrish.pdfreader.ui.screen.tools.editor.navigateToPdfEditor
import com.codewithrish.pdfreader.ui.screen.tools.zip.navigateToZipExtract
import com.codewithrish.pdfreader.ui.screen.tools.workbench.navigateToPdfTool
import com.codewithrish.pdfreader.ui.screen.workflows.navigateToWorkflows
import com.codewithrish.pdfreader.ui.screen.settings.navigateToLanguageSettings
import com.codewithrish.pdfreader.ui.screen.settings.navigateToThemeSettings
import com.codewithrish.pdfreader.ui.screen.settings.settingsGraph
import com.codewithrish.pdfreader.ui.screen.tools.toolsSection

@Composable
fun CwrNavHost(
    rootNavController: NavHostController,
    appState: CwrAppState,
    modifier: Modifier = Modifier,
) {
    val navController = appState.navController
    val transition = remember(appState) { DockTabTransition { appState.dockSwitch } }
    val context = LocalContext.current
    val analytics = LocalAnalyticsHelper.current
    val usage = remember(context.applicationContext) { HomeUsageStore(context.applicationContext) }
    var pendingPdf by remember { mutableStateOf<Document?>(null) }

    fun trackOpen(document: Document) = analytics.track(
        GrowthEvent.DOCUMENT_OPEN, "format" to document.type.name.lowercase(),
    )

    fun playVideo(document: Document) {
        trackOpen(document)
        usage.recordDocument(document.id)
        usage.recordAction(HomeShortcut.Gallery.id)
        rootNavController.navigateToVideo(document)
    }

    fun openDocument(document: Document) {
        when (document.type) {
            DocumentType.PDF -> pendingPdf = document
            DocumentType.VIDEO -> playVideo(document)
            DocumentType.IMAGE -> {
                trackOpen(document)
                usage.recordDocument(document.id)
                usage.recordAction(HomeShortcut.Gallery.id)
                rootNavController.navigateToGallery(document.id)
            }
            else -> {
                trackOpen(document)
                usage.recordDocument(document.id)
                rootNavController.navigateToViewDocument(document)
            }
        }
    }

    fun openTool(tool: PdfTool, document: Document? = null) {
        analytics.track(GrowthEvent.PDF_TOOL_OPEN, "tool" to tool.name.lowercase())
        usage.recordAction(toolShortcut(tool))
        if (tool == PdfTool.WORKFLOW && document == null) rootNavController.navigateToWorkflows()
        else if (document == null) rootNavController.navigateToPdfTool(tool)
        else rootNavController.navigateToPdfTool(tool, Uri.parse(document.uri))
    }

    fun useShortcut(id: String) {
        when (id) {
            "onesend" -> {
                usage.recordAction(id)
                rootNavController.navigate(OneSendNavRoute()) { launchSingleTop = true }
            }
            "notes" -> rootNavController.navigate(NotesRoute()) { launchSingleTop = true }
            "reminders" -> rootNavController.navigate(RemindersRoute()) { launchSingleTop = true }
            "private" -> rootNavController.navigateToPrivateGallery()
            "library" -> appState.navigateToTopLevelDestination(TopLevelDestination.LIBRARY)
            HomeShortcut.Gallery.id -> appState.navigateToTopLevelDestination(TopLevelDestination.GALLERY)
            HomeShortcut.Bookmarks.id -> {
                usage.recordAction(id)
                navController.navigate(BookmarksRoute) { launchSingleTop = true }
            }
            HomeShortcut.Tools.id -> appState.navigateToTopLevelDestination(TopLevelDestination.TOOLS)
            else -> if (id.startsWith("note:")) {
                rootNavController.navigate(NotesRoute(noteId = id.removePrefix("note:"))) { launchSingleTop = true }
            } else {
                PdfTool.entries.firstOrNull { toolShortcut(it) == id }?.let { openTool(it) }
            }
        }
    }

    NavigationReveal(navController, appState.dockSwitch) {
        NavHost(
            navController = navController,
            startDestination = HomeGraph,
            modifier = modifier.clipToBounds(),
            enterTransition = transition.enter,
            exitTransition = transition.exit,
            popEnterTransition = transition.popEnter,
            popExitTransition = transition.popExit,
            predictivePopEnterTransition = AnimationTransition.predictiveEnter,
            predictivePopExitTransition = AnimationTransition.predictiveExit,
        ) {
            homeSection(
                onDocumentClick = ::openDocument,
                onTool = ::openTool,
                usageStore = usage,
                onShortcut = ::useShortcut,
                onBackFromBookmarks = navController::navigateUp,
            )
            galleryTab(
                onCreatePdf = { sources ->
                    analytics.track(GrowthEvent.PDF_TOOL_OPEN, "tool" to "image")
                    usage.recordAction(toolShortcut(PdfTool.IMAGE))
                    rootNavController.navigateToPdfTool(PdfTool.IMAGE, sources)
                },
                onPrivateGallery = rootNavController::navigateToPrivateGallery,
                onVideo = ::playVideo,
                onVisit = { usage.recordAction(HomeShortcut.Gallery.id) },
            )
            toolsSection(
                onToolClick = { openTool(it) },
                onOneSend = { useShortcut("onesend") },
                onEditPdf = { rootNavController.navigateToPdfEditor() },
                onExtractZip = { rootNavController.navigateToZipExtract() },
            )
            settingsGraph(
                goToThemeSettings = navController::navigateToThemeSettings,
                goToLanguageSettings = navController::navigateToLanguageSettings,
                goBack = navController::navigateUp,
            )
        }
    }

    pendingPdf?.let { document ->
        PdfLibraryOpenGate(
            document = document,
            onDismiss = { pendingPdf = null },
            onOpen = {
                pendingPdf = null
                trackOpen(it)
                usage.recordDocument(it.id)
                rootNavController.navigateToViewDocument(it)
            },
        )
    }
}
