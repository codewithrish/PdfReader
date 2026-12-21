package com.codewithrish.pdfreader.ui.screen.workflows

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.screen.onesend.OneSendNavRoute
import com.codewithrish.pdfreader.ui.screen.tools.MobileFormSheet
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioBackdrop
import com.codewithrish.pdfreader.ui.theme.studioPalette
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
internal data class WorkflowRoute(val runName: String = "", val draftJson: String = "")

internal fun NavController.navigateToWorkflows(command: WorkflowCommand? = null) {
    val route = when (command) {
        is WorkflowCommand.Run -> WorkflowRoute(runName = command.name)
        is WorkflowCommand.Create -> WorkflowRoute(draftJson = Json.encodeToString(command.draft))
        else -> WorkflowRoute()
    }
    navigate(route) { launchSingleTop = true }
}

internal fun NavGraphBuilder.workflowScreen(nav: NavController) {
    animatedComposable<WorkflowRoute> { entry ->
        val route = entry.toRoute<WorkflowRoute>()
        val app = LocalContext.current.applicationContext as Application
        val analytics = LocalAnalyticsHelper.current
        val model: WorkflowViewModel = viewModel { WorkflowViewModel(app, analytics) }
        LaunchedEffect(route.runName) {
            if (route.runName.isNotBlank()) model.startByName(route.runName)
        }
        WorkflowsScreen(model, route.draftJson, nav::navigateUp) { uri ->
            nav.navigate(OneSendNavRoute(initialUris = listOf(uri.toString())))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkflowsScreen(
    model: WorkflowViewModel,
    initialDraft: String = "",
    goBack: () -> Unit,
    oneSend: (Uri) -> Unit,
) {
    TrackScreenViewEvent("workflows")
    val workflows by model.workflows.collectAsStateWithLifecycle()
    val run by model.run.collectAsStateWithLifecycle()
    val storeError by model.storeError.collectAsStateWithLifecycle()
    var draftJson by rememberSaveable(initialDraft) { mutableStateOf(initialDraft) }
    val draft = remember(draftJson) {
        draftJson.takeIf(String::isNotEmpty)?.let { Json.decodeFromString<Workflow>(it) }
    }
    val runState = run
    val presetWorkflows = WorkflowPreset.entries.map { it.workflow(stringResource(it.title)) }
    val palette = studioPalette()

    fun edit(next: Workflow?) {
        draftJson = next?.let(Json::encodeToString).orEmpty()
    }

    fun back() {
        when {
            draft != null -> edit(null)
            runState != null -> if (!runState.busy) model.closeRun()
            else -> goBack()
        }
    }

    BackHandler(enabled = draft != null || runState != null) { back() }
    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.background(studioBackdrop(palette)),
        topBar = {
            TopAppBar(
                title = {
                    Text(when {
                        draft != null -> stringResource(R.string.workflow_builder)
                        runState != null -> runState.workflow.name
                        else -> stringResource(R.string.workflow_title)
                    })
                },
                navigationIcon = {
                    IconButton(onClick = ::back, enabled = runState?.busy != true) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.workflow_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        bottomBar = if (draft != null) {
            {
                WorkflowActions {
                    Button(
                        enabled = draft.validate() == null,
                        onClick = { model.save(draft) { edit(null) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.workflow_save)) }
                }
            }
        } else {
            {}
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding).imePadding()
        when {
            draft != null -> WorkflowBuilder(draft, ::edit, storeError, modifier)
            runState != null -> WorkflowRunContent(model, runState, oneSend, modifier)
            else -> LazyColumn(
                modifier = modifier,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (storeError) item { WorkflowError(stringResource(R.string.workflow_store_error)) }
                item {
                    Button(onClick = { edit(Workflow()) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Add, null)
                        Text(stringResource(R.string.workflow_create), Modifier.padding(start = 6.dp))
                    }
                }
                if (workflows.isNotEmpty()) {
                    item { Text(stringResource(R.string.workflow_saved), style = MaterialTheme.typography.titleMedium) }
                    items(workflows, key = Workflow::id) { workflow ->
                        WorkflowCard(workflow, onRun = { model.start(workflow) }, onEdit = { edit(workflow) })
                    }
                }
                item { Text(stringResource(R.string.workflow_presets), style = MaterialTheme.typography.titleMedium) }
                items(presetWorkflows, key = Workflow::id) { workflow ->
                    WorkflowCard(workflow, onRun = { model.start(workflow) },
                        onEdit = { edit(workflow.copy(id = Workflow().id)) })
                }
            }
        }
    }
}

@Composable
private fun WorkflowCard(workflow: Workflow, onRun: () -> Unit, onEdit: () -> Unit) {
    StudioPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(workflow.name, style = MaterialTheme.typography.titleMedium)
            Text(workflow.steps.map { stringResource(it.tool.label) }.joinToString(" → "),
                style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRun) { Text(stringResource(R.string.workflow_run)) }
                OutlinedButton(onClick = onEdit) { Text(stringResource(R.string.workflow_edit)) }
            }
        }
    }
}

@Composable
private fun WorkflowBuilder(
    draft: Workflow,
    update: (Workflow) -> Unit,
    storeError: Boolean,
    modifier: Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    fun change(index: Int, step: WorkflowStep) {
        update(draft.copy(steps = draft.steps.toMutableList().also { it[index] = step }))
    }
    fun move(index: Int, target: Int) {
        if (target in draft.steps.indices) {
            update(draft.copy(steps = draft.steps.toMutableList().apply { add(target, removeAt(index)) }))
        }
    }

    LazyColumn(
        modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (storeError) item { WorkflowError(stringResource(R.string.workflow_store_error)) }
        item {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { update(draft.copy(name = it.take(80))) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.workflow_name)) },
                singleLine = true,
            )
        }
        items(draft.steps.size) { index ->
            val step = draft.steps[index]
            StudioPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.workflow_step, index + 1, stringResource(step.tool.label)),
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { move(index, index - 1) }, enabled = index > 0) {
                            Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.workflow_move_up))
                        }
                        IconButton(onClick = { move(index, index + 1) }, enabled = index < draft.steps.lastIndex) {
                            Icon(Icons.Outlined.ArrowDownward, stringResource(R.string.workflow_move_down))
                        }
                        IconButton(onClick = {
                            update(draft.copy(steps = draft.steps.toMutableList().apply { removeAt(index) }))
                        }) {
                            Icon(Icons.Outlined.Close, stringResource(R.string.workflow_remove))
                        }
                    }
                    when (step.tool) {
                        WorkflowTool.COMPRESS -> OutlinedTextField(
                            value = step.targetKb.takeIf { it > 0 }?.toString().orEmpty(),
                            onValueChange = { input ->
                                change(index, step.copy(targetKb = input.filter(Char::isDigit).take(6).toIntOrNull() ?: 0))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.workflow_target)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        WorkflowTool.SCAN -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(step.searchable, { change(index, step.copy(searchable = it)) })
                            Text(stringResource(R.string.workflow_scan_searchable))
                        }
                        WorkflowTool.ROTATE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (angle in listOf(90, 180, 270)) {
                                androidx.compose.material3.FilterChip(
                                    selected = step.angle == angle,
                                    onClick = { change(index, step.copy(angle = angle)) },
                                    label = { Text(stringResource(R.string.workflow_degrees, angle)) },
                                )
                            }
                        }
                        else -> Unit
                    }
                    if (step.tool.pdfTool?.usesPages == true) {
                        OutlinedTextField(
                            value = step.pages,
                            onValueChange = { change(index, step.copy(pages = it.take(120))) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(if (step.tool == WorkflowTool.SIGN) R.string.workflow_pages_sign else R.string.workflow_pages)) },
                            singleLine = true,
                        )
                    }
                    WorkflowStepSummary(step)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { menu = true }, enabled = draft.steps.size < MAX_WORKFLOW_STEPS,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.workflow_add_step)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                WorkflowTool.entries.forEach { tool ->
                    DropdownMenuItem(
                        text = { Text(stringResource(tool.label)) },
                        onClick = {
                            menu = false
                            update(draft.copy(steps = draft.steps + WorkflowStep(tool)))
                        },
                    )
                }
            }
        }
        val validation = draft.validate()
        if (draft.steps.isNotEmpty() && validation != null) item { WorkflowError(stringResource(validation.message)) }
    }
}

@Composable
private fun WorkflowStepSummary(step: WorkflowStep) {
    val details = buildList {
        when (step.tool) {
            WorkflowTool.COMPRESS -> add(stringResource(R.string.workflow_target_summary, step.targetKb))
            WorkflowTool.SIGN, WorkflowTool.WATERMARK -> add(stringResource(R.string.workflow_ask_text))
            WorkflowTool.SCAN -> if (step.searchable) add(stringResource(R.string.workflow_scan_searchable))
            WorkflowTool.ROTATE -> add(stringResource(R.string.workflow_degrees, step.angle))
            WorkflowTool.ONESEND, WorkflowTool.SHARE -> add(stringResource(R.string.workflow_ask_share))
            else -> Unit
        }
        if (step.pages.isNotBlank()) add(stringResource(R.string.workflow_pages_summary, step.pages))
    }
    if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun WorkflowRunContent(
    model: WorkflowViewModel,
    run: WorkflowRun,
    oneSend: (Uri) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val step = run.step
    val ready = step == null || step.tool.isHandoff
    val isZip = run.workflow.steps.first().tool == WorkflowTool.FORM_PACK
    val mime = if (isZip) "application/zip" else "application/pdf"
    val previewSource = if (ready && !isZip && run.output != null) model.currentUri() else null
    val preview by produceState<android.graphics.Bitmap?>(null, previewSource) {
        value = previewSource?.let { model.preview(it) }
    }
    var text by remember(run.index) { mutableStateOf("") }
    var password by remember(run.index) { mutableStateOf("") }
    var captureFile by rememberSaveable { mutableStateOf<String?>(null) }
    var showPack by rememberSaveable { mutableStateOf(false) }
    val choosePdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::choosePdf)
    }
    val chooseImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        model.scan(it.take(com.codewithrish.pdfreader.core.pdf.PdfTool.SCAN.maximumFiles))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        captureFile?.let(::File)?.let { file ->
            if (captured) model.scan(listOf(FileProvider.getUriForFile(context, "${context.packageName}.provider", file)))
            else file.delete()
        }
        captureFile = null
    }
    val saveOutput = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        uri?.let(model::saveCopy)
    }

    if (showPack) MobileFormSheet(resize = false, onDismiss = { showPack = false }, onPackReady = {
        showPack = false
        model.completePack(it)
    })

    Column(modifier) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StudioPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(when {
                            run.busy -> R.string.workflow_working
                            ready -> R.string.workflow_ready
                            run.currentFile -> R.string.workflow_file_ready
                            else -> R.string.workflow_needs_file
                        }), style = MaterialTheme.typography.titleMedium)
                        if (run.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        preview?.let {
                            Image(
                                it.asImageBitmap(), stringResource(R.string.workflow_preview),
                                Modifier.fillMaxWidth().heightIn(max = 160.dp),
                            )
                        }
                    }
                }
            }
            items(run.workflow.steps.size) { index ->
                val current = run.workflow.steps[index]
                StudioPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(stringResource(R.string.workflow_step, index + 1, stringResource(current.tool.label)),
                            style = MaterialTheme.typography.titleSmall)
                        WorkflowStepSummary(current)
                        Text(stringResource(when {
                            index < run.index -> R.string.workflow_done
                            index == run.index -> R.string.workflow_current
                            else -> R.string.workflow_pending
                        }), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (step?.tool?.pdfTool?.acceptsText == true && run.currentFile) item {
                OutlinedTextField(
                    text, { text = it.take(200) }, Modifier.fillMaxWidth(), enabled = !run.busy,
                    label = { Text(stringResource(if (step.tool == WorkflowTool.SIGN) R.string.workflow_signature else R.string.workflow_watermark)) },
                    singleLine = true,
                )
            }
            if (run.passwordRequired) item {
                OutlinedTextField(
                    password, { password = it }, Modifier.fillMaxWidth(), enabled = !run.busy,
                    label = { Text(stringResource(R.string.workflow_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
            }
            run.error?.let { error -> item { WorkflowError(error) } }
            if (run.exported) item { Text(stringResource(R.string.workflow_exported)) }
        }

        if (!run.busy) WorkflowActions {
            val toolkit = step?.tool
            when {
                toolkit == WorkflowTool.SCAN -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        try {
                            val file = File.createTempFile("workflow-scan-", ".jpg", context.cacheDir)
                            captureFile = file.absolutePath
                            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.provider", file))
                        } catch (error: Exception) {
                            NonFatal.report("workflow_camera", error)
                            captureFile?.let { File(it).delete() }
                            captureFile = null
                            model.reportUiError(R.string.workflow_failed)
                        }
                    }) { Text(stringResource(R.string.workflow_camera)) }
                    OutlinedButton(onClick = { chooseImages.launch(arrayOf("image/*")) }) {
                        Text(stringResource(R.string.workflow_choose_images))
                    }
                }
                toolkit == WorkflowTool.FORM_PACK -> Button(onClick = { showPack = true }) {
                    Text(stringResource(R.string.workflow_exam))
                }
                !run.currentFile -> Button(onClick = { choosePdf.launch(arrayOf("application/pdf")) }) {
                    Text(stringResource(R.string.workflow_choose_pdf))
                }
                ready -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (toolkit == WorkflowTool.ONESEND) {
                        Button(onClick = { model.currentUri()?.let(oneSend) }) {
                            Text(stringResource(R.string.workflow_onesend))
                        }
                    }
                    if (toolkit == WorkflowTool.SHARE) Button(onClick = {
                        val uri = model.currentUri() ?: return@Button
                        val intent = Intent(Intent.ACTION_SEND).setType(mime)
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(intent, null))
                    }) { Text(stringResource(R.string.workflow_share)) }
                    OutlinedButton(onClick = {
                        saveOutput.launch(if (isZip) "one-app-form-pack.zip" else "one-app-workflow.pdf")
                    }) { Text(stringResource(R.string.workflow_export)) }
                }
                else -> Button(
                    onClick = { model.advance(inputText = text, password = password) },
                    enabled = (!run.passwordRequired || password.isNotEmpty()) &&
                        (toolkit?.pdfTool?.acceptsText != true || text.isNotBlank()),
                ) { Text(stringResource(R.string.workflow_continue)) }
            }
        }
    }
}

@Composable
private fun WorkflowActions(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        content()
    }
}

@Composable
private fun WorkflowError(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}
