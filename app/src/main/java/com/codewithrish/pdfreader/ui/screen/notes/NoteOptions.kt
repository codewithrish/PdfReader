package com.codewithrish.pdfreader.ui.screen.notes

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@Composable
internal fun noteSurfaceColor(color: NoteColor): Color {
    val palette = studioPalette()
    val tint = when (color) {
        NoteColor.DEFAULT -> return palette.card
        NoteColor.AMBER -> Color(0xffffb866)
        NoteColor.MINT -> Color(0xff62d7b4)
        NoteColor.VIOLET -> Color(0xffad91fb)
        NoteColor.ROSE -> Color(0xfff590a9)
        NoteColor.BLUE -> Color(0xff78b6ff)
    }
    return lerp(palette.card, tint, 0.19f)
}

@Composable
internal fun NoteOrganizationDialog(note: Note, onDismiss: () -> Unit, onSave: (NoteColor, List<String>) -> Unit) {
    var labels by rememberSaveable(note.id) { mutableStateOf(note.labels.joinToString(", ")) }
    var color by rememberSaveable(note.id) { mutableStateOf(note.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Color and labels") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NoteColor.entries.forEach { option ->
                        FilterChip(
                            selected = option == color, onClick = { color = option },
                            label = { Text(option.name.lowercase(Locale.ROOT).replaceFirstChar(Char::uppercaseChar)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = labels, onValueChange = { labels = it.take(250) },
                    label = { Text("Labels") }, supportingText = { Text("Separate labels with commas.") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(color, labels.split(',').map(String::trim).filter(String::isNotEmpty)
                    .distinctBy { it.lowercase(Locale.ROOT) }.take(12))
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun localDate(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
internal fun dateForNote(time: Long): LocalDate = localDate(time)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteDateDialog(
    initial: LocalDate?,
    confirmLabel: String = "Choose date",
    onDismiss: () -> Unit,
    onDate: (LocalDate) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@Composable
internal fun ReminderPicker(current: Long?, onDismiss: () -> Unit, onTime: (Long) -> Unit) {
    val context = LocalContext.current
    NoteDateDialog(current?.let(::localDate) ?: LocalDate.now(), "Next", onDismiss) { day ->
        onDismiss()
        val initial = current?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
        TimePickerDialog(
            context,
            { _, hour, minute -> onTime(day.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) },
            initial?.hour ?: 9, initial?.minute ?: 0, DateFormat.is24HourFormat(context),
        ).show()
    }
}
