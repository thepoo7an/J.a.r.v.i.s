package com.jarvis.assistant.core.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * NOAA solar-position algorithm (date-only precision, ±1 minute is plenty for a brief).
 * Pure Kotlin — unit-tested, no Android dependencies.
 */
object SolarCalculator {

    private const val ZENITH_SUNSET = 90.833 // refraction + solar disk

    data class SunTimes(val sunriseEpochMs: Long?, val sunsetEpochMs: Long?)

    /**
     * Sunrise/sunset for [epochMs]'s local date at [latitude]/[longitude] degrees,
     * with local time offset [zoneOffsetMinutes] east of UTC.
     * Returns nulls on polar day/night (sun never crosses the horizon) — callers must cope.
     */
    fun sunTimesForDate(epochMs: Long, latitude: Double, longitude: Double, zoneOffsetMinutes: Int, timeZone: TimeZone = TimeZone.getDefault()): SunTimes {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        // Fractional year (radians) at local noon
        val gamma = 2.0 * Math.PI / 365.0 * (dayOfYear - 1 + (cal.get(Calendar.HOUR_OF_DAY) - 12.0) / 24.0)
        val eqTime = equationOfTime(gamma)
        val decl = solarDeclination(gamma)

        val cosHour = (cos(Math.toRadians(ZENITH_SUNSET)) / (cos(Math.toRadians(latitude)) * cos(decl)) - tan(Math.toRadians(latitude)) * tan(decl))
        if (cosHour > 1.0 || cosHour < -1.0) {
            // Polar night or midnight sun — honest absence.
            return SunTimes(null, null)
        }
        val hourAngleDeg = Math.toDegrees(acos(cosHour))

        // Minutes from UTC midnight
        val sunriseUtc = 720 - 4 * (longitude + hourAngleDeg) - eqTime
        val sunsetUtc = 720 - 4 * (longitude - hourAngleDeg) - eqTime

        val localMidnight = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val localMidnightMs = localMidnight.timeInMillis
        fun toEpoch(utcMinutes: Double): Long {
            val utcMs = localMidnightMs - zoneOffsetMinutes * 60_000L + (utcMinutes * 60_000).toLong()
            return utcMs
        }
        return SunTimes(sunriseEpochMs = toEpoch(sunriseUtc), sunsetEpochMs = toEpoch(sunsetUtc))
    }

    /** Convenience: just today's sunset (or null on polar day/night). */
    fun sunsetForDate(epochMs: Long, latitude: Double, longitude: Double, zoneOffsetMinutes: Int, timeZone: TimeZone = TimeZone.getDefault()): Long? =
        sunTimesForDate(epochMs, latitude, longitude, zoneOffsetMinutes, timeZone).sunsetEpochMs

    private fun equationOfTime(gamma: Double): Double =
        229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma)
            - 0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))

    private fun solarDeclination(gamma: Double): Double =
        0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma)
            - 0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma)
            - 0.002697 * cos(3 * gamma) + 0.001480 * sin(3 * gamma)

    /** Next sunset strictly after [epochMs] — scans up to 3 days ahead (polar edge cases). */
    fun nextSunset(epochMs: Long, latitude: Double, longitude: Double, zoneOffsetMinutes: Int, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        var day = epochMs
        repeat(3) {
            val s = sunsetForDate(day, latitude, longitude, zoneOffsetMinutes, timeZone)
            if (s != null && s > epochMs) return s
            day += 86_400_000L
        }
        return null
    }
}
