package com.jarvis.assistant.platform.security

import android.app.Activity
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * androidx.biometric gate protecting L3/L4 high-risk actions.
 * BIOMETRIC_STRONG or DEVICE_CREDENTIAL — never silently bypasses approval:
 * when the host cannot show a BiometricPrompt (not a FragmentActivity, or
 * strong auth unavailable), callers must present an explicit high-friction
 * confirmation dialog via [onFallbackRequired].
 */
object BiometricGate {

    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun isStrongAuthAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(
        activity: Activity,
        title: String,
        subtitle: String,
        cancelLabel: String,
        onAuthenticated: () -> Unit,
        onDenied: (String) -> Unit,
        onFallbackRequired: () -> Unit,
    ) {
        val host = activity as? FragmentActivity
        if (host == null || !isStrongAuthAvailable(host)) {
            onFallbackRequired()
            return
        }

        val executor = ContextCompat.getMainExecutor(host)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onAuthenticated()
            }

            override fun onAuthenticationFailed() {
                // Individual attempt rejected by the sensor; the system keeps the prompt up.
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    -> onDenied(errString.toString())
                    else -> onFallbackRequired()
                }
            }
        }

        try {
            BiometricPrompt(host, executor, callback).authenticate(promptInfo)
        } catch (_: IllegalArgumentException) {
            // e.g. a non-AppCompat host theme on some OEMs — never silently bypass.
            onFallbackRequired()
        }
    }
}
