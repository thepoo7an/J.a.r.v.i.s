package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.core.model.ReminderItem
import com.jarvis.assistant.core.model.ThermalStateLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Composes the compact «امروز چه خبر؟ / What's today?» card:
 * device health (battery / free RAM / thermals) + today's reminders + today's
 * scheduled publishes + local sunset time. Fully offline; no network anywhere.
 *
 * Pure Kotlin — unit-tested. Persian locale renders Jalali dates and Persian digits.
 */
object DailyPulseComposer {

    fun build(
        nowEpochMs: Long,
        locale: AppLocale,
        telemetry: DeviceTelemetrySnapshot?,
        remindersToday: List<ReminderItem>,
        publishTodayCount: Int,
        sunsetTodayMs: Long?,
        sunsetCity: String,
    ): String {
        val persian = locale == AppLocale.PERSIAN
        val dateLine = if (persian) {
            JalaliCalendar.formatJalaliDateLine(nowEpochMs)
        } else {
            SimpleDateFormat("EEEE d MMMM", Locale.US).format(Date(nowEpochMs))
        }
        val active = remindersToday.filterNot { it.isCompleted }.sortedBy { it.triggerAtEpochMs }
        val timeFmt = SimpleDateFormat("HH:mm", if (persian) Locale("fa", "IR") else Locale.US)
        val ramGb = telemetry?.let { "%.1f".format(Locale.US, it.freeRamMb / 1024.0) }

        return buildString {
            append(if (persian) "گزارش امروز — " else "Today's pulse — ").append(dateLine).append('\n')

            if (telemetry != null) {
                val battery = if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}%" else "—"
                val thermal = thermalLabel(telemetry.thermalState, persian)
                if (persian) {
                    val faBattery = JalaliCalendar.toPersianDigits(battery)
                    val faRam = JalaliCalendar.toPersianDigits(ramGb ?: "—")
                    append("باتری $faBattery · رم آزاد ${faRam}G · دمای دستگاه: $thermal")
                    if (telemetry.isCharging) append(" (در حال شارژ)")
                    append('\n')
                } else {
                    append("Battery $battery · Free RAM ${ramGb}G · Thermals: $thermal")
                    if (telemetry.isCharging) append(" (charging)")
                    append('\n')
                }
            }

            if (active.isEmpty()) {
                append(if (persian) "یادآوری فعالی برای امروز نیست." else "No active reminders today.")
            } else {
                val first = active.first()
                if (persian) {
                    append("${JalaliCalendar.toPersianDigits(active.size.toString())} یادآور امروز (نخست: «${first.title.take(48)}» ساعت ${JalaliCalendar.toPersianDigits(timeFmt.format(Date(first.triggerAtEpochMs)))}).")
                } else {
                    append("${active.size} reminder(s) today (first: \"${first.title.take(48)}\" at ${timeFmt.format(Date(first.triggerAtEpochMs))}).")
                }
            }
            append('\n')
            if (publishTodayCount > 0) {
                append(
                    if (persian) "${JalaliCalendar.toPersianDigits(publishTodayCount.toString())} انتشار زمان‌بندی‌شده امروز در صف است."
                    else "$publishTodayCount scheduled publish(es) queued for today.",
                )
                append('\n')
            }
            if (sunsetTodayMs != null) {
                val sunset = timeFmt.format(Date(sunsetTodayMs))
                append(if (persian) "غروب آفتاب ($sunsetCity): $sunset" else "Sunset ($sunsetCity): $sunset")
            } else {
                append(if (persian) "غروب آفتاب امروز قابل محاسبه نیست (عرض قطبی یا بدون داده)." else "Sunset unavailable today (polar condition or missing data).")
            }
        }.trim()
    }

    private fun thermalLabel(state: ThermalStateLabel, persian: Boolean): String =
        if (persian) {
            when (state) {
                ThermalStateLabel.NOMINAL -> "عادی"
                ThermalStateLabel.LIGHT -> "سبک"
                ThermalStateLabel.MODERATE -> "متوسط"
                ThermalStateLabel.SEVERE -> "بالا"
                ThermalStateLabel.CRITICAL -> "بحرانی"
                ThermalStateLabel.UNKNOWN -> "نامشخص"
            }
        } else {
            state.name.lowercase(Locale.US)
        }
}
