package com.jarvis.assistant.platform.ai

import android.util.Base64
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.model.GroundingStatus
import com.jarvis.assistant.core.model.LanguageModelProvider
import com.jarvis.assistant.core.model.ModelCapabilities
import com.jarvis.assistant.core.model.ModelRequest
import com.jarvis.assistant.core.model.ModelResponse
import com.jarvis.assistant.core.model.ModelToken
import com.jarvis.assistant.core.model.PrivacyPolicy
import com.jarvis.assistant.core.model.ResearchSource
import com.jarvis.assistant.platform.device.OsPermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Zero-extra-dependency Gemini Interactions API provider for Native Android.
 *
 * Uses built-in java.net.HttpURLConnection + org.json so builds stay lightweight and resilient.
 * Supports either:
 *  1. Optional custom backend proxy URL (POST /api/gemini/chat)
 *  2. Direct BYOM call to Gemini Interactions API v1beta with key decrypted in-memory from Android Keystore.
 *
 * Always passes store=false for stateless privacy by default and never silently masks errors.
 */
data class VisionAnalysisResult(
    val text: String,
    val suggestedTitle: String = "",
    val suggestedKind: String = "info",
)

@Singleton
class GeminiLanguageModelProvider @Inject constructor(
    private val preferences: JarvisPreferences,
    private val osPermissionChecker: OsPermissionChecker,
) : LanguageModelProvider {

    override val providerId: String = "gemini_cloud"
    override val isLocal: Boolean = false

    override suspend fun isAvailable(): Boolean {
        if (!osPermissionChecker.isNetworkConnected()) return false
        val prefs = preferences.preferencesFlow.first()
        return prefs.hasGeminiApiKey || prefs.geminiBackendUrl.isNotBlank()
    }

    override suspend fun generate(request: ModelRequest): ModelResponse = withContext(Dispatchers.IO) {
        if (request.privacyPolicy == PrivacyPolicy.LOCAL_ONLY) {
            throw IOException("Cloud Gemini call blocked by LOCAL_ONLY privacy policy.")
        }
        if (!osPermissionChecker.isNetworkConnected()) {
            throw IOException("No active internet connection.")
        }

        val prefs = preferences.preferencesFlow.first()
        val model = prefs.geminiModelId.ifBlank { JarvisPreferences.DEFAULT_GEMINI_MODEL }

        if (prefs.geminiBackendUrl.isNotBlank()) {
            callBackendProxy(prefs.geminiBackendUrl, model, request)
        } else {
            val apiKey = preferences.getDecryptedGeminiApiKey()
                ?: throw IOException("Gemini API key is not configured. Add it in Settings or set a proxy URL.")
            callInteractionsApi(apiKey, model, request)
        }
    }

    override fun stream(request: ModelRequest): Flow<ModelToken> = flow {
        val response = generate(request)
        emit(ModelToken(delta = response.text, isDone = true))
    }

    suspend fun analyzeImage(
        imageBytes: ByteArray,
        mimeType: String,
        prompt: String,
        languageHint: String,
        privacyPolicy: PrivacyPolicy,
    ): VisionAnalysisResult = withContext(Dispatchers.IO) {
        if (privacyPolicy == PrivacyPolicy.LOCAL_ONLY) {
            throw IOException("Cloud vision call blocked by LOCAL_ONLY privacy policy.")
        }
        val cleanMime = mimeType.trim().lowercase()
        if (cleanMime !in ALLOWED_IMAGE_MIMES) {
            throw IOException("Unsupported image format. Use JPEG, PNG, or WebP.")
        }
        if (imageBytes.isEmpty() || imageBytes.size > MAX_IMAGE_BYTES) {
            throw IOException("Image size must be between 1 byte and 5 MB.")
        }
        if (!osPermissionChecker.isNetworkConnected()) {
            throw IOException("No active internet connection.")
        }

        val prefs = preferences.preferencesFlow.first()
        val model = prefs.geminiModelId.ifBlank { JarvisPreferences.DEFAULT_GEMINI_MODEL }
        val base64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val locale = if (languageHint.startsWith("en")) "en" else "fa"
        val effectivePrompt = prompt.trim().ifEmpty {
            if (locale == "en") {
                "Analyze this image carefully. Extract key text, dates/times, amounts, or details concisely, and suggest the best next action."
            } else {
                "این تصویر را دقیق تحلیل کن. متن‌های مهم، تاریخ/ساعت، مبلغ یا نکته‌های کلیدی را خلاصه استخراج کن و بهترین اقدام بعدی را پیشنهاد بده."
            }
        }

        if (prefs.geminiBackendUrl.isNotBlank()) {
            val payload = JSONObject().apply {
                put("imageBase64", base64)
                put("mimeType", cleanMime)
                put("prompt", effectivePrompt)
                put("mode", "ONLINE")
                put("locale", locale)
                put("model", model)
            }
            val json = executePostJson(
                endpoint = "${prefs.geminiBackendUrl.trimEnd('/')}/api/gemini/vision",
                body = payload.toString(),
                headers = mapOf("User-Agent" to "jarvis-android"),
            )
            val reply = json.optString("reply").trim()
            if (reply.isEmpty()) throw IOException("Proxy returned an empty vision response.")
            VisionAnalysisResult(
                text = reply,
                suggestedTitle = json.optString("suggestedTitle").trim().take(80),
                suggestedKind = json.optString("suggestedKind").trim().ifEmpty { "info" },
            )
        } else {
            val apiKey = preferences.getDecryptedGeminiApiKey()
                ?: throw IOException("Gemini API key is not configured. Add it in Settings or set a proxy URL.")
            val systemInstruction = if (locale == "en") {
                "You are Jarvis. Analyze the attached image accurately and return a concise, actionable English summary. For suggestedKind use only one of: reminder, publish_draft, memory, or info."
            } else {
                "تو جارویز (Jarvis) هستی. تصویر ارسال‌شده را دقیق و امن تحلیل کن و پاسخ کوتاه و کاربردی به زبان فارسی برگردان. در فیلد suggestedKind فقط یکی از reminder، publish_draft، memory یا info را قرار بده."
            }
            val inputBlocks = JSONArray()
                .put(
                    JSONObject().apply {
                        put("type", "image")
                        put("mime_type", cleanMime)
                        put("data", base64)
                    },
                )
                .put(
                    JSONObject().apply {
                        put("type", "text")
                        put("text", effectivePrompt)
                    },
                )
            val schema = JSONObject().apply {
                put("type", "object")
                put(
                    "properties",
                    JSONObject().apply {
                        put("reply", JSONObject().apply { put("type", "string") })
                        put("suggestedTitle", JSONObject().apply { put("type", "string") })
                        put("suggestedKind", JSONObject().apply { put("type", "string") })
                    },
                )
                put("required", JSONArray().put("reply").put("suggestedTitle").put("suggestedKind"))
            }
            val payload = JSONObject().apply {
                put("model", model)
                put("system_instruction", systemInstruction)
                put("input", inputBlocks)
                if (model == JarvisPreferences.DEFAULT_GEMINI_MODEL) {
                    put("generation_config", JSONObject().apply { put("thinking_level", "low") })
                }
                put("store", false)
                put(
                    "response_format",
                    JSONObject().apply {
                        put("type", "text")
                        put("mime_type", "application/json")
                        put("schema", schema)
                    },
                )
            }
            val json = executePostJson(
                endpoint = INTERACTIONS_ENDPOINT,
                body = payload.toString(),
                headers = mapOf(
                    "x-goog-api-key" to apiKey,
                    "User-Agent" to "jarvis-android",
                ),
            )
            val directText = json.optString("output_text").trim()
            val rawText = if (directText.isNotEmpty()) directText else extractTextFromSteps(json)
            if (rawText.isEmpty()) throw IOException("Gemini returned an empty vision response.")
            val parsed = runCatching { JSONObject(rawText) }.getOrNull()
            val reply = parsed?.optString("reply")?.trim().takeIf { !it.isNullOrEmpty() } ?: rawText
            VisionAnalysisResult(
                text = reply,
                suggestedTitle = parsed?.optString("suggestedTitle")?.trim().orEmpty().take(80),
                suggestedKind = parsed?.optString("suggestedKind")?.trim().orEmpty().ifEmpty { "info" },
            )
        }
    }

    override suspend fun capabilities(): ModelCapabilities = ModelCapabilities(
        supportsStreaming = false,
        supportsStructuredJson = true,
        supportsToolCalling = false,
        supportsPersianWell = true,
        maxContextTokens = 1_000_000,
        estimatedRamMb = 0,
    )

    override suspend fun unload() {
        // Stateless remote HTTP provider; no in-memory model weights to release.
    }

    private fun callBackendProxy(baseUrl: String, model: String, request: ModelRequest): ModelResponse {
        val isResearch = request.privacyPolicy == PrivacyPolicy.CLOUD_RESEARCH
        val cleanBase = baseUrl.trimEnd('/')
        val endpoint = if (isResearch) "$cleanBase/api/gemini/research" else "$cleanBase/api/gemini/chat"
        val prompt = request.turns.lastOrNull()?.text.orEmpty()
        val payload = JSONObject().apply {
            put("prompt", prompt)
            put("mode", "ONLINE")
            put("locale", if (request.languageHint.startsWith("en")) "en" else "fa")
            put("model", model)
        }
        val responseJson = executePostJson(
            endpoint = endpoint,
            body = payload.toString(),
            headers = mapOf("User-Agent" to "jarvis-android"),
        )
        val reply = responseJson.optString("reply").trim()
        if (reply.isEmpty()) {
            throw IOException("Proxy returned an empty response.")
        }
        val sources = parseProxySources(responseJson)
        val groundingStatus = when {
            !isResearch -> null
            sources.isNotEmpty() -> GroundingStatus.GROUNDED
            else -> GroundingStatus.UNGROUNDED_EXPLANATION
        }
        return ModelResponse(
            text = reply,
            finishReason = "stop",
            sources = sources,
            groundingStatus = groundingStatus,
        )
    }

    private fun callInteractionsApi(apiKey: String, model: String, request: ModelRequest): ModelResponse {
        val isResearch = request.privacyPolicy == PrivacyPolicy.CLOUD_RESEARCH
        val inputArray = JSONArray()
        for (turn in request.turns) {
            val roleType = if (turn.role == "assistant") "model_output" else "user_input"
            val contentArray = JSONArray().put(
                JSONObject().apply {
                    put("type", "text")
                    put("text", turn.text)
                },
            )
            inputArray.put(
                JSONObject().apply {
                    put("type", roleType)
                    put("content", contentArray)
                },
            )
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("system_instruction", request.systemPrompt)
            put("input", if (request.turns.size <= 1) request.turns.firstOrNull()?.text.orEmpty() else inputArray)
            if (isResearch) {
                put("tools", JSONArray().put(JSONObject().apply { put("type", "google_search") }))
            }
            if (model == JarvisPreferences.DEFAULT_GEMINI_MODEL) {
                put("generation_config", JSONObject().apply { put("thinking_level", "low") })
            }
            put("store", false)
        }

        val responseJson = executePostJson(
            endpoint = INTERACTIONS_ENDPOINT,
            body = payload.toString(),
            headers = mapOf(
                "x-goog-api-key" to apiKey,
                "User-Agent" to "jarvis-android",
            ),
        )

        val directText = responseJson.optString("output_text").trim()
        val extracted = if (directText.isNotEmpty()) directText else extractTextFromSteps(responseJson)
        if (extracted.isEmpty()) {
            throw IOException("Gemini returned an empty response.")
        }
        val sources = if (isResearch) extractUrlCitations(responseJson) else emptyList()
        val groundingStatus = when {
            !isResearch -> null
            sources.isNotEmpty() -> GroundingStatus.GROUNDED
            else -> GroundingStatus.UNGROUNDED_EXPLANATION
        }
        return ModelResponse(
            text = extracted,
            finishReason = "stop",
            sources = sources,
            groundingStatus = groundingStatus,
        )
    }

    private fun extractTextFromSteps(json: JSONObject): String {
        val steps = json.optJSONArray("steps") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until steps.length()) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") != "model_output") continue
            val content = step.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val block = content.optJSONObject(j) ?: continue
                if (block.optString("type") == "text") {
                    sb.append(block.optString("text"))
                }
            }
        }
        return sb.toString().trim()
    }

    private fun parseProxySources(json: JSONObject): List<ResearchSource> {
        val arr = json.optJSONArray("sources") ?: return emptyList()
        val result = mutableListOf<ResearchSource>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val safe = sanitizeHttpUrl(obj.optString("url")) ?: continue
            if (seen.add(safe)) {
                val title = obj.optString("title").trim().takeIf { it.isNotEmpty() }
                result += ResearchSource(url = safe, title = title)
            }
        }
        return result.take(10)
    }

    private fun extractUrlCitations(json: JSONObject): List<ResearchSource> {
        val steps = json.optJSONArray("steps") ?: return emptyList()
        val result = mutableListOf<ResearchSource>()
        val seen = mutableSetOf<String>()
        for (i in 0 until steps.length()) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") != "model_output") continue
            val content = step.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val block = content.optJSONObject(j) ?: continue
                if (block.optString("type") != "text") continue
                val anns = block.optJSONArray("annotations") ?: continue
                for (k in 0 until anns.length()) {
                    val ann = anns.optJSONObject(k) ?: continue
                    if (ann.optString("type") == "url_citation") {
                        val safe = sanitizeHttpUrl(ann.optString("url")) ?: continue
                        if (seen.add(safe)) {
                            val title = ann.optString("title").trim().takeIf { it.isNotEmpty() }
                            result += ResearchSource(url = safe, title = title)
                        }
                    }
                }
            }
        }
        return result.take(10)
    }

    private fun sanitizeHttpUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val parsed = URL(trimmed)
            if (parsed.protocol == "https" || parsed.protocol == "http") parsed.toString() else null
        }.getOrNull()
    }

    private fun executePostJson(
        endpoint: String,
        body: String,
        headers: Map<String, String>,
    ): JSONObject {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

        try {
            conn.outputStream.use { out ->
                out.write(body.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                throw IOException(formatHttpError(code, raw))
            }
            return JSONObject(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun formatHttpError(code: Int, rawBody: String): String {
        val serverMsg = runCatching {
            val obj = JSONObject(rawBody)
            obj.optString("error").takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()

        return when (code) {
            400, 403 -> "Gemini API rejected the request (HTTP $code). Verify your API key in Settings."
            404 -> "Gemini model not found (HTTP 404). Check the model ID in Settings."
            429 -> "Gemini API quota exceeded (HTTP 429). Please retry shortly or check quota."
            else -> serverMsg?.take(220) ?: "Gemini request failed (HTTP $code)."
        }
    }

    companion object {
        const val INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
        val ALLOWED_IMAGE_MIMES = setOf("image/jpeg", "image/png", "image/webp")
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 60_000
    }
}
