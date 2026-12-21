package com.codewithrish.pdfreader.navigation

import androidx.annotation.StringRes
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons.Home
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons.HomeSelected
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons.Tools
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons.ToolsSelected
import com.codewithrish.pdfreader.ui.screen.gallery.GalleryTabRoute
import com.codewithrish.pdfreader.ui.screen.home.HomeGraph
import com.codewithrish.pdfreader.ui.screen.home.HomeRoute
import com.codewithrish.pdfreader.ui.screen.home.LibraryRoute
import com.codewithrish.pdfreader.ui.screen.settings.SettingsGraph
import com.codewithrish.pdfreader.ui.screen.settings.SettingsScreen
import com.codewithrish.pdfreader.ui.screen.tools.ToolsGraph
import com.codewithrish.pdfreader.ui.screen.tools.ToolsRoute
import kotlin.reflect.KClass

enum class TopLevelDestination(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    @StringRes val iconTextId: Int,
    @StringRes val titleTextId: Int,
    val route: KClass<*>,
    val baseRoute: KClass<*> = route,
) {
    HOME(
        selectedIcon = HomeSelected,
        unselectedIcon = Home,
        iconTextId = R.string.feature_home,
        titleTextId = R.string.app_name,
        route = HomeRoute::class,
        baseRoute = HomeGraph::class,
    ),

    LIBRARY(
        selectedIcon = Icons.Filled.Folder,
        unselectedIcon = Icons.Outlined.Folder,
        iconTextId = R.string.feature_library,
        titleTextId = R.string.feature_library,
        route = LibraryRoute::class,
    ),

    GALLERY(
        selectedIcon = Icons.Filled.PhotoLibrary,
        unselectedIcon = Icons.Outlined.PhotoLibrary,
        iconTextId = R.string.feature_gallery,
        titleTextId = R.string.feature_gallery,
        route = GalleryTabRoute::class,
    ),

    TOOLS(
        selectedIcon = ToolsSelected,
        unselectedIcon = Tools,
        iconTextId = R.string.feature_tools,
        titleTextId = R.string.app_name,
        route = ToolsRoute::class,
        baseRoute = ToolsGraph::class,
    ),

    SETTINGS(
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = CwrIcons.Settings,
        iconTextId = R.string.settings,
        titleTextId = R.string.settings,
        route = SettingsScreen::class,
        baseRoute = SettingsGraph::class,
    ),
}
internal fun NavDestination?.dockTab(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { tab ->
        this?.hierarchy?.any { it.hasRoute(tab.baseRoute) } == true
    }
