package com.jarvis.assistant.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.RouterMode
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
    /** Non-secret BYOM configuration (keys themselves are stored encrypted via Keystore). */
    val cloudProvider: String = "gemini",
    val geminiModel: String = "gemini-2.5-flash",
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    /** Nightly "read my day back" routine at 23:00 — posts a notification only, never speaks without user action. */
    val nightlyBriefEnabled: Boolean = false,
    /** «امروز چه خبر؟» — city + coordinates for the offline sunset calculation (default: Tehran). */
    val dailyCity: String = "تهران",
    val dailySunsetLat: Double = 35.6892,
    val dailySunsetLng: Double = 51.3890,
)

@Singleton
class JarvisPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ROUTER_MODE = stringPreferencesKey("router_mode")
        val LOCALE = stringPreferencesKey("locale")
        val MEMORY_CAPTURE = booleanPreferencesKey("memory_capture_enabled")
        val CLOUD_CONSENT = booleanPreferencesKey("cloud_consent_sensitive")
        val L2_AUTO_CONFIRM = booleanPreferencesKey("l2_auto_confirm")
        val CLOUD_PROVIDER = stringPreferencesKey("cloud_provider")
        val GEMINI_MODEL = stringPreferencesKey("cloud_gemini_model")
        val OPENAI_BASE_URL = stringPreferencesKey("cloud_openai_base_url")
        val OPENAI_MODEL = stringPreferencesKey("cloud_openai_model")
        val NIGHTLY_BRIEF = booleanPreferencesKey("routine_nightly_brief")
        val DAILY_CITY = stringPreferencesKey("daily_city")
        val DAILY_SUNSET_LAT = stringPreferencesKey("daily_sunset_lat")
        val DAILY_SUNSET_LNG = stringPreferencesKey("daily_sunset_lng")
    }

    private fun cipherKey(slot: String) = stringPreferencesKey("cloud_cipher_$slot")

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
            cloudProvider = prefs[Keys.CLOUD_PROVIDER] ?: "gemini",
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-2.5-flash",
            openAiBaseUrl = prefs[Keys.OPENAI_BASE_URL] ?: "https://api.openai.com/v1",
            openAiModel = prefs[Keys.OPENAI_MODEL] ?: "gpt-4o-mini",
            nightlyBriefEnabled = prefs[Keys.NIGHTLY_BRIEF] ?: false,
            dailyCity = prefs[Keys.DAILY_CITY] ?: "تهران",
            dailySunsetLat = prefs[Keys.DAILY_SUNSET_LAT]?.toDoubleOrNull() ?: 35.6892,
            dailySunsetLng = prefs[Keys.DAILY_SUNSET_LNG]?.toDoubleOrNull() ?: 51.3890,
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

    suspend fun setNightlyBriefEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.NIGHTLY_BRIEF] = enabled }
    }

    suspend fun setDailySunsetLocation(city: String, latitude: Double, longitude: Double) {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.DAILY_CITY] = city.trim().take(40)
            prefs[Keys.DAILY_SUNSET_LAT] = latitude.toString()
            prefs[Keys.DAILY_SUNSET_LNG] = longitude.toString()
        }
    }

    suspend fun setCloudProvider(provider: String) {
        context.jarvisDataStore.edit { it[Keys.CLOUD_PROVIDER] = provider }
    }

    suspend fun setGeminiModel(model: String) {
        context.jarvisDataStore.edit { it[Keys.GEMINI_MODEL] = model }
    }

    suspend fun setOpenAiBaseUrl(baseUrl: String) {
        context.jarvisDataStore.edit { it[Keys.OPENAI_BASE_URL] = baseUrl }
    }

    suspend fun setOpenAiModel(model: String) {
        context.jarvisDataStore.edit { it[Keys.OPENAI_MODEL] = model }
    }

    /**
     * Ciphertext of a cloud API key, or null when none is stored.
     * The plaintext key and the AES-256-GCM key material never leave the Android Keystore.
     */
    suspend fun getCloudCipher(slot: String): String? =
        context.jarvisDataStore.data.first()[cipherKey(slot)]

    suspend fun setCloudCipher(slot: String, cipher: String?) {
        context.jarvisDataStore.edit { prefs ->
            val key = cipherKey(slot)
            if (cipher == null) {
                prefs.remove(key)
            } else {
                prefs[key] = cipher
            }
        }
    }
}
