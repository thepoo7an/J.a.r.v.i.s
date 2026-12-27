package com.jarvis.assistant.platform.cloud

import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.model.ConversationTurn
import com.jarvis.assistant.core.model.LanguageModelProvider
import com.jarvis.assistant.core.model.GroundingStatus
import com.jarvis.assistant.core.model.ModelCapabilities
import com.jarvis.assistant.core.model.ModelRequest
import com.jarvis.assistant.core.model.ModelResponse
import com.jarvis.assistant.core.model.ModelToken
import com.jarvis.assistant.core.model.ResearchSource
import com.jarvis.assistant.core.security.CloudProviderSlot
import com.jarvis.assistant.core.security.ProviderKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** Failure classification for cloud calls — drives failover and user-facing diagnostics. */
enum class CloudFailureKind {
    MISSING_KEY,
    NETWORK,
    UNAUTHORIZED,
    RATE_LIMITED,
    SERVER,
    BAD_RESPONSE,
    EMPTY_COMPLETION,
}

class CloudException(val kind: CloudFailureKind, message: String) : Exception(message)

/** A BYOM text provider with a human-readable label for the UI. */
interface CloudTextProvider : LanguageModelProvider {
    val displayName: String

    /** True when the provider can attach live web grounding (and real sources) to answers. */
    val supportsResearch: Boolean
}

/**
 * Extracts web sources from a Gemini `candidates[i].groundingMetadata` object.
 * Dedupes by URL, keeps only http(s) links, caps at 6 sources.
 * Returns an empty list when there is no metadata — caller then reports UNGROUNDED, honestly.
 */
internal fun parseGeminiGroundingSources(candidate: JSONObject?): List<ResearchSource> {
    val chunks = candidate?.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
        ?: return emptyList()
    val seen = LinkedHashSet<String>()
    val sources = mutableListOf<ResearchSource>()
    for (index in 0 until chunks.length()) {
        val web = chunks.optJSONObject(index)?.optJSONObject("web") ?: continue
        val uri = web.optString("uri").trim()
        if (!uri.startsWith("http://") && !uri.startsWith("https://")) continue
        if (!seen.add(uri)) continue
        val title = web.optString("title").trim().take(120).ifBlank { null }
        sources += ResearchSource(url = uri, title = title)
        if (sources.size >= 6) break
    }
    return sources
}

private object CloudHttp {
    fun postJson(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        return try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            code to text
        } catch (error: SocketTimeoutException) {
            throw CloudException(CloudFailureKind.NETWORK, "Request timed out: ${error.message}")
        } catch (error: IOException) {
            throw CloudException(CloudFailureKind.NETWORK, error.message ?: "Network I/O error")
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    fun mapHttpError(code: Int, body: String): CloudException = when {
        code == 401 || code == 403 -> CloudException(CloudFailureKind.UNAUTHORIZED, "HTTP $code (invalid or missing API key)")
        code == 429 -> CloudException(CloudFailureKind.RATE_LIMITED, "HTTP 429 (rate limited)")
        code >= 500 -> CloudException(CloudFailureKind.SERVER, "HTTP $code (provider server error)")
        else -> CloudException(CloudFailureKind.BAD_RESPONSE, "HTTP $code: ${body.take(120)}")
    }
}

private fun defaultModelCapabilities() = ModelCapabilities(
    supportsStreaming = false,
    supportsStructuredJson = true,
    supportsToolCalling = false,
    supportsPersianWell = true,
    maxContextTokens = 128_000,
    estimatedRamMb = 0,
)

private fun ModelRequest.toJsonArrayOfTurns(roleMapper: (String) -> String): JSONArray =
    JSONArray().apply {
        turns.forEach { turn ->
            put(JSONObject().apply {
                put("role", roleMapper(turn.role))
                put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            })
        }
    }

private fun ConversationTurn.toOpenAiMessage(): JSONObject =
    JSONObject().apply {
        put("role", if (role == "system") "system" else role)
        put("content", text)
    }

/**
 * Google Gemini via the public Generative Language REST API.
 * API key goes in the `x-goog-api-key` header; the key itself comes exclusively
 * from the Keystore-backed [ProviderKeyStore].
 */
@Singleton
class GeminiCloudProvider @Inject constructor(
    private val keyStore: ProviderKeyStore,
    private val preferences: JarvisPreferences,
) : CloudTextProvider {
    override val providerId: String = "gemini"
    override val isLocal: Boolean = false
    override val displayName: String = "Gemini (Google)"
    override val supportsResearch: Boolean = true

    override suspend fun isAvailable(): Boolean = keyStore.hasKey(CloudProviderSlot.GEMINI)

    override suspend fun capabilities() = defaultModelCapabilities()

    override suspend fun unload() = Unit

    override fun stream(request: ModelRequest): Flow<ModelToken> = flow {
        val response = generate(request)
        emit(ModelToken(response.text, isDone = true))
    }.flowOn(Dispatchers.IO)

    override suspend fun generate(request: ModelRequest): ModelResponse = withContext(Dispatchers.IO) {
        val key = keyStore.getKey(CloudProviderSlot.GEMINI)
            ?: throw CloudException(CloudFailureKind.MISSING_KEY, "No Gemini API key saved")
        val prefs = preferences.preferencesFlow.first()
        val model = prefs.geminiModel.trim().ifEmpty { DEFAULT_GEMINI_MODEL }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent"

        val body = JSONObject().apply {
            if (request.systemPrompt.isNotBlank()) {
                put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", request.systemPrompt)),
                    ),
                )
            }
            put("contents", request.toJsonArrayOfTurns { role -> if (role == "assistant") "model" else "user" })
            if (request.requiresResearch) {
                // Live Google Search grounding — the answer is backed by retrieved pages,
                // and groundingMetadata in the response carries the actual source URLs.
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", request.maxTokens.coerceIn(1, 4096))
                    put("temperature", 0.7)
                },
            )
        }.toString()

        val (code, respBody) = CloudHttp.postJson(url, mapOf("x-goog-api-key" to key), body)
        if (code !in 200..299) throw CloudHttp.mapHttpError(code, respBody)

        val root = runCatching { JSONObject(respBody) }.getOrElse {
            throw CloudException(CloudFailureKind.BAD_RESPONSE, "Invalid JSON from Gemini API")
        }
        val candidates = root.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val blockReason = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw CloudException(
                CloudFailureKind.EMPTY_COMPLETION,
                if (blockReason.isNotEmpty()) "Prompt blocked by Gemini safety: $blockReason"
                else "Gemini returned no candidates",
            )
        }
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            if (parts != null) {
                for (index in 0 until parts.length()) {
                    append(parts.optJSONObject(index)?.optString("text").orEmpty())
                }
            }
        }
        if (text.isBlank()) {
            throw CloudException(CloudFailureKind.EMPTY_COMPLETION, "Gemini returned empty text")
        }
        val finishReason = candidates.optJSONObject(0)?.optString("finishReason").orEmpty()
        if (request.requiresResearch) {
            val sources = parseGeminiGroundingSources(candidates.optJSONObject(0))
            return@withContext ModelResponse(
                text = text,
                finishReason = finishReason.ifBlank { "stop" },
                sources = sources,
                groundingStatus = if (sources.isNotEmpty()) {
                    GroundingStatus.GROUNDED
                } else {
                    GroundingStatus.UNGROUNDED_EXPLANATION
                },
            )
        }
        ModelResponse(text = text, finishReason = finishReason.ifBlank { "stop" })
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    }
}

/**
 * Any OpenAI-compatible chat-completions endpoint (OpenAI, Groq, OpenRouter,
 * NVIDIA NIM, Mistral…). Base URL and model are user-configurable (not secret)
 * and persisted in DataStore; the bearer key comes from [ProviderKeyStore].
 */
@Singleton
class OpenAiCompatCloudProvider @Inject constructor(
    private val keyStore: ProviderKeyStore,
    private val preferences: JarvisPreferences,
) : CloudTextProvider {
    override val providerId: String = "openai_compat"
    override val isLocal: Boolean = false
    override val displayName: String = "OpenAI-compatible"
    override val supportsResearch: Boolean = false

    override suspend fun isAvailable(): Boolean = keyStore.hasKey(CloudProviderSlot.OPENAI_COMPAT)

    override suspend fun capabilities() = defaultModelCapabilities()

    override suspend fun unload() = Unit

    override fun stream(request: ModelRequest): Flow<ModelToken> = flow {
        val response = generate(request)
        emit(ModelToken(response.text, isDone = true))
    }.flowOn(Dispatchers.IO)

    override suspend fun generate(request: ModelRequest): ModelResponse = withContext(Dispatchers.IO) {
        val key = keyStore.getKey(CloudProviderSlot.OPENAI_COMPAT)
            ?: throw CloudException(CloudFailureKind.MISSING_KEY, "No OpenAI-compatible API key saved")
        val prefs = preferences.preferencesFlow.first()
        val baseUrl = prefs.openAiBaseUrl.trim().trimEnd('/').ifEmpty { DEFAULT_BASE_URL }
        val model = prefs.openAiModel.trim().ifEmpty { DEFAULT_OPENAI_MODEL }
        val url = "$baseUrl/chat/completions"

        val messages = JSONArray().apply {
            if (request.systemPrompt.isNotBlank()) {
                put(JSONObject().put("role", "system").put("content", request.systemPrompt))
            }
            request.turns.forEach { turn -> put(turn.toOpenAiMessage()) }
        }
        val body = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("max_tokens", request.maxTokens.coerceIn(1, 4096))
            put("temperature", 0.7)
        }.toString()

        val (code, respBody) = CloudHttp.postJson(url, mapOf("Authorization" to "Bearer $key"), body)
        if (code !in 200..299) throw CloudHttp.mapHttpError(code, respBody)

        val root = runCatching { JSONObject(respBody) }.getOrElse {
            throw CloudException(CloudFailureKind.BAD_RESPONSE, "Invalid JSON from provider")
        }
        val choices = root.optJSONArray("choices")
        if (choices == null || choices.length() == 0) {
            throw CloudException(CloudFailureKind.EMPTY_COMPLETION, "Provider returned no choices")
        }
        val text = choices.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
        if (text.isBlank()) {
            throw CloudException(CloudFailureKind.EMPTY_COMPLETION, "Provider returned empty text")
        }
        val finishReason = choices.optJSONObject(0)?.optString("finish_reason").orEmpty()
        ModelResponse(
            text = text,
            finishReason = finishReason.ifBlank { "stop" },
            // This endpoint family has no standard live-web grounding contract:
            // never imply sources that were not actually retrieved.
            groundingStatus = if (request.requiresResearch) GroundingStatus.UNGROUNDED_EXPLANATION else null,
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
    }
}
