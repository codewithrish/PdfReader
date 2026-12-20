package com.codewithrish.pdfreader.ui.screen.notes

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.codewithrish.pdfreader.core.analytics.NonFatal
import java.io.File

internal class NoteAudioSession(
    private val context: Context,
    private val onSaved: (File) -> Unit,
    private val onNotice: (String) -> Unit,
    private val onPlaybackStarted: () -> Unit,
) {
    private data class Recording(val engine: MediaRecorder, val file: File, val startedAt: Long)

    private var recorder: Recording? = null
    private var player: ExoPlayer? = null
    private var trackedPlayback = false

    var recordingSince by mutableStateOf<Long?>(null)
        private set
    var playingClip by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set

    fun record() {
        if (recorder != null) return
        releasePlayer()
        var file: File? = null
        var engine: MediaRecorder? = null
        try {
            file = File.createTempFile("note-voice-", ".m4a", context.cacheDir)
            engine = newRecorder()
            engine.setAudioSource(MediaRecorder.AudioSource.MIC)
            engine.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            engine.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            engine.setAudioChannels(1)
            engine.setAudioEncodingBitRate(64_000)
            engine.setOutputFile(file.absolutePath)
            engine.setOnErrorListener { source, what, extra ->
                if (source === recorder?.engine) {
                    finishRecording(save = false)
                    fail("notes_voice_record", "The microphone recording was interrupted.", IllegalStateException("Recorder error $what/$extra"))
                }
            }
            engine.prepare()
            engine.start()
            val startedAt = SystemClock.elapsedRealtime()
            recorder = Recording(engine, file, startedAt)
            recordingSince = startedAt
        } catch (error: SecurityException) {
            engine?.release()
            file?.delete()
            onNotice("Allow microphone access to record a voice note.")
        } catch (error: Exception) {
            engine?.release()
            file?.delete()
            fail("notes_voice_start", "Couldn’t start recording. Check that the microphone is available.", error)
        }
    }

    fun finishRecording(save: Boolean = true) {
        val active = recorder ?: return
        recorder = null
        recordingSince = null
        val longEnough = SystemClock.elapsedRealtime() - active.startedAt >= MinVoiceDurationMs
        var completed = false
        try {
            if (save && longEnough) {
                active.engine.stop()
                completed = true
            } else if (save) {
                onNotice("Record for at least one second.")
            }
        } catch (error: RuntimeException) {
            fail("notes_voice_stop", "Couldn’t finish this recording. Try recording again.", error)
        } finally {
            active.engine.release()
            if (!completed) active.file.delete()
        }
        if (completed) onSaved(active.file)
    }

    fun togglePlayback(clip: NoteVoice, file: File) {
        if (recorder != null) return
        if (playingClip == clip.id) {
            val current = player ?: return
            if (current.playWhenReady) current.pause() else current.play()
            return
        }
        releasePlayer()
        if (!file.isFile) {
            onNotice("This recording is missing.")
            return
        }
        try {
            val engine = ExoPlayer.Builder(context).build()
            player = engine
            playingClip = clip.id
            engine.setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            engine.setHandleAudioBecomingNoisy(true)
            engine.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    if (player !== engine) return
                    isPlaying = playing
                    if (playing && !trackedPlayback) {
                        trackedPlayback = true
                        onPlaybackStarted()
                    }
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (player === engine && state == Player.STATE_ENDED) {
                        engine.pause()
                        engine.seekTo(0)
                        trackedPlayback = false
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (player === engine) {
                        releasePlayer()
                        fail("notes_voice_play", "Couldn’t play this recording.", error)
                    }
                }
            })
            engine.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            engine.prepare()
            engine.play()
        } catch (error: Exception) {
            releasePlayer()
            fail("notes_voice_play", "Couldn’t play this recording.", error)
        }
    }

    fun positionMs(): Long = player?.currentPosition ?: 0L

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs)
    }

    fun removeClip(clip: NoteVoice) {
        if (playingClip == clip.id) releasePlayer()
    }

    fun onStop() {
        player?.pause()
        finishRecording()
    }

    fun dispose() {
        finishRecording(save = false)
        releasePlayer()
    }

    private fun releasePlayer() {
        val previous = player
        player = null
        playingClip = null
        isPlaying = false
        trackedPlayback = false
        previous?.release()
    }

    private fun fail(operation: String, message: String, error: Throwable) {
        NonFatal.report(operation, error)
        onNotice(message)
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
}

internal const val MinVoiceDurationMs = 1000L
