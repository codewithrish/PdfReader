package com.codewithrish.pdfreader.ui.screen.gallery

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.screen.gallery.player.videoScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun playerRouteCanRegisterInTheAppGraphBeforeOpeningAVideo() {
        compose.setContent {
            val navController = rememberNavController()
            NavHost(navController, startDestination = "library") {
                composable("library") { Text("Library") }
                videoScreen { navController.navigateUp() }
            }
        }

        compose.onNodeWithText("Library").assertIsDisplayed()
    }
}
