package com.codewithrish.pdfreader.ui.screen.gallery.player

import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.core.analytics.NonFatal
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.common.Tracks
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.navigation.serializer.genericNavType
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.HomeViewModel
import com.codewithrish.pdfreader.ui.screen.home.modifiedMillis
import com.codewithrish.pdfreader.ui.screen.home.type
import com.codewithrish.pdfreader.ui.theme.StudioPrimary
import com.codewithrish.pdfreader.ui.util.documentUri
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.reflect.typeOf

@Serializable
internal data class VideoRoute(val video: Document)

internal fun NavController.navigateToVideo(video: Document) = navigate(VideoRoute(video))

internal fun NavGraphBuilder.videoScreen(goBack: () -> Unit) {
    animatedComposable<VideoRoute>(
        typeMap = mapOf(typeOf<Document>() to genericNavType<Document>()),
    ) { entry ->
        val document = entry.toRoute<VideoRoute>().video
        val viewModel: HomeViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(viewModel) { viewModel.loadCachedMedia() }
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = StudioPrimary)
            }
        } else {
            val videos = remember(state.documents, document) {
                (state.documents.filter { it.type == DocumentType.VIDEO } + document)
                    .distinctBy(Document::id).sortedByDescending(Document::modifiedMillis)
            }
            VideoPlayer(document.id, videos, goBack)
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoPlayer(initialId: Long, documents: List<Document>, onBack: () -> Unit) {
    TrackScreenViewEvent("video_player")
    val analytics = LocalAnalyticsHelper.current
    val context = LocalContext.current
    val activity = LocalActivity.current
    val window = activity?.window
    val configuration = LocalConfiguration.current
    val originalOrientation = rememberSaveable {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val entryOrientation = rememberSaveable {
        if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    var changedOrientation by rememberSaveable { mutableStateOf(false) }
    val timing = remember(context) { context.getSharedPreferences("local_video_progress", android.content.Context.MODE_PRIVATE) }
    val videos = remember(context, documents) {
        documents.mapNotNull { video -> runCatching { video to context.documentUri(video) }.getOrNull() }
    }
    val initialIndex = videos.indexOfFirst { it.first.id == initialId }
    if (initialIndex < 0) {
        VideoUnavailable(onBack)
        return
    }

    var currentIndex by rememberSaveable(initialId) { mutableIntStateOf(initialIndex) }
    var position by rememberSaveable(initialId) { mutableLongStateOf(timing.getLong(initialId.toString(), 0L)) }
    var playOnStart by rememberSaveable(initialId) { mutableStateOf(true) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var fit by rememberSaveable { mutableStateOf(true) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var level by remember { mutableStateOf<GestureLevel?>(null) }
    var levelSequence by remember { mutableIntStateOf(0) }
    var chrome by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var duration by remember { mutableLongStateOf(0L) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var seek by remember { mutableStateOf<Float?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var speedMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var trackPicker by rememberSaveable { mutableStateOf<PlayerTrackKind?>(null) }

    fun save(id: Long, time: Long) {
        timing.edit().putLong(id.toString(), time.coerceAtLeast(0L)).apply()
    }

    LifecycleStartEffect(videos) {
        val engine = ExoPlayer.Builder(context).build()
        val listener = object : Player.Listener {
            private var lastState = Player.STATE_IDLE
            private var observedReady = false
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying
                buffering = player.playbackState == Player.STATE_BUFFERING
                duration = player.duration.coerceAtLeast(0L)
                val state = player.playbackState
                if (state == Player.STATE_READY && !observedReady) {
                    observedReady = true
                    analytics.track(GrowthEvent.VIDEO_READY)
                }
                if (state == Player.STATE_ENDED && lastState != state) {
                    analytics.track(GrowthEvent.VIDEO_COMPLETE)
                    chrome = true
                    videos.getOrNull(player.currentMediaItemIndex)?.let { save(it.first.id, 0L) }
                }
                lastState = state
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentIndex = engine.currentMediaItemIndex
                observedReady = false
                seek = null
            }

            override fun onTracksChanged(updatedTracks: Tracks) {
                tracks = updatedTracks
            }

            override fun onPlayerError(failure: PlaybackException) {
                NonFatal.report("video_playback", failure)
                error = "This video couldn’t be played on this device."
                chrome = true
            }
        }
        // The start index and the resume position must be chosen before Media3 dispatches playlist events.
        val startIndex = currentIndex.coerceIn(videos.indices)
        val startPosition = position.coerceAtLeast(0)
        engine.addListener(listener)
        engine.setAudioAttributes(AudioAttributes.DEFAULT, true)
        engine.setHandleAudioBecomingNoisy(true)
        engine.setMediaItems(videos.map { MediaItem.fromUri(it.second) }, startIndex, startPosition)
        engine.setPlaybackSpeed(speed)
        engine.playWhenReady = playOnStart
        engine.prepare()
        player = engine

        onStopOrDispose {
            currentIndex = engine.currentMediaItemIndex
            position = if (engine.playbackState == Player.STATE_ENDED) 0L else engine.currentPosition
            playOnStart = engine.playWhenReady
            videos.getOrNull(currentIndex)?.let { save(it.first.id, position) }
            engine.removeListener(listener)
            player = null
            tracks = Tracks.EMPTY
            engine.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            val engine = player ?: break
            if (seek == null) position = engine.currentPosition
            delay(250)
        }
    }
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(950)
            feedback = null
        }
    }
    LaunchedEffect(levelSequence) {
        if (level != null) {
            delay(950)
            level = null
        }
    }
    val current = videos[currentIndex.coerceIn(videos.indices)].first
    val brightnessAtStart = remember(window) { window?.attributes?.screenBrightness ?: -1f }
    DisposableEffect(window) {
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousStyle = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (previousStyle != null) controller?.isAppearanceLightStatusBars = previousStyle
            window?.attributes = window.attributes.apply { screenBrightness = brightnessAtStart }
        }
    }
    DisposableEffect(window, fullscreen) {
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val behavior = controller?.systemBarsBehavior
        if (fullscreen && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullscreen && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                behavior?.let { controller.systemBarsBehavior = it }
            }
        }
    }
    LaunchedEffect(activity, fullscreen) {
        if (fullscreen) changedOrientation = true
        if (changedOrientation) {
            activity?.requestedOrientation =
                if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else entryOrientation
        }
    }
    DisposableEffect(activity) {
        onDispose {
            if (changedOrientation) activity?.requestedOrientation = originalOrientation
        }
    }
    fun back() {
        if (locked) return
        if (fullscreen) fullscreen = false else onBack()
    }
    BackHandler(fullscreen || locked) { back() }

    fun skip(engine: ExoPlayer, offset: Long) {
        if (engine.duration > 0) {
            engine.seekTo((engine.currentPosition + offset).coerceIn(0L, engine.duration))
            feedback = if (offset < 0) "−10 seconds" else "+10 seconds"
        }
    }

    fun changeVideo(direction: Int) {
        val engine = player ?: return
        val target = engine.currentMediaItemIndex + direction
        if (target !in videos.indices) return
        save(current.id, engine.currentPosition)
        error = null
        engine.seekTo(target, timing.getLong(videos[target].first.id.toString(), 0L))
        engine.prepare()
        engine.play()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.player = player
                view.keepScreenOn = playing
                view.resizeMode = if (fit) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            },
            onRelease = { it.player = null },
        )
        if (!locked) Box(
            Modifier.fillMaxSize()
                .pointerInput(player) {
                    detectTapGestures(
                        onTap = { chrome = !chrome },
                        onDoubleTap = { tap ->
                            player?.let { engine ->
                                when {
                                    tap.x < size.width * .35f -> skip(engine, -10_000)
                                    tap.x > size.width * .65f -> skip(engine, 10_000)
                                    engine.isPlaying -> engine.pause()
                                    else -> engine.play()
                                }
                            }
                        },
                    )
                }
                .pointerInput(player, window) {
                    var total = Offset.Zero
                    var gesture = 0
                    var start = 0L
                    var onRight = false
                    var volume = 0f
                    var brightness = .5f
                    var target = 0L
                    detectDragGestures(
                        onDragStart = {
                            total = Offset.Zero
                            gesture = 0
                            start = player?.currentPosition ?: 0L
                            target = start
                            onRight = it.x > size.width / 2
                            volume = player?.volume ?: 1f
                            brightness = window?.attributes?.screenBrightness?.takeIf { value -> value >= 0 } ?: .5f
                        },
                        onDragEnd = { if (gesture == 1) player?.seekTo(target) },
                    ) { change, drag ->
                        val engine = player ?: return@detectDragGestures
                        total += drag
                        if (gesture == 0) gesture = if (abs(total.x) > abs(total.y)) 1 else 2
                        change.consume()
                        if (gesture == 1 && engine.duration > 0) {
                            target = (start + (total.x / size.width * minOf(engine.duration, 90_000L)).toLong())
                                .coerceIn(0L, engine.duration)
                            feedback = "${videoTime(target)} / ${videoTime(engine.duration)}"
                        } else if (gesture == 2 && onRight) {
                            engine.volume = (volume - total.y / size.height).coerceIn(0f, 1f)
                            level = GestureLevel(brightness = false, engine.volume)
                            levelSequence++
                        } else if (gesture == 2 && window != null) {
                            val adjusted = (brightness - total.y / size.height).coerceIn(.04f, 1f)
                            window.attributes = window.attributes.apply { screenBrightness = adjusted }
                            level = GestureLevel(brightness = true, adjusted)
                            levelSequence++
                        }
                    }
                },
        )
        if (buffering && error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = StudioPrimary)
        }
        error?.takeUnless { locked }?.let { message ->
            Column(
                Modifier.align(Alignment.Center).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(message, color = Color.White)
                TextButton(onClick = { error = null; player?.prepare() }) { Text("Retry", color = StudioPrimary) }
            }
        }
        if (feedback != null) {
            Surface(
                Modifier.align(Alignment.Center), shape = CircleShape,
                color = Color.Black.copy(alpha = .78f), contentColor = Color.White,
            ) { Text(feedback.orEmpty(), Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) }
        }
        level?.takeUnless { locked }?.let {
            PlayerLevelMeter(
                level = it,
                modifier = Modifier.align(if (it.brightness) Alignment.CenterStart else Alignment.CenterEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 12.dp),
            )
        }
        if (locked) {
            FilledTonalIconButton(
                onClick = {
                    locked = false
                    chrome = true
                    analytics.track(GrowthEvent.VIDEO_CONTROL_LOCK, "enabled" to "false")
                },
                modifier = Modifier.align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 12.dp),
            ) { Icon(Icons.Outlined.Lock, "Unlock player controls") }
        }
        if (!locked) AnimatedVisibility(chrome, modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .86f), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text(current.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { trackPicker = PlayerTrackKind.SUBTITLES }, enabled = player != null) {
                    Icon(Icons.Outlined.Subtitles, "Subtitles", tint = Color.White)
                }
                IconButton(onClick = { trackPicker = PlayerTrackKind.AUDIO }, enabled = player != null) {
                    Icon(Icons.Outlined.Audiotrack, "Audio tracks", tint = Color.White)
                }
                IconButton(onClick = {
                    feedback = null
                    level = null
                    locked = true
                    analytics.track(GrowthEvent.VIDEO_CONTROL_LOCK, "enabled" to "true")
                }) { Icon(Icons.Outlined.LockOpen, "Lock player controls", tint = Color.White) }
                Box {
                    IconButton({ speedMenu = true }) { Icon(Icons.Outlined.Speed, "Playback speed", tint = Color.White) }
                    DropdownMenu(speedMenu, { speedMenu = false }) {
                        for (rate in listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f)) {
                            DropdownMenuItem(text = { Text("${rate}×") }, onClick = {
                                speed = rate
                                analytics.track(GrowthEvent.VIDEO_SPEED_CHANGE, "rate" to rate.toString())
                                player?.setPlaybackSpeed(rate)
                                speedMenu = false
                            })
                        }
                    }
                }
            }
        }
        if (!locked) AnimatedVisibility(chrome && error == null, modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .95f))))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                val fraction = if (duration > 0) position.toFloat().div(duration).coerceIn(0f, 1f) else 0f
                Slider(
                    value = seek ?: fraction,
                    onValueChange = { seek = it },
                    onValueChangeFinished = {
                        seek?.let { player?.seekTo((it * duration).toLong()) }
                        seek = null
                    },
                    enabled = duration > 0,
                    colors = SliderDefaults.colors(thumbColor = StudioPrimary, activeTrackColor = StudioPrimary),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(videoTime(seek?.let { (it * duration).toLong() } ?: position), color = Color.White)
                    Text(videoTime(duration), color = Color.White)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { changeVideo(-1) }, enabled = currentIndex > 0) {
                        Icon(Icons.Filled.SkipPrevious, "Previous video", tint = Color.White)
                    }
                    IconButton(onClick = { player?.let { skip(it, -10_000) } }) {
                        Icon(Icons.Outlined.Replay10, "Back 10 seconds", tint = Color.White)
                    }
                    FilledIconButton(
                        onClick = {
                            player?.let {
                                if (it.isPlaying) it.pause()
                                else {
                                    if (it.playbackState == Player.STATE_ENDED) it.seekTo(0L)
                                    it.play()
                                }
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = StudioPrimary, contentColor = Color(0xFF302112)),
                    ) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play") }
                    IconButton(onClick = { player?.let { skip(it, 10_000) } }) {
                        Icon(Icons.Outlined.Forward10, "Forward 10 seconds", tint = Color.White)
                    }
                    IconButton(onClick = { changeVideo(1) }, enabled = currentIndex < videos.lastIndex) {
                        Icon(Icons.Filled.SkipNext, "Next video", tint = Color.White)
                    }
                    IconButton(onClick = { fit = !fit }) {
                        Icon(Icons.Outlined.FitScreen, if (fit) "Fill screen with video" else "Fit video on screen", tint = Color.White)
                    }
                    IconButton(onClick = {
                        fullscreen = !fullscreen
                        analytics.track(GrowthEvent.VIDEO_FULLSCREEN, "enabled" to fullscreen.toString())
                    }) {
                        Icon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                            if (fullscreen) "Exit full screen" else "Full screen", tint = Color.White)
                    }
                }
            }
        }
    }
    val kind = trackPicker
    val engine = player
    if (kind != null && engine != null && !locked) {
        PlayerTrackPicker(
            kind = kind,
            tracks = playerTrackOptions(kind, tracks, engine.trackSelectionParameters),
            onDismiss = { trackPicker = null },
            onChoose = { selected ->
                try {
                    val selection = engine.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(kind.type)
                        .setTrackTypeDisabled(kind.type, kind == PlayerTrackKind.SUBTITLES && selected == null)
                    if (selected != null) selection.setOverrideForType(selected.override)
                    engine.trackSelectionParameters = selection.build()
                    analytics.track(
                        GrowthEvent.VIDEO_TRACK_CHANGE,
                        "kind" to kind.name.lowercase(),
                        "mode" to when {
                            selected != null -> "manual"
                            kind == PlayerTrackKind.AUDIO -> "automatic"
                            else -> "off"
                        },
                    )
                } catch (failure: RuntimeException) {
                    NonFatal.report("video_track_selection", failure)
                    feedback = "Couldn’t change the track"
                }
                trackPicker = null
            },
        )
    }
}

private data class GestureLevel(val brightness: Boolean, val fraction: Float)

@Composable
private fun PlayerLevelMeter(level: GestureLevel, modifier: Modifier = Modifier) {
    val label = if (level.brightness) "Brightness" else "Volume"
    Surface(
        modifier.semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(level.fraction, 0f..1f)
        },
        shape = CircleShape,
        color = Color.Black.copy(alpha = .8f),
        contentColor = Color.White,
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(if (level.brightness) Icons.Outlined.Brightness6 else Icons.Outlined.VolumeUp, null)
            Box(Modifier.width(6.dp).height(92.dp).clip(CircleShape).background(Color.White.copy(alpha = .28f))) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(level.fraction)
                        .background(StudioPrimary),
                )
            }
            Text("${(level.fraction * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun VideoUnavailable(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("This video is unavailable.", color = Color.White)
        TextButton(onBack) { Text("Back", color = StudioPrimary) }
    }
}

internal fun videoTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    return if (seconds < 3600) String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60)
}
