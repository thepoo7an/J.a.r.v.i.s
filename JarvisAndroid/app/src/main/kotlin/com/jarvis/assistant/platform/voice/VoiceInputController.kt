package com.jarvis.assistant.platform.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Why voice capture failed — surfaced honestly in the UI, never silently swallowed. */
enum class VoiceError {
    PERMISSION,
    UNAVAILABLE,
    NO_MATCH,
    NETWORK,
    BUSY,
    SERVER,
    CLIENT,
    UNKNOWN,
}

/**
 * Push-to-talk speech input via the device's own [SpeechRecognizer].
 *
 * Honest contract:
 * - This uses whatever speech service the device provides (usually Google).
 *   Depending on the device and whether its offline speech pack is installed,
 *   recognition may require network access. It is NOT the offline sherpa-onnx /
 *   openWakeWord pipeline — that remains an isolated spike pending real hardware
 *   measurements (see spikes/voice-eval/SPIKE_VOICE_REPORT.md).
 * - Persian is requested as `fa-IR`; English as `en-US`. If the device has no
 *   matching recognizer, an UNAVAILABLE/NO_MATCH error is surfaced, never faked.
 * - The microphone is only ever open while [state] is Listening and the user
 *   initiated it (push-to-talk). There is no background listening here.
 */
sealed interface VoiceInputState {
    data object Idle : VoiceInputState
    data class Listening(val partial: String) : VoiceInputState

    /** A final transcription is ready. [id] increments per utterance so observers fire once. */
    data class Final(val id: Long, val text: String) : VoiceInputState

    data class Error(val id: Long, val kind: VoiceError) : VoiceInputState
}

@Singleton
class VoiceInputController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _state = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    /** Live mic level in dB (~0 quiet … ~12 loud), updated by onRmsChanged while listening. */
    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private var eventId: Long = 0L

    /** Must be called on the main thread (Compose does this). */
    fun start(languageTag: String) {
        destroyRecognizer()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = VoiceInputState.Error(++eventId, VoiceError.UNAVAILABLE)
            return
        }
        val instance = SpeechRecognizer.createSpeechRecognizer(context)
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                _rmsDb.value = rmsdB
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                // Keep the listening caption; onResults/onError will follow.
            }

            override fun onError(error: Int) {
                val kind = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceError.PERMISSION
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    -> VoiceError.NO_MATCH
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    -> VoiceError.NETWORK
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> VoiceError.BUSY
                    SpeechRecognizer.ERROR_SERVER -> VoiceError.SERVER
                    SpeechRecognizer.ERROR_CLIENT -> VoiceError.CLIENT
                    else -> VoiceError.UNKNOWN
                }
                destroyRecognizer()
                _rmsDb.value = 0f
                _state.value = VoiceInputState.Error(++eventId, kind)
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                destroyRecognizer()
                _rmsDb.value = 0f
                _state.value = if (text.isEmpty()) {
                    VoiceInputState.Error(++eventId, VoiceError.NO_MATCH)
                } else {
                    VoiceInputState.Final(++eventId, text)
                }
            }

            override fun onPartialResults(results: Bundle?) {
                val partial = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    _state.value = VoiceInputState.Listening(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer = instance
        _rmsDb.value = 0f
        _state.value = VoiceInputState.Listening("")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        }
        runCatching { instance.startListening(intent) }
            .onFailure {
                destroyRecognizer()
                _state.value = VoiceInputState.Error(++eventId, VoiceError.CLIENT)
            }
    }

    /** User tapped the mic while listening — ask the recognizer to finalize gracefully. */
    fun stopListening() {
        recognizer?.stopListening()
            ?: run { if (_state.value is VoiceInputState.Listening) _state.value = VoiceInputState.Idle }
    }

    /** Drop back to Idle once the UI consumed a Final/Error event. */
    fun clearTransient() {
        when (_state.value) {
            is VoiceInputState.Final, is VoiceInputState.Error -> _state.value = VoiceInputState.Idle
            else -> Unit
        }
    }

    fun reportPermissionDenied() {
        _state.value = VoiceInputState.Error(++eventId, VoiceError.PERMISSION)
    }

    fun release() {
        destroyRecognizer()
        _rmsDb.value = 0f
        _state.value = VoiceInputState.Idle
    }

    private fun destroyRecognizer() {
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
    }
}
