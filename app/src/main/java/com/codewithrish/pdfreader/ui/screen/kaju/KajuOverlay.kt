package com.codewithrish.pdfreader.ui.screen.kaju

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.ui.LocalAppLocale
import com.codewithrish.pdfreader.multiplatform.KajuAccessPolicy
import com.codewithrish.pdfreader.navigation.TopLevelDestination
import com.codewithrish.pdfreader.ui.CwrAppState
import com.codewithrish.pdfreader.ui.screen.bookmark.BookmarksRoute
import com.codewithrish.pdfreader.ui.screen.document_viewer.navigateToViewDocument
import com.codewithrish.pdfreader.ui.screen.gallery.navigateToGallery
import com.codewithrish.pdfreader.ui.screen.gallery.player.navigateToVideo
import com.codewithrish.pdfreader.ui.screen.gallery.privategallery.navigateToPrivateGallery
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.type
import com.codewithrish.pdfreader.ui.screen.notes.NotesRoute
import com.codewithrish.pdfreader.ui.screen.onesend.OneSendNavRoute
import com.codewithrish.pdfreader.ui.screen.workflows.navigateToWorkflows
import com.codewithrish.pdfreader.ui.screen.reminders.RemindersRoute
import com.codewithrish.pdfreader.ui.screen.tools.MobileFormSheet
import com.codewithrish.pdfreader.ui.screen.tools.workbench.navigateToPdfTool
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette
import kotlin.math.PI
import kotlin.math.sin

private val KajuBlue = Color(0xFF4F7CFF)
private val KajuViolet = Color(0xFF7A5AF8)
private val KajuSparkle = Color(0xFFFABF24)
private val KajuTeal = Color(0xFF2DD4BF)
private val KajuMicCoral = Color(0xFFF0645C)

@Composable
internal fun KajuAssistantHost(
    rootNavController: NavHostController,
    appState: CwrAppState,
    showLabelPill: Boolean,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    if (!KajuAccessPolicy.canUseKaju(isProEntitled = false)) return
    val context = LocalContext.current
    val analytics = LocalAnalyticsHelper.current
    val haptic = LocalHapticFeedback.current
    val locale = LocalAppLocale.current
    val hindiUi = locale.language.startsWith("hi")
    val viewModel: KajuViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    var open by remember { mutableStateOf(false) }
    var formSheet by remember { mutableStateOf<String?>(null) }

    val speech = remember(context) {
        KajuSpeechController(context) { finalText ->
            viewModel.submit(finalText, hindiUi)
        }
    }
    DisposableEffect(speech) { onDispose { speech.destroy() } }
    val speechState by speech.state.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            analytics.track(GrowthEvent.KAJU_VOICE_START)
            speech.start(if (hindiUi) "hi-IN" else "en-IN")
        }
    }

    LaunchedEffect(state.navEffect) {
        val effect = state.navEffect ?: return@LaunchedEffect
        viewModel.consumeNavEffect()
        analytics.track(GrowthEvent.KAJU_COMMAND, "intent" to (state.activePlan?.action?.type?.name?.lowercase() ?: "nav"))
        when (effect) {
            is KajuNavEffect.Workflows -> {
                open = false
                rootNavController.navigateToWorkflows(effect.command)
            }
            is KajuNavEffect.Tab -> {
                open = false
                val dest = TopLevelDestination.entries.firstOrNull { it.name.equals(effect.tab, true) }
                if (dest != null) appState.navigateToTopLevelDestination(dest)
            }
            is KajuNavEffect.Feature -> {
                when (effect.feature) {
                    "notes" -> { open = false; rootNavController.navigate(NotesRoute()) { launchSingleTop = true } }
                    "reminders" -> { open = false; rootNavController.navigate(RemindersRoute()) { launchSingleTop = true } }
                    "bookmarks" -> { open = false; appState.navController.navigate(BookmarksRoute) { launchSingleTop = true } }
                    "private_vault" -> { open = false; rootNavController.navigateToPrivateGallery() }
                    "form_resize" -> { formSheet = "resize"; if (state.nextStep == null) open = false }
                    "form_pack" -> { open = false; formSheet = "pack" }
                    "onesend_send" -> {
                        open = false
                        rootNavController.navigate(OneSendNavRoute(startOnReceive = false, initialUris = effect.uris.map { it.toString() })) { launchSingleTop = true }
                    }
                    "onesend_receive" -> {
                        open = false
                        rootNavController.navigate(OneSendNavRoute(startOnReceive = true)) { launchSingleTop = true }
                    }
                }
            }
            is KajuNavEffect.OpenTool -> {
                open = false
                if (effect.tool == PdfTool.WORKFLOW) rootNavController.navigateToWorkflows()
                else if (effect.sourceUri != null) rootNavController.navigateToPdfTool(effect.tool, effect.sourceUri)
                else rootNavController.navigateToPdfTool(effect.tool)
            }
            is KajuNavEffect.OpenDocument -> {
                open = false
                when (effect.document.type) {
                    DocumentType.VIDEO -> rootNavController.navigateToVideo(effect.document)
                    DocumentType.IMAGE -> rootNavController.navigateToGallery(effect.document.id)
                    else -> rootNavController.navigateToViewDocument(effect.document)
                }
            }
            is KajuNavEffect.OpenNote -> {
                open = false
                rootNavController.navigate(NotesRoute(noteId = effect.noteId)) { launchSingleTop = true }
            }
            is KajuNavEffect.OpenReminder -> {
                open = false
                rootNavController.navigate(RemindersRoute(effect.reminderId)) { launchSingleTop = true }
            }
        }
    }

    formSheet?.let { mode ->
        MobileFormSheet(resize = mode == "resize", onDismiss = { formSheet = null })
    }

    val animate = remember(context) { animationsEnabled(context) }
    val pulse = if (animate) {
        val inf = rememberInfiniteTransition(label = "kaju-orb-breath")
        inf.animateFloat(
            initialValue = 0.97f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse),
            label = "scale",
        ).value
    } else 1f

    Box(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(visible = showLabelPill, enter = fadeIn(), exit = fadeOut()) {
                val palette = studioPalette()
                Text(
                    text = stringResource(R.string.kaju_pill),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.ink,
                    modifier = Modifier
                        .studioGlass(palette, RoundedCornerShape(50))
                        .clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            analytics.track(GrowthEvent.KAJU_OPEN)
                            open = true
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
            val askLabel = stringResource(R.string.kaju_pill)
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .scale(pulse)
                    .semantics { contentDescription = askLabel }
                    .clickable(role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        analytics.track(GrowthEvent.KAJU_OPEN)
                        open = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                KajuOrb(size = 58.dp, animate = animate, active = open || speechState.listening)
            }
        }
    }

    if (open) {
        KajuSheet(
            state = state,
            speechState = speechState,
            hindiUi = hindiUi,
            animate = animate,
            onDismiss = {
                speech.stop()
                open = false
            },
            onInputChange = viewModel::updateInput,
            onSubmit = { query ->
                speech.stop()
                viewModel.submit(query, hindiUi)
            },
            onToggleMic = {
                if (speechState.listening) {
                    speech.stop()
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    analytics.track(GrowthEvent.KAJU_VOICE_START)
                    speech.start(if (hindiUi) "hi-IN" else "en-IN")
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onConfirm = { viewModel.confirmPending(hindiUi) },
            onCancelConfirm = viewModel::dismissConfirmation,
            onNextStep = { viewModel.runNextStep(hindiUi) },
            onHitClick = { hit ->
                open = false
                when (hit) {
                    is KajuSearchHit.FileHit -> when (hit.document.type) {
                        DocumentType.VIDEO -> rootNavController.navigateToVideo(hit.document)
                        DocumentType.IMAGE -> rootNavController.navigateToGallery(hit.document.id)
                        else -> rootNavController.navigateToViewDocument(hit.document)
                    }
                    is KajuSearchHit.NoteHit -> rootNavController.navigate(NotesRoute(noteId = hit.note.id)) { launchSingleTop = true }
                    is KajuSearchHit.ReminderHit -> rootNavController.navigate(RemindersRoute(hit.reminder.id)) { launchSingleTop = true }
                    is KajuSearchHit.ToolHit -> if (hit.tool == PdfTool.WORKFLOW) {
                        rootNavController.navigateToWorkflows()
                    } else {
                        rootNavController.navigateToPdfTool(hit.tool)
                    }
                }
            },
            onToggleEngine = viewModel::toggleEngineSettings,
            onSaveEngine = viewModel::saveLlmConfig,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KajuSheet(
    state: KajuUiState,
    speechState: KajuSpeechState,
    hindiUi: Boolean,
    animate: Boolean,
    onDismiss: () -> Unit,
    onInputChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onToggleMic: () -> Unit,
    onConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
    onNextStep: () -> Unit,
    onHitClick: (KajuSearchHit) -> Unit,
    onToggleEngine: () -> Unit,
    onSaveEngine: (com.codewithrish.pdfreader.multiplatform.KajuLocalLlmConfig) -> Unit,
) {
    val palette = studioPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
        contentColor = palette.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.kaju_free_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.mintInk,
                    modifier = Modifier
                        .background(palette.mint.copy(alpha = 0.25f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                IconButton(onClick = onToggleEngine) {
                    Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.kaju_engine_title), tint = palette.muted)
                }
            }

            KajuOrb(size = 86.dp, animate = animate, active = speechState.listening || state.busy)

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (speechState.listening) stringResource(R.string.kaju_greeting) else stringResource(R.string.kaju_greeting_idle),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.kaju_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }

            KajuWaveform(
                rms = speechState.rmsLevel,
                listening = speechState.listening,
                animate = animate,
                modifier = Modifier.fillMaxWidth().height(42.dp),
            )

            if (speechState.partialText.isNotBlank()) {
                Text(
                    text = speechState.partialText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = KajuTeal,
                    textAlign = TextAlign.Center,
                )
            }

            when (speechState.error) {
                "unavailable" -> Text(stringResource(R.string.kaju_mic_unavailable), style = MaterialTheme.typography.bodySmall, color = palette.muted, textAlign = TextAlign.Center)
                "permission" -> Text(stringResource(R.string.kaju_mic_denied), style = MaterialTheme.typography.bodySmall, color = palette.roseInk, textAlign = TextAlign.Center)
            }

            if (state.showEngineSettings) {
                KajuEngineCard(state.llmConfig, onSave = onSaveEngine)
            }

            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            if (state.statusMessage.isNotBlank()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .studioGlass(palette, StudioCardShape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(state.statusMessage, style = MaterialTheme.typography.bodyMedium, color = palette.ink)
                    if (state.pendingConfirmation != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCancelConfirm, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.kaju_cancel))
                            }
                            Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.kaju_confirm))
                            }
                        }
                    }
                    state.nextStep?.let {
                        Button(onClick = onNextStep, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.kaju_next_step))
                        }
                    }
                }
            }

            if (state.searchHits.isNotEmpty()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.searchHits.forEach { hit ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .studioGlass(palette, RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) { onHitClick(hit) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                when (hit) {
                                    is KajuSearchHit.FileHit -> Icons.Outlined.Description
                                    is KajuSearchHit.NoteHit -> Icons.Outlined.EditNote
                                    is KajuSearchHit.ReminderHit -> Icons.Outlined.NotificationsNone
                                    is KajuSearchHit.ToolHit -> Icons.Outlined.Build
                                },
                                contentDescription = null,
                                tint = KajuTeal,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(hit.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (hit.subtitle.isNotBlank()) {
                                    Text(hit.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Three tappable example chips (matching Kaju Flow 1/3 mockup!)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = listOf(
                    stringResource(R.string.kaju_chip_compress),
                    stringResource(R.string.kaju_chip_resize_send),
                    stringResource(R.string.kaju_chip_remind),
                )
                chips.forEach { prompt ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(palette.canvas.copy(alpha = 0.65f))
                            .border(1.dp, palette.line, RoundedCornerShape(50))
                            .clickable(role = Role.Button) { onSubmit(prompt) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(prompt, style = MaterialTheme.typography.bodyMedium, color = palette.ink, textAlign = TextAlign.Center)
                    }
                }
            }

            OutlinedTextField(
                value = state.input,
                onValueChange = onInputChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.kaju_input_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSubmit(state.input) }),
                trailingIcon = {
                    IconButton(onClick = { onSubmit(state.input) }, enabled = state.input.isNotBlank() && !state.busy) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.kaju_pill))
                    }
                },
            )

            val micLabel = stringResource(if (speechState.listening) R.string.kaju_mic_stop else R.string.kaju_mic_start)
            Button(
                onClick = onToggleMic,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = KajuMicCoral, contentColor = Color.White),
                modifier = Modifier.size(62.dp).semantics { contentDescription = micLabel },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Icon(if (speechState.listening) Icons.Outlined.Stop else Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun KajuEngineCard(
    config: com.codewithrish.pdfreader.multiplatform.KajuLocalLlmConfig,
    onSave: (com.codewithrish.pdfreader.multiplatform.KajuLocalLlmConfig) -> Unit,
) {
    val palette = studioPalette()
    var enabled by remember(config) { mutableStateOf(config.enabled) }
    var url by remember(config) { mutableStateOf(config.baseUrl) }
    var model by remember(config) { mutableStateOf(config.model) }
    Column(
        Modifier.fillMaxWidth().studioGlass(palette, StudioCardShape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.kaju_engine_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.kaju_engine_offline), style = MaterialTheme.typography.bodySmall, color = palette.mintInk)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.kaju_engine_llm_toggle), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        if (enabled) {
            OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.kaju_engine_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(model, { model = it }, label = { Text(stringResource(R.string.kaju_engine_model)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.kaju_engine_note), style = MaterialTheme.typography.labelSmall, color = palette.muted)
        }
        TextButton(onClick = { onSave(config.copy(enabled = enabled, baseUrl = url, model = model)) }, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.kaju_save))
        }
    }
}

@Composable
internal fun KajuOrb(size: Dp, animate: Boolean, active: Boolean) {
    val phase = if (animate) {
        val inf = rememberInfiniteTransition(label = "kaju-sparkle")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(if (active) 1100 else 2800, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        ).value
    } else 0.3f

    Canvas(
        modifier = Modifier
            .size(size)
            .shadow(if (active) 18.dp else 10.dp, CircleShape, ambientColor = KajuBlue, spotColor = KajuViolet),
    ) {
        val w = this.size.width
        val h = this.size.height
        val radius = w * 0.42f
        val center = Offset(w / 2f, h / 2f)

        // Soft outer halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(KajuBlue.copy(alpha = if (active) 0.45f else 0.25f), Color.Transparent),
                center = center,
                radius = w * 0.54f,
            ),
            radius = w * 0.54f,
            center = center,
        )

        // Main blue-violet gradient orb
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(KajuBlue, KajuViolet),
                start = Offset(center.x - radius, center.y - radius),
                end = Offset(center.x + radius, center.y + radius),
            ),
            radius = radius,
            center = center,
        )

        // Subtle glass top highlight
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(center.x - radius * 0.28f, center.y - radius * 0.32f),
                radius = radius * 0.72f,
            ),
            radius = radius,
            center = center,
        )

        // Stylized white "K" mark inside orb
        val stroke = Stroke(width = radius * 0.19f, cap = StrokeCap.Round)
        val xLeft = center.x - radius * 0.22f
        val topY = center.y - radius * 0.32f
        val botY = center.y + radius * 0.34f
        drawLine(Color.White, Offset(xLeft, topY), Offset(xLeft, botY), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(xLeft + radius * 0.04f, center.y + radius * 0.04f), Offset(center.x + radius * 0.28f, topY + radius * 0.03f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(xLeft + radius * 0.05f, center.y + radius * 0.02f), Offset(center.x + radius * 0.28f, botY - radius * 0.02f), strokeWidth = stroke.width, cap = StrokeCap.Round)

        // Twinkling yellow 4-point sparkles around orb
        val twinkle1 = 0.7f + 0.3f * sin(phase * 2f * PI.toFloat())
        val twinkle2 = 0.7f + 0.3f * sin((phase + 0.45f) * 2f * PI.toFloat())
        val twinkle3 = 0.65f + 0.35f * sin((phase + 0.75f) * 2f * PI.toFloat())
        drawSparkle(Offset(w * 0.84f, h * 0.18f), radius * 0.20f * twinkle1, KajuSparkle)
        drawSparkle(Offset(w * 0.14f, h * 0.28f), radius * 0.12f * twinkle2, KajuSparkle)
        drawSparkle(Offset(w * 0.86f, h * 0.78f), radius * 0.14f * twinkle3, KajuSparkle)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparkle(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x + r * 0.2f, center.y - r * 0.2f, center.x + r, center.y)
        quadraticTo(center.x + r * 0.2f, center.y + r * 0.2f, center.x, center.y + r)
        quadraticTo(center.x - r * 0.2f, center.y + r * 0.2f, center.x - r, center.y)
        quadraticTo(center.x - r * 0.2f, center.y - r * 0.2f, center.x, center.y - r)
        close()
    }
    drawPath(path, color)
}

@Composable
private fun KajuWaveform(rms: Float, listening: Boolean, animate: Boolean, modifier: Modifier) {
    val phase = if (animate) {
        val inf = rememberInfiniteTransition(label = "kaju-wave")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(tween(if (listening) 900 else 2200, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        ).value
    } else 0f

    Canvas(modifier) {
        val barCount = 27
        val gap = size.width / (barCount * 2f)
        val barW = gap
        val midY = size.height / 2f
        for (i in 0 until barCount) {
            val env = sin((i.toFloat() / (barCount - 1)) * PI.toFloat())
            val wave = if (animate) (0.35f + 0.65f * kotlin.math.abs(sin(phase + i * 0.48f))) else 0.4f
            val amp = if (listening) (0.28f + 0.72f * rms) * wave else 0.22f + 0.28f * wave
            val h = (size.height * amp * env).coerceAtLeast(6f)
            val color = when (i % 3) {
                0 -> KajuTeal
                1 -> KajuBlue
                else -> KajuViolet
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(i * 2f * gap + gap * 0.5f, midY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

private fun animationsEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
}.getOrDefault(true)
