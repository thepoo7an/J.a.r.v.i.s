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
}
