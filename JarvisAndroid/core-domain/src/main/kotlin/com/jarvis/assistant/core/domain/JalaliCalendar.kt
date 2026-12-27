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
 * Pure Kotlin — unit-tested, no Android imports. Conversion is a faithful port of
 * the Borkowski 33-year-cycle algorithm (jalaali-js v2, exact for Jalaali -61..3177);
 * roundtrip-verified in unit tests. Persian month/weekday names are returned directly;
 * Gregorian formatting is intentionally left to the caller.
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

    /**
     * Borkowski 33-year-cycle breaks (same table as jalaali-js v2 — exact within Jalaali -61..3177).
     */
    private val BREAKS = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
        1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
    )
    private const val MIN_JY = -61
    private const val MAX_JY = 3177

    /** Integer division truncating toward zero (matches JS `~~(a / b)`). */
    private fun div(a: Int, b: Int): Int = a / b

    /** Modulo paired with [div] (matches JS `a - ~~(a / b) * b`). */
    private fun mod(a: Int, b: Int): Int = a - (a / b) * b

    private data class JalCalCore(val gy: Int, val march: Int, val jump: Int, val n: Int)
    private data class JalCal(val leap: Int, val gy: Int, val march: Int)

    private fun jalCalCore(jy: Int): JalCalCore {
        require(jy in MIN_JY..MAX_JY) { "Jalaali year $jy out of supported range" }
        val gy = jy + 621
        var leapJ = -14
        var jp = BREAKS[0]
        var jump = 0
        var n = 0
        for (i in 1 until BREAKS.size) {
            val jm = BREAKS[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += div(jump, 33) * 8 + div(mod(jump, 33), 4)
            jp = jm
        }
        n = jy - jp
        leapJ += div(n, 33) * 8 + div(mod(n, 33) + 3, 4)
        if (mod(jump, 33) == 4 && jump - n == 4) leapJ += 1
        val leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150
        val march = 20 + leapJ - leapG
        return JalCalCore(gy, march, jump, n)
    }

    private fun leapFromCycle(jump: Int, n: Int): Int {
        var adjusted = n
        if (jump - n < 6) {
            adjusted = n - jump + div(jump + 4, 33) * 33
        }
        var leap = mod(mod(adjusted + 1, 33) - 1, 4)
        if (leap == -1) leap = 4
        return leap
    }

    private fun jalCal(jy: Int): JalCal {
        val core = jalCalCore(jy)
        return JalCal(leap = leapFromCycle(core.jump, core.n), gy = core.gy, march = core.march)
    }

    /** Gregorian calendar date → Julian Day number (noon UT). */
    fun g2d(gy: Int, gm: Int, gd: Int): Int {
        var d = div((gy + div(gm - 8, 6) + 100100) * 1461, 4) + div(153 * mod(gm + 9, 12) + 2, 5) + gd - 34840408
        d -= div(div(gy + 100100 + div(gm - 8, 6), 100) * 3, 4)
        return d + 752
    }

    /** Julian Day number → Gregorian calendar date. */
    fun d2g(jdn: Int): Triple<Int, Int, Int> {
        var j = 4 * jdn + 139361631
        j += div(div(4 * jdn + 183187720, 146097) * 3, 4) * 4 - 3908
        val i = div(mod(j, 1461), 4) * 5 + 308
        val gd = div(mod(i, 153), 5) + 1
        val gm = mod(div(i, 153), 12) + 1
        val gy = div(j, 1461) - 100100 + div(8 - gm, 6)
        return Triple(gy, gm, gd)
    }

    /** Jalaali date → Julian Day number. */
    fun j2d(jy: Int, jm: Int, jd: Int): Int {
        val r = jalCal(jy)
        return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - div(jm, 7) * (jm - 7) + jd - 1
    }

    /** Julian Day number → Jalaali date. */
    fun d2j(jdn: Int): JalaliDate {
        val gy = d2g(jdn).first
        var jy = minOf(gy - 621, MAX_JY)
        val r = jalCal(jy)
        val jdn1f = g2d(r.gy, 3, r.march)
        var k = jdn - jdn1f
        if (k >= 0) {
            if (k <= 185) return JalaliDate(jy, 1 + div(k, 31), mod(k, 31) + 1)
            k -= 186
        } else {
            jy -= 1
            k += 179
            if (r.leap == 1) k += 1
        }
        return JalaliDate(jy, 7 + div(k, 30), mod(k, 30) + 1)
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate =
        d2j(g2d(gy, gm, gd))

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> =
        d2g(j2d(jy, jm, jd))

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
