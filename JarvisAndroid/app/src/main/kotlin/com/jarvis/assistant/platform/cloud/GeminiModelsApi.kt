package com.jarvis.assistant.platform.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.io.IOException

data class GeminiModelOption(val id: String, val displayName: String)

/**
 * Read-only discovery of the models a user's own Gemini API key may use.
 * Calls the official ListModels endpoint with the key from the Keystore — the only
 * source of truth for "which model should this key use"; no model names are guessed.
 */
object GeminiModelsApi {

    private const val LIST_URL = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"

    /** Blocking — call from a background dispatcher. Throws [IOException] with a readable message on failure. */
    fun listModels(apiKey: String): List<GeminiModelOption> {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IOException("No Gemini API key available")
        val connection = (URL(LIST_URL).openConnection() as HttpURLConnection)
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("x-goog-api-key", key)

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val serverMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")?.take(220)
                }.getOrNull()
                throw IOException(serverMsg?.takeIf { it.isNotBlank() } ?: "ListModels request failed (HTTP $code).")
            }

            val root = runCatching { JSONObject(body) }.getOrElse {
                throw IOException("Invalid JSON from ListModels")
            }
            val models = root.optJSONArray("models") ?: JSONArray()
            val out = mutableListOf<GeminiModelOption>()
            for (i in 0 until models.length()) {
                val entry = models.optJSONObject(i) ?: continue
                val methods = entry.optJSONArray("supportedGenerationMethods")
                var supportsGenerate = false
                if (methods != null) {
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                }
                if (!supportsGenerate) continue
                val id = entry.optString("name").removePrefix("models/").trim()
                if (id.isEmpty()) continue
                val displayName = entry.optString("displayName").trim().ifBlank { id }
                out += GeminiModelOption(id = id, displayName = displayName)
            }
            out.sortedBy { it.id }
        } catch (e: SocketTimeoutException) {
            throw IOException("ListModels timed out")
        } catch (e: java.io.IOException) {
            // Intentional IOExceptions thrown above carry readable messages — rethrow them as-is.
            throw e
        } finally {
            connection.disconnect()
        }
    }
}
