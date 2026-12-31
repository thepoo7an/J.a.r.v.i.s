package com.jarvis.assistant.platform.ai

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.domain.OfflineModelReadiness
import com.jarvis.assistant.core.domain.OnDeviceModelPolicy
import com.jarvis.assistant.core.model.LanguageModelProvider
import com.jarvis.assistant.core.model.ModelCapabilities
import com.jarvis.assistant.core.model.ModelRequest
import com.jarvis.assistant.core.model.ModelResponse
import com.jarvis.assistant.core.model.ModelToken
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class LocalBenchmarkResult(
    val latencyMs: Long,
    val outputChars: Int,
    val estimatedTokensPerSec: Float,
)

/**
 * Real on-device LLM provider backed by Google MediaPipe GenAI / LiteRT-LM.
 *
 * Zero model weights are bundled in the APK. Users import a local .task, .litertlm,
 * or .bin model file via Android's document picker into app-private storage, and can
 * enable, benchmark, or remove it anytime from Settings.
 */
@Singleton
class LocalOnDeviceModelProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: JarvisPreferences,
    private val telemetryMonitor: DeviceTelemetryMonitor,
) : LanguageModelProvider {

    override val providerId: String = "local_llm"
    override val isLocal: Boolean = true

    private val mutex = Mutex()
    private var cachedInference: LlmInference? = null
    private var cachedModelPath: String? = null

    fun freeStorageMb(): Long = runCatching {
        val dir = modelsDir()
        val stat = StatFs(dir.absolutePath)
        stat.availableBytes / (1024L * 1024L)
    }.getOrDefault(0L)

    suspend fun currentReadiness(): OfflineModelReadiness {
        val prefs = preferences.preferencesFlow.first()
        val profile = OnDeviceModelPolicy.profileById(prefs.offlineModelProfileId)
        val telemetry = telemetryMonitor.capture()
        val fileExists = prefs.offlineModelPath.isNotBlank() && File(prefs.offlineModelPath).isFile
        return OnDeviceModelPolicy.evaluateReadiness(
            enabled = prefs.offlineModelEnabled,
            modelPath = if (fileExists) prefs.offlineModelPath else "",
            modelSizeBytes = if (fileExists) prefs.offlineModelSizeBytes else 0L,
            freeRamMb = telemetry.freeRamMb,
            freeStorageMb = freeStorageMb(),
            thermalState = telemetry.thermalState,
            minFreeRamMb = profile.minFreeRamMb,
        )
    }

    override suspend fun isAvailable(): Boolean = currentReadiness() == OfflineModelReadiness.READY

    override suspend fun generate(request: ModelRequest): ModelResponse = withContext(Dispatchers.IO) {
        val prefs = preferences.preferencesFlow.first()
        val readiness = currentReadiness()
        if (readiness != OfflineModelReadiness.READY) {
            throw IOException("On-device model unavailable: $readiness")
        }
        val prompt = buildPrompt(request)
        val inference = getOrCreateInference(prefs.offlineModelPath, request.maxTokens)
        val output = inference.generateResponse(prompt)?.trim().orEmpty()
        if (output.isEmpty()) {
            throw IOException("On-device model returned an empty response.")
        }
        ModelResponse(
            text = output,
            finishReason = "stop",
        )
    }

    override fun stream(request: ModelRequest): Flow<ModelToken> = flow {
        val response = generate(request)
        emit(ModelToken(delta = response.text, isDone = true))
    }

    override suspend fun capabilities(): ModelCapabilities {
        val prefs = preferences.preferencesFlow.first()
        val profile = OnDeviceModelPolicy.profileById(prefs.offlineModelProfileId)
        return ModelCapabilities(
            supportsStreaming = false,
            supportsStructuredJson = false,
            supportsToolCalling = false,
            supportsPersianWell = profile.supportsPersianWell,
            maxContextTokens = 1_024,
            estimatedRamMb = profile.minFreeRamMb.toInt(),
        )
    }

    suspend fun importModelFromUri(uri: Uri, rawDisplayName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = rawDisplayName.trim().substringAfterLast('/').substringAfterLast('\\')
            require(OnDeviceModelPolicy.isSafeModelName(safeName)) {
                "Unsupported file. Select a .task, .litertlm, or .bin model file."
            }
            val freeMb = freeStorageMb()
            require(freeMb >= OnDeviceModelPolicy.DEFAULT_STORAGE_HEADROOM_MB) {
                "Insufficient free storage (${freeMb} MB free)."
            }

            val dir = modelsDir()
            val target = File(dir, safeName)
            val tempFile = File(dir, "$safeName.part")
            if (tempFile.exists()) tempFile.delete()

            var copiedBytes = 0L
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output ->
                        val buffer = ByteArray(1024 * 64)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            copiedBytes += read
                            if (copiedBytes > OnDeviceModelPolicy.MAX_MODEL_BYTES) {
                                throw IOException("Model file exceeds 6 GB safety limit.")
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                } ?: throw IOException("Could not open selected model file.")

                if (copiedBytes <= 0L) {
                    throw IOException("Selected model file is empty.")
                }

                // Replace any previously imported model to avoid wasting storage.
                unload()
                dir.listFiles()?.forEach { existing ->
                    if (existing.absolutePath != tempFile.absolutePath && existing.isFile) {
                        existing.delete()
                    }
                }
                if (!tempFile.renameTo(target)) {
                    tempFile.copyTo(target, overwrite = true)
                    tempFile.delete()
                }
            } catch (e: Throwable) {
                if (tempFile.exists()) tempFile.delete()
                throw e
            }

            preferences.saveOfflineModel(
                path = target.absolutePath,
                name = safeName,
                sizeBytes = copiedBytes,
            )
            safeName
        }
    }

    suspend fun removeImportedModel(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            unload()
            modelsDir().listFiles()?.forEach { file ->
                if (file.isFile) file.delete()
            }
            preferences.clearOfflineModel()
        }
    }

    suspend fun benchmarkQuick(isPersian: Boolean): Result<LocalBenchmarkResult> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferences.preferencesFlow.first()
            val readiness = currentReadiness()
            check(readiness == OfflineModelReadiness.READY) {
                "Offline model is not ready ($readiness)."
            }
            val started = System.currentTimeMillis()
            val inference = getOrCreateInference(prefs.offlineModelPath, maxTokens = 96)
            val probe = if (isPersian) "در یک جمله کوتاه خودت را معرفی کن." else "Introduce yourself in one short sentence."
            val text = inference.generateResponse(probe)?.trim().orEmpty()
            val elapsedMs = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val approxTokens = (text.length / 4.0f).coerceAtLeast(1f)
            val tokPerSec = approxTokens / (elapsedMs / 1000.0f)
            LocalBenchmarkResult(
                latencyMs = elapsedMs,
                outputChars = text.length,
                estimatedTokensPerSec = tokPerSec,
            )
        }
    }

    override suspend fun unload() {
        mutex.withLock {
            runCatching { cachedInference?.close() }
            cachedInference = null
            cachedModelPath = null
        }
    }

    private suspend fun getOrCreateInference(modelPath: String, maxTokens: Int): LlmInference = mutex.withLock {
        val current = cachedInference
        if (current != null && cachedModelPath == modelPath) {
            return@withLock current
        }
        runCatching { current?.close() }
        val file = File(modelPath)
        if (!file.isFile) {
            throw IOException("Offline model file missing on disk.")
        }
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(maxTokens.coerceIn(128, 1_024))
            .build()
        val created = LlmInference.createFromOptions(context, options)
        cachedInference = created
        cachedModelPath = modelPath
        created
    }

    private fun buildPrompt(request: ModelRequest): String = buildString {
        if (request.systemPrompt.isNotBlank()) {
            append(request.systemPrompt.trim())
            append("\n\n")
        }
        val recent = request.turns.takeLast(4)
        for (turn in recent) {
            val prefix = if (turn.role == "assistant") "Icy: " else "User: "
            append(prefix)
            append(turn.text.trim())
            append("\n")
        }
        append("Icy: ")
    }

    private fun modelsDir(): File = File(context.filesDir, "models").apply {
        if (!exists()) mkdirs()
    }
}
