package com.codewithrish.pdfreader.ui.screen.kaju

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

internal data class KajuSpeechState(
    val listening: Boolean = false,
    val available: Boolean = true,
    val partialText: String = "",
    val rmsLevel: Float = 0f,
    val error: String? = null,
)

/**
 * Free, native speech-to-text wrapper using Android SpeechRecognizer with EXTRA_PREFER_OFFLINE.
 * Emits normalized amplitude for Kaju's live waveform without storing or logging transcripts.
 */
internal class KajuSpeechController(
    private val context: Context,
    private val onFinalTranscript: (String) -> Unit,
) {
    private val _state = MutableStateFlow(
        KajuSpeechState(available = SpeechRecognizer.isRecognitionAvailable(context)),
    )
    val state: StateFlow<KajuSpeechState> = _state.asStateFlow()

    private var recognizer: SpeechRecognizer? = null

    fun start(languageTag: String = "en-IN") {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(available = false, listening = false, error = "unavailable")
            return
        }
        stop()
        val instance = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (instance == null) {
            _state.value = _state.value.copy(available = false, listening = false, error = "unavailable")
            return
        }
        recognizer = instance
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = KajuSpeechState(listening = true, available = true)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = min(1f, max(0f, (rmsdB + 2f) / 12f))
                _state.value = _state.value.copy(rmsLevel = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(listening = false, rmsLevel = 0f)
            }

            override fun onError(error: Int) {
                val code = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "permission"
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                    else -> "unavailable"
                }
                _state.value = _state.value.copy(listening = false, rmsLevel = 0f, error = code)
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                _state.value = KajuSpeechState(listening = false, available = true)
                if (text.isNotEmpty()) onFinalTranscript(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _state.value = _state.value.copy(partialText = text)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        runCatching { instance.startListening(intent) }.onFailure {
            _state.value = _state.value.copy(listening = false, available = false, error = "unavailable")
        }
    }

    fun stop() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        _state.value = _state.value.copy(listening = false, rmsLevel = 0f)
    }

    fun destroy() = stop()
}
