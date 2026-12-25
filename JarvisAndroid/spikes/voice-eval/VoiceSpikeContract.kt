package com.jarvis.assistant.spike.voice

/**
 * ISOLATED OFFLINE VOICE SPIKE CONTRACT — NOT INCLUDED IN :app GRADLE BUILD.
 *
 * Evaluates on-device Wake Word, Persian STT, and Persian TTS candidates
 * on Nothing Phone (2a) Plus (Dimensity 7350 Pro, 12 GB RAM) before adding
 * any native C++/ONNX binaries to the main application.
 */
enum class VoiceStage {
    WAKE_WORD,
    STT_PERSIAN,
    TTS_PERSIAN,
}

enum class VoiceCandidate {
    OPEN_WAKE_WORD_ONNX,
    SHERPA_ONNX_KWS,
    SHERPA_ONNX_STT_FA,
    ANDROID_SPEECH_RECOGNIZER_OFFLINE,
    PIPER_TTS_FA,
    ANDROID_SYSTEM_TTS_FA,
}

data class VoiceBenchmarkResult(
    val candidate: VoiceCandidate,
    val stage: VoiceStage,
    val modelFileName: String,
    val coldLoadMs: Long,
    val latencyMs: Long,
    val realTimeFactor: Double, // < 1.0 required for real-time usability
    val peakPssMb: Long,
    val batteryDrainPctPerHour: Double?,
    val falseWakePerHour: Double?,
    val persianWerOrNaturalnessNote: String,
)

object VoiceSpikeThresholds {
    const val MAX_WAKE_CPU_PCT = 5.0
    const val MAX_FALSE_WAKE_PER_HOUR = 0.5
    const val MAX_BATTERY_DRAIN_PCT_PER_HOUR = 4.0
    const val MAX_STT_RTF = 0.65
    const val MAX_TTS_FIRST_AUDIO_MS = 900L
    const val MAX_COMBINED_VOICE_PSS_MB = 650L
}
