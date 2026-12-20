package com.codewithrish.pdfreader.ui.screen.notes

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette
import kotlinx.coroutines.delay

@Composable
internal fun NoteRecordingControls(audio: NoteAudioSession, modifier: Modifier = Modifier) {
    val startedAt = audio.recordingSince
    var elapsed by remember(startedAt) { mutableLongStateOf(0L) }
    LaunchedEffect(startedAt) {
        if (startedAt == null) return@LaunchedEffect
        while (elapsed < MaxVoiceDurationMs) {
            elapsed = SystemClock.elapsedRealtime() - startedAt
            if (elapsed < MaxVoiceDurationMs) delay(150)
        }
        audio.finishRecording()
    }
    AnimatedVisibility(visible = startedAt != null, modifier = modifier) {
        StudioPanel {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Mic, null, tint = studioPalette().amberInk)
                    Text(
                        "Recording voice note",
                        Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(voiceClock(elapsed), style = MaterialTheme.typography.labelLarge)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { audio.finishRecording() }, enabled = elapsed >= MinVoiceDurationMs && startedAt != null) {
                        Icon(Icons.Outlined.Stop, null)
                        Text("Stop and save", Modifier.padding(start = 6.dp))
                    }
                    TextButton(onClick = { audio.finishRecording(save = false) }) { Text("Discard") }
                }
            }
        }
    }
}

@Composable
internal fun NoteVoiceRow(
    audio: NoteAudioSession,
    clip: NoteVoice,
    index: Int,
    enabled: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = studioPalette()
    val selected = audio.playingClip == clip.id
    val playing = selected && audio.isPlaying
    var position by remember(selected, clip.id) { mutableLongStateOf(0L) }
    var seek by remember(selected, clip.id) { mutableStateOf<Float?>(null) }
    LaunchedEffect(selected, playing, clip.id) {
        if (!selected) return@LaunchedEffect
        position = audio.positionMs()
        while (playing) {
            delay(250)
            position = audio.positionMs()
        }
    }
    StudioPanel {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPlay, enabled = enabled) {
                    Icon(
                        if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        if (playing) "Pause recording ${index + 1}" else "Play recording ${index + 1}",
                        tint = if (enabled) palette.amberInk else palette.muted,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Recording ${index + 1}", style = MaterialTheme.typography.titleSmall)
                    val duration = voiceClock(clip.durationMs)
                    Text(
                        if (selected) "${voiceClock(seek?.toLong() ?: position)} / $duration" else duration,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.muted,
                    )
                }
                IconButton(onClick = onRemove, enabled = enabled) {
                    Icon(Icons.Outlined.Delete, "Remove recording ${index + 1}", tint = palette.muted)
                }
            }
            if (selected) {
                Slider(
                    value = (seek ?: position.toFloat()).coerceIn(0f, clip.durationMs.toFloat()),
                    onValueChange = { seek = it },
                    onValueChangeFinished = {
                        seek?.let {
                            position = it.toLong()
                            audio.seekTo(position)
                        }
                        seek = null
                    },
                    enabled = enabled,
                    valueRange = 0f..clip.durationMs.toFloat(),
                    modifier = Modifier.padding(horizontal = 12.dp).semantics { contentDescription = "Recording position" },
                )
            }
        }
    }
}
