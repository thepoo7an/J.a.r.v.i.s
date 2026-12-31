package com.jarvis.assistant.core.model

/**
 * Models inspired by multi-step planning, time-limited consent, live agent activity,
 * and efficiency-aware provider failover — authored independently for Jarvis Android.
 */

enum class TaskStepStatus {
    PENDING,
    WAITING_APPROVAL,
    RUNNING,
    VERIFIED,
    BLOCKED,
    SKIPPED,
    FAILED,
}

data class TaskStep(
    val id: String,
    val order: Int,
    val title: String,
    val actionId: String,
    val riskLevel: RiskLevel,
    val requiresConfirmation: Boolean,
    val dependsOnStepId: String? = null,
    val arguments: Map<String, String> = emptyMap(),
    val status: TaskStepStatus = TaskStepStatus.PENDING,
    val outputSummary: String? = null,
)

data class TaskPlan(
    val id: String,
    val userGoal: String,
    val language: AppLocale,
    val route: RouteDecision,
    val steps: List<TaskStep>,
    val createdAtEpochMs: Long,
) {
    val isComplete: Boolean
        get() = steps.all {
            it.status == TaskStepStatus.VERIFIED ||
                it.status == TaskStepStatus.SKIPPED ||
                it.status == TaskStepStatus.FAILED ||
                it.status == TaskStepStatus.BLOCKED
        }
}

enum class AgentActivityPhase {
    PLANNING,
    WAITING_APPROVAL,
    RUNNING,
    VERIFIED,
    BLOCKED,
    EXPIRED,
}

data class AgentActivityEvent(
    val id: String,
    val label: String,
    val actionId: String,
    val riskLevel: RiskLevel,
    val phase: AgentActivityPhase,
    val detail: String,
    val timestampEpochMs: Long,
)

/**
 * Time-limited consent grant for sensitive Android device capabilities.
 * Default state is revoked (expiresAtEpochMs == null).
 */
data class ConsentGrant(
    val permission: AndroidPermissionType,
    val grantedAtEpochMs: Long? = null,
    val expiresAtEpochMs: Long? = null,
    val killedManually: Boolean = false,
) {
    fun isActive(nowEpochMs: Long): Boolean {
        if (killedManually) return false
        val expires = expiresAtEpochMs ?: return false
        return nowEpochMs < expires
    }

    fun remainingSeconds(nowEpochMs: Long): Long {
        if (!isActive(nowEpochMs)) return 0L
        return ((expiresAtEpochMs ?: nowEpochMs) - nowEpochMs).coerceAtLeast(0L) / 1000L
    }
}

enum class ThermalStateLabel {
    NOMINAL,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
    UNKNOWN,
}

data class DeviceTelemetrySnapshot(
    val freeRamMb: Long,
    val totalRamMb: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val thermalState: ThermalStateLabel,
    val capturedAtEpochMs: Long,
)

data class ProviderDescriptor(
    val id: String,
    val displayName: String,
    val engine: RouteEngine,
    val isLocal: Boolean,
    val minFreeRamMb: Long = 0L,
    val supportsResearch: Boolean = false,
    val priority: Int = 100,
)

data class ProviderRuntimeHealth(
    val providerId: String,
    val available: Boolean,
    val rateLimitedUntilEpochMs: Long? = null,
    val lastLatencyMs: Long? = null,
    val lastError: String? = null,
)

data class ProviderRouteAttempt(
    val providerId: String,
    val accepted: Boolean,
    val reason: String,
)

data class FailoverRouteResult(
    val selected: ProviderDescriptor,
    val decision: RouteDecision,
    val attempts: List<ProviderRouteAttempt>,
)

data class ConversationBubble(
    val id: String,
    val role: String, // "user" | "assistant"
    val text: String,
    val language: AppLocale,
    val timestampEpochMs: Long,
    val routeLabel: String? = null,
    val latencyMs: Long? = null,
    val taskPlan: TaskPlan? = null,
    val retrievedMemoryTopics: List<String> = emptyList(),
    val sources: List<ResearchSource> = emptyList(),
    val groundingStatus: GroundingStatus? = null,
    val isVision: Boolean = false,
    val suggestedTitle: String? = null,
)
