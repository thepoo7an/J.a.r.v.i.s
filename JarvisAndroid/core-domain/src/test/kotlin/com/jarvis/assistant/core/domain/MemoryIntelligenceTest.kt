package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryIntelligenceTest {

    private val now = 1_750_000_000_000L

    private fun mem(
        id: String,
        topic: String,
        content: String,
        layer: MemoryLayer = MemoryLayer.LONG_TERM,
        keywords: List<String> = emptyList(),
        consent: Boolean = true,
        updatedAt: Long = now,
        expiresAt: Long? = null,
    ) = MemoryItem(
        id = id,
        layer = layer,
        topic = topic,
        content = content,
        keywords = keywords,
        consentGranted = consent,
        createdAtEpochMs = updatedAt,
        updatedAtEpochMs = updatedAt,
        expiresAtEpochMs = expiresAt,
    )

    @Test
    fun expiration_filtersExpiredItemsFromActiveAndBm25Ranking() {
        val expired = mem("m1", "Coffee Pref", "Prefer espresso morning", expiresAt = now - 1_000L)
        val active = mem("m2", "Coffee Shop", "Favorite espresso near office", expiresAt = now + 86_400_000L)
        val permanent = mem("m3", "Espresso Bean", "Always buy dark roast espresso", expiresAt = null)

        assertTrue(MemoryIntelligence.isExpired(expired, now))
        assertFalse(MemoryIntelligence.isExpired(active, now))
        assertFalse(MemoryIntelligence.isExpired(permanent, now))

        val filtered = MemoryIntelligence.filterActive(listOf(expired, active, permanent), now)
        assertEquals(listOf("m2", "m3"), filtered.map { it.id })

        val ranked = MemorySearchEngine.rankBm25(
            query = "espresso",
            candidates = listOf(expired, active, permanent),
            nowEpochMs = now,
        )
        assertFalse(ranked.any { it.id == "m1" })
        assertEquals(2, ranked.size)
    }

    @Test
    fun expiryPreset_computesExpectedFutureTimestamps() {
        assertNull(MemoryExpiryPreset.NEVER.expiresAtFrom(now))
        assertEquals(now + 7L * 24L * 3_600_000L, MemoryExpiryPreset.DAYS_7.expiresAtFrom(now))
        assertEquals(now + 30L * 24L * 3_600_000L, MemoryExpiryPreset.DAYS_30.expiresAtFrom(now))
        assertEquals(now + 90L * 24L * 3_600_000L, MemoryExpiryPreset.DAYS_90.expiresAtFrom(now))
    }

    @Test
    fun detectIssues_flagsDuplicateInEnglishAndPersianAndIgnoresExpired() {
        val existing = listOf(
            mem("m1", "Daily Standup", "Team daily standup meeting every morning at 09:30"),
            mem("m2", "جلسه تیم", "جلسه روزانه تیم ساعت ۱۰ صبح برگزار می‌شود"),
            mem("m3", "Expired Duplicate", "Old reminder text exact match", expiresAt = now - 10L),
        )

        val enDup = MemoryIntelligence.detectIssues(
            topic = "Daily Standup",
            content = "Team daily standup meeting every morning at 09:30",
            existing = existing,
            nowEpochMs = now,
        )
        assertEquals(1, enDup.size)
        assertEquals(MemoryIssueType.DUPLICATE, enDup.first().type)
        assertEquals("m1", enDup.first().existingItem.id)

        // Persian digits normalized: 10 == ۱۰
        val faDup = MemoryIntelligence.detectIssues(
            topic = "جلسه تیم",
            content = "جلسه روزانه تیم ساعت 10 صبح برگزار می‌شود",
            existing = existing,
            nowEpochMs = now,
        )
        assertEquals(1, faDup.size)
        assertEquals(MemoryIssueType.DUPLICATE, faDup.first().type)
        assertEquals("m2", faDup.first().existingItem.id)

        val expiredIgnored = MemoryIntelligence.detectIssues(
            topic = "Expired Duplicate",
            content = "Old reminder text exact match",
            existing = existing,
            nowEpochMs = now,
        )
        assertTrue(expiredIgnored.isEmpty())
    }

    @Test
    fun detectIssues_flagsNumericAndPolarityConflictsInFaAndEn() {
        val existing = listOf(
            mem("m1", "ساعت خواب", "ساعت خواب من ۲۳ شب است"),
            mem("m2", "Coffee Preference", "I prefer drinking black coffee every morning"),
            mem("m3", "رژیم غذایی", "من لبنیات مصرف دارم"),
        )

        // Numeric conflict (23 vs 01)
        val numConflict = MemoryIntelligence.detectIssues(
            topic = "ساعت خواب",
            content = "ساعت خواب من 1 شب است",
            existing = existing,
            nowEpochMs = now,
        )
        assertEquals(1, numConflict.size)
        assertEquals(MemoryIssueType.CONFLICT, numConflict.first().type)
        assertEquals("m1", numConflict.first().existingItem.id)

        // English preference/negation conflict
        val enConflict = MemoryIntelligence.detectIssues(
            topic = "Coffee Preference",
            content = "I don't like drinking black coffee every morning",
            existing = existing,
            nowEpochMs = now,
        )
        assertEquals(1, enConflict.size)
        assertEquals(MemoryIssueType.CONFLICT, enConflict.first().type)
        assertEquals("m2", enConflict.first().existingItem.id)

        // Persian polarity conflict (دارم vs ندارم)
        val faConflict = MemoryIntelligence.detectIssues(
            topic = "رژیم غذایی",
            content = "من لبنیات مصرف ندارم",
            existing = existing,
            nowEpochMs = now,
        )
        assertEquals(1, faConflict.size)
        assertEquals(MemoryIssueType.CONFLICT, faConflict.first().type)
        assertEquals("m3", faConflict.first().existingItem.id)
    }

    @Test
    fun compaction_mergesOldestActiveNonCompactedItemsOffline() {
        val items = listOf(
            mem("old1", "Note One", "First older note about Kotlin", keywords = listOf("kotlin"), updatedAt = now - 5_000L),
            mem("old2", "Note Two", "Second older note about Room", keywords = listOf("room"), updatedAt = now - 4_000L),
            mem("old3", "Note Three", "Third older note about Compose", keywords = listOf("compose"), updatedAt = now - 3_000L),
            mem("exp", "Expired Note", "Should not be compacted", updatedAt = now - 6_000L, expiresAt = now - 10L),
            mem("cmp", "[Compacted] Prior", "Already compacted summary", updatedAt = now - 7_000L),
            mem("new", "Newest Note", "Keep newest note separate", updatedAt = now),
        )

        val plan = MemoryIntelligence.buildLocalCompactionSummary(
            items = items,
            nowEpochMs = now,
            maxItems = 3,
            isPersian = false,
            summaryId = "summary-1",
        )
        assertNotNull(plan)
        requireNotNull(plan)
        assertEquals(listOf("old1", "old2", "old3"), plan.sourceIds)
        assertEquals("summary-1", plan.summaryItem.id)
        assertTrue(plan.summaryItem.topic.startsWith(MemoryIntelligence.COMPACTED_PREFIX_EN))
        assertTrue(plan.summaryItem.content.contains("Note One"))
        assertTrue(plan.summaryItem.content.contains("Note Two"))
        assertTrue(plan.summaryItem.content.contains("Note Three"))
        assertFalse(plan.summaryItem.content.contains("Expired Note"))
        assertFalse(plan.summaryItem.content.contains("Newest Note"))
        assertTrue(plan.summaryItem.consentGranted)
    }

    @Test
    fun compaction_returnsNullWhenFewerThanTwoActiveCandidates() {
        val single = listOf(mem("only", "Solo", "Only one memory item"))
        assertNull(MemoryIntelligence.buildLocalCompactionSummary(single, now))
    }
}
