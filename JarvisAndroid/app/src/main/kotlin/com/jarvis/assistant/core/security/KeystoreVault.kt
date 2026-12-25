package com.jarvis.assistant.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed Android Keystore wrapper for encrypting user-supplied cloud API keys.
 * Plaintext secrets must NEVER be stored in Room or DataStore.
 */
@Singleton
class KeystoreVault @Inject constructor() {
    private val keyStoreType = "AndroidKeyStore"
    private val cipherTransform = "AES/GCM/NoPadding"
    private val gcmTagBits = 128

    private fun getOrCreateKey(alias: String): SecretKey {
        val ks = KeyStore.getInstance(keyStoreType).apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, keyStoreType)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(alias: String, plaintext: String): String {
        val cipher = Cipher.getInstance(cipherTransform)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(alias))
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }

    fun decrypt(alias: String, payload: String): String {
        val parts = payload.split(":")
        require(parts.size == 2) { "Invalid encrypted payload format." }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(cipherTransform)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(alias), GCMParameterSpec(gcmTagBits, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }
}
