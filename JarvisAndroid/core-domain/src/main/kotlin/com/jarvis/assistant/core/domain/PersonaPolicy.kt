package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.AssistantTone

/**
 * Pure Kotlin helper for Persona tone instructions, TTS speech rate bounds,
 * and Quiet Hours evaluation (supports overnight windows like 23 -> 7).
 */
object PersonaPolicy {
    val ALLOWED_TTS_RATES: List<Float> = listOf(0.85f, 1.0f, 1.15f, 1.3f)
    const val MIN_TTS_RATE: Float = 0.6f
    const val MAX_TTS_RATE: Float = 1.6f
    const val DEFAULT_QUIET_START_HOUR: Int = 23
    const val DEFAULT_QUIET_END_HOUR: Int = 7

    fun clampTtsRate(rate: Float): Float =
        if (rate.isNaN() || rate.isInfinite()) 1.0f else rate.coerceIn(MIN_TTS_RATE, MAX_TTS_RATE)

    fun normalizeHour(hour: Int): Int = ((hour % 24) + 24) % 24

    fun isWithinQuietHours(
        hourOfDay: Int,
        startHour: Int,
        endHour: Int,
        enabled: Boolean,
    ): Boolean {
        if (!enabled) return false
        val h = normalizeHour(hourOfDay)
        val start = normalizeHour(startHour)
        val end = normalizeHour(endHour)
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            h >= start || h < end
        }
    }

    fun shouldAutoSpeak(
        hourOfDay: Int,
        quietEnabled: Boolean,
        startHour: Int,
        endHour: Int,
    ): Boolean = !isWithinQuietHours(hourOfDay, startHour, endHour, quietEnabled)

    fun buildToneInstruction(tone: AssistantTone, locale: AppLocale): String =
        if (locale == AppLocale.PERSIAN) tone.promptFa else tone.promptEn

    fun formatHourLabel(hour: Int): String = "${normalizeHour(hour).toString().padStart(2, '0')}:00"
}
