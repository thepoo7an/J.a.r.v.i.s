package com.jarvis.assistant.core.model

import kotlinx.coroutines.flow.Flow

interface LanguageModelProvider {
    val providerId: String
    val isLocal: Boolean

    suspend fun generate(request: ModelRequest): ModelResponse
    fun stream(request: ModelRequest): Flow<ModelToken>
    suspend fun isAvailable(): Boolean
    suspend fun capabilities(): ModelCapabilities
    suspend fun unload()
}

data class ModelRequest(
    val systemPrompt: String,
    val turns: List<ConversationTurn>,
    val maxTokens: Int = 512,
    val privacyPolicy: PrivacyPolicy = PrivacyPolicy.LOCAL_ONLY,
    val languageHint: String = "auto",
    /** When true the provider should use live web grounding if it has one; otherwise answer ungrounded and say so. */
    val requiresResearch: Boolean = false,
)

data class ConversationTurn(
    val role: String,
    val text: String,
)

data class ModelResponse(
    val text: String,
    val finishReason: String,
    val sources: List<ResearchSource> = emptyList(),
    val groundingStatus: GroundingStatus? = null,
)

data class ModelToken(
    val delta: String,
    val isDone: Boolean = false,
)

data class ModelCapabilities(
    val supportsStreaming: Boolean,
    val supportsStructuredJson: Boolean,
    val supportsToolCalling: Boolean,
    val supportsPersianWell: Boolean,
    val maxContextTokens: Int,
    val estimatedRamMb: Int,
)

interface SpeechToTextProvider {
    val engineId: String
    val isLocal: Boolean

    suspend fun isModelReady(): Boolean
    fun transcribeStream(pcmAudio16kHz: Flow<ShortArray>, languageHint: String = "auto"): Flow<TranscriptionEvent>
    suspend fun release()
}

sealed interface TranscriptionEvent {
    data class Partial(val text: String) : TranscriptionEvent
    data class Final(val text: String, val confidence: Float) : TranscriptionEvent
    data class Error(val message: String, val recoverable: Boolean) : TranscriptionEvent
}

interface TextToSpeechProvider {
    val engineId: String
    val isLocal: Boolean

    suspend fun isReady(): Boolean
    suspend fun speak(text: String, voiceId: String, rate: Float = 1.0f, volume: Float = 1.0f): Result<Unit>
    fun stopImmediately()
    suspend fun release()
}

interface WakeWordProvider {
    val engineId: String
    val isLocal: Boolean // Must remain true for privacy compliance

    suspend fun start(phrase: String, sensitivity: Float, pcmAudio16kHz: Flow<ShortArray>): Flow<WakeWordEvent>
    suspend fun stop()
    suspend fun release()
}

data class WakeWordEvent(
    val phrase: String,
    val confidence: Float,
    val timestampEpochMs: Long,
)

interface AssistantTool {
    val id: String
    val name: String
    val description: String
    val riskLevel: RiskLevel

    suspend fun validate(arguments: Map<String, String>): ValidationResult
    suspend fun execute(arguments: Map<String, String>): ToolExecutionResult
}

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val reason: String, val field: String? = null) : ValidationResult
}

data class ToolExecutionResult(
    val success: Boolean,
    val summary: String,
    val verificationNote: String,
    val producedEntityId: String? = null,
)

interface DeviceAction {
    val id: String
    val requiredPermissions: Set<AndroidPermissionType>

    fun riskLevel(): RiskLevel
    suspend fun validate(arguments: Map<String, String>): ValidationResult
    suspend fun execute(arguments: Map<String, String>): ActionExecutionResult
}

data class ActionExecutionResult(
    val status: ActionExecutionStatus,
    val message: String,
    val verifiedAfterExecution: Boolean,
    val auditDetail: String,
)

enum class ActionExecutionStatus {
    SUCCESS,
    BLOCKED_PERMISSION,
    DENIED_USER,
    FAILED_VALIDATION,
    FAILED_RUNTIME,
}

interface MemoryRepository {
    fun observeAll(layer: MemoryLayer? = null): Flow<List<MemoryItem>>
    suspend fun upsert(item: MemoryItem): Result<Unit>
    suspend fun setConsent(id: String, granted: Boolean): Result<Unit>
    suspend fun delete(id: String): Result<Unit>
    suspend fun searchConsented(query: String, layers: Set<MemoryLayer> = MemoryLayer.entries.toSet(), limit: Int = 3): List<MemoryItem>
    suspend fun clearLayer(layer: MemoryLayer): Result<Unit>
}

interface AutomationEngine {
    suspend fun evaluateTrigger(triggerType: String, payload: Map<String, String>): List<ProposedAction>
    suspend fun recordExecution(ruleId: String, status: String, verificationNote: String)
}
