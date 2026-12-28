package com.jarvis.assistant.platform.device

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.jarvis.assistant.core.model.AndroidPermissionType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queries real Android OS permission and network state so authorization gates
 * never rely on stale or simulated in-memory flags.
 */
@Singleton
class OsPermissionChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun getGrantedPermissions(): Set<AndroidPermissionType> = buildSet {
        if (isNotificationsGranted()) add(AndroidPermissionType.NOTIFICATIONS)
        if (isRuntimeGranted(Manifest.permission.RECORD_AUDIO)) add(AndroidPermissionType.RECORD_AUDIO)
        if (isRuntimeGranted(Manifest.permission.CAMERA)) add(AndroidPermissionType.CAMERA)
        if (isExactAlarmAllowed()) add(AndroidPermissionType.EXACT_ALARM)
        if (isAccessibilityServiceEnabled()) add(AndroidPermissionType.ACCESSIBILITY_SERVICE)
        if (isNotificationListenerEnabled()) add(AndroidPermissionType.NOTIFICATION_LISTENER)
    }

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun isRuntimeGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun isNotificationsGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isRuntimeGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

    private fun isExactAlarmAllowed(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.canScheduleExactAlarms() == true
        } else {
            true
        }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val expected = ComponentName(context, JarvisNotificationListenerService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}
