package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.PublishSchedule
import com.jarvis.assistant.core.model.ReminderItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Composes the Persian/English morning briefing text.
 *
 * Pure Kotlin, no Android imports — unit-tested. All inputs are pre-filtered
 * to "today" by the caller; the online research headline is optional and is
 * only ever attached verbatim (already fetched by the caller or absent).
 */
object MorningBriefComposer {

    private const val MAX_LISTED = 3

    fun build(
        nowEpochMs: Long,
        locale: AppLocale,
        remindersToday: List<ReminderItem>,
        publishToday: List<PublishSchedule>,
        researchHeadline: String? = null,
    ): String {
        val devLocale = if (locale == AppLocale.PERSIAN) Locale("fa", "IR") else Locale.US
        // Persian locale gets a real Jalali date line (۵ شنبه …), independent of device locale.
        val dateLine = if (locale == AppLocale.PERSIAN) {
            JalaliCalendar.formatJalaliDateLine(nowEpochMs)
        } else {
            SimpleDateFormat("EEEE d MMMM", devLocale).format(Date(nowEpochMs))
        }
        val timeFmt = SimpleDateFormat("HH:mm", devLocale)
        val active = remindersToday.filterNot { it.isCompleted }.sortedBy { it.triggerAtEpochMs }
        val publish = publishToday.sortedBy { it.scheduledAtEpochMs }

        return buildString {
            if (locale == AppLocale.PERSIAN) {
                append("صبح بخیر. امروز ").append(dateLine).append(" است. ")
                if (active.isEmpty()) {
                    append("یادآوری فعالی برای امروز نداری. ")
                } else {
                    append("امروز ").append(active.size).append(" یادآوری داری: ")
                    append(active.take(MAX_LISTED).joinToString("، ") { "«" + it.title.take(40) + "»" })
                    if (active.size > MAX_LISTED) append(" و ").append(active.size - MAX_LISTED).append(" مورد دیگر")
                    append(". ")
                }
                if (publish.isEmpty()) {
                    append("انتشار زمان‌بندی‌شده‌ای هم برای امروز نداری. ")
                } else {
                    append("امروز ").append(publish.size).append(" انتشار زمان‌بندی‌شده داری (ساعت ")
                    append(publish.take(4).joinToString("، ") { timeFmt.format(Date(it.scheduledAtEpochMs)) })
                    append("). ")
                }
                researchHeadline?.takeIf { it.isNotBlank() }?.let {
                    append("از جهان (آنلاین): ").append(it.trim().take(220)).append(". ")
                }
                append("روز خوبی داشته باشی.")
            } else {
                append("Good morning. Today is ").append(dateLine).append(". ")
                if (active.isEmpty()) {
                    append("No active reminders for today. ")
                } else {
                    append("You have ").append(active.size).append(" reminder")
                    if (active.size != 1) append("s")
                    append(" today: ")
                    append(active.take(MAX_LISTED).joinToString(", ") { "'" + it.title.take(40) + "'" })
                    if (active.size > MAX_LISTED) append(" and ").append(active.size - MAX_LISTED).append(" more")
                    append(". ")
                }
                if (publish.isEmpty()) {
                    append("And no scheduled publishes today. ")
                } else {
                    append("You have ").append(publish.size).append(" scheduled publish")
                    if (publish.size != 1) append("es")
                    append(" today (at ")
                    append(publish.take(4).joinToString(", ") { timeFmt.format(Date(it.scheduledAtEpochMs)) })
                    append("). ")
                }
                researchHeadline?.takeIf { it.isNotBlank() }?.let {
                    append("From the world (online): ").append(it.trim().take(220)).append(". ")
                }
                append("Have a great day.")
            }
        }
    }
}
