package com.codewithrish.pdfreader.navigation.wrapper

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.codewithrish.pdfreader.ui.theme.studioBackdrop
import com.codewithrish.pdfreader.ui.theme.studioPalette

internal data class DockSwitch(val from: String, val to: String)

internal data class NavigationRevealState(
    val current: String?,
    val previous: String?,
    val visible: List<String>,
    val dockSwitch: DockSwitch?,
) {
    fun arrivesOnBack(entry: String): Boolean {
        val current = current ?: return false
        // A predictive Back target is already visible while the outgoing entry is still current.
        if (entry != current) return true
        val isDockArrival = dockSwitch?.let { it.to == entry && it.from in visible } == true
        return !isDockArrival && visible.any { it != entry && it != previous }
    }

    fun leavesOnDockSwitch(entry: String): Boolean =
        dockSwitch?.let { current == it.to && entry == it.from } == true
}

internal val LocalNavigationRevealState = staticCompositionLocalOf<NavigationRevealState?> { null }

@Composable
internal fun NavigationReveal(
    controller: NavHostController,
    dockSwitch: DockSwitch? = null,
    content: @Composable () -> Unit,
) {
    val current by controller.currentBackStackEntryAsState()
    val visible by controller.visibleEntries.collectAsState()
    val state = NavigationRevealState(current?.id, controller.previousBackStackEntry?.id, visible.map { it.id }, dockSwitch)
    CompositionLocalProvider(LocalNavigationRevealState provides state, content = content)
}

@Composable
internal fun AnimatedContentScope.BackRevealSurface(
    revealedByBack: Boolean,
    leavingOnDockSwitch: Boolean = false,
    content: @Composable () -> Unit,
) {
    val radius = transition.animateDp(
        transitionSpec = {
            if (leavingOnDockSwitch && targetState == EnterExitState.PostExit) {
                tween(120)
            } else {
                // Keep the reveal frosted while the foreground shrinks, then sharpen as it fades.
                tween(
                    durationMillis = AnimationTransition.BackDuration - AnimationTransition.BackRevealDelay,
                    delayMillis = AnimationTransition.BackRevealDelay,
                )
            }
        },
        label = "Previous screen blur",
    ) { stage ->
        val showBlur = (revealedByBack && stage == EnterExitState.PreEnter) ||
            (leavingOnDockSwitch && stage == EnterExitState.PostExit)
        if (showBlur) 14.dp else 0.dp
    }
    val palette = studioPalette()
    val window = LocalWindowInfo.current
    var top by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { top = it.positionInRoot().y }
            .graphicsLayer {
                val px = radius.value.toPx()
                renderEffect = if (px > 0.5f) BlurEffect(px, px, TileMode.Clamp) else null
            }
            .drawWithCache {
                // Keep each opaque screen aligned with the window's Studio gradient.
                val height = window.containerSize.height.toFloat()
                val backdrop = if (height > 0f) studioBackdrop(palette, -top, height - top) else studioBackdrop(palette)
                onDrawBehind { drawRect(backdrop) }
            },
    ) { content() }
}
