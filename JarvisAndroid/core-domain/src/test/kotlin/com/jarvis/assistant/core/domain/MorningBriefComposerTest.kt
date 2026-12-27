package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.PublishSchedule
import com.jarvis.assistant.core.model.ReminderItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MorningBriefComposerTest {

    private fun reminder(id: String, title: String, at: Long, done: Boolean = false) =
        ReminderItem(
            id = id, title = title, triggerAtEpochMs = at, timezoneId = "Asia/Tehran",
            scheduleId = null, isCompleted = done, source = "manual", createdAtEpochMs = at,
        )

    private fun schedule(id: String, at: Long) = PublishSchedule(
        id = id, contentId = "cnt-$id", platform = PlatformType.INSTAGRAM,
        scheduledAtEpochMs = at, status = "scheduled",
    )

    private val now = 1_735_000_000_000L // fixed instant, timezone-agnostic assertions only

    @Test
    fun `empty day still produces greeting and closing`() {
        val fa = MorningBriefComposer.build(now, AppLocale.PERSIAN, emptyList(), emptyList())
        assertTrue(fa.contains("صبح بخیر"))
        assertTrue(fa.contains("روز خوبی داشته باشی"))
        val en = MorningBriefComposer.build(now, AppLocale.ENGLISH, emptyList(), emptyList())
        assertTrue(en.contains("Good morning"))
        assertTrue(en.contains("Have a great day"))
    }

    @Test
    fun `lists active reminders and completed ones are hidden, capped at three`() {
        val items = listOf(
            reminder("1", "خرید نون", now + 1_000),
            reminder("2", "تماس با مامان", now + 2_000),
            reminder("3", "ورزش", now + 3_000),
            reminder("4", "جلسهٔ تیم", now + 4_000),
            reminder("5", "هرس گیاه", now + 500, done = true),
        )
        val text = MorningBriefComposer.build(now, AppLocale.PERSIAN, items, emptyList())
        assertTrue(text.contains("4 یادآوری"))
        assertTrue(text.contains("خرید نون"))
        assertFalse("completed reminder must not be listed", text.contains("هرس گیاه"))
        assertTrue("capped listing keeps overflow count", text.contains("1 مورد دیگر"))
    }

    @Test
    fun `publish schedules are counted with times`() {
        val schedules = listOf(schedule("a", now + 3_600_000))
        val text = MorningBriefComposer.build(now, AppLocale.ENGLISH, emptyList(), schedules)
        assertTrue(text.contains("1 scheduled publish"))
    }

    @Test
    fun `research headline is only appended when provided`() {
        val withNews = MorningBriefComposer.build(now, AppLocale.ENGLISH, emptyList(), emptyList(), "Markets stabilize after the Fed decision")
        assertTrue(withNews.contains("Markets stabilize"))
        val withoutNews = MorningBriefComposer.build(now, AppLocale.ENGLISH, emptyList(), emptyList(), null)
        assertFalse(withoutNews.contains("From the world"))
    }
}
