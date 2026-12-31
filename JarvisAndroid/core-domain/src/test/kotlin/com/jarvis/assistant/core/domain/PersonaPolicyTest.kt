package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.AssistantTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonaPolicyTest {

    @Test
    fun quietHours_handlesOvernightWrapCorrectly() {
        assertTrue(PersonaPolicy.isWithinQuietHours(23, 23, 7, enabled = true))
        assertTrue(PersonaPolicy.isWithinQuietHours(0, 23, 7, enabled = true))
        assertTrue(PersonaPolicy.isWithinQuietHours(6, 23, 7, enabled = true))
        assertFalse(PersonaPolicy.isWithinQuietHours(7, 23, 7, enabled = true))
        assertFalse(PersonaPolicy.isWithinQuietHours(14, 23, 7, enabled = true))
        assertFalse(PersonaPolicy.isWithinQuietHours(22, 23, 7, enabled = true))
    }

    @Test
    fun quietHours_handlesSameDayWindowAndDisabledState() {
        assertTrue(PersonaPolicy.isWithinQuietHours(13, 13, 15, enabled = true))
        assertTrue(PersonaPolicy.isWithinQuietHours(14, 13, 15, enabled = true))
        assertFalse(PersonaPolicy.isWithinQuietHours(15, 13, 15, enabled = true))
        assertFalse(PersonaPolicy.isWithinQuietHours(14, 13, 15, enabled = false))
        assertFalse(PersonaPolicy.isWithinQuietHours(10, 10, 10, enabled = true))
    }

    @Test
    fun clampTtsRate_boundsInvalidAndExtremeValues() {
        assertEquals(0.6f, PersonaPolicy.clampTtsRate(0.2f), 0.001f)
        assertEquals(1.6f, PersonaPolicy.clampTtsRate(2.5f), 0.001f)
        assertEquals(1.15f, PersonaPolicy.clampTtsRate(1.15f), 0.001f)
        assertEquals(1.0f, PersonaPolicy.clampTtsRate(Float.NaN), 0.001f)
    }

    @Test
    fun toneInstructions_returnLocalizedGuidance() {
        assertTrue(PersonaPolicy.buildToneInstruction(AssistantTone.CONCISE, AppLocale.PERSIAN).contains("کوتاه"))
        assertTrue(PersonaPolicy.buildToneInstruction(AssistantTone.FRIENDLY, AppLocale.ENGLISH).contains("warm"))
        assertTrue(PersonaPolicy.buildToneInstruction(AssistantTone.ANALYTICAL, AppLocale.PERSIAN).contains("تحلیلی"))
    }
}
