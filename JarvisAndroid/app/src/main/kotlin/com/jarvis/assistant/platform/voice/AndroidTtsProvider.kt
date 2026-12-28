package com.jarvis.assistant.platform.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import com.jarvis.assistant.core.model.TextToSpeechProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Local-first Android TextToSpeech wrapper implementing TextToSpeechProvider.
 * Prefers offline/on-device voices when available and supports instant barge-in cancellation.
 * Note: actual Persian voice quality depends on the OEM/Google TTS voice pack installed on device.
 */
@Singleton
class AndroidTtsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : TextToSpeechProvider {
    override val engineId: String = "android_system_tts"
    override val isLocal: Boolean = true

    private val initMutex = Mutex()
    private var tts: TextToSpeech? = null
    private var initialized: Boolean = false

    private suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (initialized && tts != null) return@withLock true
        suspendCancellableCoroutine { cont ->
            val holder = arrayOfNulls<TextToSpeech>(1)
            var callbackStatus: Int? = null
            var callbackFiredSync = false
            val created = TextToSpeech(context) { status ->
                val ok = status == TextToSpeech.SUCCESS
                val readyEngine = holder[0]
                if (readyEngine != null) {
                    initialized = ok
                    if (ok) tts = readyEngine
                    if (cont.isActive) cont.resume(ok)
                } else {
                    callbackStatus = status
                    callbackFiredSync = true
                }
            }
            holder[0] = created
            if (callbackFiredSync) {
                val ok = callbackStatus == TextToSpeech.SUCCESS
                initialized = ok
                if (ok) tts = created
                if (cont.isActive) cont.resume(ok)
            }
        }
    }

    override suspend fun isReady(): Boolean = ensureInitialized()

    override suspend fun speak(
        text: String,
        voiceId: String,
        rate: Float,
        volume: Float,
    ): Result<Unit> = runCatching {
        val ready = ensureInitialized()
        check(ready && tts != null) { "Android TTS engine unavailable" }
        val engine = tts!!

        val locale = if (voiceId.startsWith("en", ignoreCase = true)) {
            Locale.US
        } else {
            Locale("fa", "IR")
        }
        engine.language = locale
        engine.setSpeechRate(rate.coerceIn(0.7f, 1.4f))

        // Prefer non-network (offline) voice matching locale if installed on device.
        val offlineVoice = engine.voices?.firstOrNull { v ->
            !v.isNetworkConnectionRequired &&
                v.locale.language.equals(locale.language, ignoreCase = true)
        }
        if (offlineVoice != null) {
            engine.voice = offlineVoice
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "jarvis-${System.currentTimeMillis()}")
    }

    override fun stopImmediately() {
        tts?.stop()
    }

    override suspend fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        initialized = false
    }
}
