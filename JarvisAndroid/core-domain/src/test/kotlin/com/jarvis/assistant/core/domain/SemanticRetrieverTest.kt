package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticRetrieverTest {

    private fun memory(
        id: String,
        topic: String,
        content: String,
        updated: Long,
        consent: Boolean = true,
        layer: MemoryLayer = MemoryLayer.LONG_TERM,
        keywords: List<String> = listOf("k"),
    ) = MemoryItem(
        id = id, layer = layer, topic = topic, content = content,
        keywords = keywords, consentGranted = consent,
        createdAtEpochMs = updated, updatedAtEpochMs = updated,
    )

    @Test
    fun `normalizer unifies arabic letters persian ezafe and zwnj`() {
        // Combining kasra (ezafe) stripped
        assertEquals("معماری", SemanticRetriever.normalizeForRetrieval("معماریِ"))
        // Arabic ك/ي/ة unify to Persian
        assertEquals("کافیه علی", SemanticRetriever.normalizeForRetrieval("كافيه علي"))
        // ZWNJ joining prefixes/suffixes dissolves
        assertEquals("میروم", SemanticRetriever.normalizeForRetrieval("می‌روم"))
        // Persian digits normalize to ascii
        assertEquals("1405", SemanticRetriever.normalizeForRetrieval("۱۴۰۵"))
    }

    @Test
    fun `semantic rank surfaces morphologically related persian doc above unrelated`() {
        val relevant = memory("m1", "معماری", "تصمیم گرفتیم معماری local-first را نگه داریم", 1_735_000_000_000L)
        val unrelated = memory("m2", "خرید", "قیمت برنج و روغن امروز رفت بالا", 1_735_000_000_000L)
        val hits = SemanticRetriever.rankSemantic(
            query = "معماریِ سیستم",
            candidates = listOf(unrelated, relevant),
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("m1", hits.first().id)
    }

    @Test
    fun `hybrid recovers ezafe query that pure bm25 misses`() {
        val doc = memory("m1", "تصمیم", "تصمیم درباره معماری سیستم گرفته شد", 1_735_000_000_000L)
        val bm25 = MemorySearchEngine.rankBm25("معماریِ", listOf(doc))
        assertTrue("sanity: plain BM25/FTS tokens miss the ezafe form", bm25.isEmpty())

        val hybrid = SemanticRetriever.rankHybrid("معماریِ", listOf(doc))
        assertEquals(listOf("m1"), hybrid.map { it.id })
    }

    @Test
    fun `non consented items never surface`() {
        val doc = memory("m1", "معماری", "تصمیم گرفتیم معماری local-first را نگه داریم", 1_735_000_000_000L, consent = false)
        assertTrue(SemanticRetriever.rankSemantic("معماری", listOf(doc)).isEmpty())
        assertTrue(SemanticRetriever.rankHybrid("معماری", listOf(doc)).isEmpty())
    }

    @Test
    fun `empty query yields empty result honestly`() {
        val doc = memory("m1", "معماری", "معماری local-first", 1_735_000_000_000L)
        assertTrue(SemanticRetriever.rankHybrid("   ", listOf(doc)).isEmpty())
        assertTrue(SemanticRetriever.rankSemantic("", listOf(doc)).isEmpty())
    }

    @Test
    fun `arabic-variant query matches persian document`() {
        val doc = memory("m1", "تیم", "علی و کاظم مسئول زیرساخت شخصی هستند", 1_735_000_000_000L)
        val hits = SemanticRetriever.rankHybrid("علي و كاظم", listOf(doc))
        assertEquals(listOf("m1"), hits.map { it.id })
    }
}
