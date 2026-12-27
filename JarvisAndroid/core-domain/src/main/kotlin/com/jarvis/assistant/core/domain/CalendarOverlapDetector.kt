package com.jarvis.assistant.core.domain

/** One event read from the device's system calendar (read-only, on-device only). */
data class SystemCalendarEvent(
    val id: Long,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val calendarName: String,
)

/** Two time-overlapping events, with the overlap window in minutes. */
data class CalendarOverlap(
    val a: SystemCalendarEvent,
    val b: SystemCalendarEvent,
    val overlapMinutes: Long,
)

/**
 * Finds pairwise time overlaps among same-day system calendar events.
 * Pure Kotlin — unit-tested. All-day events (zero/negative duration) are ignored.
 */
object CalendarOverlapDetector {

    fun findOverlaps(events: List<SystemCalendarEvent>): List<CalendarOverlap> {
        val timed = events
            .filter { it.endEpochMs > it.startEpochMs }
            .sortedBy { it.startEpochMs }
        val overlaps = mutableListOf<CalendarOverlap>()
        for (i in timed.indices) {
            for (j in i + 1 until timed.size) {
                val a = timed[i]
                val b = timed[j]
                if (b.startEpochMs >= a.endEpochMs) break
                val overlapMs = minOf(a.endEpochMs, b.endEpochMs) - b.startEpochMs
                if (overlapMs > 0) {
                    overlaps += CalendarOverlap(a, b, overlapMs / 60_000L)
                }
            }
        }
        return overlaps
    }
}
