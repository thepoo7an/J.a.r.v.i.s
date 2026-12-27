package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Phase-1 local retrieval: BM25 + hashed character n-gram vectors, fused with
 * Reciprocal Rank Fusion (RRF).
 *
 * Honesty contract: this is NOT a neural embedding model and never will be claimed as one.
 * It is a deterministic, on-device lexical-semantic vectorizer built from:
 *   - token unigrams with sublinear TF,
 *   - character 3/4-gram features (robust to Persian ezafe/ZWNJ, Arabic-letter variants and
 *     light typos, which plain token matching — including FTS4/BM25 — silently misses),
 *   - corpus IDF computed on the fly over the candidate set,
 *   - FNV-1a feature hashing with a sign bit into a fixed 512-d vector (L2-normalized).
 *
 * Everything runs locally; no weights are downloaded, nothing leaves the device.
 * A neural on-device encoder is reserved for a later phase and only with real device benchmarks.
 */
object SemanticRetriever {

    private const val VECTOR_DIM = 512
    private const val RRF_K = 60.0
    private const val MIN_SEMANTIC_COSINE = 0.20f

    private val splitRegex = Regex("[\\s،,.:;!?()\\[\\]{}\"']+")
    private val diacriticsRegex = Regex("[\\u064B-\\u0655\\u0670\\u06D6-\\u06ED]")
    private val nonWordRegex = Regex("[^\\p{L}\\p{N}\\s]")

    /**
     * Normalizes text for retrieval:
     * ASCII digits (Fa/Ar digits map to 0-9 upstream), lowercase,
     * Arabic letter variants unified to Persian (ك→ک، ي/ى→ی، ة→ه، أ/إ/آ→ا),
     * ZWNJ removed (می‌روم → میروم) and Arabic diacritics/ezafe marks stripped.
     */
    fun normalizeForRetrieval(text: String): String =
        JarvisOrchestrator.normalizeDigits(text)
            .lowercase()
            .replace('ك', 'ک')
            .replace('ي', 'ی')
            .replace('ى', 'ی')
            .replace('ة', 'ه')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace("\u200C", "")
            .replace(diacriticsRegex, "")
            .replace(nonWordRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun tokenize(text: String): List<String> =
        normalizeForRetrieval(text)
            .split(splitRegex)
            .map { it.trim() }
            .filter { it.length >= 2 }

    private fun fnv1a(text: String): Int {
        var hash = 0x811c9dc5.toInt()
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            hash = hash xor (byte.toInt() and 0xff)
            hash *= 0x01000193
        }
        return hash
    }

    private fun buildFeatures(tokens: List<String>): Map<String, Float> {
        val weights = HashMap<String, Double>()
        fun add(key: String, w: Double) {
            weights[key] = (weights[key] ?: 0.0) + w
        }
        val tf = tokens.groupingBy { it }.eachCount()
        for ((token, count) in tf) {
            add("w:$token", 1.0 + ln(count.toDouble()))
            val padded = " $token "
            for (n in 3..4) {
                if (padded.length < n) continue
                val gramWeight = if (n == 3) 0.40 else 0.25
                for (i in 0..padded.length - n) {
                    add("c$n:" + padded.substring(i, i + n), gramWeight)
                }
            }
        }
        return weights.mapValues { it.value.toFloat() }
    }

    private fun corpusIdf(docs: List<Map<String, Float>>): Map<String, Double> {
        val df = HashMap<String, Int>()
        for (features in docs) {
            for (feature in features.keys) {
                df[feature] = (df[feature] ?: 0) + 1
            }
        }
        val n = docs.size.toDouble().coerceAtLeast(1.0)
        return df.mapValues { (_, dfv) -> ln(1.0 + (n - dfv + 0.5) / (dfv + 0.5)) }
    }

    private fun toVector(features: Map<String, Float>, idf: Map<String, Double>): FloatArray {
        val vector = FloatArray(VECTOR_DIM)
        for ((feature, weight) in features) {
            val h = fnv1a(feature)
            val slot = ((h.toLong() and 0xffffffffL) % VECTOR_DIM).toInt()
            val sign = if ((h and 0x40000000) == 0) 1f else -1f
            vector[slot] += sign * weight * (idf[feature] ?: 1.0).toFloat()
        }
        var norm = 0.0
        for (value in vector) norm += value.toDouble() * value
        norm = sqrt(norm)
        if (norm > 0.0) {
            val inv = (1.0 / norm).toFloat()
            for (i in vector.indices) vector[i] *= inv
        }
        return vector
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    private fun docTokensOf(item: MemoryItem): List<String> =
        tokenize("${item.topic} ${item.topic} ${item.content} ${item.keywords.joinToString(" ")}")

    /**
     * Cosine-similarity ranking over [candidates]; only consent-granted items in [allowedLayers].
     * Items below [MIN_SEMANTIC_COSINE] are dropped (honest: no signal, no result).
     */
    fun rankSemantic(
        query: String,
        candidates: List<MemoryItem>,
        allowedLayers: Set<MemoryLayer> = MemoryLayer.entries.toSet(),
        limit: Int = 5,
    ): List<MemoryItem> {
        val eligible = candidates.filter { it.consentGranted && it.layer in allowedLayers }
        if (eligible.isEmpty()) return emptyList()
        val queryTokens = tokenize(query)
        if (queryTokens.isEmpty()) return emptyList()

        val docFeatures = eligible.map { buildFeatures(docTokensOf(it)) }
        val idf = corpusIdf(docFeatures)
        val queryVector = toVector(buildFeatures(queryTokens), idf)

        return eligible.zip(docFeatures)
            .map { (item, features) -> item to dot(queryVector, toVector(features, idf)) }
            .filter { (_, score) -> score >= MIN_SEMANTIC_COSINE }
            .sortedWith(
                compareByDescending<Pair<MemoryItem, Float>> { it.second }
                    .thenByDescending { it.first.updatedAtEpochMs },
            )
            .take(limit)
            .map { it.first }
    }

    /**
     * Hybrid ranking: BM25 (exact-token) ∪ semantic (char n-gram), fused with RRF.
     * Either side may contribute; both respect consent and layer filters.
     */
    fun rankHybrid(
        query: String,
        candidates: List<MemoryItem>,
        allowedLayers: Set<MemoryLayer> = MemoryLayer.entries.toSet(),
        limit: Int = 5,
    ): List<MemoryItem> {
        val eligible = candidates.filter { it.consentGranted && it.layer in allowedLayers }
        if (eligible.isEmpty() || tokenize(query).isEmpty()) return emptyList()

        val bm25 = MemorySearchEngine.rankBm25(query, eligible, allowedLayers, limit = eligible.size)
        val semantic = rankSemantic(query, eligible, allowedLayers, limit = eligible.size)

        val rrf = HashMap<String, Double>()
        bm25.forEachIndexed { index, item -> rrf[item.id] = (rrf[item.id] ?: 0.0) + 1.0 / (RRF_K + index + 1) }
        semantic.forEachIndexed { index, item -> rrf[item.id] = (rrf[item.id] ?: 0.0) + 1.0 / (RRF_K + index + 1) }

        if (rrf.isEmpty()) return emptyList()
        val byId = eligible.associateBy { it.id }
        return rrf.entries
            .sortedByDescending { it.value }
            .take(limit)
            .mapNotNull { byId[it.key] }
    }
}
