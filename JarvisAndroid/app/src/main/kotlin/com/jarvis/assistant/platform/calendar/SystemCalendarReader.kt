package com.jarvis.assistant.platform.calendar

import android.content.Context
import android.provider.CalendarContract
import com.jarvis.assistant.core.domain.SystemCalendarEvent
import java.util.Calendar

/**
 * Read-only access to the device's system calendar (READ_CALENDAR, granted at runtime).
 *
 * Honesty contract: this only READS today's timed events and shows them locally.
 * Nothing is written back, nothing is uploaded, and all-day events are excluded
 * (they are reminders, not time blocks, and would false-trigger overlap warnings).
 */
object SystemCalendarReader {

    data class DayWindow(val startMs: Long, val endMs: Long)

    fun todayWindow(): DayWindow {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = start.timeInMillis
        start.add(Calendar.DAY_OF_YEAR, 1)
        return DayWindow(startMs, start.timeInMillis)
    }

    fun todaysTimedEvents(context: Context): List<SystemCalendarEvent> {
        val window = todayWindow()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.EVENT_ALL_DAY,
        )
        val events = mutableListOf<SystemCalendarEvent>()
        val uri = CalendarContract.Instances.CONTENT_URI
        val selection = "${CalendarContract.Instances.BEGIN} >= ? AND ${CalendarContract.Instances.BEGIN} < ?"
        val args = arrayOf(window.startMs.toString(), window.endMs.toString())
        context.contentResolver.query(
            uri,
            projection,
            selection,
            args,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
            val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val beginCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val calCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
            val allDayCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ALL_DAY)
            while (cursor.moveToNext()) {
                if (cursor.getInt(allDayCol) != 0) continue
                val begin = cursor.getLong(beginCol)
                val end = cursor.getLong(endCol)
                if (end <= begin) continue
                events += SystemCalendarEvent(
                    id = cursor.getLong(idCol),
                    title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "(بدون عنوان / untitled)",
                    startEpochMs = begin,
                    endEpochMs = end,
                    calendarName = cursor.getString(calCol).orEmpty(),
                )
            }
        }
        return events
    }
}
