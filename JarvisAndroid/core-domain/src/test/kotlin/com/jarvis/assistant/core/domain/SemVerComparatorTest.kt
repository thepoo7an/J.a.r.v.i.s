package com.jarvis.assistant.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerComparatorTest {

    @Test
    fun `newer patch wins`() {
        assertTrue(SemVerComparator.isNewer("v0.4.0", "v0.3.0"))
        assertFalse(SemVerComparator.isNewer("v0.3.0", "v0.3.0"))
        assertFalse(SemVerComparator.isNewer("v0.2.0", "v0.3.0"))
    }

    @Test
    fun `minor beats patch regardless of width`() {
        assertTrue(SemVerComparator.isNewer("v0.10.0", "v0.9.0"))
        assertTrue(SemVerComparator.isNewer("v1.0.0", "v0.99.99"))
    }

    @Test
    fun `prerelease suffix is ignored`() {
        assertEquals(0, SemVerComparator.compare("v0.1.0-phase0", "v0.1.0"))
        assertTrue(SemVerComparator.isNewer("v0.2.0", "v0.1.0-phase0"))
    }

    @Test
    fun `v prefix is optional and case-insensitive`() {
        assertEquals(0, SemVerComparator.compare("0.3.0", "v0.3.0"))
        assertEquals(0, SemVerComparator.compare("V0.3.0", "v0.3.0"))
    }

    @Test
    fun `missing segments count as zero`() {
        assertEquals(0, SemVerComparator.compare("v0.3", "v0.3.0"))
        assertTrue(SemVerComparator.isNewer("v0.3.1", "v0.3"))
    }
}
