package com.codewithrish.pdfreader.ui.screen.reminders

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.navigation.wrapper.AnimationTransition
import com.codewithrish.pdfreader.navigation.wrapper.BackRevealSurface
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import kotlinx.serialization.Serializable

@Serializable
internal data class RemindersRoute(val reminderId: String? = null)

internal fun NavGraphBuilder.remindersScreen(onBack: () -> Unit) {
    animatedComposable<RemindersRoute> { entry ->
        RemindersScreen(hiltViewModel(), entry.toRoute<RemindersRoute>().reminderId, onBack)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindersScreen(model: RemindersViewModel, initial: String?, onBack: () -> Unit) {
    TrackScreenViewEvent("reminders")
    val loaded by model.data.collectAsStateWithLifecycle()
    val message by model.messages.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val data = loaded ?: ReminderData()
    val palette = studioPalette()
    val context = LocalContext.current
    var view by rememberSaveable { mutableStateOf(ReminderView.ALL) }
    var list by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var handledInitial by rememberSaveable(initial) { mutableStateOf(false) }
    var listDialog by rememberSaveable { mutableStateOf(false) }
    var renameList by rememberSaveable { mutableStateOf(false) }
    var removeList by rememberSaveable { mutableStateOf(false) }
    var removeReminder by rememberSaveable { mutableStateOf<String?>(null) }
    var canNotify by remember { mutableStateOf(model.notificationsAllowed()) }
    var precise by remember { mutableStateOf(model.exactAllowed()) }
    var zone by remember { mutableStateOf(ZoneId.systemDefault()) }
    var today by remember { mutableStateOf(LocalDate.now(zone)) }
    val snack = remember { SnackbarHostState() }
    val selectedList = data.lists.firstOrNull { it.id == list }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        canNotify = model.notificationsAllowed()
        if (allowed) model.refresh()
        else model.notice("Reminders are saved. Enable notifications to receive alerts.")
    }
    fun requestNotifications(force: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (force && !canNotify) {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canNotify = model.notificationsAllowed()
        precise = model.exactAllowed()
        zone = ZoneId.systemDefault()
        today = LocalDate.now(zone)
        model.refresh()
    }
    LaunchedEffect(initial, loaded) {
        if (!handledInitial && initial != null && loaded != null) {
            handledInitial = true
            data.reminders.firstOrNull { it.id == initial && it.deletedAt == null }?.let {
                editing = it.id
                editor = true
            }
        }
    }
    LaunchedEffect(message) {
        message?.let {
            snack.showSnackbar(it)
            model.clearNotice(it)
        }
    }

    val back: () -> Unit = {
        when {
            busy -> Unit
            editor -> { editor = false; editing = null }
            else -> onBack()
        }
    }
    BackHandler(editor || busy, onBack = back)

    if (listDialog) {
        ReminderListDialog(if (renameList) selectedList else null, onDismiss = { listDialog = false }) { changed ->
            model.saveList(changed) {
                listDialog = false
                list = changed.id
                view = ReminderView.ALL
            }
        }
    }
    if (removeList && selectedList != null) {
        AlertDialog(
            onDismissRequest = { removeList = false },
            title = { Text("Delete this list?") },
            text = { Text("Its reminders will move to Inbox.") },
            dismissButton = { TextButton(onClick = { removeList = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    model.removeList(selectedList.id) {
                        list = null
                        removeList = false
                    }
                }, enabled = !busy) { Text("Delete list") }
            },
        )
    }
    removeReminder?.let { id ->
        data.reminders.firstOrNull { it.id == id }?.let { reminder ->
            AlertDialog(
                onDismissRequest = { removeReminder = null },
                title = { Text("Delete reminder permanently?") },
                dismissButton = { TextButton(onClick = { removeReminder = null }) { Text("Cancel") } },
                confirmButton = {
                    TextButton(onClick = { model.remove(reminder); removeReminder = null }, enabled = !busy) {
                        Text("Delete permanently")
                    }
                },
            )
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text(if (editor) if (editing == null) "New reminder" else "Edit reminder" else "Reminders") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = palette.ink),
                navigationIcon = {
                    IconButton(onClick = back, enabled = !busy) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (!editor) Box {
                        IconButton(onClick = { menu = true }, enabled = !busy && loaded != null) {
                            Icon(Icons.Outlined.MoreVert, "Reminder options")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("New list") }, onClick = {
                                menu = false
                                renameList = false
                                listDialog = true
                            })
                            if (selectedList != null) {
                                DropdownMenuItem(text = { Text("Rename list") }, onClick = {
                                    menu = false
                                    renameList = true
                                    listDialog = true
                                })
                                DropdownMenuItem(text = { Text("Delete list") }, onClick = { menu = false; removeList = true })
                            }
                            DropdownMenuItem(text = { Text("Recently deleted") }, onClick = {
                                menu = false
                                view = ReminderView.DELETED
                                list = null
                            })
                            if (!canNotify) {
                                DropdownMenuItem(text = { Text("Enable notifications") }, onClick = {
                                    menu = false
                                    requestNotifications(force = true)
                                })
                                DropdownMenuItem(text = { Text("Notification settings") }, onClick = {
                                    menu = false
                                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                })
                            }
                            if (Build.VERSION.SDK_INT >= 31 && !precise) {
                                DropdownMenuItem(text = { Text("Enable precise alerts") }, onClick = {
                                    menu = false
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        model.notice("Open Alarms & reminders in Android settings to allow precise alerts.")
                                    }
                                })
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!editor && loaded != null) ExtendedFloatingActionButton(
                text = { Text("New reminder") },
                icon = { Icon(Icons.Filled.Add, null) },
                onClick = { if (!busy) { editing = null; editor = true } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (loaded == null) {
                if (message == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                AnimatedContent(
                    targetState = if (editor) EditorDestination(editing) else null,
                    transitionSpec = {
                        if (targetState == null) {
                            (EnterTransition.None togetherWith AnimationTransition.backExit)
                                .apply { targetContentZIndex = -1f }
                        } else {
                            (slideIntoContainer(SlideDirection.Start, tween(220)) { it / 8 } + fadeIn(tween(220))) togetherWith
                                fadeOut(tween(180))
                        }
                    },
                    label = "Reminder editor",
                ) { destination ->
                    BackRevealSurface(revealedByBack = destination == null) {
                        if (destination != null) {
                            val original = data.reminders.firstOrNull { it.id == destination.id }
                            ReminderEditor(
                                original = original,
                                initialList = list ?: InboxId,
                                lists = data.lists,
                                enabled = !busy,
                                onSave = { reminder ->
                                    model.save(reminder, original == null) {
                                        editor = false
                                        editing = null
                                        if (reminder.alertAt != null && !canNotify) requestNotifications()
                                    }
                                },
                                onDelete = original?.let { { model.trash(it) { editor = false; editing = null } } },
                                onSnooze = original?.takeIf { it.active && (it.alertAt ?: Long.MAX_VALUE) <= System.currentTimeMillis() }
                                    ?.let { { model.snooze(it); editor = false; editing = null } },
                            )
                        } else {
                            RemindersOverview(
                                data, view, list, query, today, zone, busy,
                                canNotify = canNotify,
                                onQuery = { query = it },
                                onView = { view = it; list = null },
                                onList = { list = it; view = ReminderView.ALL },
                                onNewList = { renameList = false; listDialog = true },
                                onNotifications = { requestNotifications(force = true) },
                                onOpen = { editing = it.id; editor = true },
                                onComplete = model::complete,
                                onFlag = model::flag,
                                onRecover = model::recover,
                                onRemove = { removeReminder = it.id },
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class EditorDestination(val id: String?)

@Composable
private fun RemindersOverview(
    data: ReminderData,
    view: ReminderView,
    list: String?,
    query: String,
    day: LocalDate,
    zone: ZoneId,
    busy: Boolean,
    canNotify: Boolean,
    onQuery: (String) -> Unit,
    onView: (ReminderView) -> Unit,
    onList: (String?) -> Unit,
    onNewList: () -> Unit,
    onNotifications: () -> Unit,
    onOpen: (Reminder) -> Unit,
    onComplete: (Reminder) -> Unit,
    onFlag: (Reminder) -> Unit,
    onRecover: (Reminder) -> Unit,
    onRemove: (Reminder) -> Unit,
) {
    val palette = studioPalette()
    val counts = remember(data, day, zone) { ReminderView.entries.associateWith { view -> data.reminders.count { view.accepts(it, day, zone) } } }
    val filtered = remember(data, view, list, query, day, zone) {
        data.reminders.filter { view.accepts(it, day, zone) && (list == null || it.listId == list) && it.matches(query.trim()) }
            .sortedWith(when (view) {
                ReminderView.COMPLETED -> compareByDescending(Reminder::completedAt)
                ReminderView.DELETED -> compareByDescending(Reminder::deletedAt)
                else -> compareBy<Reminder> { it.alertAt ?: Long.MAX_VALUE }.thenByDescending(Reminder::flagged)
            })
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("search") {
            OutlinedTextField(
                value = query, onValueChange = onQuery, label = { Text("Search reminders") },
                singleLine = true, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth(),
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, "Clear search") }
                }),
            )
        }
        item("views") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    listOf(ReminderView.TODAY, ReminderView.SCHEDULED),
                    listOf(ReminderView.FLAGGED, ReminderView.COMPLETED),
                ).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { option ->
                            val (fill, ink) = when (option) {
                                ReminderView.TODAY -> palette.amber to palette.amberInk
                                ReminderView.SCHEDULED -> palette.violet to palette.violetInk
                                ReminderView.FLAGGED -> palette.rose to palette.roseInk
                                else -> palette.mint to palette.mintInk
                            }
                            val selected = list == null && view == option
                            Column(
                                Modifier.weight(1f)
                                    .studioGlass(palette, StudioCardShape, if (selected) fill else palette.card)
                                    .selectable(selected, onClick = { onView(option) }, role = Role.Tab)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(counts.getValue(option).toString(), style = MaterialTheme.typography.headlineSmall, color = ink)
                                Text(option.title, style = MaterialTheme.typography.labelLarge, color = palette.ink)
                            }
                        }
                    }
                }
            }
        }
        item("folders") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item("all") {
                    FilterChip(view == ReminderView.ALL && list == null, { onView(ReminderView.ALL) }, { Text("All") })
                }
                item(InboxId) {
                    FilterChip(list == InboxId, { onList(InboxId) }, { Text("Inbox") })
                }
                items(data.lists, key = ReminderList::id) { folder ->
                    FilterChip(
                        list == folder.id, { onList(folder.id) },
                        { Text(folder.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        Modifier.widthIn(max = 180.dp),
                    )
                }
                item("new_list") { AssistChip(onClick = onNewList, label = { Text("New list") }) }
                item("deleted") {
                    FilterChip(view == ReminderView.DELETED, { onView(ReminderView.DELETED) }, { Text("Recently deleted") })
                }
            }
        }
        if (!canNotify && counts.getValue(ReminderView.SCHEDULED) > 0) item("permissions") {
            StudioPanel {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Alerts are off", Modifier.weight(1f), color = palette.muted)
                    TextButton(onClick = onNotifications) { Text("Enable notifications") }
                }
            }
        }
        item("heading") {
            val heading = if (query.isNotBlank()) "Search results" else list?.let(data::listName) ?: view.title
            Text(heading, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 2.dp))
        }
        if (filtered.isEmpty()) item("empty") {
            Text(
                when {
                    query.isNotBlank() -> "No matching reminders"
                    view == ReminderView.TODAY -> "Nothing due today"
                    view == ReminderView.COMPLETED -> "No completed reminders"
                    view == ReminderView.DELETED -> "No deleted reminders"
                    else -> "No reminders here yet"
                },
                color = palette.muted, modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        items(filtered, key = Reminder::id) { reminder ->
            ReminderRow(
                reminder, data.listName(reminder.listId), !busy,
                onOpen = { onOpen(reminder) }, onDone = { onComplete(reminder) }, onFlag = { onFlag(reminder) },
                onRecover = { onRecover(reminder) }, onRemove = { onRemove(reminder) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun ReminderRow(
    reminder: Reminder,
    folder: String,
    enabled: Boolean,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onFlag: () -> Unit,
    onRecover: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    StudioPanel(modifier) {
        if (reminder.deletedAt != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(reminder.title, style = MaterialTheme.typography.titleSmall)
                Row {
                    TextButton(onClick = onRecover, enabled = enabled) { Text("Recover") }
                    TextButton(onClick = onRemove, enabled = enabled) { Text("Delete") }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpen, enabled = enabled, role = Role.Button)
                    .padding(end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val completed = reminder.completedAt != null
                Checkbox(
                    checked = completed, onCheckedChange = { onDone() }, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = if (completed) "Mark incomplete" else "Complete reminder" },
                )
                Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        reminder.title, style = MaterialTheme.typography.titleSmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (completed) TextDecoration.LineThrough else null,
                    )
                    val due = reminder.alertAt
                    val date = remember(due) { due?.let(::reminderDate) }
                    val progress = if (reminder.steps.isEmpty()) null else "${reminder.steps.count(ReminderStep::complete)}/${reminder.steps.size} subtasks"
                    Text(
                        listOfNotNull(date, folder, progress).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall, color = palette.muted,
                    )
                    if (reminder.tags.isNotEmpty()) Text(
                        reminder.tags.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.muted,
                    )
                }
                IconButton(onClick = onFlag, enabled = enabled) {
                    Icon(
                        Icons.Outlined.Flag, if (reminder.flagged) "Unflag reminder" else "Flag reminder",
                        tint = if (reminder.flagged) palette.roseInk else palette.muted,
                    )
                }
            }
        }
    }
}

internal fun reminderDate(time: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

@Composable
private fun ReminderListDialog(list: ReminderList?, onDismiss: () -> Unit, onSave: (ReminderList) -> Unit) {
    var title by rememberSaveable(list?.id) { mutableStateOf(list?.title.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (list == null) "New list" else "Rename list") },
        text = {
            OutlinedTextField(
                value = title, onValueChange = { title = it.take(60) }, label = { Text("List name") }, singleLine = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = { onSave(list?.copy(title = title.trim()) ?: ReminderList(title = title.trim())) }, enabled = title.isNotBlank()) {
                Text("Save list")
            }
        },
    )
}
