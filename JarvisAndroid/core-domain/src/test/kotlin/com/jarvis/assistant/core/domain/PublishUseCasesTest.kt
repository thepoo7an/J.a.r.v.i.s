package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.ContentItem
import com.jarvis.assistant.core.model.ContentStatus
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.PublishHistoryRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublishUseCasesTest {

    private fun sampleContent(
        id: String = "cnt-1",
        title: String = "New Music Edit",
        status: ContentStatus = ContentStatus.READY,
        archived: Boolean = false,
    ) = ContentItem(
        id = id,
        title = title,
        description = "Synth reel",
        contentType = "video_edit",
        tags = listOf("music", "reel"),
        status = status,
        isArchived = archived,
        createdAtEpochMs = 1_700_000_000_000L,
        updatedAtEpochMs = 1_700_000_000_000L,
    )

    @Test
    fun createScheduleWithReminder_linksMinus30MinReminderAndHistory() {
        val scheduledAt = 1_700_100_000_000L
        val now = 1_700_050_000_000L
        val bundle = PublishUseCases.createScheduleWithReminder(
            input = CreateScheduleInput(
                content = sampleContent(),
                platform = PlatformType.INSTAGRAM,
                scheduledAtEpochMs = scheduledAt,
                reminderOffsetMinutes = 30,
            ),
            idSuffix = "test1",
            nowEpochMs = now,
        )

        assertEquals(bundle.schedule.id, bundle.reminder.scheduleId)
        assertEquals(scheduledAt - 30 * 60_000L, bundle.reminder.triggerAtEpochMs)
        assertEquals("publish", bundle.reminder.source)
        assertEquals("scheduled", bundle.historyEntry.eventType)
        assertEquals("New Music Edit", bundle.historyEntry.contentTitleSnapshot)
    }

    @Test
    fun archiveContentSafely_softDeletesAndPreservesExistingHistory() {
        val contents = listOf(sampleContent(status = ContentStatus.PUBLISHED))
        val existingHistory = listOf(
            PublishHistoryRecord(
                id = "h1",
                contentId = "cnt-1",
                contentTitleSnapshot = "New Music Edit",
                platform = PlatformType.TIKTOK,
                eventType = "published",
                detail = "Published to TikTok",
                timestampEpochMs = 1_700_000_100_000L,
            ),
        )

        val result = PublishUseCases.archiveContentSafely(
            contents = contents,
            history = existingHistory,
            contentId = "cnt-1",
            idSuffix = "arch1",
            nowEpochMs = 1_700_000_200_000L,
        )

        assertTrue(result.contents.single().isArchived)
        assertEquals(ContentStatus.ARCHIVED, result.contents.single().status)
        assertEquals(2, result.history.size)
        assertEquals("archived", result.history.first().eventType)
        assertEquals("published", result.history.last().eventType)
        assertTrue(PublishUseCases.filterContents(result.contents, "", ContentFilter.ACTIVE).isEmpty())
        assertEquals(1, PublishUseCases.filterContents(result.contents, "", ContentFilter.ARCHIVED).size)
    }

    @Test
    fun restoreContentItem_returnsArchivedItemToDraftAndLogsHistory() {
        val contents = listOf(sampleContent(status = ContentStatus.ARCHIVED, archived = true))
        val result = PublishUseCases.restoreContentItem(
            contents = contents,
            history = emptyList(),
            contentId = "cnt-1",
            idSuffix = "res1",
            nowEpochMs = 1_700_000_300_000L,
        )

        assertFalse(result.contents.single().isArchived)
        assertEquals(ContentStatus.DRAFT, result.contents.single().status)
        assertEquals("restored", result.history.single().eventType)
    }

    @Test
    fun buildCalendarTimeline_mergesSchedulesAndRemindersChronologically() {
        val content = sampleContent()
        val bundle = PublishUseCases.createScheduleWithReminder(
            input = CreateScheduleInput(
                content = content,
                platform = PlatformType.YOUTUBE_SHORTS,
                scheduledAtEpochMs = 1_700_100_000_000L,
                reminderOffsetMinutes = 30,
            ),
            idSuffix = "tl1",
            nowEpochMs = 1_700_000_000_000L,
        )

        val timeline = PublishUseCases.buildCalendarTimeline(
            contents = listOf(content),
            schedules = listOf(bundle.schedule),
            reminders = listOf(bundle.reminder),
        )

        assertEquals(2, timeline.size)
        assertTrue(timeline.first() is CalendarTimelineItem.ReminderEntry)
        assertTrue(timeline.last() is CalendarTimelineItem.ScheduleEntry)
    }
}
