package com.jarvis.assistant.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelRankerTest {

    @Test
    fun `helium family names outrank numeric flash models`() {
        val best = GeminiModelRanker.bestOf(
            listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-helium"),
        )
        // pro has 2.5 version +35 tier = 285; helium = 4.0*100 + 32 = 432
        assertEquals("gemini-helium", best)
    }

    @Test
    fun `carbon flagship outranks helium`() {
        assertEquals(
            "gemini-4-carbon",
            GeminiModelRanker.bestOf(listOf("gemini-helium", "gemini-4-carbon", "gemini-3-8-flash")),
        )
    }

    @Test
    fun `lite never beats plain flash`() {
        assertEquals(
            "gemini-3-8-flash",
            GeminiModelRanker.bestOf(listOf("gemini-3-5-flash-lite", "gemini-3-8-flash")),
        )
    }

    @Test
    fun `higher version beats lower tier`() {
        assertEquals(
            "gemini-4-hydrogen",
            GeminiModelRanker.bestOf(listOf("gemini-3-8-flash", "gemini-4-hydrogen")),
        )
    }

    @Test
    fun `empty input yields null honestly`() {
        assertNull(GeminiModelRanker.bestOf(emptyList()))
        assertNull(GeminiModelRanker.bestOf(listOf("  ", "")))
    }

    @Test
    fun `ranking is deterministic`() {
        val ids = listOf("gemini-b-flash", "gemini-a-flash")
        assertEquals(GeminiModelRanker.bestOf(ids), GeminiModelRanker.bestOf(ids.reversed()))
        assertTrue(GeminiModelRanker.score("gemini-helium") > GeminiModelRanker.score("gemini-2.5-flash"))
    }
}
