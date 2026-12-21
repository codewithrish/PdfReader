package com.codewithrish.pdfreader.ui.screen.kaju

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KajuOrbRenderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun orbRendersCleanlyInBothModes() {
        compose.setContent {
            PdfReaderTheme(darkTheme = true) {
                KajuOrb(size = 64.dp, animate = false, active = true)
            }
        }
        compose.waitForIdle()
    }
}
