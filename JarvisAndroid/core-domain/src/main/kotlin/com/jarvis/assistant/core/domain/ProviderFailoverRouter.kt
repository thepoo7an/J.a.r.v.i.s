package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.core.model.FailoverRouteResult
import com.jarvis.assistant.core.model.PrivacyPolicy
import com.jarvis.assistant.core.model.ProviderDescriptor
import com.jarvis.assistant.core.model.ProviderRouteAttempt
import com.jarvis.assistant.core.model.ProviderRuntimeHealth
import com.jarvis.assistant.core.model.RouteDecision
import com.jarvis.assistant.core.model.RouteEngine
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.core.model.ThermalStateLabel

/**
 * BYOM / local-first failover router inspired by OpenJarvis:
 * picks the best healthy provider honoring Offline isolation, privacy consent,
 * real free RAM, rate-limits, and thermal throttling.
 */
object ProviderFailoverRouter {
    val DEFAULT_PROVIDERS: List<ProviderDescriptor> = listOf(
        ProviderDescriptor(
            id = "local_llm",
            displayName = "On-Device LLM",
            engine = RouteEngine.LOCAL_LLM,
            isLocal = true,
            minFreeRamMb = 2_800L,
            supportsResearch = false,
            priority = 10,
        ),
        ProviderDescriptor(
            id = "lan_openai_compat",
            displayName = "LAN Server (Local Network)",
            engine = RouteEngine.LOCAL_LLM,
            isLocal = true,
            minFreeRamMb = 0L,
            supportsResearch = false,
            priority = 20,
        ),
        ProviderDescriptor(
            id = "cloud_research",
            displayName = "Cloud Research (Grounded)",
            engine = RouteEngine.CLOUD_RESEARCH,
            isLocal = false,
            supportsResearch = true,
            priority = 30,
        ),
        ProviderDescriptor(
            id = "cloud_llm",
            displayName = "Cloud LLM (BYOM)",
            engine = RouteEngine.CLOUD_LLM,
            isLocal = false,
            supportsResearch = false,
            priority = 40,
        ),
        ProviderDescriptor(
            id = "local_rule_engine",
            displayName = "Local Rule Engine",
            engine = RouteEngine.LOCAL_RULE_ENGINE,
            isLocal = true,
            minFreeRamMb = 0L,
            supportsResearch = false,
            priority = 100,
        ),
    )

    fun selectProvider(
        mode: RouterMode,
        internetConnected: Boolean,
        isSensitive: Boolean,
        requiresResearch: Boolean,
        cloudConsentForSensitive: Boolean,
        telemetry: DeviceTelemetrySnapshot,
        healthById: Map<String, ProviderRuntimeHealth>,
        providers: List<ProviderDescriptor> = DEFAULT_PROVIDERS,
        nowEpochMs: Long = telemetry.capturedAtEpochMs,
    ): FailoverRouteResult {
        val attempts = mutableListOf<ProviderRouteAttempt>()
        val sorted = providers.sortedBy { it.priority }
        val isHot = telemetry.thermalState == ThermalStateLabel.SEVERE ||
            telemetry.thermalState == ThermalStateLabel.CRITICAL

        val candidateOrder = when {
            mode == RouterMode.OFFLINE -> sorted.filter { it.isLocal }
            mode == RouterMode.ONLINE -> {
                if (requiresResearch) {
                    sorted.sortedBy { if (it.supportsResearch) 0 else if (!it.isLocal) 1 else 2 }
                } else {
                    sorted.sortedBy { if (!it.isLocal && !it.supportsResearch) 0 else if (it.isLocal) 1 else 2 }
                }
            }
            requiresResearch && internetConnected -> {
                sorted.sortedBy { if (it.supportsResearch) 0 else if (it.isLocal) 1 else 2 }
            }
            else -> sorted
        }

        for (candidate in candidateOrder) {
            if (mode == RouterMode.OFFLINE && !candidate.isLocal) {
                attempts += ProviderRouteAttempt(candidate.id, false, "Blocked: Offline mode")
                continue
            }
            if (!candidate.isLocal && !internetConnected) {
                attempts += ProviderRouteAttempt(candidate.id, false, "No internet connection")
                continue
            }
            if (!candidate.isLocal && isSensitive && !cloudConsentForSensitive) {
                attempts += ProviderRouteAttempt(candidate.id, false, "Blocked: sensitive data requires consent")
                continue
            }
            if (candidate.minFreeRamMb > 0L && telemetry.freeRamMb < candidate.minFreeRamMb) {
                attempts += ProviderRouteAttempt(
                    candidate.id,
                    false,
                    "Low free RAM (${telemetry.freeRamMb}MB < ${candidate.minFreeRamMb}MB)",
                )
                continue
            }
            if (isHot && candidate.id == "local_llm") {
                attempts += ProviderRouteAttempt(candidate.id, false, "Thermal guard: ${telemetry.thermalState}")
                continue
            }

            val health = healthById[candidate.id]
            if (health != null) {
                if (!health.available) {
                    attempts += ProviderRouteAttempt(candidate.id, false, health.lastError ?: "Unavailable")
                    continue
                }
                val limitedUntil = health.rateLimitedUntilEpochMs
                if (limitedUntil != null && nowEpochMs < limitedUntil) {
                    attempts += ProviderRouteAttempt(candidate.id, false, "Rate limited")
                    continue
                }
            }

            attempts += ProviderRouteAttempt(candidate.id, true, "Selected")
            val privacyPolicy = when {
                candidate.isLocal -> PrivacyPolicy.LOCAL_ONLY
                candidate.supportsResearch -> PrivacyPolicy.CLOUD_RESEARCH
                else -> PrivacyPolicy.CLOUD_WITH_CONSENT
            }
            val fallbackUsed = attempts.any { !it.accepted }
            return FailoverRouteResult(
                selected = candidate,
                decision = RouteDecision(
                    engine = candidate.engine,
                    providerLabel = candidate.displayName,
                    privacyPolicy = privacyPolicy,
                    reasonFa = if (fallbackUsed) "مسیر جایگزین امن انتخاب شد: ${candidate.displayName}" else "انتخاب مستقیم: ${candidate.displayName}",
                    reasonEn = if (fallbackUsed) "Failover selected: ${candidate.displayName}" else "Direct selection: ${candidate.displayName}",
                    fallbackUsed = fallbackUsed,
                ),
                attempts = attempts,
            )
        }

        val ruleFallback = providers.firstOrNull { it.engine == RouteEngine.LOCAL_RULE_ENGINE }
            ?: DEFAULT_PROVIDERS.last()
        attempts += ProviderRouteAttempt(ruleFallback.id, true, "Guaranteed local fallback")
        return FailoverRouteResult(
            selected = ruleFallback,
            decision = RouteDecision(
                engine = RouteEngine.LOCAL_RULE_ENGINE,
                providerLabel = ruleFallback.displayName,
                privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
                reasonFa = "بازگشت قطعی به موتور قواعد محلی.",
                reasonEn = "Guaranteed fallback to local rule engine.",
                fallbackUsed = true,
            ),
            attempts = attempts,
        )
    }
}
