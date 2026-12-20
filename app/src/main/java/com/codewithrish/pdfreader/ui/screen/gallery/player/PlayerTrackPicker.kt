package com.codewithrish.pdfreader.ui.screen.gallery.player

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.util.Locale

internal enum class PlayerTrackKind(
    val type: Int,
    val title: String,
    val emptyMessage: String,
    val defaultLabel: String,
) {
    AUDIO(C.TRACK_TYPE_AUDIO, "Audio tracks", "This video has no playable audio tracks.", "Automatic"),
    SUBTITLES(C.TRACK_TYPE_TEXT, "Subtitles", "This video has no available subtitles.", "Off"),
}

internal data class PlayerTrack(val label: String, val override: TrackSelectionOverride, val selected: Boolean)

@OptIn(UnstableApi::class)
internal fun playerTrackOptions(
    kind: PlayerTrackKind,
    tracks: Tracks,
    parameters: TrackSelectionParameters,
): List<PlayerTrack> = buildList {
    for (group in tracks.groups.filter { it.type == kind.type }) {
        for (index in 0 until group.length) {
            if (!group.isTrackSupported(index)) continue
            val format = group.getTrackFormat(index)
            val language = format.language?.takeUnless { it.isBlank() || it == "und" }
                ?.let { Locale.forLanguageTag(it).displayLanguage }?.takeIf(String::isNotBlank)
            val label = format.label?.takeIf(String::isNotBlank) ?: language
                ?: if (kind == PlayerTrackKind.AUDIO) "Audio track ${size + 1}" else "Subtitle track ${size + 1}"
            val selected = if (kind == PlayerTrackKind.AUDIO) {
                parameters.overrides[group.mediaTrackGroup]?.trackIndices?.contains(index) == true
            } else {
                group.isTrackSelected(index)
            }
            add(PlayerTrack(label, TrackSelectionOverride(group.mediaTrackGroup, index), selected))
        }
    }
}

@Composable
internal fun PlayerTrackPicker(
    kind: PlayerTrackKind,
    tracks: List<PlayerTrack>,
    onChoose: (PlayerTrack?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = studioPalette()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(kind.title) },
        containerColor = palette.card,
        text = {
            if (tracks.isEmpty()) {
                Text(kind.emptyMessage)
            } else {
                LazyColumn(Modifier.heightIn(max = 220.dp).selectableGroup()) {
                    item {
                        TrackChoice(kind.defaultLabel, tracks.none(PlayerTrack::selected)) { onChoose(null) }
                    }
                    items(tracks) { track ->
                        TrackChoice(track.label, track.selected) { onChoose(track) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun TrackChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
