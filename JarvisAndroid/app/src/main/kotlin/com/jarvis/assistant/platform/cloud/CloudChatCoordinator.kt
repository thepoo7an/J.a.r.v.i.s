package com.jarvis.assistant.platform.cloud

import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.domain.CloudPromptComposer
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.ConversationTurn
import com.jarvis.assistant.core.model.GroundingStatus
import com.jarvis.assistant.core.model.ModelRequest
import com.jarvis.assistant.core.model.PrivacyPolicy
import com.jarvis.assistant.core.model.ProviderRuntimeHealth
import com.jarvis.assistant.core.model.ResearchSource
import com.jarvis.assistant.core.security.CloudProviderSlot
import com.jarvis.assistant.core.security.ProviderKeyStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Result of a successful cloud completion (provider may differ from the requested primary). */
data class CloudCompletion(
    val text: String,
    val providerLabel: String,
    val latencyMs: Long,
    val fallbackUsed: Boolean,
    val attemptsSummary: String,
    /** Web sources when the provider actually grounded the answer. Empty = ungrounded, say so. */
    val sources: List<ResearchSource> = emptyList(),
    val groundingStatus: GroundingStatus? = null,
)

/**
 * Orchestrates cloud BYOM calls behind [com.jarvis.assistant.core.domain.ProviderFailoverRouter].
 *
 * Privacy contract:
 * - Offline mode never reaches this class (the router refuses to select cloud providers there).
 * - No key material is ever logged; keys come only from the Keystore-backed ProviderKeyStore.
 * - Health flags are kept in memory only (never persisted, never uploaded).
 *
 * Fallback chain: user-selected primary provider first, then the other configured provider,
 * otherwise null → caller falls back to the on-device rule engine with an honest note.
 * For grounded research the chain prefers Gemini (google_search tool); OpenAI-compatible
 * endpoints answer ungrounded and are labelled UNGROUNDED_EXPLANATION, never sourced.
 */
@Singleton
class CloudChatCoordinator @Inject constructor(
    private val preferences: JarvisPreferences,
    private val keyStore: ProviderKeyStore,
    private val gemini: GeminiCloudProvider,
    private val openAi: OpenAiCompatCloudProvider,
) {
    private data class SlotHealth(
        var available: Boolean = true,
        var rateLimitedUntilEpochMs: Long = 0L,
        var disabledReason: String? = null,
    )

    private val lock = Any()
    private val healthBySlot: MutableMap<String, SlotHealth> = mutableMapOf(
        SLOT_GEMINI to SlotHealth(),
        SLOT_OPENAI to SlotHealth(),
    )

    private fun healthyNow(slot: String, nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        synchronized(lock) {
            val health = healthBySlot.getValue(slot)
            health.available && nowEpochMs >= health.rateLimitedUntilEpochMs
        }

    private fun markOk(slot: String) = synchronized(lock) {
        healthBySlot.getValue(slot).rateLimitedUntilEpochMs = 0L
    }

    private fun markRateLimited(slot: String) = synchronized(lock) {
        healthBySlot.getValue(slot).rateLimitedUntilEpochMs = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MILLIS
    }

    private fun markUnauthorized(slot: String) = synchronized(lock) {
        val health = healthBySlot.getValue(slot)
        health.available = false
        health.disabledReason = "Invalid API key"
    }

    /**
     * Honest health map handed to the failover router. The on-device LLM, LAN server and
     * grounded-research transports are intentionally reported as unavailable: they are not
     * implemented, so the router must not select them and silently produce nothing.
     */
    suspend fun healthForRouter(): Map<String, ProviderRuntimeHealth> {
        val geminiKey = keyStore.hasKey(CloudProviderSlot.GEMINI)
        val openAiKey = keyStore.hasKey(CloudProviderSlot.OPENAI_COMPAT)
        val now = System.currentTimeMillis()
        val anyUsable =
            (geminiKey && healthyNow(SLOT_GEMINI, now)) || (openAiKey && healthyNow(SLOT_OPENAI, now))
        return mapOf(
            "local_llm" to ProviderRuntimeHealth(
                providerId = "local_llm",
                available = false,
                lastError = "On-device LLM not installed",
            ),
            "lan_openai_compat" to ProviderRuntimeHealth(
                providerId = "lan_openai_compat",
                available = false,
                lastError = "LAN server endpoint not configured",
            ),
            "cloud_research" to ProviderRuntimeHealth(
                providerId = "cloud_research",
                available = geminiKey && healthyNow(SLOT_GEMINI, now),
                lastError = if (geminiKey && healthyNow(SLOT_GEMINI, now)) null
                else "Grounded research needs a Gemini API key (google_search tool)",
            ),
            "cloud_llm" to ProviderRuntimeHealth(
                providerId = "cloud_llm",
                available = anyUsable,
                lastError = if (anyUsable) null else "No usable cloud key configured (or provider rate-limited)",
            ),
        )
    }

    /**
     * Calls the configured primary cloud provider, then the other configured provider.
     * Returns null when no usable cloud path exists — the caller must then fall back to
     * the local rule engine and say so to the user.
     */
    suspend fun complete(
        languageHint: AppLocale,
        userText: String,
        memorySnippets: List<String>,
        includeMemory: Boolean,
        planSummary: String?,
        maxTokens: Int = 512,
        requiresResearch: Boolean = false,
    ): CloudCompletion? {
        val prefs = preferences.preferencesFlow.first()
        // Grounded research prefers the Gemini google_search tool — it is the only
        // provider here with live web retrieval. OpenAI-compatible endpoints answer
        // ungrounded and are labelled as such, never passed off as sourced.
        val chain: List<Pair<CloudProviderSlot, CloudTextProvider>> = when {
            requiresResearch -> listOf(CloudProviderSlot.GEMINI to gemini, CloudProviderSlot.OPENAI_COMPAT to openAi)
            prefs.cloudProvider == SLOT_OPENAI ->
                listOf(CloudProviderSlot.OPENAI_COMPAT to openAi, CloudProviderSlot.GEMINI to gemini)
            else -> listOf(CloudProviderSlot.GEMINI to gemini, CloudProviderSlot.OPENAI_COMPAT to openAi)
        }

        val sanitizedSnippets = CloudPromptComposer.snippetsFromMemory(memorySnippets)
        val systemPrompt = CloudPromptComposer.buildSystemPrompt(
            languageHint = languageHint,
            memorySnippets = sanitizedSnippets,
            includeMemory = includeMemory,
            planSummary = planSummary,
            requiresResearch = requiresResearch,
        )

        val attempts = mutableListOf<String>()
        for ((slot, provider) in chain) {
            val slotName = slot.name.lowercase()
            if (!keyStore.hasKey(slot)) {
                attempts += "${provider.providerId}×(no key)"
                continue
            }
            if (!healthyNow(slotName)) {
                attempts += "${provider.providerId}×(unavailable)"
                continue
            }
            val started = System.currentTimeMillis()
            try {
                val response = provider.generate(
                    ModelRequest(
                        systemPrompt = systemPrompt,
                        turns = listOf(ConversationTurn(role = "user", text = userText)),
                        maxTokens = maxTokens,
                        privacyPolicy = PrivacyPolicy.CLOUD_WITH_CONSENT,
                        languageHint = if (languageHint == AppLocale.PERSIAN) "fa" else "en",
                        requiresResearch = requiresResearch,
                    ),
                )
                markOk(slotName)
                attempts += "${provider.providerId}✓"
                return CloudCompletion(
                    text = response.text,
                    providerLabel = provider.displayName,
                    latencyMs = System.currentTimeMillis() - started,
                    fallbackUsed = attempts.any { it.contains("×") },
                    attemptsSummary = attempts.joinToString(" → "),
                    sources = response.sources,
                    groundingStatus = response.groundingStatus,
                )
            } catch (error: CloudException) {
                attempts += "${provider.providerId}×(${error.kind})"
                when (error.kind) {
                    CloudFailureKind.UNAUTHORIZED -> markUnauthorized(slotName)
                    CloudFailureKind.RATE_LIMITED -> markRateLimited(slotName)
                    else -> Unit // transient: keep slot eligible for the next request
                }
            }
        }
        return null
    }

    /** One-shot connectivity check for the provider setup screen. Not used by the hot path. */
    suspend fun testConnection(slot: CloudProviderSlot): Pair<Boolean, String> {
        val provider: CloudTextProvider = if (slot == CloudProviderSlot.GEMINI) gemini else openAi
        if (!keyStore.hasKey(slot)) {
            return false to "no-key"
        }
        return try {
            val response = provider.generate(
                ModelRequest(
                    systemPrompt = "Reply with exactly: ok",
                    turns = listOf(ConversationTurn(role = "user", text = "ping")),
                    maxTokens = 8,
                    privacyPolicy = PrivacyPolicy.CLOUD_WITH_CONSENT,
                ),
            )
            true to response.text.take(60)
        } catch (error: CloudException) {
            false to "${error.kind}: ${error.message.orEmpty().take(80)}"
        }
    }

    private companion object {
        const val SLOT_GEMINI = "gemini"
        const val SLOT_OPENAI = "openai_compat"
        const val RATE_LIMIT_COOLDOWN_MILLIS = 60_000L
    }
}
