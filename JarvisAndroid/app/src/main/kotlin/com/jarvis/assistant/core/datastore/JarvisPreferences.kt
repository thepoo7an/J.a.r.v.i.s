package com.jarvis.assistant.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jarvis.assistant.core.domain.OnDeviceModelPolicy
import com.jarvis.assistant.core.domain.PersonaPolicy
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.AssistantTone
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.core.security.KeystoreVault
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_preferences")

data class UserPreferences(
    val routerMode: RouterMode = RouterMode.AUTO,
    val locale: AppLocale = AppLocale.PERSIAN,
    val memoryCaptureEnabled: Boolean = true,
    val cloudConsentForSensitive: Boolean = false,
    val l2AutoConfirm: Boolean = false,
    val geminiModelId: String = JarvisPreferences.DEFAULT_GEMINI_MODEL,
    val hasGeminiApiKey: Boolean = false,
    val geminiBackendUrl: String = "",
    val biometricGateEnabled: Boolean = true,
    val assistantTone: AssistantTone = AssistantTone.CONCISE,
    val ttsSpeechRate: Float = 1.0f,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = PersonaPolicy.DEFAULT_QUIET_START_HOUR,
    val quietEndHour: Int = PersonaPolicy.DEFAULT_QUIET_END_HOUR,
    val offlineModelEnabled: Boolean = true,
    val offlineModelPath: String = "",
    val offlineModelName: String = "",
    val offlineModelSizeBytes: Long = 0L,
    val offlineModelProfileId: String = OnDeviceModelPolicy.DEFAULT_PROFILE_ID,
    /** In-app update check against public GitHub Releases (anonymous, read-only). */
    val autoUpdateCheckEnabled: Boolean = true,
    val updateDismissedTag: String? = null,
    val updateLastCheckMs: Long = 0L,
)

@Singleton
class JarvisPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keystoreVault: KeystoreVault,
) {
    private object Keys {
        val ROUTER_MODE = stringPreferencesKey("router_mode")
        val LOCALE = stringPreferencesKey("locale")
        val MEMORY_CAPTURE = booleanPreferencesKey("memory_capture_enabled")
        val CLOUD_CONSENT = booleanPreferencesKey("cloud_consent_sensitive")
        val L2_AUTO_CONFIRM = booleanPreferencesKey("l2_auto_confirm")
        val GEMINI_MODEL_ID = stringPreferencesKey("gemini_model_id")
        val GEMINI_API_KEY_ENC = stringPreferencesKey("gemini_api_key_enc")
        val GEMINI_BACKEND_URL = stringPreferencesKey("gemini_backend_url")
        val BIOMETRIC_GATE_ENABLED = booleanPreferencesKey("biometric_gate_enabled")
        val ASSISTANT_TONE = stringPreferencesKey("assistant_tone")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val OFFLINE_MODEL_ENABLED = booleanPreferencesKey("offline_model_enabled")
        val OFFLINE_MODEL_PATH = stringPreferencesKey("offline_model_path")
        val OFFLINE_MODEL_NAME = stringPreferencesKey("offline_model_name")
        val OFFLINE_MODEL_SIZE_BYTES = longPreferencesKey("offline_model_size_bytes")
        val OFFLINE_MODEL_PROFILE_ID = stringPreferencesKey("offline_model_profile_id")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("update_auto_check_enabled")
        val UPDATE_DISMISSED = stringPreferencesKey("update_dismissed_tag")
        val UPDATE_LAST_CHECK = longPreferencesKey("update_last_check_ms")
    }

    val preferencesFlow: Flow<UserPreferences> = context.jarvisDataStore.data.map { prefs ->
        UserPreferences(
            routerMode = runCatching {
                RouterMode.valueOf(prefs[Keys.ROUTER_MODE] ?: RouterMode.AUTO.name)
            }.getOrDefault(RouterMode.AUTO),
            locale = runCatching {
                AppLocale.valueOf(prefs[Keys.LOCALE] ?: AppLocale.PERSIAN.name)
            }.getOrDefault(AppLocale.PERSIAN),
            memoryCaptureEnabled = prefs[Keys.MEMORY_CAPTURE] ?: true,
            cloudConsentForSensitive = prefs[Keys.CLOUD_CONSENT] ?: false,
            l2AutoConfirm = prefs[Keys.L2_AUTO_CONFIRM] ?: false,
            geminiModelId = prefs[Keys.GEMINI_MODEL_ID]?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_GEMINI_MODEL,
            hasGeminiApiKey = !prefs[Keys.GEMINI_API_KEY_ENC].isNullOrBlank(),
            geminiBackendUrl = prefs[Keys.GEMINI_BACKEND_URL].orEmpty(),
            biometricGateEnabled = prefs[Keys.BIOMETRIC_GATE_ENABLED] ?: true,
            assistantTone = runCatching {
                AssistantTone.valueOf(prefs[Keys.ASSISTANT_TONE] ?: AssistantTone.CONCISE.name)
            }.getOrDefault(AssistantTone.CONCISE),
            ttsSpeechRate = PersonaPolicy.clampTtsRate(prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f),
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartHour = PersonaPolicy.normalizeHour(prefs[Keys.QUIET_START_HOUR] ?: PersonaPolicy.DEFAULT_QUIET_START_HOUR),
            quietEndHour = PersonaPolicy.normalizeHour(prefs[Keys.QUIET_END_HOUR] ?: PersonaPolicy.DEFAULT_QUIET_END_HOUR),
            offlineModelEnabled = prefs[Keys.OFFLINE_MODEL_ENABLED] ?: true,
            offlineModelPath = prefs[Keys.OFFLINE_MODEL_PATH].orEmpty(),
            offlineModelName = prefs[Keys.OFFLINE_MODEL_NAME].orEmpty(),
            offlineModelSizeBytes = prefs[Keys.OFFLINE_MODEL_SIZE_BYTES] ?: 0L,
            offlineModelProfileId = prefs[Keys.OFFLINE_MODEL_PROFILE_ID]?.takeIf { it.isNotBlank() }
                ?: OnDeviceModelPolicy.DEFAULT_PROFILE_ID,
            autoUpdateCheckEnabled = prefs[Keys.AUTO_UPDATE_CHECK] ?: true,
            updateDismissedTag = prefs[Keys.UPDATE_DISMISSED],
            updateLastCheckMs = prefs[Keys.UPDATE_LAST_CHECK] ?: 0L,
        )
    }

    suspend fun setRouterMode(mode: RouterMode) {
        context.jarvisDataStore.edit { it[Keys.ROUTER_MODE] = mode.name }
    }

    suspend fun setLocale(locale: AppLocale) {
        context.jarvisDataStore.edit { it[Keys.LOCALE] = locale.name }
    }

    suspend fun setMemoryCaptureEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.MEMORY_CAPTURE] = enabled }
    }

    suspend fun setL2AutoConfirm(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.L2_AUTO_CONFIRM] = enabled }
    }

    suspend fun setCloudConsentForSensitive(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CLOUD_CONSENT] = enabled }
    }

    suspend fun setBiometricGateEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BIOMETRIC_GATE_ENABLED] = enabled }
    }

    suspend fun setAssistantTone(tone: AssistantTone) {
        context.jarvisDataStore.edit { it[Keys.ASSISTANT_TONE] = tone.name }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.TTS_SPEECH_RATE] = PersonaPolicy.clampTtsRate(rate) }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.QUIET_HOURS_ENABLED] = enabled }
    }

    suspend fun setQuietHoursWindow(startHour: Int, endHour: Int) {
        context.jarvisDataStore.edit {
            it[Keys.QUIET_START_HOUR] = PersonaPolicy.normalizeHour(startHour)
            it[Keys.QUIET_END_HOUR] = PersonaPolicy.normalizeHour(endHour)
        }
    }

    suspend fun setOfflineModelEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.OFFLINE_MODEL_ENABLED] = enabled }
    }

    suspend fun setOfflineModelProfileId(profileId: String) {
        val valid = OnDeviceModelPolicy.profileById(profileId).id
        context.jarvisDataStore.edit { it[Keys.OFFLINE_MODEL_PROFILE_ID] = valid }
    }

    suspend fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_UPDATE_CHECK] = enabled }
    }

    suspend fun setUpdateDismissedTag(tag: String?) {
        context.jarvisDataStore.edit { prefs ->
            if (tag == null) prefs.remove(Keys.UPDATE_DISMISSED) else prefs[Keys.UPDATE_DISMISSED] = tag
        }
    }

    suspend fun setUpdateLastCheckMs(epochMs: Long) {
        context.jarvisDataStore.edit { it[Keys.UPDATE_LAST_CHECK] = epochMs }
    }

    suspend fun saveOfflineModel(path: String, name: String, sizeBytes: Long) {
        context.jarvisDataStore.edit {
            it[Keys.OFFLINE_MODEL_PATH] = path
            it[Keys.OFFLINE_MODEL_NAME] = name
            it[Keys.OFFLINE_MODEL_SIZE_BYTES] = sizeBytes
            it[Keys.OFFLINE_MODEL_ENABLED] = true
        }
    }

    suspend fun clearOfflineModel() {
        context.jarvisDataStore.edit {
            it.remove(Keys.OFFLINE_MODEL_PATH)
            it.remove(Keys.OFFLINE_MODEL_NAME)
            it.remove(Keys.OFFLINE_MODEL_SIZE_BYTES)
        }
    }

    suspend fun setGeminiModelId(modelId: String) {
        val cleaned = modelId.trim().ifEmpty { DEFAULT_GEMINI_MODEL }
        context.jarvisDataStore.edit { it[Keys.GEMINI_MODEL_ID] = cleaned }
    }

    suspend fun setGeminiBackendUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        if (cleaned.isNotEmpty() && !cleaned.startsWith("https://") && !cleaned.startsWith("http://")) {
            return
        }
        context.jarvisDataStore.edit {
            if (cleaned.isEmpty()) it.remove(Keys.GEMINI_BACKEND_URL)
            else it[Keys.GEMINI_BACKEND_URL] = cleaned
        }
    }

    /**
     * Encrypts the user's BYOM Gemini API key inside hardware-backed Android Keystore (AES-256-GCM).
     * Plaintext secrets are never persisted in DataStore or Room.
     */
    suspend fun saveGeminiApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        val encrypted = keystoreVault.encrypt(GEMINI_KEY_ALIAS, trimmed)
        context.jarvisDataStore.edit { it[Keys.GEMINI_API_KEY_ENC] = encrypted }
    }

    suspend fun getDecryptedGeminiApiKey(): String? {
        val encrypted = context.jarvisDataStore.data.first()[Keys.GEMINI_API_KEY_ENC]
        if (encrypted.isNullOrBlank()) return null
        return runCatching { keystoreVault.decrypt(GEMINI_KEY_ALIAS, encrypted) }.getOrNull()
    }

    suspend fun clearGeminiApiKey() {
        context.jarvisDataStore.edit { it.remove(Keys.GEMINI_API_KEY_ENC) }
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-helium"
        const val GEMINI_KEY_ALIAS = "jarvis_gemini_byom_key"
    }
}
