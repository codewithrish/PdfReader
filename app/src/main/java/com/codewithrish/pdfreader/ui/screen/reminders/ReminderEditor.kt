package com.codewithrish.pdfreader.ui.screen.reminders

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.ui.screen.notes.ReminderPicker
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlinx.serialization.json.Json

private val ReminderDraftSaver = Saver<Reminder, String>(
    save = { Json.encodeToString(it) },
    restore = { Json.decodeFromString(it) },
)

@Composable
internal fun ReminderEditor(
    original: Reminder?,
    initialList: String,
    lists: List<ReminderList>,
    enabled: Boolean,
    onSave: (Reminder) -> Unit,
    onDelete: (() -> Unit)?,
    onSnooze: (() -> Unit)?,
) {
    val palette = studioPalette()
    var draft by rememberSaveable(original?.id, stateSaver = ReminderDraftSaver) {
        mutableStateOf(original ?: Reminder(listId = initialList))
    }
    var tags by rememberSaveable(original?.id) { mutableStateOf(draft.tags.joinToString(", ")) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var listMenu by rememberSaveable { mutableStateOf(false) }
    var repeatMenu by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()

    if (showDate) ReminderPicker(draft.dueAt, { showDate = false }) { picked ->
        draft = draft.withSchedule(picked, draft.repeat, zone)
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item("title") {
                OutlinedTextField(
                    value = draft.title, onValueChange = { draft = draft.copy(title = it.take(160)) },
                    label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = enabled,
                )
            }
            item("schedule") {
                StudioPanel {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Schedule", style = MaterialTheme.typography.titleMedium)
                        if (draft.dueAt != null) {
                            val due = draft.dueAt ?: return@Column
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(reminderDate(due), color = palette.amberInk, modifier = Modifier.align(Alignment.CenterVertically))
                                TextButton(onClick = { draft = draft.withSchedule(null, RepeatRule.NONE) }, enabled = enabled) {
                                    Text("Clear date")
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateShortcut.entries.forEach { option ->
                                AssistChip(onClick = {
                                    draft = draft.withSchedule(option.at(ZonedDateTime.now(zone)), draft.repeat, zone)
                                }, label = { Text(option.title) }, enabled = enabled)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showDate = true }, enabled = enabled) { Text("Date and time") }
                            Box {
                                OutlinedButton(onClick = { repeatMenu = true }, enabled = enabled && draft.dueAt != null) {
                                    Text(if (draft.repeat == RepeatRule.NONE) "Repeat" else draft.repeat.title)
                                }
                                DropdownMenu(expanded = repeatMenu, onDismissRequest = { repeatMenu = false }) {
                                    RepeatRule.entries.forEach { rule ->
                                        DropdownMenuItem(text = { Text(rule.title) }, onClick = {
                                            draft = draft.withSchedule(draft.dueAt, rule, zone)
                                            repeatMenu = false
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item("organize") {
                val folder = lists.firstOrNull { it.id == draft.listId }?.title ?: "Inbox"
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        OutlinedButton(onClick = { listMenu = true }, enabled = enabled) { Text(folder) }
                        DropdownMenu(expanded = listMenu, onDismissRequest = { listMenu = false }) {
                            DropdownMenuItem(text = { Text("Inbox") }, onClick = {
                                draft = draft.copy(listId = InboxId)
                                listMenu = false
                            })
                            lists.forEach { list ->
                                DropdownMenuItem(text = { Text(list.title) }, onClick = {
                                    draft = draft.copy(listId = list.id)
                                    listMenu = false
                                })
                            }
                        }
                    }
                    FilterChip(
                        selected = draft.flagged, onClick = { draft = draft.copy(flagged = !draft.flagged) },
                        label = { Text(if (draft.flagged) "Flagged" else "Flag") },
                        leadingIcon = { Icon(Icons.Outlined.Flag, null, Modifier.size(18.dp)) }, enabled = enabled,
                    )
                }
            }
            item("details") {
                OutlinedTextField(
                    value = draft.details, onValueChange = { draft = draft.copy(details = it.take(4000)) },
                    label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth(), enabled = enabled,
                )
            }
            item("tags") {
                OutlinedTextField(
                    value = tags, onValueChange = { tags = it.take(240) }, label = { Text("Tags") },
                    supportingText = { Text("Separate tags with commas.") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = enabled,
                )
            }
            if (draft.steps.isNotEmpty()) item("steps") {
                Text("Subtasks", style = MaterialTheme.typography.titleMedium)
            }
            items(draft.steps, key = ReminderStep::id) { step ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = step.complete, enabled = enabled,
                        onCheckedChange = { complete ->
                            draft = draft.copy(steps = draft.steps.map { if (it.id == step.id) it.copy(complete = complete) else it })
                        },
                        modifier = Modifier.semantics { contentDescription = if (step.complete) "Mark subtask incomplete" else "Complete subtask" },
                    )
                    OutlinedTextField(
                        value = step.title,
                        onValueChange = { title ->
                            draft = draft.copy(steps = draft.steps.map { if (it.id == step.id) it.copy(title = title.take(160)) else it })
                        },
                        label = { Text("Subtask") }, modifier = Modifier.weight(1f), singleLine = true, enabled = enabled,
                    )
                    IconButton(onClick = { draft = draft.copy(steps = draft.steps.filterNot { it.id == step.id }) }, enabled = enabled) {
                        Icon(Icons.Outlined.Close, "Remove subtask")
                    }
                }
            }
            item("actions") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { draft = draft.copy(steps = draft.steps + ReminderStep()) },
                        enabled = enabled && draft.steps.size < 30,
                    ) { Text("Add subtask") }
                    if (onSnooze != null) TextButton(onClick = onSnooze, enabled = enabled) { Text("Snooze 10 min") }
                    if (onDelete != null) TextButton(onClick = onDelete, enabled = enabled) {
                        Text("Move to Recently deleted", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        StudioPanel(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Button(
                modifier = Modifier.fillMaxWidth().padding(6.dp), enabled = enabled && draft.title.isNotBlank(),
                onClick = {
                    onSave(draft.copy(
                        title = draft.title.trim(),
                        details = draft.details.trim(),
                        steps = draft.steps.filter { it.title.isNotBlank() }.map { it.copy(title = it.title.trim()) },
                        tags = tags.split(',').map(String::trim).filter(String::isNotEmpty)
                            .distinctBy { it.lowercase(Locale.ROOT) }.take(12),
                    ))
                },
            ) { Text("Save reminder") }
        }
    }
}

private enum class DateShortcut(val title: String) {
    TODAY("Today"), TOMORROW("Tomorrow"), WEEKEND("This weekend"), NEXT_WEEK("Next week");

    fun at(now: ZonedDateTime): Long {
        val date = now.toLocalDate()
        val morning = LocalTime.of(9, 0)
        val scheduled = when (this) {
            TODAY -> {
                val atNine = date.atTime(morning).atZone(now.zone)
                if (atNine > now) atNine
                else now.plusMinutes(30).withSecond(0).withNano(0)
                    .coerceAtMost(date.atTime(23, 59).atZone(now.zone))
            }
            TOMORROW -> date.plusDays(1).atTime(morning).atZone(now.zone)
            WEEKEND -> {
                val todayMorning = date.atTime(morning).atZone(now.zone)
                when {
                    date.dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) && now < todayMorning -> todayMorning
                    date.dayOfWeek == DayOfWeek.SATURDAY -> date.plusDays(1).atTime(morning).atZone(now.zone)
                    else -> date.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).atTime(morning).atZone(now.zone)
                }
            }
            NEXT_WEEK -> date.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(morning).atZone(now.zone)
        }
        return scheduled.toInstant().toEpochMilli()
    }
}
