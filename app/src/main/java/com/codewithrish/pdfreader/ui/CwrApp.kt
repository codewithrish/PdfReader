package com.codewithrish.pdfreader.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.navigation.NavHostController
import com.codewithrish.pdfreader.core.designsystem.component.CwrNavigationSuiteScaffold
import com.codewithrish.pdfreader.core.designsystem.component.CwrText
import com.codewithrish.pdfreader.navigation.TopLevelDestination
import com.codewithrish.pdfreader.navigation.dockTab
import com.codewithrish.pdfreader.navigation.CwrNavHost
import com.codewithrish.pdfreader.ui.screen.kaju.KajuAssistantHost
import kotlinx.serialization.Serializable

@Serializable object DashboardGraphRoute

internal val LocalDashboardDockClearance = staticCompositionLocalOf { 0.dp }
internal val LocalGalleryViewing = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CwrApp(
    rootNavController: NavHostController,
    appState: CwrAppState,
    modifier: Modifier = Modifier,
    windowAdaptiveInfo: WindowAdaptiveInfo = currentWindowAdaptiveInfo(),
) {
    MobileOnboarding()
    val selected = appState.currentDestination.dockTab()
    val layoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(windowAdaptiveInfo)
    if (layoutType == NavigationSuiteType.NavigationBar) {
        val density = LocalDensity.current
        val imeVisible = WindowInsets.ime.getBottom(density) > 0
        var viewingMedia by remember(selected) { mutableStateOf(false) }
        val showDock = !imeVisible && !viewingMedia
        val clearance = if (showDock) 84.dp + with(density) { WindowInsets.navigationBars.getBottom(this).toDp() } else 0.dp
        val kajuBottom = if (showDock) 82.dp + with(density) { WindowInsets.navigationBars.getBottom(this).toDp() } else 18.dp
        Box(Modifier.fillMaxSize().imePadding().semantics { testTagsAsResourceId = true }) {
            CompositionLocalProvider(LocalDashboardDockClearance provides clearance, LocalGalleryViewing provides { viewingMedia = it }) {
                DashboardContent(
                    rootNavController,
                    appState,
                    modifier.consumeWindowInsets(WindowInsets.navigationBars),
                )
            }
            if (showDock) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StudioNavigationDock(
                        destinations = appState.topLevelDestinations,
                        selected = selected,
                        onSelect = appState::navigateToTopLevelDestination,
                        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                    )
                }
            }
            if (!imeVisible && !viewingMedia) {
                KajuAssistantHost(
                    rootNavController = rootNavController,
                    appState = appState,
                    showLabelPill = selected == TopLevelDestination.HOME,
                    bottomPadding = kajuBottom,
                )
            }
        }
        return
    }

    CwrNavigationSuiteScaffold (
        navigationSuiteItems = {
            appState.topLevelDestinations.forEach { destination ->
                item(
                    selected = destination == selected,
                    onClick = { appState.navigateToTopLevelDestination(destination) },
                    icon = {
                        Icon(
                            imageVector = destination.unselectedIcon,
                            contentDescription = null,
                        )
                    },
                    selectedIcon = {
                        Icon(
                            imageVector = destination.selectedIcon,
                            contentDescription = null,
                        )
                    },
                    label = { CwrText(stringResource(destination.iconTextId)) },
                    modifier = Modifier.testTag("CwrNavItem"),
                )
            }
        },
        windowAdaptiveInfo = windowAdaptiveInfo,
        modifier = Modifier.imePadding(),
    ) {
        DashboardContent(rootNavController, appState, modifier)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DashboardContent(
    rootNavController: NavHostController,
    appState: CwrAppState,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.semantics {
            testTagsAsResourceId = true
        }.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.statusBars,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                )
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier.consumeWindowInsets(WindowInsets.statusBars),
            ) {
                CwrNavHost(rootNavController = rootNavController, appState = appState)
            }
        }
    }
}
