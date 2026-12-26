package com.jarvis.assistant.core.security

import com.jarvis.assistant.core.datastore.JarvisPreferences
import javax.inject.Inject
import javax.inject.Singleton

/** Cloud BYOM provider slot — which cloud key the user wants to use. */
enum class CloudProviderSlot {
    GEMINI,
    OPENAI_COMPAT,
}

/**
 * Stores user-supplied cloud API keys.
 *
 * Design: the AES-256-GCM key material lives inside the Android Keystore
 * (hardware-backed where available) via [KeystoreVault]; only the *ciphertext*
 * is persisted in DataStore. Plaintext keys are never written to Room,
 * DataStore, logs, or any file. [hasKey] lets UI render "key saved (hidden)"
 * without decrypting.
 */
@Singleton
class ProviderKeyStore @Inject constructor(
    private val vault: KeystoreVault,
    private val preferences: JarvisPreferences,
) {
    private fun aesAlias(slot: CloudProviderSlot): String =
        "jarvis_cloud_key_${slot.name.lowercase()}"

    suspend fun hasKey(slot: CloudProviderSlot): Boolean =
        preferences.getCloudCipher(slot.name.lowercase()) != null

    suspend fun getKey(slot: CloudProviderSlot): String? {
        val cipher = preferences.getCloudCipher(slot.name.lowercase()) ?: return null
        return runCatching { vault.decrypt(aesAlias(slot), cipher) }.getOrNull()
    }

    suspend fun saveKey(slot: CloudProviderSlot, plaintext: String) {
        val trimmed = plaintext.trim()
        require(trimmed.isNotEmpty()) { "API key must not be blank" }
        val cipher = vault.encrypt(aesAlias(slot), trimmed)
        preferences.setCloudCipher(slot.name.lowercase(), cipher)
    }

    suspend fun clearKey(slot: CloudProviderSlot) {
        preferences.setCloudCipher(slot.name.lowercase(), null)
    }
}
