package com.jarvis.assistant.spike.llm

/**
 * ISOLATED BENCHMARK SPIKE CONTRACT — NOT INCLUDED IN :app GRADLE BUILD.
 *
 * Purpose:
 * Evaluate on-device LLM runtimes (LiteRT-LM vs llama.cpp CPU / Vulkan GPU)
 * on the target device (Nothing Phone (2a) Plus, Dimensity 7350 Pro, 12 GB RAM)
 * without polluting the main application dependencies or binary size.
 */
enum class SpikeRuntime {
    LITERT_LM_CPU,
    LITERT_LM_GPU,
    LLAMA_CPP_CPU_Q4,
    LLAMA_CPP_VULKAN_Q4,
}

data class SpikePromptCase(
    val id: String,
    val category: String, // "persian_chat" | "mixed_fa_en" | "tool_json"
    val prompt: String,
    val expectValidJson: Boolean = false,
)

data class SpikeSampleResult(
    val runtime: SpikeRuntime,
    val modelFileName: String,
    val promptId: String,
    val coldStartLoadMs: Long,
    val timeToFirstTokenMs: Long,
    val decodeTokensPerSec: Double,
    val peakPssMb: Long,
    val thermalStatusLabel: String, // from PowerManager.getCurrentThermalStatus()
    val validJsonOutput: Boolean?,
    val notes: String,
)

interface LlmSpikeEngine {
    val runtime: SpikeRuntime
    suspend fun loadModel(absolutePath: String, contextLength: Int = 2048): Long
    suspend fun generate(prompt: String, maxTokens: Int = 160): Pair<String, SpikeTiming>
    fun unload()
}

data class SpikeTiming(
    val timeToFirstTokenMs: Long,
    val totalGenerationMs: Long,
    val outputTokens: Int,
) {
    val decodeTokensPerSec: Double
        get() {
            val decodeMs = (totalGenerationMs - timeToFirstTokenMs).coerceAtLeast(1L)
            return (outputTokens * 1000.0) / decodeMs
        }
}

object SpikeAcceptanceThresholds {
    const val MAX_COLD_START_MS = 8_000L
    const val MAX_TTFT_MS = 3_500L
    const val MIN_DECODE_TOK_PER_SEC = 8.0
    const val MAX_PEAK_PSS_MB = 5_500L
    const val MIN_JSON_VALID_RATE = 0.80
}
