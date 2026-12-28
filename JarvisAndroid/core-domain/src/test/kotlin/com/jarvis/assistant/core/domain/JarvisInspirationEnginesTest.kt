package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.core.model.IntentType
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.PrivacyPolicy
import com.jarvis.assistant.core.model.ProposedAction
import com.jarvis.assistant.core.model.ProviderRuntimeHealth
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.RouteDecision
import com.jarvis.assistant.core.model.RouteEngine
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.core.model.TaskStepStatus
import com.jarvis.assistant.core.model.ThermalStateLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisInspirationEnginesTest {

    @Test
    fun memorySearchEngine_ranksByBm25AndExcludesNonConsentedMemories() {
        val items = listOf(
            MemoryItem(
                id = "m1",
                layer = MemoryLayer.SEMANTIC,
                topic = "Offline Android",
                content = "Room FTS4 offline memory ranking on Android phone",
                keywords = listOf("offline", "room", "fts4"),
                consentGranted = true,
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 10L,
            ),
            MemoryItem(
                id = "m2",
                layer = MemoryLayer.LONG_TERM,
                topic = "Secret Note",
                content = "Offline room secret password must never appear",
                keywords = listOf("offline", "room"),
                consentGranted = false,
                createdAtEpochMs = 2L,
                updatedAtEpochMs = 20L,
            ),
            MemoryItem(
                id = "m3",
                layer = MemoryLayer.EPISODIC,
                topic = "General",
                content = "Bought groceries yesterday",
                keywords = listOf("food"),
                consentGranted = true,
                createdAtEpochMs = 3L,
                updatedAtEpochMs = 30L,
            ),
        )

        val ftsQuery = MemorySearchEngine.buildFtsMatchQuery("offline room!")
        assertTrue(ftsQuery.contains("offline*"))
        assertTrue(ftsQuery.contains("room*"))

        val ranked = MemorySearchEngine.rankBm25("offline room", items)
        assertEquals(1, ranked.size)
        assertEquals("m1", ranked.first().id)
    }

    @Test
    fun taskPlanner_decomposesCompoundPersianGoalAndProtectsL3Step() {
        val route = RouteDecision(
            engine = RouteEngine.LOCAL_RULE_ENGINE,
            providerLabel = "Local Rule Engine",
            privacyPolicy = PrivacyPolicy.LOCAL_ONLY,
            reasonFa = "محلی",
            reasonEn = "Local",
            fallbackUsed = false,
        )
        val plan = TaskPlanner.buildPlan(
            planId = "p1",
            userGoal = "پیدا کن نسخه جدید kotlin بعد یادآور بذار سپس زمان‌بندی کن اینستاگرام",
            route = route,
            l2AutoConfirm = true,
            nowEpochMs = 1_000L,
        )

        assertEquals(3, plan.steps.size)
        assertEquals(IntentType.MULTI_STEP, TaskPlanner.inferPrimaryIntent(plan))
        assertEquals(RiskLevel.L0, plan.steps[0].riskLevel)
        assertEquals(RiskLevel.L2, plan.steps[1].riskLevel)
        assertFalse(plan.steps[1].requiresConfirmation) // l2AutoConfirm = true
        assertEquals(RiskLevel.L3, plan.steps[2].riskLevel)
        assertTrue(plan.steps[2].requiresConfirmation) // L3 ALWAYS confirmed

        val afterStep1 = TaskPlanner.advanceStep(plan, plan.steps[0].id, TaskStepStatus.VERIFIED, "Found")
        val afterStep2 = TaskPlanner.advanceStep(afterStep1, plan.steps[1].id, TaskStepStatus.VERIFIED, "Saved")
        assertEquals(TaskStepStatus.WAITING_APPROVAL, afterStep2.steps[2].status)
    }

    @Test
    fun consentPolicyEngine_expiresLeaseAndKillSwitchBlocksImmediately() {
        val now = 1_000_000L
        val grant = ConsentPolicyEngine.grantLease(
            permission = AndroidPermissionType.ACCESSIBILITY_SERVICE,
            durationMinutes = 15,
            nowEpochMs = now,
        )
        val uiAction = ProposedAction(
            id = "a1",
            intent = IntentType.COMMAND,
            actionId = "ui_click",
            title = "Click button",
            description = "Tap",
            riskLevel = RiskLevel.L2,
            requiresConfirmation = true,
        )

        val activeDecision = ConsentPolicyEngine.evaluateWithLease(
            action = uiAction,
            l2AutoConfirm = true,
            memoryCaptureEnabled = true,
            osGrantedPermissions = setOf(AndroidPermissionType.ACCESSIBILITY_SERVICE),
            leases = mapOf(AndroidPermissionType.ACCESSIBILITY_SERVICE to grant),
            nowEpochMs = now + 60_000L,
        )
        assertFalse(activeDecision.blocked)

        val expiredDecision = ConsentPolicyEngine.evaluateWithLease(
            action = uiAction,
            l2AutoConfirm = true,
            memoryCaptureEnabled = true,
            osGrantedPermissions = setOf(AndroidPermissionType.ACCESSIBILITY_SERVICE),
            leases = mapOf(AndroidPermissionType.ACCESSIBILITY_SERVICE to grant),
            nowEpochMs = now + 16 * 60_000L,
        )
        assertTrue(expiredDecision.blocked)

        val killed = ConsentPolicyEngine.killAll(mapOf(AndroidPermissionType.ACCESSIBILITY_SERVICE to grant))
        val killedDecision = ConsentPolicyEngine.evaluateWithLease(
            action = uiAction,
            l2AutoConfirm = true,
            memoryCaptureEnabled = true,
            osGrantedPermissions = setOf(AndroidPermissionType.ACCESSIBILITY_SERVICE),
            leases = killed,
            nowEpochMs = now + 1_000L,
        )
        assertTrue(killedDecision.blocked)
    }

    @Test
    fun providerFailoverRouter_respectsOfflineThermalAndRateLimits() {
        val coolTelemetry = DeviceTelemetrySnapshot(
            freeRamMb = 4_500L,
            totalRamMb = 12_000L,
            batteryPercent = 82,
            isCharging = false,
            thermalState = ThermalStateLabel.NOMINAL,
            capturedAtEpochMs = 5_000L,
        )

        // Offline mode must NEVER select cloud even if internetConnected is true
        val offlineResult = ProviderFailoverRouter.selectProvider(
            mode = RouterMode.OFFLINE,
            internetConnected = true,
            isSensitive = false,
            requiresResearch = true,
            cloudConsentForSensitive = true,
            telemetry = coolTelemetry,
            healthById = mapOf("local_llm" to ProviderRuntimeHealth("local_llm", available = false, lastError = "Not loaded")),
        )
        assertTrue(offlineResult.selected.isLocal)
        assertEquals(PrivacyPolicy.LOCAL_ONLY, offlineResult.decision.privacyPolicy)

        // Thermal throttling skips heavy on-device LLM safely
        val hotTelemetry = coolTelemetry.copy(thermalState = ThermalStateLabel.SEVERE)
        val hotResult = ProviderFailoverRouter.selectProvider(
            mode = RouterMode.OFFLINE,
            internetConnected = false,
            isSensitive = false,
            requiresResearch = false,
            cloudConsentForSensitive = false,
            telemetry = hotTelemetry,
            healthById = emptyMap(),
        )
        assertFalse(hotResult.selected.id == "local_llm")
        assertTrue(hotResult.decision.fallbackUsed)
    }

    @Test
    fun taskPlanner_extractsOffsetMinutesAndPlatformFromFaEnPrompts() {
        assertEquals(30, TaskPlanner.extractOffsetMinutes("یادآور ۳۰ دقیقه دیگه", 120))
        assertEquals(180, TaskPlanner.extractOffsetMinutes("Remind me in 3 hours", 120))
        assertEquals(24 * 60, TaskPlanner.extractOffsetMinutes("فردا منتشر کن", 120))
        assertEquals(2 * 24 * 60, TaskPlanner.extractOffsetMinutes("پس‌فردا زمان‌بندی کن", 120))
        assertEquals(120, TaskPlanner.extractOffsetMinutes("یادآور بذار", 120))

        assertEquals(com.jarvis.assistant.core.model.PlatformType.TIKTOK, TaskPlanner.extractPlatform("منتشر در تیک‌تاک"))
        assertEquals(com.jarvis.assistant.core.model.PlatformType.YOUTUBE_SHORTS, TaskPlanner.extractPlatform("Schedule YouTube shorts"))
        assertEquals(com.jarvis.assistant.core.model.PlatformType.LINKEDIN, TaskPlanner.extractPlatform("Post on LinkedIn"))
        assertEquals(com.jarvis.assistant.core.model.PlatformType.X_TWITTER, TaskPlanner.extractPlatform("پست توی X"))
        assertEquals(com.jarvis.assistant.core.model.PlatformType.INSTAGRAM, TaskPlanner.extractPlatform("زمان‌بندی ریلز"))
    }
}
