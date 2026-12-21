package com.codewithrish.pdfreader.ui.screen.gallery

import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.track
import androidx.compose.material.icons.filled.PlayArrow
import androidx.navigation.NavOptions
import com.codewithrish.pdfreader.navigation.wrapper.dashboardComposable
import com.codewithrish.pdfreader.ui.LocalGalleryViewing
import androidx.compose.ui.graphics.Brush
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.components.DocumentSearchTopBar
import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import com.codewithrish.pdfreader.ui.permission.StoragePermissionManager
import com.codewithrish.pdfreader.ui.screen.home.DocumentActions
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.HomeUiEvent
import com.codewithrish.pdfreader.ui.screen.home.HomeViewModel
import com.codewithrish.pdfreader.ui.screen.home.modifiedMillis
import com.codewithrish.pdfreader.ui.screen.home.type
import com.codewithrish.pdfreader.ui.theme.*
import com.codewithrish.pdfreader.ui.util.documentUri
import com.codewithrish.pdfreader.ui.util.shareDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.DateFormat
import java.util.Date

@Serializable
internal data class GalleryRoute(val photoId: Long? = null)

@Serializable
internal data object GalleryTabRoute

internal fun NavController.navigateToGallery(photoId: Long? = null) = navigate(GalleryRoute(photoId))

internal fun NavController.navigateToGalleryTab(options: NavOptions) = navigate(GalleryTabRoute, options)

internal fun NavGraphBuilder.galleryTab(
    onCreatePdf: (List<Uri>) -> Unit,
    onPrivateGallery: () -> Unit,
    onVideo: (Document) -> Unit,
    onVisit: () -> Unit,
) {
    dashboardComposable<GalleryTabRoute> {
        LaunchedEffect(Unit) { onVisit() }
        StoragePermissionManager {
            GalleryDestination(null, null, onCreatePdf, onPrivateGallery, onVideo)
        }
    }
}

internal fun NavGraphBuilder.galleryScreen(
    goBack: () -> Unit,
    onCreatePdf: (List<Uri>) -> Unit,
    onPrivateGallery: () -> Unit,
    onVideo: (Document) -> Unit,
) {
    animatedComposable<GalleryRoute> { entry ->
        GalleryDestination(entry.toRoute<GalleryRoute>().photoId, goBack, onCreatePdf, onPrivateGallery, onVideo)
    }
}

@Composable
private fun GalleryDestination(
    initialPhoto: Long?,
    goBack: (() -> Unit)?,
    onCreatePdf: (List<Uri>) -> Unit,
    onPrivateGallery: () -> Unit,
    onVideo: (Document) -> Unit,
) {
    val viewModel: HomeViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exportRevision by galleryExportRevision.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel, exportRevision) {
        viewModel.refreshIfStale(mediaOnly = true, galleryRevision = exportRevision)
        onPauseOrDispose { }
    }
    PhotoGallery(
        documents = state.documents,
        initialPhoto = initialPhoto,
        loading = state.isLoading,
        onBack = goBack,
        onFavorite = { media -> viewModel.onEvent(HomeUiEvent.OnBookmarkClick(media.id, !media.bookmarked)) },
        onRefresh = { viewModel.onEvent(HomeUiEvent.OnDocumentsLoadInDb) },
        onFileChanged = { viewModel.onEvent(HomeUiEvent.OnDocumentsLoad) },
        onCreatePdf = onCreatePdf,
        onPrivateGallery = onPrivateGallery,
        onVideo = onVideo,
    )
}

private enum class GallerySection(val label: String) {
    Library("Library"), Videos("Videos"), Albums("Albums"), Favorites("Favorites"),
}

private data class Album(val key: String, val name: String, val photos: List<Document>, val custom: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoGallery(
    documents: List<Document>,
    initialPhoto: Long?,
    loading: Boolean,
    onBack: (() -> Unit)?,
    onFavorite: (Document) -> Unit,
    onRefresh: () -> Unit,
    onFileChanged: () -> Unit,
    onCreatePdf: (List<Uri>) -> Unit,
    onPrivateGallery: () -> Unit,
    onVideo: (Document) -> Unit,
) {
    TrackScreenViewEvent("gallery")
    val context = LocalContext.current
    val dockClearance = LocalDashboardDockClearance.current
    val analytics = LocalAnalyticsHelper.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val prefs = remember(context) { context.getSharedPreferences("photo_albums", Context.MODE_PRIVATE) }
    var savedAlbums by remember(prefs) {
        mutableStateOf(runCatching {
            Json.decodeFromString<Map<String, List<Long>>>(prefs.getString("albums", "{}") ?: "{}")
        }.getOrDefault(emptyMap()))
    }
    fun updateAlbums(value: Map<String, List<Long>>) {
        savedAlbums = value
        prefs.edit().putString("albums", Json.encodeToString(value)).apply()
    }
    val palette = studioPalette()
    var section by rememberSaveable { mutableStateOf(GallerySection.Library) }
    var sort by rememberSaveable { mutableStateOf(GallerySort.Recent) }
    var albumKey by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by rememberSaveable { mutableStateOf(longArrayOf()) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var photoId by rememberSaveable { mutableStateOf(initialPhoto) }
    var optionsId by rememberSaveable { mutableStateOf<Long?>(null) }
    var addToAlbum by rememberSaveable { mutableStateOf(false) }
    var albumName by rememberSaveable { mutableStateOf("") }
    var removeAlbum by rememberSaveable { mutableStateOf(false) }
    var viewerIds by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var importing by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) {
            importing = true
            scope.launch {
                try {
                    val copied = context.importMedia(uris)
                    if (copied > 0) {
                        analytics.track(GrowthEvent.MEDIA_IMPORT, "source" to "gallery")
                        section = GallerySection.Library
                        albumKey = null
                        search = null
                        onRefresh()
                    }
                    snackbar.showSnackbar(when {
                        copied == 0 -> "Couldn’t import media."
                        copied == uris.size -> "Imported $copied items."
                        else -> "Imported $copied of ${uris.size} items."
                    })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } finally {
                    importing = false
                }
            }
        }
    }
    val importPhotos = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }

    val photos = remember(documents) {
        documents.filter { it.type == DocumentType.IMAGE || it.type == DocumentType.VIDEO }.sortedByDescending(Document::modifiedMillis)
    }
    val byId = remember(photos) { photos.associateBy(Document::id) }
    val albums = remember(photos, byId, savedAlbums) {
        savedAlbums.map { (name, ids) -> Album("saved:$name", name, ids.mapNotNull(byId::get), true) }
            .sortedBy { it.name.lowercase() } +
            photos.groupBy { it.path.substringBeforeLast('/', "") }.map { (path, members) ->
                Album("folder:$path", path.substringAfterLast('/').ifBlank { "Other locations" }, members, false)
            }.sortedBy { it.name.lowercase() }
    }
    val album = albums.firstOrNull { it.key == albumKey }
    val browsingAlbums = section == GallerySection.Albums && album == null
    val visibleAlbums = remember(albums, search) {
        val query = search.orEmpty().trim()
        albums.filter { it.name.contains(query, ignoreCase = true) }
    }
    val selectedPhotos = remember(selection, byId) { selection.asIterable().mapNotNull(byId::get) }
    val visible = remember(photos, section, album, search, sort) {
        val source = when (section) {
            GallerySection.Albums -> album?.photos ?: photos
            GallerySection.Favorites -> photos.filter(Document::bookmarked)
            GallerySection.Videos -> photos.filter { it.type == DocumentType.VIDEO }
            GallerySection.Library -> photos
        }
        val query = search.orEmpty().trim()
        val filtered = if (query.isEmpty()) source else source.filter {
            it.name.contains(query, true) || it.path.substringBeforeLast('/').substringAfterLast('/').contains(query, true)
        }
        when (sort) {
            GallerySort.Recent -> filtered.sortedByDescending(Document::modifiedMillis)
            GallerySort.Oldest -> filtered.sortedBy(Document::modifiedMillis)
            GallerySort.Name -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        }
    }
    val dayFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val days = remember(visible, dayFormat, sort) {
        if (sort == GallerySort.Name && visible.isNotEmpty()) mapOf("Sorted by name" to visible) else visible.groupBy { if (it.modifiedMillis > 0) dayFormat.format(Date(it.modifiedMillis)) else "Date unavailable" }
    }

    fun openAlbum(collection: Album) {
        focus.clearFocus()
        keyboard?.hide()
        search = null
        section = GallerySection.Albums
        albumKey = collection.key
        scope.launch { gridState.scrollToItem(0) }
    }

    fun toggle(photo: Document) {
        selecting = true
        selection = if (photo.id in selection) selection.filterNot { it == photo.id }.toLongArray()
        else selection + photo.id
    }

    fun report(action: () -> Unit) {
        runCatching(action).onFailure { scope.launch { snackbar.showSnackbar("Couldn’t complete this photo action.") } }
    }

    fun createPdf(items: List<Document>) {
        report { onCreatePdf(items.map(context::documentUri)) }
    }

    fun leaveViewer() {
        if (initialPhoto != null) onBack?.invoke() else {
            photoId = null
            viewerIds = null
            selection = longArrayOf()
        }
    }

    fun clearSelection() {
        selection = longArrayOf()
        selecting = false
    }

    BackHandler(photoId == null && (selecting || search == null && album != null)) {
        if (selecting) clearSelection() else albumKey = null
    }

    val current = photoId?.let(byId::get)?.takeIf { it.type == DocumentType.IMAGE }
    val viewing = LocalGalleryViewing.current
    DisposableEffect(current != null) {
        if (current != null) viewing(true)
        onDispose { if (current != null) viewing(false) }
    }
    if (current != null) {
        val viewerPhotos = (viewerIds?.asIterable()?.mapNotNull(byId::get) ?: photos)
            .filter { it.type == DocumentType.IMAGE }.ifEmpty { listOf(current) }
        PhotoViewer(
            photos = viewerPhotos,
            initialId = current.id,
            onBack = ::leaveViewer,
            onFavorite = onFavorite,
            onOptions = { optionsId = it.id },
            onPdf = { createPdf(listOf(it)) },
            onPhotoSaved = onRefresh,
            onAlbum = {
                selection = longArrayOf(it.id)
                albumName = ""
                addToAlbum = true
            },
            snackbar = snackbar,
        )
    } else {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = palette.ink,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            when {
                                selecting -> "${selectedPhotos.size} selected"
                                album != null -> album.name
                                else -> stringResource(R.string.feature_gallery)
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        if (onBack != null || selecting || album != null) IconButton(onClick = {
                            when {
                                selecting -> clearSelection()
                                album != null -> albumKey = null
                                else -> onBack?.invoke()
                            }
                        }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    },
                    actions = {
                        if (!selecting && album == null) {
                            IconButton(onClick = onPrivateGallery) { Icon(Icons.Outlined.Lock, "Private gallery") }
                        }
                        if (selecting) {
                            TextButton(onClick = { selection = visible.map(Document::id).toLongArray() }) { Text("Select all") }
                        } else if (album?.custom == true) {
                            TextButton(onClick = { removeAlbum = true }) { Text("Delete album") }
                        } else if (section == GallerySection.Albums && album == null) {
                            TextButton(onClick = { albumName = ""; addToAlbum = true }) { Text("New album") }
                        } else {
                            TextButton(onClick = importPhotos, enabled = !importing) { Text("Import") }
                            if (visible.isNotEmpty()) {
                                TextButton(onClick = { selecting = true }) { Text("Select") }
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (current == null && selectedPhotos.isNotEmpty()) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        FlowRow(
                            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val launchOneSend = LocalOneSendLauncher.current
                            TextButton(onClick = {
                                val uris = selectedPhotos.mapNotNull { runCatching { context.documentUri(it) }.getOrNull() }
                                if (uris.isNotEmpty()) {
                                    clearSelection()
                                    launchOneSend(uris, false)
                                }
                            }) {
                                Text(stringResource(R.string.onesend_title))
                            }
                            TextButton(onClick = { report { context.sharePhotos(selectedPhotos) } }) {
                                Icon(Icons.Outlined.Share, null, Modifier.size(17.dp))
                                Text("Share", Modifier.padding(start = 6.dp))
                            }
                            TextButton(onClick = { albumName = ""; addToAlbum = true }) { Text("Add to album") }
                            TextButton(
                                onClick = { createPdf(selectedPhotos) },
                                enabled = selectedPhotos.size <= PdfTool.IMAGE.maximumFiles && selectedPhotos.all { it.type == DocumentType.IMAGE },
                            ) { Text("Create PDF") }
                            if (album?.custom == true) {
                                TextButton(onClick = {
                                    val ids = selection.toSet()
                                    updateAlbums(savedAlbums + (album.name to savedAlbums[album.name].orEmpty().filterNot(ids::contains)))
                                    clearSelection()
                                }) { Text("Remove from album") }
                            }
                        }
                    }
                }
            }
        ) { insets ->
            Column(
                Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
            ) {
                if (!selecting) {
                    DocumentSearchTopBar(search, { search = it }, hint = if (browsingAlbums) "Search albums" else if (section == GallerySection.Videos) "Search videos" else "Search media")
                    if (!browsingAlbums && (album != null || search != null)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${visible.size} items", Modifier.weight(1f), color = palette.muted,
                                style = MaterialTheme.typography.labelMedium)
                            GallerySortButton(sort) { sort = it; scope.launch { gridState.scrollToItem(0) } }
                        }
                    }
                }
                if (album == null && search == null && !selecting) {
                    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(GallerySection.entries) { filter ->
                                StudioFilter(section == filter, {
                                    if (section != filter) analytics.track(GrowthEvent.GALLERY_FILTER, "filter" to filter.name.lowercase())
                                    section = filter
                                    albumKey = null
                                    scope.launch { gridState.scrollToItem(0) }
                                }, if (filter == GallerySection.Library) stringResource(R.string.gallery_all_media) else filter.label, StudioPrimary)
                            }
                        }
                        GallerySortButton(sort) { sort = it; scope.launch { gridState.scrollToItem(0) } }
                    }
                }
                if (loading || importing) LinearProgressIndicator(Modifier.fillMaxWidth())
                val showCollections = browsingAlbums && photoId == null
                val empty = if (showCollections) visibleAlbums.isEmpty() else visible.isEmpty()
                if (empty && !loading) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(when {
                            photoId != null -> "This photo is no longer available."
                            !search.isNullOrBlank() -> if (showCollections) "No matching albums" else "No matching media"
                            section == GallerySection.Favorites -> "Favorites appear here."
                            section == GallerySection.Videos -> "Videos on this device appear here."
                            showCollections -> "Create an album to organize your photos."
                            album != null -> "This album is empty."
                            else -> "Photos and videos on this device appear here."
                        }, color = palette.muted)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(if (showCollections) 144.dp else 105.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 16.dp + dockClearance),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showCollections) {
                            visibleAlbums.groupBy(Album::custom).forEach { (custom, group) ->
                                item(key = "albums:$custom", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        if (custom) "Your albums" else "On this device",
                                        Modifier.padding(top = 8.dp, bottom = 4.dp, start = 4.dp),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.ink,
                                    )
                                }
                                items(group, key = Album::key) { collection ->
                                    AlbumTile(collection) { openAlbum(collection) }
                                }
                            }
                        } else {
                            if (section == GallerySection.Library && search == null && !selecting && albums.isNotEmpty()) {
                                item(key = "collection-shelf", span = { GridItemSpan(maxLineSpan) }) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(start = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Collections", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                                            TextButton(onClick = {
                                                section = GallerySection.Albums
                                                scope.launch { gridState.scrollToItem(0) }
                                            }) { Text("See albums") }
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(albums.take(8), key = Album::key) { collection ->
                                                AlbumTile(collection, Modifier.width(174.dp)) { openAlbum(collection) }
                                            }
                                        }
                                    }
                                }
                            }
                            days.forEach { (day, images) ->
                                item(key = "day:$day", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(day, Modifier.padding(start = 4.dp, top = 8.dp), color = palette.ink, style = MaterialTheme.typography.titleMedium)
                                }
                                items(images, key = { "photo:${it.id}" }, contentType = { "photo" }) { photo ->
                                    PhotoTile(
                                        photo, photo.id in selection,
                                        onOpen = {
                                            if (selecting) toggle(photo)
                                            else if (photo.type == DocumentType.VIDEO) onVideo(photo)
                                            else {
                                                viewerIds = visible.map(Document::id).toLongArray()
                                                photoId = photo.id
                                            }
                                        },
                                        onSelect = { toggle(photo) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    byId[optionsId]?.let { photo ->
        DocumentActions(
            document = photo,
            onDismiss = { optionsId = null },
            onBookmark = { _, _ -> onFavorite(photo) },
            onChanged = { updated ->
                if (updated?.id != photo.id) {
                    val revised = savedAlbums.mapValues { (_, ids) ->
                        ids.mapNotNull { id -> if (id == photo.id) updated?.id else id }
                    }
                    if (revised != savedAlbums) updateAlbums(revised)
                    if (updated == null) leaveViewer()
                }
                onFileChanged()
            },
            onTool = null,
            onMessage = { scope.launch { snackbar.showSnackbar(it) } },
        )
    }
    if (addToAlbum) {
        val hasSelection = selectedPhotos.isNotEmpty()
        AlbumDialog(
            name = albumName,
            existing = if (hasSelection) savedAlbums.keys.sorted() else emptyList(),
            onName = { albumName = it.take(80) },
            onDismiss = {
                addToAlbum = false
                if (photoId != null) selection = longArrayOf()
            },
            onSave = { name ->
                val ids = (savedAlbums[name].orEmpty() + selectedPhotos.map(Document::id)).distinct()
                updateAlbums(savedAlbums + (name to ids))
                clearSelection()
                addToAlbum = false
                scope.launch { snackbar.showSnackbar(if (hasSelection) "Added to $name" else "Album created") }
            },
        )
    }
    if (removeAlbum && album != null) {
        AlertDialog(
            onDismissRequest = { removeAlbum = false },
            title = { Text("Delete album?") },
            text = { Text("Your photos will stay in the library.") },
            confirmButton = { TextButton(onClick = {
                updateAlbums(savedAlbums - album.name)
                albumKey = null
                removeAlbum = false
            }) { Text("Delete album") } },
            dismissButton = { TextButton(onClick = { removeAlbum = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AlbumDialog(
    name: String,
    existing: List<String>,
    onName: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing.isEmpty()) "New album" else "Add to album") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, onName, label = { Text("Album name") }, singleLine = true)
                if (existing.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existing) { album ->
                            FilterChip(name == album, { onName(album) }, label = { Text(album) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) { Text("Save album") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AlbumTile(album: Album, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val palette = studioPalette()
    val amount = album.photos.size
    Surface(
        onClick = onOpen,
        modifier = modifier,
        shape = StudioCardShape,
        color = palette.card,
        border = BorderStroke(1.dp, studioGlassRim(palette)),
        contentColor = Color.White,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.12f).background(palette.violet)) {
            val covers = album.photos.take(3)
            if (covers.isEmpty()) {
                Icon(Icons.Outlined.Folder, null, Modifier.align(Alignment.Center).offset(y = (-14).dp), tint = palette.violetInk)
            } else {
                Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    GalleryThumbnail(covers[0], Modifier.weight(if (covers.size == 1) 1f else 1.7f).fillMaxHeight())
                    if (covers.size > 1) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (photo in covers.drop(1)) {
                                GalleryThumbnail(photo, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                }
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, .32f to Color.Transparent, 1f to Color(0xF0101623),
            )))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                Text(album.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(if (amount == 1) "1 item" else "$amount items", style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFE1E7F3))
            }
        }
    }
}

@Composable
private fun PhotoTile(photo: Document, selected: Boolean, onOpen: () -> Unit, onSelect: () -> Unit) {
    val palette = studioPalette()
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(StudioControlShape).background(palette.card)
            .semantics { this.selected = selected }
            .combinedClickable(role = Role.Button, onLongClickLabel = "Select photo", onLongClick = onSelect, onClick = onOpen),
    ) {
        GalleryThumbnail(photo, Modifier.fillMaxSize(), description = photo.name)
        if (photo.type == DocumentType.VIDEO) {
            Icon(
                Icons.Filled.PlayArrow, "Video", Modifier.align(Alignment.Center).size(37.dp)
                    .background(Color(0xAA101623), StudioControlShape).padding(6.dp), tint = Color.White,
            )
        }
        if (selected || photo.bookmarked) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Outlined.FavoriteBorder,
                if (selected) "Selected" else "Favorite photo",
                Modifier.align(Alignment.BottomEnd).padding(5.dp).size(25.dp)
                    .background(Color(0xBB101623), StudioControlShape).padding(3.dp),
                tint = if (selected) StudioPrimary else Color.White,
            )
        }
    }
}

@Composable
internal fun GalleryThumbnail(photo: Document, modifier: Modifier, description: String? = null) {
    val context = LocalContext.current
    val uri = remember(context, photo.uri, photo.path) { runCatching { context.documentUri(photo) }.getOrNull() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Image, null, tint = studioPalette().muted)
        if (photo.type == DocumentType.VIDEO) {
            VideoThumbnail(uri, photo.modifiedMillis, description, Modifier.fillMaxSize())
        } else {
            AsyncImage(uri, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private fun Context.sharePhotos(photos: List<Document>) {
    if (photos.size == 1) {
        shareDocument(photos.single())
        return
    }
    val uris = ArrayList(photos.map(::documentUri))
    val payload = ClipData.newUri(contentResolver, "Photos", uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    val share = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        clipData = payload
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(share, null))
}
