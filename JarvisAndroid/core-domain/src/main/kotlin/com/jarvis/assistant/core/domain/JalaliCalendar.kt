package com.jarvis.assistant.core.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** A date in the Solar Hijri (Jalali/Shamsi) calendar. */
data class JalaliDate(val year: Int, val month: Int, val day: Int) {
    override fun toString(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
}

/**
 * Gregorian ⇄ Jalali conversion and formatting helpers.
 *
 * Pure Kotlin — unit-tested, no Android imports. The algorithm is the standard
 * jalaali-js port (valid for dates after 1600-03-21). Persian month/weekday names
 * are returned directly; Gregorian formatting is intentionally left to the caller.
 */
object JalaliCalendar {

    val MONTH_NAMES = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    /** Index 0 = شنبه (Saturday) … 6 = جمعه (Friday), matching a Saturday-first week. */
    val WEEKDAY_NAMES = listOf(
        "شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه",
    )

    private val G_DAYS_BEFORE = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    private val J_DAYS_IN_MONTH = intArrayOf(0, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)

    fun isGregorianLeap(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        require(gy in 1600..2399) { "Jalali conversion supports Gregorian years 1600..2399" }
        val gy2 = gy - 1600
        val gm2 = gm - 1
        var gDayNo = 365 * gy2 + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + G_DAYS_BEFORE[gm2] + (gd - 1)
        if (gm2 > 1 && isGregorianLeap(gy)) gDayNo += 1

        var jDayNo = gDayNo - 79
        val jNp = jDayNo / 12053
        jDayNo %= 12053

        var jy = 979 + 33 * jNp + 4 * (jDayNo / 1461)
        jDayNo %= 1461

        if (jDayNo >= 366) {
            jy += (jDayNo - 1) / 365
            jDayNo = (jDayNo - 1) % 365
        }

        var jm = 0
        while (jm < 11 && jDayNo >= J_DAYS_IN_MONTH[jm + 1]) {
            jDayNo -= J_DAYS_IN_MONTH[jm + 1]
            jm += 1
        }
        return JalaliDate(jy, jm + 1, jDayNo + 1)
    }

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        require(jy in 979..3171) { "Jalali year out of supported range" }
        var jDayNo = 365 * (jy - 979) + (jy - 979) / 33 * 8 + (jy - 979) % 33 / 4 + jd - 1
        for (i in 1 until jm) jDayNo += J_DAYS_IN_MONTH[i]

        var gDayNo = jDayNo + 79
        var gy = 1600 + 400 * (gDayNo / 146097)
        gDayNo %= 146097

        var leap = true
        if (gDayNo >= 36525) {
            gDayNo -= 1
            gy += 100 * (gDayNo / 36524)
            gDayNo %= 36524
            if (gDayNo >= 365) gDayNo += 1 else leap = false
        }
        gy += 4 * (gDayNo / 1461)
        gDayNo %= 1461
        if (gDayNo >= 366) {
            leap = false
            gDayNo -= 1
            gy += gDayNo / 365
            gDayNo %= 365
        }
        val gMonths = if (leap) intArrayOf(0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335)
        else intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        var gm = 0
        while (gm < 11 && gDayNo >= gMonths[gm + 1]) gm += 1
        return Triple(gy, gm + 1, gDayNo - gMonths[gm] + 1)
    }

    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toPersianDigits(ascii: String): String = buildString(ascii.length) {
        for (ch in ascii) {
            append(if (ch in '0'..'9') PERSIAN_DIGITS[ch - '0'] else ch)
        }
    }

    /** Saturday-first weekday name for the given Gregorian calendar fields. */
    fun persianWeekdayName(year: Int, month: Int, day: Int): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day)
        }
        // Calendar.get(DAY_OF_WEEK): 1=Sunday … 7=Saturday → Saturday-first index 0..6
        val sundayFirst = cal.get(Calendar.DAY_OF_WEEK) - 1
        val saturdayFirst = (sundayFirst + 1) % 7
        return WEEKDAY_NAMES[saturdayFirst]
    }

    /** e.g. «پنجشنبه ۴ دی ۱۴۰۵» for an instant in [timeZone]. */
    fun formatJalaliDateLine(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val j = gregorianToJalali(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        val weekday = persianWeekdayName(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        return "$weekday ${toPersianDigits(j.day.toString())} ${MONTH_NAMES[j.month - 1]} ${toPersianDigits(j.year.toString())}"
    }

    /** e.g. «۴ دی ۱۴۰۵» for an instant in [timeZone]. */
    fun formatJalaliShort(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val j = gregorianToJalali(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        return "${toPersianDigits(j.day.toString())} ${MONTH_NAMES[j.month - 1]} ${toPersianDigits(j.year.toString())}"
    }

    /** e.g. «۱۴۰۵/۱۰/۰۴ ۱۴:۳۰» — compact timestamp used in memory/calendar rows (Persian digits, 24h). */
    fun formatJalaliTimestamp(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val j = gregorianToJalali(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        val hh = cal.get(Calendar.HOUR_OF_DAY)
        val mm = cal.get(Calendar.MINUTE)
        val date = String.format(Locale.US, "%02d/%02d/%02d", j.year, j.month, j.day)
        val time = String.format(Locale.US, "%02d:%02d", hh, mm)
        return "${toPersianDigits(date)} ${toPersianDigits(time)}"
    }
}
