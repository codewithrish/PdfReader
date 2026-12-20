package com.codewithrish.pdfreader.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.codewithrish.pdfreader.navigation.wrapper.AnimationTransition
import com.codewithrish.pdfreader.navigation.wrapper.NavigationReveal
import com.codewithrish.pdfreader.navigation.wrapper.dashboardComposable
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import kotlinx.serialization.Serializable
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 31)
class BackRevealTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun backShrinksTheSolidForegroundAndThenSharpensThePreviousScreen() {
        lateinit var nav: NavHostController
        val foreground = Color(0.1f, 0.2f, 0.8f)
        compose.setContent {
            PdfReaderTheme {
                nav = rememberNavController()
                NavigationReveal(nav) {
                    NavHost(
                        nav,
                        startDestination = Previous,
                        modifier = Modifier.testTag("host"),
                        popEnterTransition = AnimationTransition.popEnterTransition,
                        popExitTransition = AnimationTransition.popExitTransition,
                    ) {
                        dashboardComposable<Previous> {
                            Box(Modifier.fillMaxSize().background(Color.White).padding(top = 8.dp)) {
                                Box(Modifier.fillMaxWidth().height(4.dp).background(Color.Black))
                            }
                        }
                        dashboardComposable<Foreground> {
                            Box(Modifier.fillMaxSize().background(foreground))
                        }
                    }
                }
            }
        }
        compose.runOnIdle { nav.navigate(Foreground) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        compose.runOnIdle { nav.popBackStack() }
        compose.mainClock.advanceTimeBy(144)

        val stripeY = with(compose.density) { 10.dp.toPx().roundToInt() }
        val host = compose.onNodeWithTag("host")
        val during = host.captureToImage().toPixelMap()
        val center = during[during.width / 2, during.height / 2]
        val blurredStripe = during[during.width / 2, stripeY]
        assertTrue("The shrinking foreground should still be solid", center.blue > 0.7f && center.red < 0.2f)
        assertTrue("The stripe should be blurred while Back is in progress", blurredStripe.red in 0.2f..0.95f)

        compose.mainClock.advanceTimeBy(400)
        val after = host.captureToImage().toPixelMap()
        assertTrue("The revealed stripe should be sharp", after[after.width / 2, stripeY].red < 0.1f)
    }

    @Serializable
    private data object Previous

    @Serializable
    private data object Foreground
}
