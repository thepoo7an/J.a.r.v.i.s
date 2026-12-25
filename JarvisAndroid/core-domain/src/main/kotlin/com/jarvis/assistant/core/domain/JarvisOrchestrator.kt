package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.IntentType
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.PrivacyPolicy
import com.jarvis.assistant.core.model.ProposedAction
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.RouteDecision
import com.jarvis.assistant.core.model.RouteEngine
import com.jarvis.assistant.core.model.RouterMode

data class ParsedIntent(
    val intent: IntentType,
    val language: AppLocale,
    val isSensitive: Boolean,
    val requiresResearch: Boolean,
    val complexity: String,
    val proposedAction: ProposedAction? = null,
)

data class RoutingContext(
    val mode: RouterMode,
    val internetConnected: Boolean,
    val localModelAvailable: Boolean,
    val freeRamGb: Double,
    val cloudConsentForSensitive: Boolean,
    val parsed: ParsedIntent,
)

data class AuthorizationSettings(
    val l2AutoConfirm: Boolean,
    val memoryCaptureEnabled: Boolean,
    val grantedPermissions: Set<AndroidPermissionType> = emptySet(),
)

data class ActionAuthorizationDecision(
    val authoritativeRiskLevel: RiskLevel,
    val allowedToExecuteImmediately: Boolean,
    val requiresConfirmation: Boolean,
    val blocked: Boolean,
    val reasonFa: String,
    val reasonEn: String,
)

object JarvisOrchestrator {
    private val persianDigitMap = mapOf(
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
    )

    fun normalizeDigits(input: String): String =
        buildString(input.length) {
            for (ch in input) append(persianDigitMap[ch] ?: ch)
        }

    fun detectLanguage(input: String): AppLocale {
        val persianCount = input.count { it in '\u0600'..'\u06FF' }
        val latinCount = input.count { it in 'A'..'Z' || it in 'a'..'z' }
        return if (persianCount >= latinCount) AppLocale.PERSIAN else AppLocale.ENGLISH
    }

    fun classifyRiskLevel(actionId: String): RiskLevel = when {
        actionId.startsWith("read_") || actionId.startsWith("list_") || actionId.startsWith("summary_") -> RiskLevel.L0
        actionId == "open_app" || actionId == "navigate_screen" -> RiskLevel.L1
        actionId == "create_reminder" || actionId == "save_memory" || actionId == "draft_content" -> RiskLevel.L2
        actionId == "schedule_publish" || actionId == "publish_now" || actionId == "send_message" -> RiskLevel.L3
        actionId == "delete_data" || actionId == "payment_action" || actionId == "security_change" -> RiskLevel.L4
        else -> RiskLevel.L2
    }

    fun getAuthoritativeRiskLevel(action: ProposedAction): RiskLevel {
        val classified = classifyRiskLevel(action.actionId)
        return if (classified.severity >= action.riskLevel.severity) classified else action.riskLevel
    }

    fun evaluateAuthorization(
        action: ProposedAction,
        settings: AuthorizationSettings,
    ): ActionAuthorizationDecision {
        val risk = getAuthoritativeRiskLevel(action)

        if (action.actionId == "save_memory" && !settings.memoryCaptureEnabled) {
            return ActionAuthorizationDecision(
                authoritativeRiskLevel = risk,
                allowedToExecuteImmediately = false,
                requiresConfirmation = false,
                blocked = true,
                reasonFa = "ثبت حافظه جدید غیرفعال است؛ حافظه‌های ذخیره‌شده فعلی حفظ می‌شوند.",
                reasonEn = "Memory capture is disabled; existing stored memories are preserved.",
            )
        }

        if (action.actionId == "ui_click" && AndroidPermissionType.ACCESSIBILITY_SERVICE !in settings.grantedPermissions) {
            return ActionAuthorizationDecision(
                authoritativeRiskLevel = risk,
                allowedToExecuteImmediately = false,
                requiresConfirmation = false,
                blocked = true,
                reasonFa = "سرویس Accessibility فعال نیست؛ اقدام تعامل با صفحه متوقف شد.",
                reasonEn = "Blocked because Accessibility Service is disabled.",
            )
        }

        // Mandatory confirmation for L3 and L4: l2AutoConfirm can NEVER bypass these.
        if (risk == RiskLevel.L3 || risk == RiskLevel.L4) {
            return ActionAuthorizationDecision(
                authoritativeRiskLevel = risk,
                allowedToExecuteImmediately = false,
                requiresConfirmation = true,
                blocked = false,
                reasonFa = "اقدام سطح $risk همیشه نیازمند تأیید صریح کاربر است.",
                reasonEn = "$risk actions always require explicit user confirmation.",
            )
        }

        if (risk == RiskLevel.L2) {
            return if (settings.l2AutoConfirm) {
                ActionAuthorizationDecision(
                    authoritativeRiskLevel = risk,
                    allowedToExecuteImmediately = true,
                    requiresConfirmation = false,
                    blocked = false,
                    reasonFa = "تأیید خودکار L2 فعال است؛ اقدام غیرحساس اجرا شد.",
                    reasonEn = "L2 auto-confirm enabled; non-sensitive action executed.",
                )
            } else {
                ActionAuthorizationDecision(
                    authoritativeRiskLevel = risk,
                    allowedToExecuteImmediately = false,
                    requiresConfirmation = true,
                    blocked = false,
                    reasonFa = "اقدام L2 منتظر تأیید کاربر است.",
                    reasonEn = "L2 action awaiting user confirmation.",
                )
            }
        }

        return ActionAuthorizationDecision(
            authoritativeRiskLevel = risk,
            allowedToExecuteImmediately = true,
            requiresConfirmation = false,
            blocked = false,
            reasonFa = "اقدام سطح $risk طبق سیاست دسترسی مجاز است.",
            reasonEn = "$risk action allowed under access policy.",
        )
    }

    fun resolveRoute(ctx: RoutingContext): RouteDecision {
        val canUseLocal = ctx.localModelAvailable && ctx.freeRamGb >= 2.5

        if (ctx.mode == RouterMode.OFFLINE) {
            return if (canUseLocal) {
                RouteDecision(
                    engine = RouteEngine.LOCAL_LLM,
                    providerLabel = "Local LLM (On-Device)",
                    privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
                    reasonFa = "حالت آفلاین فعال است؛ هیچ داده‌ای خارج نمی‌شود.",
                    reasonEn = "Offline mode active; zero data leaves device.",
                    fallbackUsed = false,
                )
            } else {
                RouteDecision(
                    engine = RouteEngine.LOCAL_RULE_ENGINE,
                    providerLabel = "Local Rule Engine",
                    privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
                    reasonFa = "بازگشت امن به موتور قطعی محلی.",
                    reasonEn = "Safe fallback to deterministic local rule engine.",
                    fallbackUsed = true,
                )
            }
        }

        if (ctx.mode == RouterMode.ONLINE) {
            if (!ctx.internetConnected) {
                return RouteDecision(
                    engine = if (canUseLocal) RouteEngine.LOCAL_LLM else RouteEngine.LOCAL_RULE_ENGINE,
                    providerLabel = if (canUseLocal) "Local LLM (Fallback)" else "Local Rule Engine",
                    privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
                    reasonFa = "اینترنت قطع است؛ پردازش محلی انجام شد.",
                    reasonEn = "Internet unavailable; routed locally.",
                    fallbackUsed = true,
                )
            }
            if (ctx.parsed.isSensitive && !ctx.cloudConsentForSensitive) {
                return RouteDecision(
                    engine = if (canUseLocal) RouteEngine.LOCAL_LLM else RouteEngine.LOCAL_RULE_ENGINE,
                    providerLabel = "Local Privacy Guard",
                    privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
                    reasonFa = "داده حساس بدون رضایت به ابر ارسال نمی‌شود.",
                    reasonEn = "Sensitive data kept local without consent.",
                    fallbackUsed = true,
                )
            }
            return RouteDecision(
                engine = if (ctx.parsed.requiresResearch) RouteEngine.CLOUD_RESEARCH else RouteEngine.CLOUD_LLM,
                providerLabel = if (ctx.parsed.requiresResearch) "Cloud Research" else "Cloud LLM",
                privacyPolicy = if (ctx.parsed.requiresResearch) PrivacyPolicy.CLOUD_RESEARCH else PrivacyPolicy.CLOUD_WITH_CONSENT,
                reasonFa = "مسیر آنلاین با سیاست شفاف انتخاب شد.",
                reasonEn = "Online mode selected with explicit policy.",
                fallbackUsed = false,
            )
        }

        // Auto (Hybrid) mode keeps personal actions and commands local
        if (ctx.parsed.intent in setOf(IntentType.COMMAND, IntentType.PUBLISH, IntentType.REMINDER, IntentType.MEMORY)) {
            return RouteDecision(
                engine = if (canUseLocal) RouteEngine.LOCAL_LLM else RouteEngine.LOCAL_RULE_ENGINE,
                providerLabel = if (canUseLocal) "Local LLM (Auto)" else "Local Rule Engine (Auto)",
                privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
                reasonFa = "فرمان‌ها و داده‌های شخصی به‌صورت محلی اجرا می‌شوند.",
                reasonEn = "Commands and personal data execute locally.",
                fallbackUsed = !canUseLocal,
            )
        }

        if (ctx.parsed.requiresResearch && ctx.internetConnected) {
            return RouteDecision(
                engine = RouteEngine.CLOUD_RESEARCH,
                providerLabel = "Cloud Research",
                privacyPolicy = PrivacyPolicy.CLOUD_RESEARCH,
                reasonFa = "تحقیق آنلاین با اتصال فعال.",
                reasonEn = "Online research routed to cloud.",
                fallbackUsed = false,
            )
        }

        return RouteDecision(
            engine = if (canUseLocal) RouteEngine.LOCAL_LLM else RouteEngine.LOCAL_RULE_ENGINE,
            providerLabel = if (canUseLocal) "Local LLM (Auto)" else "Local Rule Engine",
            privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
            reasonFa = "پردازش محلی پیش‌فرض.",
            reasonEn = "Local-first default processing.",
            fallbackUsed = !canUseLocal,
        )
    }

    fun retrieveConsentedMemories(
        query: String,
        items: List<MemoryItem>,
        limit: Int = 3,
    ): List<MemoryItem> {
        val tokens = normalizeDigits(query).lowercase()
            .split(Regex("[\\s،,.:;!?]+"))
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()

        return items
            .asSequence()
            .filter { it.consentGranted }
            .map { item ->
                val haystack = (item.topic + " " + item.content + " " + item.keywords.joinToString(" ")).lowercase()
                val score = tokens.count { haystack.contains(it) }
                item to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
    }
}
