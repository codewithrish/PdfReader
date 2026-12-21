package com.codewithrish.pdfreader.ui.screen.onesend

import android.content.ClipboardManager
import android.widget.Toast
import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.multiplatform.OneSendDevice
import com.codewithrish.pdfreader.multiplatform.OneSendMode
import com.codewithrish.pdfreader.multiplatform.OneSendProtocol
import com.codewithrish.pdfreader.multiplatform.OneSendRoute
import com.codewithrish.pdfreader.multiplatform.OneSendVisibility
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal val LocalOneSendLauncher = staticCompositionLocalOf<(List<Uri>, Boolean) -> Unit> { { _, _ -> } }

@Serializable
internal data class OneSendNavRoute(
    val startOnReceive: Boolean = false,
    val initialUris: List<String> = emptyList(),
)

private object OneSendColors {
    val Teal = Color(0xFF2DD4BF)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFFABF24)
    val Magenta = Color(0xFFE85AB8)
    val Blue = Color(0xFF3B82F6)
    val Orange = Color(0xFFF97316)
    val Navy = Color(0xFF0B1226)
    val Card = Color(0xFF182240)

    fun forOs(os: String): Color {
        val lower = os.lowercase()
        return when {
            "iphone" in lower || "ipad" in lower || "ios" in lower -> Magenta
            "android" in lower -> Emerald
            "mac" in lower || "win" in lower || "linux" in lower || "pc" in lower -> Blue
            else -> Orange
        }
    }
}

internal fun NavGraphBuilder.oneSendDestination(onBack: () -> Unit) {
    animatedComposable<OneSendNavRoute> { entry ->
        val route = entry.toRoute<OneSendNavRoute>()
        OneSendScreen(
            onBack = onBack,
            initialUris = route.initialUris.map(Uri::parse),
            startOnReceive = route.startOnReceive,
        )
    }
}

@Composable
internal fun OneSendBannerCard(
    onSend: () -> Unit,
    onReceive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    val infinite = rememberInfiniteTransition(label = "onesend-banner")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "onesend-pulse",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .studioGlass(palette, RoundedCornerShape(20.dp))
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(listOf(OneSendColors.Teal.copy(alpha = 0.6f), OneSendColors.Amber.copy(alpha = 0.4f))),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size((46 * pulse).dp)
                        .clip(CircleShape)
                        .background(OneSendColors.Teal.copy(alpha = 0.22f)),
                )
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(OneSendColors.Amber),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("1", fontWeight = FontWeight.Black, fontSize = 18.sp, color = OneSendColors.Navy)
                }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 1.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(OneSendColors.Emerald)
                        .border(1.5.dp, palette.canvas, CircleShape),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.onesend_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = palette.ink)
                Text(stringResource(R.string.onesend_banner_sub), style = MaterialTheme.typography.bodySmall, color = palette.muted, maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = OneSendColors.Amber,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f).clickable(role = Role.Button, onClick = onSend),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = OneSendColors.Navy, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send", color = OneSendColors.Navy, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1)
                }
            }
            Surface(
                color = OneSendColors.Teal.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, OneSendColors.Teal.copy(alpha = 0.45f)),
                modifier = Modifier.weight(1f).clickable(role = Role.Button, onClick = onReceive),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(OneSendColors.Emerald))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.onesend_receive), color = OneSendColors.Teal, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun OneSendScreen(
    onBack: () -> Unit,
    initialUris: List<Uri> = emptyList(),
    startOnReceive: Boolean = false,
) {
    TrackScreenViewEvent("onesend")
    val context = LocalContext.current
    val controller = remember(context.applicationContext) { OneSendController(context.applicationContext) }
    val state by controller.state.collectAsStateWithLifecycle()
    val palette = studioPalette()
    val animEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }

    val localPermission = "android.permission.ACCESS_LOCAL_NETWORK"
    var allowed by remember(context) {
        mutableStateOf(Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(context, localPermission) == PackageManager.PERMISSION_GRANTED)
    }
    val localAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    DisposableEffect(controller) { onDispose { controller.stop() } }
    LaunchedEffect(controller, allowed) {
        if (allowed) {
            controller.start()
            if (initialUris.isNotEmpty()) controller.addFiles(initialUris)
        }
    }

    var showingReceive by remember { mutableStateOf(startOnReceive) }
    val haptics = LocalHapticFeedback.current
    var addMenuOpen by remember { mutableStateOf(false) }
    var textDialogOpen by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    var trustOnAccept by remember { mutableStateOf(false) }
    var connectDialog by remember { mutableStateOf(false) }
    var enteredCode by remember { mutableStateOf("") }
    var enteredAddress by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    val qrError = stringResource(R.string.onesend_scan_error)

    LaunchedEffect(state.pendingOffer?.offer?.transferId) {
        if (state.pendingOffer != null) showingReceive = true
    }

    fun scan() {
        if (scanning) return
        scanning = true
        try {
            val scanner = GmsBarcodeScanning.getClient(context,
                GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build())
            scanner.startScan()
                .addOnSuccessListener { it.rawValue?.let(controller::connectQr) }
                .addOnFailureListener {
                    NonFatal.report("onesend_qr_scan", it)
                    Toast.makeText(context, qrError, Toast.LENGTH_LONG).show()
                }
                .addOnCompleteListener { scanning = false }
        } catch (error: Exception) {
            scanning = false
            NonFatal.report("onesend_qr_scan", error)
            Toast.makeText(context, qrError, Toast.LENGTH_LONG).show()
        }
    }

    state.pendingPair?.let { pending ->
        AlertDialog(
            onDismissRequest = { controller.decidePair(false) },
            title = { Text(stringResource(R.string.onesend_pair_prompt, pending.peer.name)) },
            text = { Text(stringResource(R.string.onesend_pair_both_directions)) },
            confirmButton = {
                TextButton(onClick = { controller.decidePair(true); showingReceive = false }) {
                    Text(stringResource(R.string.onesend_connect))
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.decidePair(false) }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
    if (connectDialog) {
        val digits = enteredCode.filter { it in '0'..'9' }
        val target = enteredAddress.trim()
        val host = target.substringBefore(':')
        val port = if (':' in target) target.substringAfter(':').toIntOrNull() else OneSendProtocol.DEFAULT_PORT
        AlertDialog(
            onDismissRequest = { connectDialog = false; enteredCode = "" },
            title = { Text(stringResource(R.string.onesend_enter_code)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.peers.isNotEmpty()) {
                        Text(stringResource(R.string.onesend_code_choose))
                        state.peers.forEach { peer ->
                            TextButton(onClick = { controller.selectPeer(peer.id); enteredAddress = "" }) {
                                Text(if (peer.id == state.selectedPeer?.id) "✓ ${peer.name}" else peer.name)
                            }
                        }
                    }
                    OutlinedTextField(enteredCode, { enteredCode = it.filter { char -> char in '0'..'9' }.take(6) },
                        label = { Text(stringResource(R.string.onesend_code_label)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(enteredAddress, { enteredAddress = it.take(24) },
                        label = { Text(stringResource(R.string.onesend_address)) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = OneSendProtocol.isPairCode(digits) &&
                        (target.isEmpty() && state.selectedPeer != null ||
                            OneSendProtocol.isLocalIPv4(host) && port != null && port in 1..65535),
                    onClick = {
                        connectDialog = false
                        enteredCode = ""
                        if (target.isEmpty()) controller.connectNearby(digits)
                        else if (port != null) controller.connectAddress(host, port, digits)
                    },
                ) { Text(stringResource(R.string.onesend_connect)) }
            },
            dismissButton = {
                TextButton(onClick = { connectDialog = false; enteredCode = "" }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) controller.addFiles(uris)
    }
    val photoPickerLimit = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            minOf(ONE_SEND_QUEUE_LIMIT, MediaStore.getPickImagesMaxLimit())
        } else {
            ONE_SEND_QUEUE_LIMIT
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(photoPickerLimit)) { uris ->
        if (uris.isNotEmpty()) controller.addFiles(uris)
    }

    if (textDialogOpen) {
        AlertDialog(
            onDismissRequest = { textDialogOpen = false },
            title = { Text(stringResource(R.string.onesend_send_text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        placeholder = { Text(stringResource(R.string.onesend_text_placeholder)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clip.isNotBlank()) draftText = clip
                    }) { Text("Paste from clipboard") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.setSharedText(draftText)
                    textDialogOpen = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { textDialogOpen = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.canvas, palette.card, palette.canvas),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (showingReceive) showingReceive = false else onBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.ink)
                }
                Text(
                    text = stringResource(if (showingReceive) R.string.onesend_receive else R.string.onesend_send_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.ink,
                    modifier = Modifier.weight(1f),
                )
                if (showingReceive) {
                    VisibilityPill(state.visibility, controller::cycleVisibility)
                } else {
                    Surface(
                        color = OneSendColors.Teal.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, OneSendColors.Teal.copy(alpha = 0.45f)),
                        modifier = Modifier.clickable(role = Role.Button) { showingReceive = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (state.visibility == OneSendVisibility.OFF) palette.muted else OneSendColors.Emerald),
                            )
                            Text(
                                text = stringResource(R.string.onesend_receive),
                                color = OneSendColors.Teal,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = showingReceive,
                transitionSpec = {
                    if (!animEnabled) fadeIn() togetherWith fadeOut()
                    else if (targetState) {
                        (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                    } else {
                        (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                    }
                },
                label = "onesend-screen",
                modifier = Modifier.weight(1f),
            ) { isReceive ->
                if (!isReceive) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (!allowed) {
                            Button(onClick = { localAccess.launch(localPermission) }) {
                                Text(stringResource(R.string.onesend_local_permission))
                            }
                        }
                        val connected = state.connectedPeer
                        if (connected == null) {
                            ModeSwitcher(selected = state.mode, onSelect = controller::setMode)
                            when (state.mode) {
                                OneSendMode.NEARBY -> {
                                    RadarStage(state, animEnabled, controller::selectPeer, controller::refreshDiscovery)
                                    Button(
                                        onClick = { controller.connectNearby() },
                                        enabled = allowed && state.listening && !state.connecting && state.selectedPeer != null,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(stringResource(R.string.onesend_connect)) }
                                }
                                OneSendMode.QR_CODE -> {
                                    PairCredentials(state, showQr = true)
                                    Button(onClick = ::scan, enabled = allowed && state.listening && !state.connecting && !scanning,
                                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onesend_scan)) }
                                }
                                OneSendMode.CODE -> {
                                    PairCredentials(state, showQr = false)
                                    Button(onClick = { connectDialog = true }, enabled = allowed && state.listening && !state.connecting,
                                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onesend_enter_code)) }
                                }
                                OneSendMode.FAR -> Unit
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.onesend_connected, connected.name), modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = controller::disconnect) { Text(stringResource(R.string.onesend_disconnect)) }
                            }
                        QueuedFilesCard(
                            state = state,
                            menuOpen = addMenuOpen,
                            onMenuToggle = { addMenuOpen = it },
                            onClear = controller::clearQueue,
                            onPickPhotos = {
                                addMenuOpen = false
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickFiles = {
                                addMenuOpen = false
                                filePicker.launch(arrayOf("*/*"))
                            },
                            onPickText = {
                                addMenuOpen = false
                                draftText = state.sharedText
                                textDialogOpen = true
                            },
                        )

                            val canSend = (state.queuedFiles.isNotEmpty() || state.sharedText.isNotBlank()) &&
                                (state.activeTransfer?.let { it.completed || it.failedMessage != null } ?: true)
                            Button(onClick = controller::sendToSelectedPeer, enabled = canSend, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.onesend_send_to, connected.name))
                            }
                        }

                        state.activeTransfer?.takeIf { !it.isIncoming }?.let { transfer ->
                            TransferProgressCard(
                                transfer = transfer,
                                onTogglePause = controller::togglePauseOutgoing,
                            )
                        }

                        if (state.statusNote.isNotBlank()) {
                            Text(state.statusNote, color = OneSendColors.Amber, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AnimatedVisibility(visible = state.pendingOffer != null) {
                            state.pendingOffer?.let { pending ->
                                IncomingOfferCard(
                                    pending = pending,
                                    trustChecked = trustOnAccept,
                                    onTrustChange = { trustOnAccept = it },
                                    onDecline = {
                                        trustOnAccept = false
                                        controller.declinePendingOffer()
                                    },
                                    onAccept = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val trust = trustOnAccept
                                        trustOnAccept = false
                                        controller.acceptPendingOffer(trust)
                                    },
                                )
                            }
                        }

                        state.activeTransfer?.let { transfer ->
                            TransferProgressCard(
                                transfer = transfer,
                                onTogglePause = controller::togglePauseOutgoing,
                            )
                        }

                        if (state.connectedPeer != null) {
                            Button(onClick = { showingReceive = false }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.onesend_back_send))
                            }
                        } else {
                            PairCredentials(state, showQr = true)
                        }
                        if (state.statusNote.isNotBlank()) Text(state.statusNote, color = palette.muted)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .studioGlass(palette, StudioCardShape)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(stringResource(R.string.onesend_route_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.ink)
                            Text(stringResource(R.string.onesend_route_body), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }

                        if (state.history.isNotEmpty()) {
                            Text(stringResource(R.string.onesend_recent), style = MaterialTheme.typography.titleMedium, color = palette.ink)
                            state.history.take(6).forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .studioGlass(palette, StudioCardShape)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = when (item.route) {
                                            OneSendRoute.GALLERY -> Icons.Outlined.PhotoLibrary
                                            OneSendRoute.TEXT -> Icons.Outlined.TextFields
                                            OneSendRoute.LIBRARY -> Icons.Outlined.Description
                                        },
                                        contentDescription = null,
                                        tint = if (item.verified) OneSendColors.Emerald else OneSendColors.Amber,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.ink)
                                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    }
                                    if (item.verified) {
                                        Icon(Icons.Outlined.VerifiedUser, contentDescription = "Verified", tint = OneSendColors.Emerald)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun QueuedFilesCard(
    state: OneSendUiState,
    menuOpen: Boolean,
    onMenuToggle: (Boolean) -> Unit,
    onClear: () -> Unit,
    onPickPhotos: () -> Unit,
    onPickFiles: () -> Unit,
    onPickText: () -> Unit,
) {
    val palette = studioPalette()
    val primary = state.queuedFiles.firstOrNull()
    val count = state.queuedFiles.size
    val subtitle = when {
        count == 0 && state.sharedText.isBlank() -> stringResource(R.string.onesend_add_hint)
        count == 0 -> "Text snippet · ${state.sharedText.length} chars"
        else -> {
            val selection = stringResource(R.string.onesend_queued_count, count, ONE_SEND_QUEUE_LIMIT)
            "$selection · ${OneSendProtocol.formatBytes(state.totalQueuedBytes)}"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .studioGlass(palette, StudioCardShape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (count == 0 && state.sharedText.isNotBlank()) OneSendColors.Teal.copy(alpha = 0.22f) else Color(0xFFD94059).copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (count == 0 && state.sharedText.isNotBlank()) "TXT" else (primary?.name?.substringAfterLast('.', "PDF")?.take(3)?.uppercase() ?: "PDF"),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (count == 0 && state.sharedText.isNotBlank()) OneSendColors.Teal else Color(0xFFF472B6),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = primary?.name ?: state.sharedText.ifBlank { stringResource(R.string.onesend_no_files) },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted, maxLines = 1)
        }
        if (count > 0 || state.sharedText.isNotBlank()) {
            IconButton(onClick = onClear) {
                Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = palette.muted)
            }
        }
        Box {
            IconButton(
                onClick = { onMenuToggle(true) },
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(OneSendColors.Blue.copy(alpha = 0.16f)),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add files", tint = OneSendColors.Blue)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuToggle(false) }) {
                DropdownMenuItem(text = { Text("Choose from Photos") }, leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) }, onClick = onPickPhotos)
                DropdownMenuItem(text = { Text("Choose from Files") }, leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) }, onClick = onPickFiles)
                DropdownMenuItem(text = { Text(stringResource(R.string.onesend_send_text)) }, leadingIcon = { Icon(Icons.Outlined.TextFields, null) }, onClick = onPickText)
            }
        }
    }
}

@Composable
private fun RadarStage(
    state: OneSendUiState,
    animEnabled: Boolean,
    onSelectPeer: (String) -> Unit,
    onRescan: () -> Unit,
) {
    val palette = studioPalette()
    val sending = state.activeTransfer != null && !state.activeTransfer.isIncoming && !state.activeTransfer.completed && !state.activeTransfer.paused
    val done = state.activeTransfer?.completed == true && !state.activeTransfer.isIncoming

    val infinite = rememberInfiniteTransition(label = "radar")
    val sonarPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "sonar",
    )
    val sweepAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (sending) 2200 else 6500, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "particle",
    )
    val bobPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )

    val ringColor = when {
        done -> OneSendColors.Emerald
        sending -> OneSendColors.Teal
        else -> OneSendColors.Blue
    }
    val baseAngles = listOf(-2.25, -0.58, 2.35, 0.72, -1.55, 1.55)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp),
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val center = Offset(widthPx / 2f, heightPx / 2f)
        val maxR = minOf(widthPx, heightPx) * 0.44f

        Canvas(Modifier.fillMaxSize()) {
            // Static orbit guides
            listOf(0.45f, 0.72f, 0.96f).forEach { scale ->
                drawCircle(
                    color = palette.muted.copy(alpha = 0.16f),
                    radius = maxR * scale,
                    center = center,
                    style = Stroke(width = 1.5f),
                )
            }
            // Expanding sonar rings
            for (i in 0 until 4) {
                val p = if (animEnabled) (sonarPhase + i * 0.25f) % 1f else (i + 1) / 4f
                val r = 28f + p * (maxR - 20f)
                drawCircle(
                    color = ringColor.copy(alpha = if (animEnabled) (1f - p) * 0.55f else 0.24f),
                    radius = r,
                    center = center,
                    style = Stroke(width = if (sending) 3f else 2f),
                )
            }
            // Rotating radar sweep
            if (animEnabled) {
                rotate(degrees = sweepAngle, pivot = center) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0f to Color.Transparent,
                            0.75f to Color.Transparent,
                            1f to (if (done) OneSendColors.Emerald else OneSendColors.Teal).copy(alpha = if (sending) 0.28f else 0.14f),
                            center = center,
                        ),
                        radius = maxR,
                        center = center,
                    )
                }
            }
            // Packet stream toward selected peer
            val targetIdx = state.peers.indexOfFirst { it.id == state.selectedPeer?.id }
            if ((sending || done) && targetIdx >= 0) {
                val angle = baseAngles.getOrElse(targetIdx) { (targetIdx.toDouble() / maxOf(1, state.peers.size)) * 2 * PI - PI / 2 }
                val target = Offset(
                    center.x + (cos(angle) * maxR * 0.78f).toFloat(),
                    center.y + (sin(angle) * maxR * 0.78f).toFloat(),
                )
                drawLine(
                    color = ringColor.copy(alpha = if (done) 0.85f else 0.5f),
                    start = center,
                    end = target,
                    strokeWidth = 3f,
                    cap = StrokeCap.Round,
                    pathEffect = if (done) null else PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                )
                if (sending && animEnabled) {
                    for (p in 0 until 4) {
                        val u = (particlePhase + p * 0.25f) % 1f
                        drawCircle(
                            color = OneSendColors.Amber,
                            radius = 7f,
                            center = Offset(
                                center.x + (target.x - center.x) * u,
                                center.y + (target.y - center.y) * u,
                            ),
                        )
                    }
                }
            }
        }

        // Center "1" orb
        val orbScale = if (animEnabled) 1f + sin(bobPhase) * 0.045f else 1f
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size((58 * orbScale).dp)
                .shadow(16.dp, CircleShape, ambientColor = OneSendColors.Amber, spotColor = OneSendColors.Amber)
                .clip(CircleShape)
                .background(if (done) OneSendColors.Emerald else OneSendColors.Amber)
                .clickable(role = Role.Button, onClick = onRescan),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(Icons.Outlined.Check, contentDescription = "Done", tint = OneSendColors.Navy, modifier = Modifier.size(28.dp))
            } else {
                Text("1", fontSize = 26.sp, fontWeight = FontWeight.Black, color = OneSendColors.Navy)
            }
        }

        // Orbital peer badges
        val halfWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { 46.dp.toPx() }
        val halfBadgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
        state.peers.forEachIndexed { idx, peer ->
            val angle = baseAngles.getOrElse(idx) { (idx.toDouble() / maxOf(1, state.peers.size)) * 2 * PI - PI / 2 }
            val bob = if (animEnabled) sin(bobPhase + idx * 1.4f) * 8f else 0f
            val px = center.x + (cos(angle) * maxR * 0.78f).toFloat()
            val py = center.y + (sin(angle) * maxR * 0.78f).toFloat() + bob
            val selected = state.selectedPeer?.id == peer.id
            val tint = OneSendColors.forOs(peer.os)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset { IntOffset((px - halfWidthPx).roundToInt(), (py - halfBadgePx).roundToInt()) }
                    .width(92.dp)
                    .clickable(role = Role.Button) { onSelectPeer(peer.id) },
            ) {
                Box(
                    modifier = Modifier
                        .size(if (selected) 56.dp else 50.dp)
                        .clip(CircleShape)
                        .background(OneSendColors.Card)
                        .border(if (selected) 2.5.dp else 2.dp, if (selected) OneSendColors.Teal else tint, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(peer.initials, color = tint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(peer.name, style = MaterialTheme.typography.labelSmall, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (state.peers.isEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .studioGlass(palette, RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.onesend_waiting_peers), style = MaterialTheme.typography.labelMedium, color = palette.muted)
            }
        }
    }
}

@Composable
private fun ModeSwitcher(selected: OneSendMode, onSelect: (OneSendMode) -> Unit) {
    val palette = studioPalette()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        val items = listOf(
            Triple(OneSendMode.NEARBY, R.string.onesend_mode_nearby, R.string.onesend_mode_nearby_sub to OneSendColors.Teal),
            Triple(OneSendMode.QR_CODE, R.string.onesend_mode_qr, R.string.onesend_mode_qr_sub to OneSendColors.Blue),
            Triple(OneSendMode.CODE, R.string.onesend_mode_code, R.string.onesend_mode_code_sub to Color(0xFF818CF8)),
        )
        items.forEach { (mode, title, meta) ->
            val active = selected == mode
            val accent by animateColorAsState(if (active) meta.second else palette.line, label = "mode-border")
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(StudioCardShape)
                    .background(if (active) meta.second.copy(alpha = 0.14f) else palette.card.copy(alpha = 0.72f))
                    .border(if (active) 1.5.dp else 1.dp, accent, StudioCardShape)
                    .clickable(role = Role.Button) { onSelect(mode) }
                    .padding(vertical = 12.dp, horizontal = 6.dp),
            ) {
                Text(stringResource(title), fontWeight = FontWeight.Bold, color = if (active) meta.second else palette.ink, fontSize = 13.5.sp, maxLines = 1)
                Text(stringResource(meta.first), color = palette.muted, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun VisibilityPill(visibility: OneSendVisibility, onClick: () -> Unit) {
    val (res, color) = when (visibility) {
        OneSendVisibility.EVERYONE -> R.string.onesend_vis_everyone to OneSendColors.Emerald
        OneSendVisibility.TRUSTED_ONLY -> R.string.onesend_vis_trusted to OneSendColors.Amber
        OneSendVisibility.OFF -> R.string.onesend_vis_off to Color.Gray
    }
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = stringResource(res),
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun IncomingOfferCard(
    pending: AndroidPendingOffer,
    trustChecked: Boolean,
    onTrustChange: (Boolean) -> Unit,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
) {
    val palette = studioPalette()
    val offer = pending.offer
    val badge = OneSendColors.forOs(offer.senderOs)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .studioGlass(palette, RoundedCornerShape(20.dp))
            .border(1.5.dp, OneSendColors.Teal.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(badge.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(offer.senderOs.take(2), color = badge, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(offer.senderName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = palette.ink)
                Text(
                    text = if (offer.files.isNotEmpty()) "${offer.summaryTitle} · ${OneSendProtocol.formatBytes(offer.totalBytes)}" else offer.textSnippet.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.onesend_trust_sender), style = MaterialTheme.typography.bodySmall, color = palette.ink, modifier = Modifier.weight(1f))
            Switch(checked = trustChecked, onCheckedChange = onTrustChange)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.onesend_decline)) }
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = OneSendColors.Amber, contentColor = OneSendColors.Navy),
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.onesend_accept), fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun TransferProgressCard(transfer: AndroidTransferProgress, onTogglePause: () -> Unit) {
    val palette = studioPalette()
    val animatedFraction by animateFloatAsState(
        targetValue = transfer.fraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "onesend-progress",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .studioGlass(palette, StudioCardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(transfer.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = if (transfer.completed) "100%" else "${transfer.percent}%",
                color = if (transfer.completed) OneSendColors.Emerald else OneSendColors.Teal,
                fontWeight = FontWeight.Bold,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.line),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceAtLeast(0.03f))
                    .height(10.dp)
                    .background(Brush.horizontalGradient(listOf(OneSendColors.Teal, OneSendColors.Emerald))),
            )
        }
        Text(
            text = OneSendProtocol.formatSpeedAndEta(transfer.transferredBytes, transfer.totalBytes, transfer.bytesPerSecond),
            style = MaterialTheme.typography.bodySmall,
            color = palette.muted,
        )
        if (transfer.fileCount > 1 && !transfer.awaitingAcceptance) {
            Text(
                text = stringResource(R.string.onesend_file_progress, transfer.fileNumber, transfer.fileCount),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    transfer.failedMessage != null -> transfer.failedMessage
                    transfer.completed && transfer.sha256Verified -> stringResource(R.string.onesend_verified)
                    transfer.completed -> stringResource(R.string.onesend_done)
                    transfer.awaitingAcceptance -> stringResource(R.string.onesend_waiting_approval)
                    else -> stringResource(R.string.onesend_resume_hint)
                },
                color = if (transfer.failedMessage != null) Color(0xFFEF4444) else OneSendColors.Emerald,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            if (!transfer.isIncoming && !transfer.awaitingAcceptance && !transfer.completed && transfer.failedMessage == null) {
                TextButton(onClick = onTogglePause) {
                    Text(stringResource(if (transfer.paused) R.string.onesend_resume else R.string.onesend_pause))
                }
            }
        }
    }
}

@Composable
private fun PairCredentials(state: OneSendUiState, showQr: Boolean) {
    val palette = studioPalette()
    Column(
        Modifier.fillMaxWidth().studioGlass(palette, StudioCardShape).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(stringResource(R.string.onesend_pair_title), style = MaterialTheme.typography.titleMedium)
        if (state.pairingQr.isNotEmpty() && state.visibility != OneSendVisibility.OFF) {
            if (showQr) OneSendQrCode(content = state.pairingQr, size = 180.dp)
            Text(state.formattedPin, style = MaterialTheme.typography.headlineMedium)
            Text("${state.localHost}:${state.listeningPort}", style = MaterialTheme.typography.bodySmall)
            Text(stringResource(if (showQr) R.string.onesend_pair_scan_hint else R.string.onesend_pair_code_hint),
                style = MaterialTheme.typography.bodySmall, color = palette.muted, textAlign = TextAlign.Center)
        } else {
            Text(stringResource(R.string.onesend_pair_wifi_hint), style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
    }
}
