package com.codewithrish.pdfreader.navigation

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import com.codewithrish.pdfreader.navigation.wrapper.DockSwitch
import com.codewithrish.pdfreader.navigation.wrapper.NavigationRevealState
import com.codewithrish.pdfreader.navigation.wrapper.dockSlideDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class DockTabTransitionTest {
    @Test
    fun everyPairMovesInTheDirectionOfTheDestination() {
        for (from in TopLevelDestination.entries) {
            for (to in TopLevelDestination.entries) {
                val expected = when {
                    from == to -> null
                    from.ordinal < to.ordinal -> SlideDirection.Start
                    else -> SlideDirection.End
                }
                assertEquals("$from to $to", expected, dockSlideDirection(from, to))
            }
        }
    }

    @Test
    fun destinationsOutsideTheDockUseTheOrdinaryNavigationMotion() {
        assertNull(dockSlideDirection(null, TopLevelDestination.SETTINGS))
        assertNull(dockSlideDirection(TopLevelDestination.TOOLS, null))
    }
    @Test
    fun dockSelectionBlursTheOutgoingScreenWhilePredictiveBackRevealsThePreviousScreen() {
        val dockSwitch = DockSwitch(from = "home", to = "tools")
        val navigating = NavigationRevealState("tools", "home", listOf("home", "tools"), dockSwitch)
        assertTrue(navigating.leavesOnDockSwitch("home"))
        assertFalse(navigating.arrivesOnBack("tools"))
        // Navigation's current entry remains Tools until the gesture commits.
        assertTrue(navigating.arrivesOnBack("home"))
        val returned = NavigationRevealState("home", null, listOf("tools", "home"), dockSwitch)
        assertTrue(returned.arrivesOnBack("home"))
        assertFalse(returned.leavesOnDockSwitch("tools"))
    }

    @Test
    fun ordinaryForwardNavigationKeepsTheNewScreenSharp() {
        val navigating = NavigationRevealState("theme", "settings", listOf("settings", "theme"), null)
        assertFalse(navigating.arrivesOnBack("theme"))
        assertFalse(navigating.leavesOnDockSwitch("settings"))
    }

}
