package com.codewithrish.pdfreader.ui.screen.notes

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
internal data class NotesRoute(val noteId: String? = null)

internal fun NavGraphBuilder.notesScreen(onBack: () -> Unit) {
    animatedComposable<NotesRoute> { entry -> NotesScreen(hiltViewModel(), entry.toRoute<NotesRoute>().noteId, onBack) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesScreen(model: NotesViewModel, initialNote: String?, onBack: () -> Unit) {
    TrackScreenViewEvent("notes")
    val state by model.state.collectAsStateWithLifecycle()
    val draft = state.draft
    val palette = studioPalette()
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val audio = remember(draft?.id, context) {
        draft?.id?.let { id ->
            NoteAudioSession(context.applicationContext, { model.saveVoice(id, it) }, model::showNotice, model::trackVoicePlayback)
        }
    }
    DisposableEffect(audio, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) audio?.onStop()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            audio?.dispose()
        }
    }
    var voicePermissionFor by rememberSaveable { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf(NotesSection.NOTES) }
    val preferences = remember(context) { context.getSharedPreferences("notes_layout", Context.MODE_PRIVATE) }
    var listView by rememberSaveable { mutableStateOf(preferences.getBoolean("list_view", false)) }
    var sort by rememberSaveable {
        mutableStateOf(NotesSort.entries.firstOrNull { it.name == preferences.getString("sort", null) } ?: NotesSort.RECENT)
    }
    var label by rememberSaveable { mutableStateOf<String?>(null) }
    var calendarDay by rememberSaveable { mutableStateOf<String?>(null) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showOrganization by rememberSaveable { mutableStateOf(false) }
    var showReminder by rememberSaveable { mutableStateOf(false) }
    var showSketch by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var createMenu by rememberSaveable { mutableStateOf(false) }
    var openedReminder by rememberSaveable(initialNote) { mutableStateOf(false) }
    var requestedFile by rememberSaveable { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MaxNotePhotos), model::attach)
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf"), model::finishExport)
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(model::backup) }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::restore) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) model.showNotice("Enable notifications in Android settings to receive reminders.")
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val requestedNote = voicePermissionFor
        voicePermissionFor = null
        if (requestedNote != null && requestedNote == draft?.id) {
            if (granted && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) audio?.record()
            else if (!granted) model.showNotice("Allow microphone access to record a voice note.")
        }
    }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(initialNote, state.loading) {
        if (!openedReminder && initialNote != null && !state.loading) {
            openedReminder = true
            state.notes.firstOrNull { it.id == initialNote && it.location == NoteLocation.ACTIVE }?.let { model.open(it) }
        }
    }
    LaunchedEffect(state.export) {
        val file = state.export ?: return@LaunchedEffect
        if (requestedFile == file.path) return@LaunchedEffect
        requestedFile = file.path
        val name = draft?.displayTitle.orEmpty().replace('/', '_').replace('\\', '_').take(80).ifBlank { "Note" }
        pdfPicker.launch("$name.pdf")
    }

    val recording = audio?.recordingSince != null
    val interactive = !state.loading && !state.busy && state.export == null && !recording
    val back: () -> Unit = {
        when {
            recording -> audio?.finishRecording()
            interactive && draft == null -> onBack()
            interactive -> model.close()
        }
    }
    BackHandler(enabled = draft != null || !interactive, onBack = back)
    if (showDelete && draft != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete this note?") },
            text = { Text("This removes the note and its attached copies.") },
            confirmButton = { TextButton(onClick = { showDelete = false; model.delete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Keep note") } },
        )
    }

    if (showOrganization && draft != null) {
        NoteOrganizationDialog(draft, { showOrganization = false }) { color, labels ->
            model.edit { it.copy(color = color, labels = labels) }
            showOrganization = false
        }
    }
    if (showReminder && draft != null) {
        ReminderPicker(draft.reminderAt, { showReminder = false }) { time ->
            if (time > System.currentTimeMillis()) {
                model.setReminder(time)
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else model.showNotice("Choose a time in the future.")
        }
    }
    if (showSketch) NoteSketch({ showSketch = false }) {
        model.addSketch(it)
        showSketch = false
    }
    if (showCalendar) NoteDateDialog(calendarDay?.let(java.time.LocalDate::parse), onDismiss = { showCalendar = false }) {
        calendarDay = it.toString()
        showCalendar = false
    }
    LaunchedEffect(state.notice) { state.notice?.let { snackbar.showSnackbar(it); model.clearNotice(it) } }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(if (draft == null) "Notes" else "Edit note") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = palette.ink),
                navigationIcon = {
                    IconButton(onClick = back, enabled = interactive || recording) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (draft != null) TextButton(onClick = model::close, enabled = interactive) { Text("Done") }
                    else Box {
                        IconButton(onClick = { createMenu = true }, enabled = interactive) { Icon(Icons.Filled.Add, "New note") }
                        DropdownMenu(createMenu, { createMenu = false }) {
                            DropdownMenuItem(text = { Text("Text note") }, onClick = { createMenu = false; model.open() })
                            DropdownMenuItem(text = { Text("Checklist") }, onClick = {
                                createMenu = false
                                model.open(checklist = true)
                            })
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }, enabled = interactive) { Icon(Icons.Outlined.MoreVert, "Notes options") }
                        DropdownMenu(menu, { menu = false }) {
                            if (draft == null) {
                                DropdownMenuItem(text = { Text(if (listView) "Use grid view" else "Use list view") }, onClick = {
                                    listView = !listView
                                    preferences.edit().putBoolean("list_view", listView).apply()
                                    menu = false
                                })
                                NotesSort.entries.forEach { order ->
                                    DropdownMenuItem(text = { Text(order.title) }, onClick = {
                                        sort = order
                                        preferences.edit().putString("sort", order.name).apply()
                                        menu = false
                                    })
                                }
                                DropdownMenuItem(text = { Text("Back up notes") }, enabled = state.notes.isNotEmpty(), onClick = {
                                    menu = false; backupPicker.launch("One-App-Notes.zip")
                                })
                                DropdownMenuItem(text = { Text("Restore from backup") }, onClick = {
                                    menu = false; restorePicker.launch(arrayOf("application/zip", "application/octet-stream"))
                                })
                            } else {
                                if (draft.location == NoteLocation.ACTIVE) {
                                    DropdownMenuItem(text = { Text(if (draft.pinned) "Unpin note" else "Pin note") }, onClick = {
                                        menu = false; model.edit { it.copy(pinned = !it.pinned) }
                                    })
                                    DropdownMenuItem(text = { Text("Color and labels") }, onClick = { menu = false; showOrganization = true })
                                    DropdownMenuItem(text = { Text("Set reminder") }, enabled = draft.hasContent, onClick = { menu = false; showReminder = true })
                                    if (draft.reminderAt != null) {
                                        DropdownMenuItem(text = { Text("Clear reminder") }, onClick = {
                                            menu = false; model.edit { it.copy(reminderAt = null) }
                                        })
                                    }
                                    DropdownMenuItem(text = { Text("Archive note") }, onClick = { menu = false; model.move(NoteLocation.ARCHIVE) })
                                } else {
                                    DropdownMenuItem(text = { Text("Restore to Notes") }, onClick = { menu = false; model.move(NoteLocation.ACTIVE) })
                                }
                                if (draft.location != NoteLocation.TRASH) {
                                    DropdownMenuItem(text = { Text("Move to trash") }, onClick = { menu = false; model.move(NoteLocation.TRASH) })
                                } else DropdownMenuItem(text = { Text("Delete permanently") }, onClick = { menu = false; showDelete = true })
                                if (draft.hasContent && draft.plainText.isNotBlank()) {
                                    DropdownMenuItem(text = { Text("Share text") }, onClick = {
                                        menu = false
                                        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, draft.plainText)
                                        context.startActivity(Intent.createChooser(share, "Share note"))
                                    })
                                }
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let {
                Text(it, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error)
            }
            if (draft != null && audio != null) {
                NoteRecordingControls(audio, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                NoteEditor(
                    note = draft,
                    photo = { model.photo(draft, it) },
                    enabled = interactive,
                    exported = state.exported,
                    onEdit = model::edit,
                    onAttach = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onExport = model::prepareExport,
                    onSketch = { showSketch = true },
                    audio = audio,
                    voiceFile = { model.voice(draft, it) },
                    onRecord = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            audio.record()
                        } else {
                            voicePermissionFor = draft.id
                            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                )
            } else if (!state.loading) {
                NotesCollection(
                    notes = state.notes, query = query, onQuery = { query = it },
                    section = section, onSection = { section = it; label = null; calendarDay = null },
                    label = label, onLabel = { label = it }, calendarDay = calendarDay,
                    onCalendar = { showCalendar = true }, onClearDate = { calendarDay = null },
                    sort = sort, listView = listView, enabled = interactive,
                    onCreate = { model.open(checklist = section == NotesSection.TASKS) },
                    onOpen = { model.open(it) }, onToggleTask = model::toggleTask, photo = model::photo,
                )
            }
        }
    }
}

private enum class NotesSection(val title: String) {
    NOTES("All notes"), TASKS("To-dos"), CALENDAR("Calendar"), ARCHIVE("Archive"), TRASH("Trash");

    fun includes(note: Note): Boolean = when (this) {
        NOTES -> note.location == NoteLocation.ACTIVE
        TASKS -> note.location == NoteLocation.ACTIVE && note.checklist
        CALENDAR -> note.location == NoteLocation.ACTIVE && note.reminderAt != null
        ARCHIVE -> note.location == NoteLocation.ARCHIVE
        TRASH -> note.location == NoteLocation.TRASH
    }
}

private enum class NotesSort(val title: String) {
    RECENT("Sort by newest"), OLDEST("Sort by oldest"), TITLE("Sort by title");

    val order: Comparator<Note> get() = when (this) {
        RECENT -> compareByDescending(Note::modifiedAt)
        OLDEST -> compareBy(Note::modifiedAt)
        TITLE -> compareBy { it.displayTitle.lowercase(Locale.ROOT) }
    }
}

@Composable
private fun NotesCollection(
    notes: List<Note>,
    query: String,
    onQuery: (String) -> Unit,
    section: NotesSection,
    onSection: (NotesSection) -> Unit,
    label: String?,
    onLabel: (String?) -> Unit,
    calendarDay: String?,
    onCalendar: () -> Unit,
    onClearDate: () -> Unit,
    sort: NotesSort,
    listView: Boolean,
    enabled: Boolean,
    onCreate: () -> Unit,
    onOpen: (Note) -> Unit,
    onToggleTask: (Note, String) -> Unit,
    photo: (Note, String) -> File,
) {
    val palette = studioPalette()
    val sectionNotes = remember(notes, section) { notes.filter(section::includes) }
    val labels = remember(sectionNotes) {
        sectionNotes.flatMap(Note::labels).distinctBy { it.lowercase(Locale.ROOT) }.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
    val matching = remember(sectionNotes, query, label, calendarDay, section, sort) {
        val term = query.trim()
        sectionNotes.filter { note ->
            note.matches(term) && (label == null || note.labels.any { it.equals(label, ignoreCase = true) }) &&
                (calendarDay == null || note.reminderAt?.let { dateForNote(it).toString() } == calendarDay)
        }.sortedWith(
            if (section == NotesSection.CALENDAR) compareBy(Note::reminderAt)
            else compareByDescending(Note::pinned).then(sort.order),
        )
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedTextField(
            value = query, onValueChange = onQuery, label = { Text("Search notes") },
            trailingIcon = if (query.isEmpty()) null else ({
                IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, "Clear search") }
            }),
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(NotesSection.entries, key = { it.name }) { option ->
                FilterChip(
                    selected = section == option,
                    onClick = { onSection(option) },
                    label = { Text(option.title) },
                )
            }
        }
        if (section == NotesSection.CALENDAR) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val dateLabel = remember(calendarDay) {
                    calendarDay?.let {
                        java.time.LocalDate.parse(it).format(
                            java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM),
                        )
                    }
                }
                OutlinedButton(onClick = onCalendar) { Text(dateLabel ?: "Choose a date") }
                if (calendarDay != null) TextButton(onClick = onClearDate) { Text("Show all dates") }
            }
        }
        if (labels.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(labels, key = { it }) { tag ->
                    FilterChip(
                        selected = tag == label, onClick = { onLabel(tag.takeUnless { it == label }) },
                        label = { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.widthIn(max = 180.dp),
                    )
                }
            }
        }
    }
    if (matching.isEmpty()) {
        StudioPanel(Modifier.padding(16.dp).fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val filtered = query.isNotBlank() || label != null || calendarDay != null
                val title = when {
                    filtered -> "No matching notes"
                    else -> when (section) {
                        NotesSection.NOTES -> "Keep an idea"
                        NotesSection.TASKS -> "Make a checklist"
                        NotesSection.CALENDAR -> "No scheduled notes"
                        NotesSection.ARCHIVE -> "Archive is empty"
                        NotesSection.TRASH -> "Trash is empty"
                    }
                }
                Icon(Icons.AutoMirrored.Outlined.NoteAdd, null, tint = palette.amberInk, modifier = Modifier.size(32.dp))
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (!filtered) when (section) {
                    NotesSection.NOTES, NotesSection.TASKS -> {
                        Text(
                            if (section == NotesSection.NOTES) "Add photos or sketches and export your notes as PDFs."
                            else "Check off tasks here or inside the note.",
                            color = palette.muted,
                        )
                        Button(onClick = onCreate, enabled = enabled) {
                            Text(if (section == NotesSection.TASKS) "Create a checklist" else "Create a note")
                        }
                    }
                    NotesSection.CALENDAR -> Text("Set a reminder from a note’s options to add it here.", color = palette.muted)
                    else -> Unit
                }
            }
        }
        return
    }
    LazyVerticalGrid(
        columns = if (listView) GridCells.Fixed(1) else GridCells.Adaptive(154.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(matching, key = Note::id) { note ->
            NoteCard(
                note = note, listView = listView, enabled = enabled, onOpen = { onOpen(note) },
                onToggleTask = { onToggleTask(note, it) }, quickChecks = section == NotesSection.TASKS, photo = { photo(note, it) },
            )
        }
    }
}

@Composable
private fun NoteCard(
    note: Note,
    listView: Boolean,
    enabled: Boolean,
    onOpen: () -> Unit,
    onToggleTask: (String) -> Unit,
    quickChecks: Boolean,
    photo: (String) -> File,
) {
    val palette = studioPalette()
    val tasks = remember(note.tasks) { note.tasks.filter { it.text.isNotBlank() } }
    StudioPanel {
        Surface(shape = MaterialTheme.shapes.large, color = if (note.color == NoteColor.DEFAULT) Color.Transparent else noteSurfaceColor(note.color), contentColor = palette.ink) {
            Column(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onOpen)) {
                note.photos.firstOrNull()?.let { cover ->
                    val coverSize = if (listView) Modifier.height(112.dp) else Modifier.aspectRatio(1.45f)
                    AsyncImage(photo(cover), null, Modifier.fillMaxWidth().then(coverSize), contentScale = ContentScale.Crop)
                }
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            note.displayTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (note.pinned) Icon(Icons.Outlined.PushPin, "Pinned", Modifier.size(17.dp), tint = palette.amberInk)
                    }
                    if (tasks.isNotEmpty()) {
                        Text("${tasks.count(NoteTask::checked)} of ${tasks.size} done", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                        tasks.sortedBy(NoteTask::checked).take(3).forEach { task ->
                            if (quickChecks) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = task.checked, onCheckedChange = { onToggleTask(task.id) }, enabled = enabled,
                                        modifier = Modifier.semantics { contentDescription = if (task.checked) "Mark incomplete" else "Mark complete" },
                                    )
                                    Text(task.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            } else Text(
                                "${if (task.checked) "✓" else "○"}  ${task.text}",
                                style = MaterialTheme.typography.bodySmall, color = palette.muted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (note.body.isNotBlank()) {
                        Text(note.body, style = MaterialTheme.typography.bodySmall, color = palette.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (note.voices.isNotEmpty()) Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Outlined.Mic, null, Modifier.size(15.dp), tint = palette.amberInk)
                        val count = note.voices.size
                        Text(
                            if (count == 1) voiceClock(note.voices.single().durationMs) else "$count recordings",
                            color = palette.muted, style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (note.labels.isNotEmpty()) Text(
                        note.labels.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                        color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val updated = remember(note.modifiedAt) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(note.modifiedAt)) }
                    val scheduled = remember(note.reminderAt) {
                        note.reminderAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) }
                    }
                    Text(scheduled ?: updated, color = if (scheduled != null) palette.amberInk else palette.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(
    note: Note,
    photo: (String) -> File,
    enabled: Boolean,
    exported: Boolean,
    onEdit: ((Note) -> Note) -> Unit,
    onAttach: () -> Unit,
    onExport: () -> Unit,
    onSketch: () -> Unit,
    audio: NoteAudioSession,
    voiceFile: (NoteVoice) -> File,
    onRecord: () -> Unit,
) {
    var selected by rememberSaveable(note.id) { mutableStateOf<String?>(null) }
    var removeVoice by rememberSaveable(note.id) { mutableStateOf<String?>(null) }
    note.voices.firstOrNull { it.id == removeVoice }?.let { clip ->
        AlertDialog(
            onDismissRequest = { removeVoice = null },
            title = { Text("Remove this recording?") },
            confirmButton = {
                TextButton(onClick = {
                    audio.removeClip(clip)
                    onEdit { it.copy(voices = it.voices.filterNot { voice -> voice.id == clip.id }) }
                    removeVoice = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removeVoice = null }) { Text("Keep recording") } },
        )
    }
    selected?.takeIf(note.photos::contains)?.let { id ->
        Dialog(onDismissRequest = { selected = null }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(12.dp)) {
                    AsyncImage(photo(id), "Attached photo", Modifier.fillMaxWidth().heightIn(max = 360.dp), contentScale = ContentScale.Fit)
                    TextButton(onClick = { selected = null }) { Text("Close photo") }
                }
            }
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            OutlinedTextField(
                value = note.title,
                onValueChange = { title -> onEdit { it.copy(title = title.take(160)) } },
                label = { Text("Title") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled,
            )
        }
        if (note.labels.isNotEmpty() || note.reminderAt != null) item {
            val palette = studioPalette()
            Surface(shape = MaterialTheme.shapes.large, color = noteSurfaceColor(note.color)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (note.labels.isNotEmpty()) Text(note.labels.joinToString(" · "), color = palette.muted)
                    note.reminderAt?.let { time ->
                        val date = remember(time) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time)) }
                        Text("Reminder · $date", color = palette.amberInk)
                    }
                }
            }
        }
        item(key = "voice_header") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Voice notes", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onRecord, enabled = enabled && note.voices.size < MaxNoteVoices) {
                    Icon(Icons.Outlined.Mic, null, Modifier.size(18.dp))
                    Text("Record audio", Modifier.padding(start = 6.dp))
                }
            }
        }
        items(note.voices.size, key = { note.voices[it].id }) { index ->
            val clip = note.voices[index]
            NoteVoiceRow(
                audio = audio,
                clip = clip,
                index = index,
                enabled = enabled,
                onPlay = { audio.togglePlayback(clip, voiceFile(clip)) },
                onRemove = { removeVoice = clip.id },
            )
        }
        if (note.checklist) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Checklist", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (note.tasks.isEmpty()) TextButton(
                        onClick = { onEdit { it.copy(checklist = false) } }, enabled = enabled,
                    ) { Text("Use text") }
                }
            }
            items(note.tasks, key = NoteTask::id) { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = task.checked, enabled = enabled,
                        modifier = Modifier.semantics { contentDescription = if (task.checked) "Mark incomplete" else "Mark complete" },
                        onCheckedChange = { checked -> onEdit { it.changeTask(task.id) { copy(checked = checked) } } },
                    )
                    OutlinedTextField(
                        value = task.text, label = { Text("Checklist item") },
                        onValueChange = { value -> onEdit { it.changeTask(task.id) { copy(text = value.take(500)) } } },
                        modifier = Modifier.weight(1f), enabled = enabled,
                        maxLines = 4,
                    )
                    IconButton(
                        onClick = { onEdit { it.copy(tasks = it.tasks.filterNot { row -> row.id == task.id }) } },
                        enabled = enabled,
                    ) { Icon(Icons.Outlined.Close, "Remove checklist item") }
                }
            }
            item {
                OutlinedButton(
                    onClick = { onEdit { it.copy(tasks = it.tasks + NoteTask()) } },
                    enabled = enabled && note.tasks.size < MaxNoteTasks,
                ) {
                    Icon(Icons.Filled.Add, null)
                    Text("Add item", Modifier.padding(start = 6.dp))
                }
            }
        } else item {
            TextButton(onClick = { onEdit { it.copy(checklist = true) } }, enabled = enabled) { Text("Add checklist") }
        }
        item {
            OutlinedTextField(
                value = note.body,
                onValueChange = { body -> onEdit { it.copy(body = body.take(100_000)) } },
                label = { Text(if (note.checklist) "Details" else "Note") },
                modifier = Modifier.fillMaxWidth(),
                minLines = if (note.checklist) 2 else 6,
                enabled = enabled,
            )
        }
        if (note.photos.isNotEmpty()) {
            item {
                Text("Photos", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(note.photos, key = { it }) { id ->
                        StudioPanel(Modifier.width(114.dp)) {
                            Column {
                                AsyncImage(
                                    photo(id), "View attached photo",
                                    Modifier.fillMaxWidth().aspectRatio(1f).clickable { selected = id },
                                    contentScale = ContentScale.Crop,
                                )
                                IconButton(
                                    onClick = { onEdit { it.copy(photos = it.photos - id) } },
                                    enabled = enabled,
                                    modifier = Modifier.align(Alignment.End),
                                ) { Icon(Icons.Outlined.Close, "Remove attached photo") }
                            }
                        }
                    }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAttach, enabled = enabled && note.photos.size < MaxNotePhotos) { Text("Add photos") }
                Button(onClick = onExport, enabled = enabled && note.hasContent) { Text("Export PDF") }
                OutlinedButton(onClick = onSketch, enabled = enabled && note.photos.size < MaxNotePhotos) { Text("Sketch") }
            }
            if (exported) Text("PDF saved.", Modifier.padding(top = 8.dp))
        }
    }
}
