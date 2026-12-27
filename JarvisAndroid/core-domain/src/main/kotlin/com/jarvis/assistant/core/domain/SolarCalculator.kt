package com.jarvis.assistant.core.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * NOAA solar-position algorithm. Date-only precision; one minute is plenty for a brief.
 * Pure Kotlin, unit-tested, no Android dependencies.
 */
object SolarCalculator {

    private const val ZENITH_SUNSET = 90.833

    data class SunTimes(val sunriseEpochMs: Long?, val sunsetEpochMs: Long?)

    /**
     * Sunrise and sunset for the local date of [epochMs] at [latitude] and [longitude]
     * (degrees), with local time zone offset [zoneOffsetMinutes] east of UTC.
     * Returns null values on polar day or polar night (sun never crosses the horizon).
     */
    fun sunTimesForDate(epochMs: Long, latitude: Double, longitude: Double, zoneOffsetMinutes: Int, timeZone: TimeZone = TimeZone.getDefault()): SunTimes {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = epochMs
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val gamma = 2.0 * Math.PI / 365.0 * (dayOfYear - 1 + (cal.get(Calendar.HOUR_OF_DAY) - 12.0) / 24.0)
        val eqTime = equationOfTime(gamma)
        val decl = solarDeclination(gamma)

        val cosZenith = cos(Math.toRadians(ZENITH_SUNSET))
        val cosLat = cos(Math.toRadians(latitude))
        val sinLat = sin(Math.toRadians(latitude))
        val cosDecl = cos(decl)
        val sinDecl = sin(decl)
        val cosHour = (cosZenith / (cosLat * cosDecl) - (sinLat / cosLat) * tan(decl))
        if (cosHour > 1.0 || cosHour < -1.0) {
            return SunTimes(null, null)
        }
        val hourAngleDeg = Math.toDegrees(acos(cosHour))

        val sunriseUtc = 720.0 - 4.0 * (longitude + hourAngleDeg) - eqTime
        val sunsetUtc = 720.0 - 4.0 * (longitude - hourAngleDeg) - eqTime

        val midnight = Calendar.getInstance(timeZone)
        midnight.timeInMillis = epochMs
        midnight.set(Calendar.HOUR_OF_DAY, 0)
        midnight.set(Calendar.MINUTE, 0)
        midnight.set(Calendar.SECOND, 0)
        midnight.set(Calendar.MILLISECOND, 0)
        val localMidnightMs = midnight.timeInMillis
        val utcOffsetMs = zoneOffsetMinutes.toLong() * 60_000L
        val sunrise = localMidnightMs - utcOffsetMs + (sunriseUtc * 60_000.0).toLong()
        val sunset = localMidnightMs - utcOffsetMs + (sunsetUtc * 60_000.0).toLong()
        return SunTimes(sunriseEpochMs = sunrise, sunsetEpochMs = sunset)
    }

    fun sunsetForDate(epochMs: Long, latitude: Double, longitude: Double, zoneOffsetMinutes: Int, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        return sunTimesForDate(epochMs, latitude, longitude, zoneOffsetMinutes, timeZone).sunsetEpochMs
    }

    private fun equationOfTime(gamma: Double): Double {
        val a = 0.000075
        val b = 0.001868 * cos(gamma)
        val c = -0.032077 * sin(gamma)
        val d = -0.014615 * cos(2.0 * gamma)
        val e = -0.040849 * sin(2.0 * gamma)
        return 229.18 * (a + b + c + d + e)
    }

    private fun solarDeclination(gamma: Double): Double {
        val a = 0.006918
        val b = -0.399912 * cos(gamma)
        val c = 0.070257 * sin(gamma)
        val d = -0.006758 * cos(2.0 * gamma)
        val e = 0.000907 * sin(2.0 * gamma)
        val f = -0.002697 * cos(3.0 * gamma)
        val g = 0.001480 * sin(3.0 * gamma)
        return a + b + c + d + e + f + g
    }

    /** Next sunset strictly after [epochMs]; scans at most three days ahead (polar edges). */
    fun nextSunset(epochMs: Long, latitude: Double, longitude: Double, zoneOffsetMinutes: Int, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        var day = epochMs
        repeat(3) {
            val s = sunsetForDate(day, latitude, longitude, zoneOffsetMinutes, timeZone)
            if (s != null && s > epochMs) {
                return s
            }
            day += 86_400_000L
        }
        return null
    }
}
