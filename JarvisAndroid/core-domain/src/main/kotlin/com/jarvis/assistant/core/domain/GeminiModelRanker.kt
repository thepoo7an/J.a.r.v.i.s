package com.jarvis.assistant.core.domain

/**
 * Heuristic ranker for Gemini model IDs returned by ListModels for a user's API key.
 *
 * Honesty contract: this is NOT a benchmark. It only knows version numbers embedded in
 * IDs and the Gemini-4 family tier names (carbon/helium/neon/hydrogen). "Best" here means
 * "most capable-looking ID for typical agentic/coding work, by naming alone" — always show
 * this to the user as a guess, never as a guarantee. Pricing and availability are the
 * user's decision, in Google AI Studio.
 *
 * Tier table (from public catalogs, December 2026): carbon > pro ≈ helium ≈ neon > hydrogen > flash > flash-lite.
 */
object GeminiModelRanker {

    private val versionRegex = Regex("(\\d+)(?:[.-](\\d+))?")

    private val GEMINI_4_TIER_NAMES = listOf("carbon", "helium", "neon", "hydrogen")

    fun score(id: String): Double {
        val lower = id.lowercase()
        var version = 0.0
        val match = versionRegex.find(lower)
        if (match != null) {
            val major = match.groupValues[1].toDoubleOrNull() ?: 0.0
            val minor = match.groupValues[2].toDoubleOrNull() ?: 0.0
            version = major + minor / 10.0
        } else if (GEMINI_4_TIER_NAMES.any { lower.contains(it) }) {
            // Gemini-4 family names carry no numeric version in their IDs (e.g. "gemini-helium").
            version = 4.0
        }
        var tier = 12.0 // unknown plain "flash-like" default
        when {
            lower.contains("carbon") -> tier = 40.0
            lower.contains("pro") -> tier = 35.0
            lower.contains("helium") -> tier = 32.0
            lower.contains("neon") -> tier = 30.0
            lower.contains("hydrogen") -> tier = 18.0
            lower.contains("flash-lite") || lower.contains("flash_lite") -> tier = 2.0
            lower.contains("flash") -> tier = 12.0
        }
        return version * 100.0 + tier
    }

    /** Best-scoring ID, or null for an empty/blank list. Deterministic (ties break on id). */
    fun bestOf(ids: List<String>): String? =
        ids.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sortedWith(compareByDescending<String> { score(it) }.thenBy { it })
            .firstOrNull()
}
