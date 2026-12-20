package com.codewithrish.pdfreader.navigation.wrapper

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.navigation.NavBackStackEntry

object AnimationTransition {
    internal const val BackDuration = 280
    internal const val BackRevealDelay = 196
    private const val ENTER_DURATION = 260
    private const val EXIT_DURATION = 190
    private val forward = AnimatedContentTransitionScope.SlideDirection.Left

    internal val backExit = scaleOut(tween(BackDuration), targetScale = 0.7f) +
        fadeOut(tween(BackDuration - BackRevealDelay, delayMillis = BackRevealDelay))

    val enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition) = {
        slideIntoContainer(forward, tween(ENTER_DURATION)) { it / 8 } + fadeIn(tween(ENTER_DURATION))
    }

    val exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition) = {
        slideOutOfContainer(forward, tween(EXIT_DURATION)) { it / 12 } + fadeOut(tween(EXIT_DURATION))
    }

    val popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition) = {
        EnterTransition.None
    }

    val popExitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition) = {
        backExit
    }

    internal val predictiveEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = {
        EnterTransition.None
    }

    internal val predictiveExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = {
        backExit
    }
}

object BottomUpAnimationTransition {
    private const val TRANSITION_DURATION = 350

    val enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition) =
        {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Up, // Bottom-to-Top
                animationSpec = tween(TRANSITION_DURATION)
            )
        }

    val exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition) = {
        slideOutOfContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.Up, // Bottom-to-Top
            animationSpec = tween(TRANSITION_DURATION)
        )
    }

    val popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition) =
        {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Down, // Top-to-Bottom
                animationSpec = tween(TRANSITION_DURATION)
            )
        }

    val popExitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition) =
        {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Down, // Top-to-Bottom
                animationSpec = tween(TRANSITION_DURATION)
            )
        }
}
