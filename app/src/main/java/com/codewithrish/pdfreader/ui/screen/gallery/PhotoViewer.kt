package com.codewithrish.pdfreader.ui.screen.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.SubcomposeAsyncImage
import coil3.imageLoader
import coil3.asDrawable
import coil3.request.allowHardware
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.theme.*
import com.codewithrish.pdfreader.ui.util.documentUri
import com.codewithrish.pdfreader.ui.util.shareDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoViewer(
    photos: List<Document>,
    initialId: Long,
    onBack: () -> Unit,
    onFavorite: (Document) -> Unit,
    onOptions: (Document) -> Unit,
    onPdf: (Document) -> Unit,
    onPhotoSaved: () -> Unit,
    onAlbum: (Document) -> Unit,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = studioPalette()
    val pager = rememberPagerState(initialPage = photos.indexOfFirst { it.id == initialId }.coerceAtLeast(0)) { photos.size }
    val photo = photos.getOrNull(pager.currentPage) ?: photos.first()
    var slideshow by remember { mutableStateOf(false) }
    var chrome by rememberSaveable { mutableStateOf(true) }
    var editor by rememberSaveable(photo.id) { mutableStateOf(false) }

    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = palette.canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (chrome) TopAppBar(
                title = {
                    Column {
                        Text(photo.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text("${pager.currentPage + 1} of ${photos.size}", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to gallery") } },
                actions = {
                    if (photos.size > 1) {
                        IconButton(onClick = { slideshow = !slideshow }) {
                            Icon(
                                if (slideshow) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (slideshow) "Pause slideshow" else "Slideshow",
                            )
                        }
                    }
                    IconButton(onClick = { onFavorite(photo) }) {
                        Icon(
                            if (photo.bookmarked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            if (photo.bookmarked) "Remove favorite" else "Add favorite",
                            tint = if (photo.bookmarked) palette.roseInk else palette.muted,
                        )
                    }
                    IconButton(onClick = { onOptions(photo) }) { Icon(Icons.Filled.MoreVert, "Photo options") }
                },
            )
        },
        bottomBar = {
            if (chrome) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.navigationBarsPadding()) {
                    if (photos.size > 1) {
                        GalleryFilmstrip(pager, { photos[it].id }, { photos[it].name }) { index, layout ->
                            GalleryThumbnail(photos[index], layout)
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        TextButton(onClick = {
                            runCatching { context.shareDocument(photo) }.onFailure {
                                scope.launch { snackbar.showSnackbar("Couldn’t share this photo.") }
                            }
                        }) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(17.dp))
                            Text("Share", Modifier.padding(start = 6.dp))
                        }
                        TextButton(onClick = { slideshow = false; editor = true }) {
                            Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp))
                            Text("Edit", Modifier.padding(start = 6.dp))
                        }
                        TextButton(onClick = { onAlbum(photo) }) { Text("Add to album") }
                        TextButton(onClick = { onPdf(photo) }) { Text("Create PDF") }
                    }
                }
            }
        }
    ) { insets ->
        GalleryPager(
            pager = pager,
            itemKey = { photos[it].id },
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            slideshow = slideshow,
            onTap = { chrome = !chrome },
        ) { page, transform -> FullPhoto(photos[page], Modifier.fillMaxSize(), imageModifier = transform) }
    }
    if (editor) {
        PhotoEditor(photo, onDismiss = { editor = false }, onSaved = {
            editor = false
            onPhotoSaved()
            scope.launch { snackbar.showSnackbar("Edited photo saved.") }
        })
    }
}

@Composable
private fun FullPhoto(
    photo: Document,
    modifier: Modifier,
    imageModifier: Modifier = Modifier,
    filter: ColorFilter? = null,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val context = LocalContext.current
    val uri = remember(context, photo.uri, photo.path) { runCatching { context.documentUri(photo) }.getOrNull() }
    Box(modifier, contentAlignment = Alignment.Center) {
        SubcomposeAsyncImage(
            model = uri,
            contentDescription = photo.name,
            modifier = Modifier.fillMaxSize().then(imageModifier),
            contentScale = contentScale,
            colorFilter = filter,
            loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } },
            error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("This photo could not be displayed.") } },
        )
    }
}

private enum class PhotoCrop(val label: String, val ratio: Float?) {
    Original("Original", null), Square("Square", 1f), Landscape("4:3", 4f / 3f), Portrait("3:4", 3f / 4f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoEditor(photo: Document, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = studioPalette()
    var rotation by rememberSaveable { mutableIntStateOf(0) }
    var mirrored by rememberSaveable { mutableStateOf(false) }
    var monochrome by rememberSaveable { mutableStateOf(false) }
    var crop by rememberSaveable { mutableStateOf(PhotoCrop.Original) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { destination ->
        if (destination != null) {
            saving = true
            error = null
            scope.launch {
                try {
                    saveEditedPhoto(context, context.documentUri(photo), destination, rotation, mirrored, crop, monochrome)
                    onSaved()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = "Couldn’t save the edited photo."
                } finally {
                    saving = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Edit photo", style = MaterialTheme.typography.titleLarge)
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(200.dp).clip(StudioControlShape).background(palette.card),
                contentAlignment = Alignment.Center,
            ) {
                val ratio = crop.ratio
                val width = if (ratio == null) maxWidth else minOf(maxWidth, maxHeight * ratio)
                val height = if (ratio == null) maxHeight else width / ratio
                val turned = rotation == 90 || rotation == 270
                Box(Modifier.size(width, height).clip(StudioControlShape), contentAlignment = Alignment.Center) {
                    FullPhoto(
                        photo,
                        Modifier.requiredSize(if (turned) height else width, if (turned) width else height)
                            .graphicsLayer {
                                rotationZ = rotation.toFloat()
                                scaleX = if (mirrored) -1f else 1f
                            },
                        filter = if (monochrome) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
                        contentScale = if (ratio == null) ContentScale.Fit else ContentScale.Crop,
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { rotation = (rotation + 90) % 360 }, enabled = !saving) { Text("Rotate") }
                FilterChip(mirrored, { mirrored = !mirrored }, label = { Text("Flip") }, enabled = !saving)
                FilterChip(monochrome, { monochrome = !monochrome }, label = { Text("Black & white") }, enabled = !saving)
            }
            Text("Center crop", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoCrop.entries.forEach { option ->
                    FilterChip(crop == option, { crop = option }, label = { Text(option.label) }, enabled = !saving)
                }
            }
            StudioButton(
                onClick = { save.launch("${photo.name.substringBeforeLast('.')}-edited.jpg") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving,
            ) { Text(if (saving) "Saving…" else "Save edited copy", color = if (saving) palette.muted else StudioOnPrimary) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

private suspend fun saveEditedPhoto(
    context: Context,
    source: Uri,
    destination: Uri,
    rotation: Int,
    mirrored: Boolean,
    crop: PhotoCrop,
    monochrome: Boolean,
) = withContext(Dispatchers.IO) {
    val result = context.imageLoader.execute(
        ImageRequest.Builder(context).data(source).size(4096)
            .scale(Scale.FIT).precision(Precision.INEXACT).allowHardware(false).build(),
    ) as? SuccessResult ?: error("Could not decode the photo.")
    val bitmap = result.image.asDrawable(context.resources).toBitmap()
    val landscape = rotation == 90 || rotation == 270
    val rotatedWidth = if (landscape) bitmap.height else bitmap.width
    val rotatedHeight = if (landscape) bitmap.width else bitmap.height
    val ratio = crop.ratio
    val width = if (ratio == null) rotatedWidth else minOf(rotatedWidth, (rotatedHeight * ratio).roundToInt()).coerceAtLeast(1)
    val height = if (ratio == null) rotatedHeight else minOf(rotatedHeight, (rotatedWidth / ratio).roundToInt()).coerceAtLeast(1)
    val rendered = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        val transform = Matrix().apply {
            postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
            if (mirrored) postScale(-1f, 1f)
            postRotate(rotation.toFloat())
            postTranslate(width / 2f, height / 2f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (monochrome) {
            paint.colorFilter = ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
        }
        Canvas(rendered).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(bitmap, transform, paint)
        }
        checkNotNull(context.contentResolver.openOutputStream(destination, "wt")).use {
            check(rendered.compress(Bitmap.CompressFormat.JPEG, 92, it))
        }
    } finally {
        rendered.recycle()
    }
}
