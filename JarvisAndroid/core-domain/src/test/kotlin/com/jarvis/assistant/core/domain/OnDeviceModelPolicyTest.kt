package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.ThermalStateLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceModelPolicyTest {
    @Test
    fun validatesSupportedExtensionsAndRejectsTraversal() {
        assertTrue(OnDeviceModelPolicy.isSupportedModelFile("gemma3-1b-it-int4.task"))
        assertTrue(OnDeviceModelPolicy.isSupportedModelFile("model.LITERTLM"))
        assertTrue(OnDeviceModelPolicy.isSupportedModelFile("weights.bin"))
        assertFalse(OnDeviceModelPolicy.isSupportedModelFile("model.apk"))
        assertFalse(OnDeviceModelPolicy.isSupportedModelFile("no_extension"))
        assertFalse(OnDeviceModelPolicy.isSafeModelName("../secret.task"))
        assertTrue(OnDeviceModelPolicy.isSafeModelName("qwen2.5-1.5b-instruct-int4.task"))
    }

    @Test
    fun evaluatesReadinessGuardsInPriorityOrder() {
        assertEquals(
            OfflineModelReadiness.NOT_INSTALLED,
            OnDeviceModelPolicy.evaluateReadiness(true, "", 0L, 4_000L, 4_000L, ThermalStateLabel.NOMINAL),
        )
        assertEquals(
            OfflineModelReadiness.DISABLED,
            OnDeviceModelPolicy.evaluateReadiness(false, "/data/model.task", 500_000_000L, 4_000L, 4_000L, ThermalStateLabel.NOMINAL),
        )
        assertEquals(
            OfflineModelReadiness.THERMAL_THROTTLED,
            OnDeviceModelPolicy.evaluateReadiness(true, "/data/model.task", 500_000_000L, 4_000L, 4_000L, ThermalStateLabel.SEVERE),
        )
        assertEquals(
            OfflineModelReadiness.LOW_RAM,
            OnDeviceModelPolicy.evaluateReadiness(true, "/data/model.task", 500_000_000L, 1_200L, 4_000L, ThermalStateLabel.NOMINAL, 2_800L),
        )
        assertEquals(
            OfflineModelReadiness.LOW_STORAGE,
            OnDeviceModelPolicy.evaluateReadiness(true, "/data/model.task", 500_000_000L, 4_000L, 100L, ThermalStateLabel.NOMINAL, 2_200L),
        )
        assertEquals(
            OfflineModelReadiness.READY,
            OnDeviceModelPolicy.evaluateReadiness(true, "/data/model.task", 500_000_000L, 4_000L, 2_000L, ThermalStateLabel.NOMINAL, 2_800L),
        )
    }

    @Test
    fun formatsBytesCompactly() {
        assertEquals("0 MB", OnDeviceModelPolicy.formatBytesCompact(0L))
        assertEquals("550 MB", OnDeviceModelPolicy.formatBytesCompact(550L * 1024L * 1024L))
        assertEquals("1.50 GB", OnDeviceModelPolicy.formatBytesCompact(1536L * 1024L * 1024L))
    }

    @Test
    fun resolvesProfileByIdWithSafeFallback() {
        assertEquals("gemma3_1b_int4", OnDeviceModelPolicy.profileById("gemma3_1b_int4").id)
        assertEquals(OnDeviceModelPolicy.DEFAULT_PROFILE_ID, OnDeviceModelPolicy.profileById("unknown").id)
    }
}
