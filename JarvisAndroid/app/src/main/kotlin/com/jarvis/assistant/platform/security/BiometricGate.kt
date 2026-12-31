package com.jarvis.assistant.platform.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometric.BiometricManager
import android.hardware.biometric.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Native framework BiometricPrompt gate protecting L3/L4 high-risk actions.
 * Works directly with ComponentActivity (zero extra androidx.biometric dependency).
 * Never silently bypasses approval: when hardware auth is unavailable, callers must
 * present an explicit high-friction confirmation dialog.
 */
object BiometricGate {

    fun isStrongAuthAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            return bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        }
        val km = context.getSystemService(KeyguardManager::class.java) ?: return false
        return km.isDeviceSecure
    }

    fun authenticate(
        activity: Activity,
        title: String,
        subtitle: String,
        cancelLabel: String,
        onAuthenticated: () -> Unit,
        onDenied: (String) -> Unit,
        onFallbackRequired: () -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isStrongAuthAvailable(activity)) {
            onFallbackRequired()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val cancellationSignal = CancellationSignal()
        val builder = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        } else {
            builder.setNegativeButton(cancelLabel, executor) { _, _ ->
                onDenied("Biometric verification cancelled")
            }
        }

        runCatching {
            val prompt = builder.build()
            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onAuthenticated()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL
                        ) {
                            onFallbackRequired()
                        } else {
                            onDenied(errString?.toString() ?: "Authentication error ($errorCode)")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        // Framework handles retry feedback; do not terminate session prematurely.
                    }
                },
            )
        }.onFailure {
            onFallbackRequired()
        }
    }
}
