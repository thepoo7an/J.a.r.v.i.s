package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.ThermalStateLabel
import java.util.Locale

data class OfflineModelProfile(
    val id: String,
    val displayName: String,
    val fileNameHint: String,
    val approxSizeMb: Long,
    val minFreeRamMb: Long,
    val minFreeStorageMb: Long,
    val supportsPersianWell: Boolean,
)

enum class OfflineModelReadiness {
    NOT_INSTALLED,
    DISABLED,
    LOW_RAM,
    LOW_STORAGE,
    THERMAL_THROTTLED,
    READY,
}

/**
 * Pure Kotlin validation and hardware-safety policy for optional on-device
 * LiteRT-LM / MediaPipe models. No model weights are bundled inside the APK.
 */
object OnDeviceModelPolicy {
    const val DEFAULT_PROFILE_ID = "qwen25_1_5b_int4"
    const val DEFAULT_MIN_FREE_RAM_MB = 2_200L
    const val DEFAULT_STORAGE_HEADROOM_MB = 300L
    const val MAX_MODEL_BYTES = 6L * 1024L * 1024L * 1024L // 6 GB hard safety cap

    val ALLOWED_MODEL_EXTENSIONS: Set<String> = setOf("task", "litertlm", "bin")

    val RECOMMENDED_PROFILES: List<OfflineModelProfile> = listOf(
        OfflineModelProfile(
            id = "gemma3_1b_int4",
            displayName = "Gemma 3 1B (INT4)",
            fileNameHint = "gemma3-1b-it-int4.task",
            approxSizeMb = 550L,
            minFreeRamMb = 2_200L,
            minFreeStorageMb = 900L,
            supportsPersianWell = false,
        ),
        OfflineModelProfile(
            id = "qwen25_1_5b_int4",
            displayName = "Qwen 2.5 1.5B (INT4)",
            fileNameHint = "qwen2.5-1.5b-instruct-int4.task",
            approxSizeMb = 950L,
            minFreeRamMb = 2_800L,
            minFreeStorageMb = 1_400L,
            supportsPersianWell = true,
        ),
        OfflineModelProfile(
            id = "gemma3n_e2b_litert",
            displayName = "Gemma 3n E2B (LiteRT)",
            fileNameHint = "gemma-3n-E2B-it-int4.litertlm",
            approxSizeMb = 1_450L,
            minFreeRamMb = 3_600L,
            minFreeStorageMb = 2_100L,
            supportsPersianWell = true,
        ),
    )

    fun profileById(id: String?): OfflineModelProfile =
        RECOMMENDED_PROFILES.firstOrNull { it.id == id } ?: RECOMMENDED_PROFILES.first { it.id == DEFAULT_PROFILE_ID }

    fun extractExtension(fileName: String): String {
        val clean = fileName.trim().substringAfterLast('/').substringAfterLast('\\')
        val dot = clean.lastIndexOf('.')
        if (dot <= 0 || dot == clean.length - 1) return ""
        return clean.substring(dot + 1).lowercase(Locale.ROOT)
    }

    fun isSupportedModelFile(fileName: String): Boolean =
        extractExtension(fileName) in ALLOWED_MODEL_EXTENSIONS

    fun isSafeModelName(fileName: String): Boolean {
        val base = fileName.trim()
        if (base.isEmpty() || base.length > 160) return false
        if (base.contains("..") || base.contains('/') || base.contains('\\')) return false
        return isSupportedModelFile(base)
    }

    fun evaluateReadiness(
        enabled: Boolean,
        modelPath: String,
        modelSizeBytes: Long,
        freeRamMb: Long,
        freeStorageMb: Long,
        thermalState: ThermalStateLabel,
        minFreeRamMb: Long = DEFAULT_MIN_FREE_RAM_MB,
    ): OfflineModelReadiness {
        if (modelPath.isBlank() || modelSizeBytes <= 0L) return OfflineModelReadiness.NOT_INSTALLED
        if (!enabled) return OfflineModelReadiness.DISABLED
        if (thermalState == ThermalStateLabel.SEVERE || thermalState == ThermalStateLabel.CRITICAL) {
            return OfflineModelReadiness.THERMAL_THROTTLED
        }
        if (freeRamMb < minFreeRamMb) return OfflineModelReadiness.LOW_RAM
        val requiredFreeMb = DEFAULT_STORAGE_HEADROOM_MB
        if (freeStorageMb < requiredFreeMb) return OfflineModelReadiness.LOW_STORAGE
        return OfflineModelReadiness.READY
    }

    fun formatBytesCompact(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }
}
