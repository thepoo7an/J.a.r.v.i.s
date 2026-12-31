package com.jarvis.assistant.core.model

enum class AppLocale(val tag: String, val isRtl: Boolean) {
    PERSIAN("fa", true),
    ENGLISH("en", false),
}

enum class RouterMode {
    OFFLINE,
    AUTO,
    ONLINE,
}

enum class AssistantTone(
    val labelEn: String,
    val labelFa: String,
    val promptEn: String,
    val promptFa: String,
) {
    CONCISE(
        labelEn = "Concise",
        labelFa = "کوتاه و رسمی",
        promptEn = "Keep answers crisp, formal, and straight to the point (1-3 short sentences when possible).",
        promptFa = "پاسخ‌ها را کوتاه، رسمی، دقیق و مستقیم بنویس (در صورت امکان ۱ تا ۳ جمله کوتاه).",
    ),
    FRIENDLY(
        labelEn = "Friendly",
        labelFa = "صمیمی",
        promptEn = "Use a warm, encouraging, conversational tone while staying helpful and accurate.",
        promptFa = "لحن گرم، صمیمی، دلگرم‌کننده و روان داشته باش و در عین حال دقیق و کاربردی بمان.",
    ),
    ANALYTICAL(
        labelEn = "Analytical",
        labelFa = "تحلیلی",
        promptEn = "Give structured reasoning with clear trade-offs, bullet points, and practical next steps.",
        promptFa = "پاسخ را با ساختار تحلیلی، نکات کلیدی، مقایسه مزایا/معایب و قدم بعدی عملی ارائه بده.",
    ),
}

enum class PrivacyPolicy {
    LOCAL_ONLY,
    CLOUD_WITH_CONSENT,
    CLOUD_RESEARCH,
}

enum class RiskLevel(val severity: Int) {
    L0(0), // Read general local info
    L1(1), // Open app / navigation
    L2(2), // Non-sensitive create/draft/memory (user-configurable auto-confirm)
    L3(3), // Publish / send message (ALWAYS requires explicit confirmation)
    L4(4), // Payment / destructive delete / security changes (ALWAYS requires explicit confirmation)
}

enum class IntentType {
    COMMAND,
    PUBLISH,
    REMINDER,
    CONVERSATION,
    MEMORY,
    RESEARCH,
    MULTI_STEP,
}

enum class PlatformType {
    INSTAGRAM,
    TIKTOK,
    YOUTUBE_SHORTS,
    X_TWITTER,
    LINKEDIN,
}

enum class ContentStatus {
    DRAFT,
    READY,
    SCHEDULED,
    PUBLISHED,
    ARCHIVED,
}

enum class MemoryLayer {
    SHORT_TERM,
    LONG_TERM,
    EPISODIC,
    SEMANTIC,
}

enum class GroundingStatus {
    GROUNDED,
    UNGROUNDED_EXPLANATION,
    UNAVAILABLE,
}

enum class RouteEngine {
    LOCAL_LLM,
    LOCAL_RULE_ENGINE,
    CLOUD_LLM,
    CLOUD_RESEARCH,
}

enum class HudCoreState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
}

enum class AndroidPermissionType {
    NOTIFICATIONS,
    RECORD_AUDIO,
    EXACT_ALARM,
    ACCESSIBILITY_SERVICE,
    NOTIFICATION_LISTENER,
    MEDIA_PROJECTION,
    CAMERA,
}

data class ResearchSource(
    val url: String,
    val title: String? = null,
)

data class ProposedAction(
    val id: String,
    val intent: IntentType,
    val actionId: String,
    val title: String,
    val description: String,
    val riskLevel: RiskLevel,
    val requiresConfirmation: Boolean,
    val arguments: Map<String, String> = emptyMap(),
)

data class RouteDecision(
    val engine: RouteEngine,
    val providerLabel: String,
    val privacyPolicy: PrivacyPolicy,
    val reasonFa: String,
    val reasonEn: String,
    val fallbackUsed: Boolean,
)

data class MemoryItem(
    val id: String,
    val layer: MemoryLayer,
    val topic: String,
    val content: String,
    val keywords: List<String>,
    val consentGranted: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val sourceConversationId: String? = null,
    val expiresAtEpochMs: Long? = null,
)

data class ContentItem(
    val id: String,
    val title: String,
    val description: String,
    val contentType: String,
    val tags: List<String>,
    val status: ContentStatus,
    val isArchived: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

data class PublishSchedule(
    val id: String,
    val contentId: String,
    val platform: PlatformType,
    val scheduledAtEpochMs: Long,
    val status: String,
    val reminderOffsetMinutes: Int = 30,
    val notes: String? = null,
)

data class ReminderItem(
    val id: String,
    val title: String,
    val triggerAtEpochMs: Long,
    val timezoneId: String,
    val scheduleId: String? = null,
    val isCompleted: Boolean = false,
    val source: String = "manual",
    val createdAtEpochMs: Long,
)

data class PublishHistoryRecord(
    val id: String,
    val contentId: String,
    val contentTitleSnapshot: String,
    val platform: PlatformType,
    val eventType: String,
    val detail: String,
    val timestampEpochMs: Long,
)

data class ActionLogRecord(
    val id: String,
    val actionId: String,
    val label: String,
    val riskLevel: RiskLevel,
    val status: String,
    val verificationNote: String,
    val timestampEpochMs: Long,
)
