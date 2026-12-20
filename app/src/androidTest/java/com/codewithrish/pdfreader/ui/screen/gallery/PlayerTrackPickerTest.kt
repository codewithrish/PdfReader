package com.codewithrish.pdfreader.ui.screen.gallery

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.screen.gallery.player.PlayerTrack
import com.codewithrish.pdfreader.ui.screen.gallery.player.PlayerTrackKind
import com.codewithrish.pdfreader.ui.screen.gallery.player.PlayerTrackPicker
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerTrackPickerTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun emptyAudioPickerDisplaysMessageAndCanClose() {
        var closed = false
        compose.setContent {
            PdfReaderTheme {
                PlayerTrackPicker(PlayerTrackKind.AUDIO, emptyList(), onChoose = {}, onDismiss = { closed = true })
            }
        }
        compose.onNodeWithText(PlayerTrackKind.AUDIO.emptyMessage).assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test
    fun embeddedSubtitleCanBeSelectedAndTurnedOff() {
        val group = TrackGroup("captions", Format.Builder().setSampleMimeType("text/vtt").build())
        val english = PlayerTrack("English", TrackSelectionOverride(group, 0), selected = true)
        val choices = mutableListOf<PlayerTrack?>()
        compose.setContent {
            PdfReaderTheme {
                PlayerTrackPicker(PlayerTrackKind.SUBTITLES, listOf(english), onChoose = { choices.add(it) }, onDismiss = {})
            }
        }
        compose.onNodeWithText("English").performClick()
        compose.onNodeWithText("Off").performClick()
        compose.runOnIdle { assertEquals(listOf(english, null), choices) }
    }
}
