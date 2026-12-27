package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.ReminderItem
import com.jarvis.assistant.core.model.ThermalStateLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class JalaliCalendarTest {

    private fun tehranEpoch(year: Int, month1: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Tehran")).apply {
            clear()
            set(year, month1 - 1, day, hour, 0, 0)
        }.timeInMillis

    @Test
    fun `nowruz 1405 equals 2026-03-21`() {
        val j = JalaliCalendar.gregorianToJalali(2026, 3, 21)
        assertEquals(JalaliDate(1405, 1, 1), j)
    }

    @Test
    fun `jalali roundtrip is stable across gregorian range`() {
        val probeDates = listOf(
            Triple(1600, 3, 21),
            Triple(1999, 12, 31),
            Triple(2024, 3, 20),
            Triple(2026, 12, 25),
            Triple(2030, 6, 10),
        )
        for ((y, m, d) in probeDates) {
            val j = JalaliCalendar.gregorianToJalali(y, m, d)
            val back = JalaliCalendar.jalaliToGregorian(j.year, j.month, j.day)
            assertEquals("roundtrip failed for $y-$m-$d", Triple(y, m, d), back)
        }
    }

    @Test
    fun `2026-12-25 tehran is friday 4 dey 1405`() {
        val epoch = tehranEpoch(2026, 12, 25)
        assertEquals("جمعه ۵ دی ۱۴۰۵", JalaliCalendar.formatJalaliDateLine(epoch, TimeZone.getTimeZone("Asia/Tehran")))
        assertEquals("۵ دی ۱۴۰۵", JalaliCalendar.formatJalaliShort(epoch, TimeZone.getTimeZone("Asia/Tehran")))
    }

    @Test
    fun `persian digits are used`() {
        assertEquals("۱۴۰۵/۱۰/۰۴", JalaliCalendar.toPersianDigits("1405/10/04"))
    }
}

class SolarCalculatorTest {

    private val tehranTz = TimeZone.getTimeZone("Asia/Tehran")
    private val tehranOffsetMin = 210

    private fun tehranEpoch(year: Int, month1: Int, day: Int, hour: Int): Long =
        Calendar.getInstance(tehranTz).apply {
            clear()
            set(year, month1 - 1, day, hour, 0, 0)
        }.timeInMillis

    @Test
    fun `tehran winter sunset falls in the late afternoon`() {
        val noon = tehranEpoch(2026, 12, 25, 12)
        val times = SolarCalculator.sunTimesForDate(noon, 35.6892, 51.3890, tehranOffsetMin, tehranTz)
        assertTrue("sunrise expected", times.sunriseEpochMs != null)
        assertTrue("sunset expected", times.sunsetEpochMs != null)
        assertTrue(times.sunriseEpochMs!! < times.sunsetEpochMs!!)
        val sunsetHour = ((times.sunsetEpochMs!! - tehranEpoch(2026, 12, 25, 0)) / 3_600_000.0)
        assertTrue("winter sunset hour $sunsetHour should be between 16 and 18", sunsetHour in 16.0..18.0)
        val sunriseHour = ((times.sunriseEpochMs!! - tehranEpoch(2026, 12, 25, 0)) / 3_600_000.0)
        assertTrue("winter sunrise hour $sunriseHour should be between 6 and 9", sunriseHour in 6.0..9.0)
    }

    @Test
    fun `polar night yields honest nulls`() {
        val winter = tehranEpoch(2026, 12, 25, 12)
        val times = SolarCalculator.sunTimesForDate(winter, 78.0, 15.0, 60, TimeZone.getTimeZone("Europe/Oslo"))
        assertTrue(times.sunriseEpochMs == null && times.sunsetEpochMs == null)
    }

    @Test
    fun `summer day is longer than winter day`() {
        val summer = tehranEpoch(2026, 6, 21, 12)
        val winter = tehranEpoch(2026, 12, 25, 12)
        val summerTimes = SolarCalculator.sunTimesForDate(summer, 35.6892, 51.3890, tehranOffsetMin, tehranTz)
        val winterTimes = SolarCalculator.sunTimesForDate(winter, 35.6892, 51.3890, tehranOffsetMin, tehranTz)
        val summerLen = summerTimes.sunsetEpochMs!! - summerTimes.sunriseEpochMs!!
        val winterLen = winterTimes.sunsetEpochMs!! - winterTimes.sunriseEpochMs!!
        assertTrue("summer day must be longer", summerLen > winterLen)
    }
}

class CalendarOverlapDetectorTest {

    private fun event(id: Long, title: String, start: Long, end: Long) =
        SystemCalendarEvent(id = id, title = title, startEpochMs = start, endEpochMs = end, calendarName = "Test")

    @Test
    fun `overlapping events are detected with overlap minutes`() {
        val base = 1_000_000_000L
        val a = event(1, "جلسه", base, base + 3_600_000)
        val b = event(2, "تماس", base + 1_800_000, base + 5_400_000)
        val overlaps = CalendarOverlapDetector.findOverlaps(listOf(a, b))
        assertEquals(1, overlaps.size)
        assertEquals(30L, overlaps[0].overlapMinutes)
    }

    @Test
    fun `containment counts the contained event duration`() {
        val base = 1_000_000_000L
        val outer = event(1, "A", base, base + 7_200_000)
        val inner = event(2, "B", base + 1_000_000, base + 2_000_000)
        val overlaps = CalendarOverlapDetector.findOverlaps(listOf(outer, inner))
        assertEquals(1, overlaps.size)
        // inner event is fully inside outer: 1_000_000 ms = 16 full minutes
        assertEquals(16L, overlaps[0].overlapMinutes)
    }

    @Test
    fun `disjoint events produce no overlap and all-day events are ignored`() {
        val base = 1_000_000_000L
        val a = event(1, "A", base, base + 3_600_000)
        val b = event(2, "B", base + 7_200_000, base + 9_000_000)
        val allDay = event(3, "Birthday", base, base) // zero duration → ignored
        assertTrue(CalendarOverlapDetector.findOverlaps(listOf(a, b)).isEmpty())
        assertTrue(CalendarOverlapDetector.findOverlaps(listOf(a, allDay)).isEmpty())
    }
}

class DailyPulseComposerTest {

    private val telemetry = DeviceTelemetrySnapshot(
        freeRamMb = 3_300,
        totalRamMb = 8_000,
        batteryPercent = 62,
        isCharging = false,
        thermalState = ThermalStateLabel.NOMINAL,
        capturedAtEpochMs = 1_735_000_000_000L,
    )

    private val reminder = ReminderItem(
        id = "r1", title = "خرید نون", triggerAtEpochMs = 1_735_000_000_000L + 3_600_000L,
        timezoneId = "Asia/Tehran", scheduleId = null, isCompleted = false,
        source = "manual", createdAtEpochMs = 1_735_000_000_000L,
    )

    @Test
    fun `persian pulse contains telemetry reminders sunset and jalali date`() {
        val text = DailyPulseComposer.build(
            nowEpochMs = 1_735_000_000_000L,
            locale = AppLocale.PERSIAN,
            telemetry = telemetry,
            remindersToday = listOf(reminder),
            publishTodayCount = 2,
            sunsetTodayMs = 1_735_000_000_000L + 5 * 3_600_000L,
            sunsetCity = "تهران",
        )
        assertTrue(text.contains("۶۲%"))
        assertTrue(text.contains("یادآور"))
        assertTrue(text.contains("خرید نون"))
        assertTrue(text.contains("تهران"))
        assertTrue(text.contains("انتشار"))
    }

    @Test
    fun `english pulse works without sunset`() {
        val text = DailyPulseComposer.build(
            nowEpochMs = 1_735_000_000_000L,
            locale = AppLocale.ENGLISH,
            telemetry = null,
            remindersToday = emptyList(),
            publishTodayCount = 0,
            sunsetTodayMs = null,
            sunsetCity = "Tehran",
        )
        assertTrue(text.contains("Today's pulse"))
        assertTrue(text.contains("No active reminders"))
        assertTrue(text.contains("Sunset unavailable"))
    }
}

class MemoryAnswerComposerTest {

    private fun memory(id: String, topic: String, content: String, updated: Long) = MemoryItem(
        id = id, layer = MemoryLayer.LONG_TERM, topic = topic, content = content,
        keywords = listOf("k"), consentGranted = true,
        createdAtEpochMs = updated, updatedAtEpochMs = updated,
    )

    @Test
    fun `empty hits honestly say not found`() {
        val fa = MemoryAnswerComposer.buildAnswer("جلسه", emptyList(), AppLocale.PERSIAN)
        assertTrue(fa.contains("پیدا نکردم"))
        val en = MemoryAnswerComposer.buildAnswer("meeting", emptyList(), AppLocale.ENGLISH)
        assertTrue(en.contains("Nothing matching"))
    }

    @Test
    fun `hits cite topic content and local source without invention`() {
        val hits = listOf(
            memory("m1", "پروژهٔ جَرویس", "تصمیم گرفتیم معماری local-first را نگه داریم با failover ابری اختیاری", 1_735_000_000_000L),
            memory("m2", "خرید سرور", "سرور خانگی برای بک‌آپ nightly فعال شد", 1_734_000_000_000L),
        )
        val fa = MemoryAnswerComposer.buildAnswer("معماری", hits, AppLocale.PERSIAN)
        assertTrue(fa.contains("پروژهٔ جَرویس"))
        assertTrue(fa.contains("local-first"))
        assertTrue(fa.contains("منبع"))
        assertFalse("must not invent facts absent from memory", fa.contains("پروژه‌های دیگر"))
    }
}
