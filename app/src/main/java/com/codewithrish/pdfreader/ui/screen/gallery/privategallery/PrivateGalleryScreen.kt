package com.codewithrish.pdfreader.ui.screen.gallery.privategallery

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.codewithrish.pdfreader.ui.screen.gallery.GalleryFilmstrip
import com.codewithrish.pdfreader.ui.screen.gallery.GalleryPager
import com.codewithrish.pdfreader.ui.screen.gallery.GallerySort
import com.codewithrish.pdfreader.ui.screen.gallery.GallerySortButton
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import com.codewithrish.pdfreader.core.gallery.AndroidVault
import com.codewithrish.pdfreader.core.gallery.PrivatePhoto
import com.codewithrish.pdfreader.core.gallery.VaultSession
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import kotlin.math.roundToInt

@Serializable
internal data object PrivateGalleryRoute

internal fun NavController.navigateToPrivateGallery() = navigate(PrivateGalleryRoute)

internal fun NavGraphBuilder.privateGalleryScreen(goBack: () -> Unit) {
    animatedComposable<PrivateGalleryRoute> { PrivateGallery(goBack) }
}

private class PrivateGalleryAccess {
    var session by mutableStateOf<VaultSession?>(null)
    var photos by mutableStateOf(emptyList<PrivatePhoto>())
    var opened by mutableStateOf<PrivatePhoto?>(null)
    var viewerIds by mutableStateOf(emptyList<String>())
    var favoritesOnly by mutableStateOf(false)
    var query by mutableStateOf("")
    var sort by mutableStateOf(GallerySort.Recent)
    var pending by mutableStateOf(emptyList<Uri>())
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var authenticating by mutableStateOf(false)
    var operation: Job? = null
    var prompt: CancellationSignal? = null

    fun lock() {
        operation?.cancel()
        session?.close()
        session = null
        photos = emptyList()
        opened = null
        viewerIds = emptyList()
        favoritesOnly = false
        query = ""
        sort = GallerySort.Recent
        error = null
        busy = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrivateGallery(goBack: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val vault = remember(context.applicationContext) { AndroidVault(context.applicationContext) }
    val access = remember { PrivateGalleryAccess() }
    val scope = rememberCoroutineScope()
    val palette = studioPalette()
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    var hasScreenLock by remember { mutableStateOf(keyguard?.isDeviceSecure == true) }
    val snackbar = remember { SnackbarHostState() }
    var deletePhoto by remember { mutableStateOf<PrivatePhoto?>(null) }

    DisposableEffect(activity, lifecycle) {
        val window = activity?.window
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val alreadySecure = window?.attributes?.flags?.and(flag) == flag
        window?.addFlags(flag)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasScreenLock = keyguard?.isDeviceSecure == true
            if (event == Lifecycle.Event.ON_PAUSE && access.session != null) {
                deletePhoto = null
                access.lock()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            access.prompt?.cancel()
            access.lock()
            access.pending = emptyList()
            if (!alreadySecure) window?.clearFlags(flag)
        }
    }

    fun runOperation(block: suspend () -> Unit) {
        access.operation?.cancel()
        access.busy = true
        access.error = null
        access.operation = scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val message = "Couldn’t complete the private gallery action. Try unlocking again."
                if (access.opened == null) access.error = message
                else scope.launch { snackbar.showSnackbar(message) }
            } finally {
                if (isActive) access.busy = false
            }
        }
    }

    fun finishUnlock() {
        access.authenticating = false
        runOperation {
            lifecycle.withResumed { }
            withContext(Dispatchers.IO) { vault.unlock() }.let { session ->
                access.photos = try {
                    withContext(Dispatchers.IO) { vault.store.list(session) }
                } catch (failure: Exception) {
                    session.close()
                    throw failure
                }
                access.session = session
                val sources = access.pending
                if (sources.isNotEmpty()) {
                    access.pending = emptyList()
                    var saved = 0
                    for (source in sources) {
                        try {
                            withContext(Dispatchers.IO) { context.copyToVault(vault, session, source) }
                            saved++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Other photos can be saved even if this source is invalid or unavailable.
                        }
                    }
                    access.photos = withContext(Dispatchers.IO) { vault.store.list(session) }
                    scope.launch { snackbar.showSnackbar("Saved $saved of ${sources.size} private copies.") }
                }
            }
        }
    }

    val screenLock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        access.authenticating = false
        if (result.resultCode == Activity.RESULT_OK) finishUnlock()
    }

    @Suppress("DEPRECATION")
    fun requestLegacyScreenLock() {
        val intent = keyguard?.createConfirmDeviceCredentialIntent("Private gallery", "Use your phone’s screen lock.")
        if (intent != null) {
            access.authenticating = true
            try {
                screenLock.launch(intent)
            } catch (_: Exception) {
                access.authenticating = false
                access.error = "Android couldn’t open the screen-lock prompt."
            }
        }
    }

    fun requestUnlock(screenLockOnly: Boolean = false) {
        if (!hasScreenLock || access.authenticating || access.busy) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
            (screenLockOnly && Build.VERSION.SDK_INT < Build.VERSION_CODES.R)
        ) {
            requestLegacyScreenLock()
            return
        }

        val executor = context.mainExecutor
        val builder = BiometricPrompt.Builder(activity ?: context)
            .setTitle("Unlock private gallery")
            .setSubtitle("Verify it’s you to view your photos.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val credential = BiometricManager.Authenticators.DEVICE_CREDENTIAL
            val authenticators = if (screenLockOnly) credential else
                credential or BiometricManager.Authenticators.BIOMETRIC_STRONG
            builder.setAllowedAuthenticators(authenticators)
        } else {
            builder.setNegativeButton("Use screen lock", executor) { _, _ -> requestLegacyScreenLock() }
        }
        val signal = CancellationSignal()
        access.authenticating = true
        access.prompt = signal
        try {
            builder.build().authenticate(signal, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!signal.isCanceled) finishUnlock()
                }

                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    if (signal.isCanceled) return
                    access.authenticating = false
                    when (code) {
                        BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, BiometricPrompt.BIOMETRIC_ERROR_CANCELED -> Unit
                        BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS, BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE -> requestLegacyScreenLock()
                        else -> access.error = "Authentication didn’t complete. You can use your screen lock."
                    }
                }
            })
        } catch (_: Exception) {
            access.authenticating = false
            requestLegacyScreenLock()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(15)) { files ->
        if (files.isNotEmpty()) {
            access.lock()
            access.pending = files.distinct()
            requestUnlock()
        }
    }
    val choose = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val session = access.session

    val opened = access.opened
    if (session != null && opened != null) {
        val byId = access.photos.associateBy(PrivatePhoto::id)
        val ordered = access.viewerIds.mapNotNull(byId::get).ifEmpty { access.photos }
        if (ordered.isNotEmpty()) {
            PrivatePhotoViewer(
                vault, session, ordered, opened.id,
                onBack = { access.opened = null },
                onLock = access::lock,
                onFavorite = { photo ->
                    runOperation {
                        access.photos = withContext(Dispatchers.IO) {
                            vault.store.setFavorite(session, photo.id, !photo.favorite)
                        }
                    }
                },
                onDelete = { deletePhoto = it },
                busy = access.busy,
                snackbar = snackbar,
            )
        }
    } else     Scaffold(
        containerColor = Color.Transparent,
        contentColor = palette.ink,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("Private gallery", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = goBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (session != null) {
                        IconButton(onClick = access::lock) { Icon(Icons.Outlined.Lock, "Lock private gallery") }
                    }
                },
            )
        },
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (access.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            access.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (session == null) {
                StudioHero(
                    "Private gallery",
                    if (hasScreenLock) "Encrypted copies, protected by your phone’s screen lock." else "Set a PIN, pattern, or password on this device to use the private gallery.",
                    StudioTone.Violet,
                    compact = true,
                    followTheme = true,
                )
                if (access.pending.isNotEmpty()) Text("${access.pending.size} selected for private import.")
                StudioButton(
                    onClick = { requestUnlock() },
                    enabled = hasScreenLock && !access.authenticating && !access.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Unlock", color = if (hasScreenLock && !access.busy && !access.authenticating) StudioOnPrimary else palette.muted) }
                if (hasScreenLock) {
                    TextButton(
                        onClick = { requestUnlock(screenLockOnly = true) },
                        enabled = !access.authenticating && !access.busy,
                    ) { Text("Use screen lock") }
                } else {
                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) {
                        Text("Set up screen lock")
                    }
                }
            } else {
                val filtered = access.photos.filter {
                    (!access.favoritesOnly || it.favorite) && it.name.contains(access.query.trim(), ignoreCase = true)
                }
                val visible = when (access.sort) {
                    GallerySort.Recent -> filtered
                    GallerySort.Oldest -> filtered.asReversed()
                    GallerySort.Name -> filtered.sortedBy { it.name.lowercase() }
                }
                if (access.photos.isEmpty() && !access.busy) {
                    StudioHero(
                        "Your private photos", "Add encrypted copies to this gallery. Originals stay where they are.",
                        StudioTone.Violet, compact = true,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StudioFilter(!access.favoritesOnly, { access.favoritesOnly = false }, "All photos", StudioPrimary)
                    StudioFilter(access.favoritesOnly, { access.favoritesOnly = true }, "Favorites", StudioTone.Rose.highlight)
                    Spacer(Modifier.weight(1f))
                    GallerySortButton(access.sort, { access.sort = it })
                }
                if (access.photos.isNotEmpty()) {
                    OutlinedTextField(
                        access.query, { access.query = it }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("Search private photos") },
                        shape = StudioCardShape,
                    )
                }
                if (visible.isEmpty() && access.photos.isNotEmpty()) {
                    Text(if (access.query.isNotBlank()) "No matching private photos" else "No private favorites yet.", color = palette.muted)
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(108.dp),
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(visible, key = PrivatePhoto::id) { photo ->
                        Surface(
                            modifier = Modifier.animateItem(),
                            onClick = {
                                access.viewerIds = visible.map(PrivatePhoto::id)
                                access.opened = photo
                            },
                            shape = StudioControlShape,
                            color = palette.card,
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                                PrivateImage(vault, session, photo, 420, Modifier.fillMaxSize(), ContentScale.Crop)
                                if (photo.favorite) {
                                    Surface(
                                        Modifier.align(Alignment.BottomEnd).padding(6.dp),
                                        shape = StudioControlShape, color = palette.canvas.copy(alpha = .86f),
                                    ) {
                                        Icon(Icons.Filled.Favorite, "Favorite", Modifier.padding(5.dp).size(15.dp), tint = palette.roseInk)
                                    }
                                }
                            }
                        }
                    }
                }
                StudioButton(choose, Modifier.fillMaxWidth().padding(bottom = 8.dp), enabled = !access.busy) {
                    Text("Add photos", color = if (access.busy) palette.muted else StudioOnPrimary)
                }
            }
        }
    }

    deletePhoto?.takeIf { session != null }?.let { photo ->
        AlertDialog(
            onDismissRequest = { deletePhoto = null },
            title = { Text("Delete private copy?") },
            text = { Text("This removes the encrypted copy from the private gallery.") },
            confirmButton = {
                TextButton(onClick = {
                    deletePhoto = null
                    val unlocked = access.session ?: return@TextButton
                    runOperation {
                        access.photos = withContext(Dispatchers.IO) {
                            vault.store.delete(unlocked, photo.id)
                            vault.store.list(unlocked)
                        }
                        access.opened = null
                    }
                }) { Text("Delete private copy") }
            },
            dismissButton = { TextButton(onClick = { deletePhoto = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrivatePhotoViewer(
    vault: AndroidVault,
    session: VaultSession,
    photos: List<PrivatePhoto>,
    initialId: String,
    onBack: () -> Unit,
    onLock: () -> Unit,
    onFavorite: (PrivatePhoto) -> Unit,
    onDelete: (PrivatePhoto) -> Unit,
    busy: Boolean,
    snackbar: SnackbarHostState,
) {
    val palette = studioPalette()
    val pager = rememberPagerState(photos.indexOfFirst { it.id == initialId }.coerceAtLeast(0)) { photos.size }
    val photo = photos.getOrNull(pager.currentPage) ?: photos.first()
    var chrome by remember { mutableStateOf(true) }
    var slideshow by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = palette.canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (chrome) TopAppBar(
                title = {
                    Column {
                        Text(photo.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text("${pager.currentPage + 1} of ${photos.size}", color = palette.muted, style = MaterialTheme.typography.labelMedium)
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to private gallery") } },
                actions = {
                    IconButton({ onFavorite(photo) }, enabled = !busy) {
                        Icon(
                            if (photo.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            if (photo.favorite) "Remove private favorite" else "Add private favorite",
                            tint = if (photo.favorite) palette.roseInk else palette.muted,
                        )
                    }
                    IconButton({ slideshow = false; onDelete(photo) }, enabled = !busy) {
                        Icon(Icons.Outlined.Delete, "Delete private copy")
                    }
                    IconButton(onLock) { Icon(Icons.Outlined.Lock, "Lock private gallery") }
                },
            )
        },
        bottomBar = {
            if (chrome && photos.size > 1) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.navigationBarsPadding()) {
                    GalleryFilmstrip(pager, { photos[it].id }, { photos[it].name }) { index, layout ->
                        PrivateImage(vault, session, photos[index], 200, layout, ContentScale.Crop, description = null)
                    }
                    TextButton(
                        { slideshow = !slideshow },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text(if (slideshow) "Pause slideshow" else "Slideshow") }
                }
            }
        },
    ) { insets ->
        GalleryPager(
            pager, { photos[it].id }, Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            slideshow = slideshow, onTap = { chrome = !chrome },
        ) { index, transform ->
            PrivateImage(vault, session, photos[index], 2048, Modifier.fillMaxSize(), ContentScale.Fit, transform)
        }
    }
}

private fun Context.copyToVault(vault: AndroidVault, session: VaultSession, uri: Uri) {
    val resolver = contentResolver
    val type = resolver.getType(uri)
    require(type?.startsWith("image/") == true)
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
    checkNotNull(resolver.openInputStream(uri)).use { vault.store.copyIn(session, name ?: "Photo", it) }
}

private val previewDispatcher = Dispatchers.IO.limitedParallelism(2)

@Composable
private fun PrivateImage(
    vault: AndroidVault,
    session: VaultSession,
    photo: PrivatePhoto,
    maxSize: Int,
    modifier: Modifier,
    scale: ContentScale,
    imageModifier: Modifier = Modifier,
    description: String? = photo.name,
) {
    val bitmap by produceState<Bitmap?>(null, session, photo.id, maxSize) {
        value = null
        value = withContext(previewDispatcher) {
            try {
                val bytes = vault.store.read(session, photo.id)
                try {
                    decodePrivateImage(bytes, maxSize)
                } finally {
                    bytes.fill(0)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
    Box(modifier.background(studioPalette().card), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), description, Modifier.fillMaxSize().then(imageModifier), contentScale = scale)
        else Icon(Icons.Outlined.Lock, description)
    }
}

private fun decodePrivateImage(bytes: ByteArray, maxSize: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            val factor = minOf(1f, maxSize.toFloat() / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize(
                (info.size.width * factor).roundToInt().coerceAtLeast(1),
                (info.size.height * factor).roundToInt().coerceAtLeast(1),
            )
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSize) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}
