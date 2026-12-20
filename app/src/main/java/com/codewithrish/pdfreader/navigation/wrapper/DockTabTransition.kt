package com.codewithrish.pdfreader.navigation.wrapper

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.navigation.NavBackStackEntry
import com.codewithrish.pdfreader.navigation.TopLevelDestination
import com.codewithrish.pdfreader.navigation.dockTab

internal fun dockSlideDirection(from: TopLevelDestination?, to: TopLevelDestination?): SlideDirection? =
    when {
        from == null || to == null || from == to -> null
        from.ordinal < to.ordinal -> SlideDirection.Start
        else -> SlideDirection.End
    }

internal class DockTabTransition(private val selectedSwitch: () -> DockSwitch?) {
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val direction = direction()
        if (direction == null) AnimationTransition.enterTransition(this)
        else slideIntoContainer(direction, tween(AnimationTransition.BackDuration)) { it / 3 }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val direction = direction()
        if (direction == null) AnimationTransition.exitTransition(this)
        else slideOutOfContainer(direction, tween(AnimationTransition.BackDuration)) { it / 3 }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (openedFromDock()) enter(this) else AnimationTransition.popEnterTransition(this)
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (openedFromDock()) exit(this) else AnimationTransition.popExitTransition(this)
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.direction() =
        dockSlideDirection(initialState.destination.dockTab(), targetState.destination.dockTab())

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.openedFromDock() =
        selectedSwitch() == DockSwitch(initialState.id, targetState.id)
}
