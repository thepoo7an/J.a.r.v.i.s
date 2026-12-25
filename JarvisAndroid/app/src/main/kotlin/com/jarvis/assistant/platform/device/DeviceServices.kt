package com.jarvis.assistant.platform.device

import android.accessibilityservice.AccessibilityService
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.data.ConsentLeaseManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Strictly opt-in AccessibilityService (disabled by default until explicit OS activation).
 * Double-gated by:
 * 1) Password field blocking (event.isPassword == true is always dropped).
 * 2) Time-limited ConsentLeaseManager lease + Emergency Kill Switch.
 */
@AndroidEntryPoint
class JarvisAccessibilityService : AccessibilityService() {
    @Inject lateinit var consentLeaseManager: ConsentLeaseManager

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.isPassword) return
        if (!consentLeaseManager.isActive(AndroidPermissionType.ACCESSIBILITY_SERVICE)) return
        // Read-only non-sensitive UI summaries are gated behind active lease only.
    }

    override fun onInterrupt() {
        // Cleanly release transient node references.
    }
}

/**
 * Strictly opt-in NotificationListenerService gated behind its time-limited lease.
 */
@AndroidEntryPoint
class JarvisNotificationListenerService : NotificationListenerService() {
    @Inject lateinit var consentLeaseManager: ConsentLeaseManager

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!consentLeaseManager.isActive(AndroidPermissionType.NOTIFICATION_LISTENER)) return
        // Route allowed non-sensitive summaries locally; never send to cloud without consent.
    }
}
