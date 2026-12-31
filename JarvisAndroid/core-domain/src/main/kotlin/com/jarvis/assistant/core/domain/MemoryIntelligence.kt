package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import java.util.UUID

enum class MemoryIssueType {
    DUPLICATE,
    CONFLICT,
}

data class MemoryIssue(
    val type: MemoryIssueType,
    val existingItem: MemoryItem,
    val reasonEn: String,
    val reasonFa: String,
)

enum class MemoryExpiryPreset(
    val labelEn: String,
    val labelFa: String,
    val durationMs: Long?,
) {
    NEVER("Never", "هرگز", null),
    DAYS_7("7 days", "۷ روز", 7L * 24L * 3_600_000L),
    DAYS_30("30 days", "۳۰ روز", 30L * 24L * 3_600_000L),
    DAYS_90("90 days", "۹۰ روز", 90L * 24L * 3_600_000L),
    ;

    fun expiresAtFrom(nowEpochMs: Long): Long? = durationMs?.let { nowEpochMs + it }
}

data class MemoryCompactionPlan(
    val summaryItem: MemoryItem,
    val sourceIds: List<String>,
)

/**
 * Pure Kotlin intelligence engine for Memory Vault v2:
 * - TTL / expiration filtering
 * - Bilingual (Persian/English) duplicate & conflict detection with Persian digit normalization
 * - Offline deterministic compaction summary of older active memories
 */
object MemoryIntelligence {
    const val DUPLICATE_JACCARD_THRESHOLD = 0.72
    const val CONFLICT_OVERLAP_THRESHOLD = 0.35
    const val TOPIC_OVERLAP_THRESHOLD = 0.40
    const val COMPACTED_PREFIX_EN = "[Compacted]"
    const val COMPACTED_PREFIX_FA = "[فشرده]"

    private val numberRegex = Regex("\\d+(?:\\.\\d+)?")
    private val cleanWhitespaceRegex = Regex("\\s+")
    private val punctuationRegex = Regex("[\\p{Punct}،؛؟«»\\u200c]+")

    private val negationTokens = setOf(
        "not", "no", "never", "dont", "don't", "doesnt", "doesn't", "wont", "won't",
        "isnt", "isn't", "arent", "aren't", "cant", "can't", "without", "stop", "avoid",
        "against", "dislike", "hate", "cancel",
        "نه", "نیست", "ندارم", "ندارد", "نداریم", "نباید", "نمیکنم", "نمیخوام", "نمیخواهم",
        "نمیتوانم", "هرگز", "اصلا", "اصلاً", "مخالف", "متنفر", "بیزار", "بدون", "ممنوع",
    )

    private val positivePreferenceTokens = setOf(
        "prefer", "like", "love", "always", "favorite", "favourite", "use", "want", "allow",
        "ترجیح", "دوست", "عاشق", "همیشه", "محبوب", "دارم", "باید", "میخوام", "میخواهم", "موافق",
    )

    private val negativePreferenceTokens = setOf(
        "hate", "dislike", "avoid", "never", "stop", "forbid", "ban", "reject",
        "متنفر", "بیزار", "هرگز", "نباید", "ندارم", "مخالف", "ممنوع", "اجتناب",
    )

    fun isExpired(item: MemoryItem, nowEpochMs: Long): Boolean {
        val expiresAt = item.expiresAtEpochMs ?: return false
        return expiresAt <= nowEpochMs
    }

    fun filterActive(items: List<MemoryItem>, nowEpochMs: Long): List<MemoryItem> =
        items.filterNot { isExpired(it, nowEpochMs) }

    fun normalizeText(text: String): String =
        JarvisOrchestrator.normalizeDigits(text)
            .lowercase()
            .replace(punctuationRegex, " ")
            .replace(cleanWhitespaceRegex, " ")
            .trim()

    fun detectIssues(
        topic: String,
        content: String,
        existing: List<MemoryItem>,
        nowEpochMs: Long,
        excludeId: String? = null,
    ): List<MemoryIssue> {
        val normTopic = normalizeText(topic)
        val normContent = normalizeText(content)
        if (normTopic.isEmpty() || normContent.isEmpty()) return emptyList()

        val newTopicTokens = MemorySearchEngine.tokenize(topic).toSet()
        val newAllTokens = MemorySearchEngine.tokenize("$topic $content").toSet()
        val newNumbers = extractNumbers(content)
        val newHasNegation = hasNegation(content)
        val newPolarity = detectPreferencePolarity(content)

        val issues = mutableListOf<MemoryIssue>()
        for (item in existing) {
            if (excludeId != null && item.id == excludeId) continue
            if (isExpired(item, nowEpochMs)) continue

            val oldTopic = normalizeText(item.topic)
            val oldContent = normalizeText(item.content)
            val oldTopicTokens = MemorySearchEngine.tokenize(item.topic).toSet()
            val oldAllTokens = MemorySearchEngine.tokenize("${item.topic} ${item.content}").toSet()

            val allOverlap = jaccard(newAllTokens, oldAllTokens)
            val topicOverlap = jaccard(newTopicTokens, oldTopicTokens)
            val exactTopicMatch = normTopic.isNotEmpty() && normTopic == oldTopic
            val exactContentMatch = normContent.isNotEmpty() && normContent == oldContent

            val relatedTopic = exactTopicMatch ||
                topicOverlap >= TOPIC_OVERLAP_THRESHOLD ||
                allOverlap >= CONFLICT_OVERLAP_THRESHOLD
            if (relatedTopic) {
                val oldNumbers = extractNumbers(item.content)
                val numericConflict = newNumbers.isNotEmpty() && oldNumbers.isNotEmpty() && newNumbers != oldNumbers

                val oldHasNegation = hasNegation(item.content)
                val oldPolarity = detectPreferencePolarity(item.content)
                val negationConflict = newHasNegation != oldHasNegation
                val preferenceConflict = newPolarity != 0 && oldPolarity != 0 && newPolarity != oldPolarity

                if (numericConflict) {
                    issues += MemoryIssue(
                        type = MemoryIssueType.CONFLICT,
                        existingItem = item,
                        reasonEn = "Different numeric value vs \"${item.topic}\" (${oldNumbers.joinToString(",")} vs ${newNumbers.joinToString(",")}).",
                        reasonFa = "تفاوت مقدار عددی با «${item.topic}» (${oldNumbers.joinToString("،")} در برابر ${newNumbers.joinToString("،")}).",
                    )
                    continue
                } else if (negationConflict || preferenceConflict) {
                    issues += MemoryIssue(
                        type = MemoryIssueType.CONFLICT,
                        existingItem = item,
                        reasonEn = "Possible contradiction with \"${item.topic}\".",
                        reasonFa = "احتمال تعارض معنایی با «${item.topic}».",
                    )
                    continue
                }
            }

            if (exactContentMatch || (newAllTokens.size >= 2 && oldAllTokens.size >= 2 && allOverlap >= DUPLICATE_JACCARD_THRESHOLD)) {
                issues += MemoryIssue(
                    type = MemoryIssueType.DUPLICATE,
                    existingItem = item,
                    reasonEn = "Very similar to existing memory \"${item.topic}\".",
                    reasonFa = "بسیار مشابه حافظه موجود «${item.topic}» است.",
                )
            }
        }

        return issues.sortedBy { if (it.type == MemoryIssueType.CONFLICT) 0 else 1 }
    }

    fun buildLocalCompactionSummary(
        items: List<MemoryItem>,
        nowEpochMs: Long,
        maxItems: Int = 5,
        targetLayer: MemoryLayer = MemoryLayer.LONG_TERM,
        isPersian: Boolean = false,
        summaryId: String = "mem-cmp-${UUID.randomUUID().toString().take(8)}",
    ): MemoryCompactionPlan? {
        val candidates = filterActive(items, nowEpochMs)
            .filterNot {
                it.topic.startsWith(COMPACTED_PREFIX_EN) || it.topic.startsWith(COMPACTED_PREFIX_FA)
            }
            .sortedBy { it.updatedAtEpochMs }
            .take(maxItems.coerceAtLeast(2))

        if (candidates.size < 2) return null

        val bulletLines = candidates.map { item ->
            val snippet = item.content.replace('\n', ' ').trim().let { raw ->
                if (raw.length > 90) raw.take(87).trimEnd() + "…" else raw
            }
            "• ${item.topic.trim()}: $snippet"
        }

        val keywords = candidates
            .flatMap { it.keywords + MemorySearchEngine.tokenize(it.topic) }
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
            .distinct()
            .take(10)

        val topic = if (isPersian) {
            "$COMPACTED_PREFIX_FA خلاصه ${candidates.size} حافظه قدیمی"
        } else {
            "$COMPACTED_PREFIX_EN Summary of ${candidates.size} older memories"
        }

        val summaryItem = MemoryItem(
            id = summaryId,
            layer = targetLayer,
            topic = topic,
            content = bulletLines.joinToString("\n"),
            keywords = keywords,
            consentGranted = candidates.all { it.consentGranted },
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            expiresAtEpochMs = null,
        )

        return MemoryCompactionPlan(
            summaryItem = summaryItem,
            sourceIds = candidates.map { it.id },
        )
    }

    internal fun extractNumbers(text: String): Set<String> =
        numberRegex.findAll(JarvisOrchestrator.normalizeDigits(text))
            .map { it.value }
            .toSet()

    internal fun hasNegation(text: String): Boolean {
        val normalized = JarvisOrchestrator.normalizeDigits(text)
            .lowercase()
            .replace("\u200c", "")
            // Strip apostrophes so contractions survive tokenization ("don't" -> "dont").
            .replace(Regex("['\u2018\u2019\u02bb]"), "")
        val rawTokens = normalized.split(Regex("[\\s،,.:;!?()\\[\\]{}\"']+")).filter { it.isNotEmpty() }
        return rawTokens.any { token ->
            token in negationTokens || (token.startsWith("نمی") && token.length >= 5)
        }
    }

    private fun detectPreferencePolarity(text: String): Int {
        val normalized = JarvisOrchestrator.normalizeDigits(text)
            .lowercase()
            .replace("\u200c", "")
            // Strip apostrophes so contractions survive tokenization ("don't" -> "dont").
            .replace(Regex("['\u2018\u2019\u02bb]"), "")
        val rawTokens = normalized.split(Regex("[\\s،,.:;!?()\\[\\]{}\"']+")).filter { it.isNotEmpty() }
        val hasPos = rawTokens.any { it in positivePreferenceTokens }
        val hasNeg = rawTokens.any { it in negativePreferenceTokens }
        return when {
            hasNeg && !hasPos -> -1
            hasPos && !hasNeg -> 1
            else -> 0
        }
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val intersection = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union == 0.0) 0.0 else intersection / union
    }
}
