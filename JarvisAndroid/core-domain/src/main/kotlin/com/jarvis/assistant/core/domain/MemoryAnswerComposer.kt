package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.MemoryItem

/**
 * «Ask your memory» — extractive answer composed ONLY from consented local memory hits.
 *
 * No LLM is involved anywhere in this path: it cannot hallucinate facts that are not
 * in the user's memory. Every bullet cites the item's topic and date. Persian output
 * uses Persian digits and Jalali dates.
 */
object MemoryAnswerComposer {

    private const val MAX_HITS = 5
    private const val SNIPPET = 140

    fun buildAnswer(query: String, hits: List<MemoryItem>, locale: AppLocale): String {
        val persian = locale == AppLocale.PERSIAN
        val cleanQuery = query.trim()

        if (hits.isEmpty()) {
            return if (persian) {
                "چیزی مرتبط با «$cleanQuery» در حافظه‌ات پیدا نکردم. " +
                    "این قابلیت فقط داخل دادهٔ خودت جستجو می‌کند و چیزی از بیرون نمی‌سازد."
            } else {
                "Nothing matching \"$cleanQuery\" in your memory. " +
                    "This searches only your own data and never invents anything."
            }
        }

        return buildString {
            append(
                if (persian) {
                    "بر اساس حافظهٔ محلی‌ات، ${hits.size.coerceAtMost(MAX_HITS)} مورد مرتبط پیدا شد:\n"
                } else {
                    "From your local memory, ${hits.size.coerceAtMost(MAX_HITS)} related item(s):\n"
                },
            )
            hits.take(MAX_HITS).forEachIndexed { index, item ->
                val date = if (persian) {
                    JalaliCalendar.formatJalaliShort(item.updatedAtEpochMs)
                } else {
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(item.updatedAtEpochMs))
                }
                val snippet = item.content.replace(Regex("\\s+"), " ").trim().let {
                    if (it.length > SNIPPET) it.take(SNIPPET) + "…" else it
                }
                if (persian) {
                    append("${JalaliCalendar.toPersianDigits((index + 1).toString())}. ${item.topic} — $date\n   $snippet\n")
                } else {
                    append("${index + 1}. ${item.topic} — $date\n   $snippet\n")
                }
            }
            append(
                if (persian) {
                    "منبع: جستجوی محلی BM25/FTS4 روی حافظهٔ همین دستگاه — هیچ داده‌ای از گوشی خارج نشد."
                } else {
                    "Source: local BM25/FTS4 over this device's memory — nothing left the phone."
                },
            )
        }.trim()
    }
}
