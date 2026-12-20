package com.codewithrish.pdfreader.ui.screen.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GalleryPagerTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun swipingAndTappingFilmstripOpenTheExpectedPhoto() {
        showGallery()
        compose.onNodeWithText("Page 1").assertIsDisplayed()
        compose.onNodeWithTag("galleryPager").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Page 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Show photo 3, Sample 3").performClick()
        compose.onNodeWithText("Page 3").assertIsDisplayed()
    }

    @Test
    fun aZoomedPhotoPansUntilZoomIsReset() {
        showGallery()
        val viewer = compose.onNodeWithTag("galleryPager")
        viewer.performTouchInput { doubleClick(center) }
        viewer.performTouchInput { swipeLeft() }
        compose.onNodeWithText("Page 1").assertIsDisplayed()

        viewer.performTouchInput { doubleClick(center) }
        viewer.performTouchInput { swipeLeft() }
        compose.onNodeWithText("Page 2").assertIsDisplayed()
    }

    private fun showGallery() {
        compose.setContent {
            PdfReaderTheme {
                val pager = rememberPagerState { 3 }
                Column {
                    GalleryPager(
                        pager = pager,
                        itemKey = { it },
                        modifier = Modifier.fillMaxWidth().height(280.dp).testTag("galleryPager"),
                    ) { index, transform ->
                        Box(transform, contentAlignment = Alignment.Center) { Text("Page ${index + 1}") }
                    }
                    GalleryFilmstrip(pager, { it }, { "Sample ${it + 1}" }) { _, layout ->
                        Box(layout)
                    }
                }
            }
        }
    }
}
