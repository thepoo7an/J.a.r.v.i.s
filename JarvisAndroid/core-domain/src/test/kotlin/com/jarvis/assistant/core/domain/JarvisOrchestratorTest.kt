package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.IntentType
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.PrivacyPolicy
import com.jarvis.assistant.core.model.ProposedAction
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.RouteEngine
import com.jarvis.assistant.core.model.RouterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisOrchestratorTest {

    @Test
    fun detectLanguage_distinguishesPersianAndEnglish() {
        assertEquals(AppLocale.PERSIAN, JarvisOrchestrator.detectLanguage("فردا ساعت ۹ یادآوری کن"))
        assertEquals(AppLocale.ENGLISH, JarvisOrchestrator.detectLanguage("Open Instagram"))
    }

    @Test
    fun normalizeDigits_convertsPersianAndArabicIndicDigits() {
        assertEquals("09:30", JarvisOrchestrator.normalizeDigits("۰۹:۳۰"))
    }

    @Test
    fun l2AutoConfirm_neverBypassesL3OrL4EvenWhenSpoofed() {
        val l2Allowed = JarvisOrchestrator.evaluateAuthorization(
            ProposedAction("1", IntentType.REMINDER, "create_reminder", "Remind", "", RiskLevel.L2, true),
            AuthorizationSettings(l2AutoConfirm = true, memoryCaptureEnabled = true),
        )
        assertTrue(l2Allowed.allowedToExecuteImmediately)
        assertFalse(l2Allowed.requiresConfirmation)

        val l3Spoofed = JarvisOrchestrator.evaluateAuthorization(
            ProposedAction("2", IntentType.PUBLISH, "schedule_publish", "Publish", "", RiskLevel.L2, false),
            AuthorizationSettings(l2AutoConfirm = true, memoryCaptureEnabled = true),
        )
        assertEquals(RiskLevel.L3, l3Spoofed.authoritativeRiskLevel)
        assertFalse(l3Spoofed.allowedToExecuteImmediately)
        assertTrue(l3Spoofed.requiresConfirmation)

        val l4Spoofed = JarvisOrchestrator.evaluateAuthorization(
            ProposedAction("3", IntentType.COMMAND, "payment_action", "Pay", "", RiskLevel.L1, false),
            AuthorizationSettings(l2AutoConfirm = true, memoryCaptureEnabled = true),
        )
        assertEquals(RiskLevel.L4, l4Spoofed.authoritativeRiskLevel)
        assertFalse(l4Spoofed.allowedToExecuteImmediately)
        assertTrue(l4Spoofed.requiresConfirmation)
    }

    @Test
    fun memoryCaptureDisabled_blocksSaveMemory() {
        val decision = JarvisOrchestrator.evaluateAuthorization(
            ProposedAction("m", IntentType.MEMORY, "save_memory", "Remember", "", RiskLevel.L2, true),
            AuthorizationSettings(l2AutoConfirm = true, memoryCaptureEnabled = false),
        )
        assertTrue(decision.blocked)
        assertFalse(decision.allowedToExecuteImmediately)
    }

    @Test
    fun uiClick_blockedWithoutAccessibilityPermission() {
        val decision = JarvisOrchestrator.evaluateAuthorization(
            ProposedAction("u", IntentType.COMMAND, "ui_click", "Click", "", RiskLevel.L2, true),
            AuthorizationSettings(l2AutoConfirm = true, memoryCaptureEnabled = true, grantedPermissions = emptySet()),
        )
        assertTrue(decision.blocked)

        val withPerm = JarvisOrchestrator.evaluateAuthorization(
            ProposedAction("u", IntentType.COMMAND, "ui_click", "Click", "", RiskLevel.L2, true),
            AuthorizationSettings(
                l2AutoConfirm = true,
                memoryCaptureEnabled = true,
                grantedPermissions = setOf(AndroidPermissionType.ACCESSIBILITY_SERVICE),
            ),
        )
        assertFalse(withPerm.blocked)
    }

    @Test
    fun offlineMode_neverRoutesToCloud() {
        val route = JarvisOrchestrator.resolveRoute(
            RoutingContext(
                mode = RouterMode.OFFLINE,
                internetConnected = true,
                localModelAvailable = true,
                freeRamGb = 6.0,
                cloudConsentForSensitive = true,
                parsed = ParsedIntent(IntentType.RESEARCH, AppLocale.ENGLISH, false, true, "complex"),
            ),
        )
        assertEquals(PrivacyPolicy.LOCAL_ONLY, route.privacyPolicy)
        assertEquals(RouteEngine.LOCAL_LLM, route.engine)
    }

    @Test
    fun retrieveConsentedMemories_excludesNonConsentedItems() {
        val memories = listOf(
            MemoryItem("1", MemoryLayer.SEMANTIC, "Publish", "Offline schedule", listOf("publish"), true, 0L, 0L),
            MemoryItem("2", MemoryLayer.LONG_TERM, "Secret", "Publish secret token", listOf("publish"), false, 0L, 0L),
        )
        val result = JarvisOrchestrator.retrieveConsentedMemories("publish", memories, limit = 3)
        assertEquals(1, result.size)
        assertEquals("1", result.first().id)
    }
}
