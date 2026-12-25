package com.jarvis.assistant.platform.device

import android.accessibilityservice.AccessibilityService
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent

/**
 * Strictly opt-in AccessibilityService (disabled by default until explicit user activation).
 * Never collects password fields and never executes L3/L4 actions without explicit approval.
 */
class JarvisAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.isPassword) return
        // Phase 4: expose read-only non-sensitive UI summary to AssistantOrchestrator when opted in.
    }

    override fun onInterrupt() {
        // Cleanly release transient node references.
    }
}

/**
 * Strictly opt-in NotificationListenerService for summarizing user-approved notifications.
 */
class JarvisNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // Phase 2+: route allowed non-sensitive summaries locally; never send to cloud without consent.
    }
}
