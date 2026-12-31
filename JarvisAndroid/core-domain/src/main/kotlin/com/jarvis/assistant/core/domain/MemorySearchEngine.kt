package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import kotlin.math.ln

/**
 * Lightweight local retrieval engine combining consent enforcement with
 * BM25-style term relevance scoring — zero vector database overhead.
 * Works directly on top of Room @Fts4 pre-filtered candidates or full local lists.
 */
object MemorySearchEngine {
    private const val K1 = 1.5
    private const val B = 0.75

    private val splitRegex = Regex("[\\s،,.:;!?()\\[\\]{}\"']+")

    fun tokenize(text: String): List<String> =
        JarvisOrchestrator.normalizeDigits(text)
            .lowercase()
            .split(splitRegex)
            .map { it.trim() }
            .filter { it.length >= 2 }

    fun buildFtsMatchQuery(rawQuery: String): String {
        val tokens = tokenize(rawQuery)
            .map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }
            .filter { it.length >= 2 }
            .distinct()
            .take(6)
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" OR ") { "$it*" }
    }

    fun rankBm25(
        query: String,
        candidates: List<MemoryItem>,
        allowedLayers: Set<MemoryLayer> = MemoryLayer.entries.toSet(),
        limit: Int = 5,
        nowEpochMs: Long? = null,
    ): List<MemoryItem> {
        val queryTerms = tokenize(query).distinct()
        val eligible = candidates.filter { item ->
            item.consentGranted &&
                item.layer in allowedLayers &&
                (nowEpochMs == null || !MemoryIntelligence.isExpired(item, nowEpochMs))
        }
        if (eligible.isEmpty() || queryTerms.isEmpty()) return emptyList()

        val tokenizedDocs = eligible.map { item ->
            val docText = "${item.topic} ${item.topic} ${item.content} ${item.keywords.joinToString(" ")}"
            item to tokenize(docText)
        }
        val docCount = tokenizedDocs.size.toDouble()
        val avgDocLen = tokenizedDocs.sumOf { it.second.size }.toDouble() / docCount.coerceAtLeast(1.0)

        val docFreq = mutableMapOf<String, Int>()
        for (term in queryTerms) {
            docFreq[term] = tokenizedDocs.count { (_, tokens) -> tokens.contains(term) }
        }

        return tokenizedDocs
            .map { (item, tokens) ->
                val dl = tokens.size.toDouble().coerceAtLeast(1.0)
                val tfMap = tokens.groupingBy { it }.eachCount()
                var score = 0.0
                for (term in queryTerms) {
                    val tf = (tfMap[term] ?: 0).toDouble()
                    if (tf <= 0.0) continue
                    val df = (docFreq[term] ?: 0).toDouble()
                    val idf = ln(1.0 + (docCount - df + 0.5) / (df + 0.5))
                    val denom = tf + K1 * (1.0 - B + B * (dl / avgDocLen.coerceAtLeast(1.0)))
                    score += idf * ((tf * (K1 + 1.0)) / denom)
                }
                item to score
            }
            .filter { it.second > 0.0 }
            .sortedWith(
                compareByDescending<Pair<MemoryItem, Double>> { it.second }
                    .thenByDescending { it.first.updatedAtEpochMs },
            )
            .take(limit)
            .map { it.first }
    }
}
