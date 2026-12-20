package com.codewithrish.pdfreader.ui.screen.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.ui.theme.StudioControlShape
import com.codewithrish.pdfreader.ui.theme.StudioPrimary
import com.codewithrish.pdfreader.ui.theme.studioPalette
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun GalleryPager(
    pager: PagerState,
    itemKey: (Int) -> Any,
    modifier: Modifier = Modifier,
    slideshow: Boolean = false,
    onTap: () -> Unit = {},
    photo: @Composable (Int, Modifier) -> Unit,
) {
    // Zoom belongs to the active page only. Swiping is restored as soon as it changes.
    var zoomedPage by remember { mutableStateOf<Int?>(null) }
    val zoomed = zoomedPage == pager.currentPage
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(slideshow, zoomed, pager.pageCount, lifecycle) {
        if (slideshow && !zoomed && pager.pageCount > 1) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(3500)
                    if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % pager.pageCount)
                }
            }
        }
    }
    HorizontalPager(state = pager, modifier = modifier, key = itemKey, userScrollEnabled = !zoomed) { page ->
        ZoomableGalleryPage(
            active = page == pager.currentPage,
            onZoom = { active -> zoomedPage = if (active) page else zoomedPage?.takeUnless { it == page } },
            onTap = onTap,
        ) { imageModifier -> photo(page, imageModifier) }
    }
}

@Composable
private fun ZoomableGalleryPage(
    active: Boolean,
    onZoom: (Boolean) -> Unit,
    onTap: () -> Unit,
    photo: @Composable (Modifier) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val latestTap by rememberUpdatedState(onTap)
    val latestZoom by rememberUpdatedState(onZoom)
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
            latestZoom(false)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }
        val height = with(LocalDensity.current) { maxHeight.toPx() }
        val transform = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            val maxX = (scale - 1f) * width / 2
            val maxY = (scale - 1f) * height / 2
            offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
            if (active) latestZoom(scale > 1.01f)
        }
        Box(
            Modifier.fillMaxSize()
                .pointerInput(active) {
                    detectTapGestures(
                        onTap = { if (active) latestTap() },
                        onDoubleTap = {
                            scale = if (scale > 1.01f) 1f else 2.25f
                            offset = Offset.Zero
                            if (active) latestZoom(scale > 1.01f)
                        },
                    )
                }
                .transformable(transform, canPan = { scale > 1.01f }),
        ) {
            photo(Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            })
        }
    }
}

@Composable
internal fun GalleryFilmstrip(
    pager: PagerState,
    key: (Int) -> Any,
    name: (Int) -> String,
    photo: @Composable (Int, Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val palette = studioPalette()
    val strip = rememberLazyListState()
    LaunchedEffect(pager.currentPage, pager.pageCount) {
        if (pager.pageCount > 0) strip.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0))
    }
    LazyRow(
        state = strip,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(pager.pageCount, key = key) { index ->
            val active = index == pager.currentPage
            val layout = Modifier.size(52.dp).clip(StudioControlShape)
                .background(palette.card)
                .border(if (active) 2.dp else 1.dp, if (active) StudioPrimary else palette.line, StudioControlShape)
                .clickable { scope.launch { pager.animateScrollToPage(index) } }
                .semantics {
                    selected = active
                    contentDescription = "Show photo ${index + 1}, ${name(index)}"
                }
                .padding(if (active) 3.dp else 1.dp).clip(StudioControlShape)
            photo(index, layout)
        }
    }
}
