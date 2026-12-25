package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.ContentItem
import com.jarvis.assistant.core.model.ContentStatus
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.PublishHistoryRecord
import com.jarvis.assistant.core.model.PublishSchedule
import com.jarvis.assistant.core.model.ReminderItem

/**
 * Pure Kotlin domain rules mirroring src/domain/publish.ts:
 * - Scheduling always creates a linked reminder (-30m default) and a publish_history snapshot.
 * - Archiving is soft-delete only; historical publish records are never destroyed.
 * - Restoring returns an archived item to DRAFT and appends a history record.
 */
enum class ContentFilter {
    ALL,
    ACTIVE,
    DRAFT,
    READY,
    SCHEDULED,
    PUBLISHED,
    ARCHIVED,
}

data class CreateScheduleInput(
    val content: ContentItem,
    val platform: PlatformType,
    val scheduledAtEpochMs: Long,
    val reminderOffsetMinutes: Int = 30,
    val notes: String? = null,
)

data class ScheduleBundleResult(
    val schedule: PublishSchedule,
    val reminder: ReminderItem,
    val historyEntry: PublishHistoryRecord,
)

data class ContentHistoryUpdate(
    val contents: List<ContentItem>,
    val history: List<PublishHistoryRecord>,
)

sealed interface CalendarTimelineItem {
    val timestampEpochMs: Long
    val id: String

    data class ScheduleEntry(
        override val id: String,
        override val timestampEpochMs: Long,
        val schedule: PublishSchedule,
        val contentTitle: String,
    ) : CalendarTimelineItem

    data class ReminderEntry(
        override val id: String,
        override val timestampEpochMs: Long,
        val reminder: ReminderItem,
    ) : CalendarTimelineItem
}

object PublishUseCases {
    const val DEFAULT_REMINDER_OFFSET_MINUTES = 30
    const val DEFAULT_TIMEZONE_ID = "Asia/Tehran"

    fun createScheduleWithReminder(
        input: CreateScheduleInput,
        idSuffix: String,
        nowEpochMs: Long,
        timezoneId: String = DEFAULT_TIMEZONE_ID,
    ): ScheduleBundleResult {
        val offsetMinutes = input.reminderOffsetMinutes.coerceAtLeast(0)
        val reminderTriggerMs = input.scheduledAtEpochMs - (offsetMinutes * 60_000L)
        val scheduleId = "sch-$idSuffix"
        val platformLabel = input.platform.name.lowercase()

        val schedule = PublishSchedule(
            id = scheduleId,
            contentId = input.content.id,
            platform = input.platform,
            scheduledAtEpochMs = input.scheduledAtEpochMs,
            status = "scheduled",
            reminderOffsetMinutes = offsetMinutes,
            notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
        )

        val reminder = ReminderItem(
            id = "rem-$idSuffix",
            title = "${input.content.title} ($platformLabel)",
            triggerAtEpochMs = reminderTriggerMs,
            timezoneId = timezoneId,
            scheduleId = scheduleId,
            isCompleted = false,
            source = "publish",
            createdAtEpochMs = nowEpochMs,
        )

        val historyEntry = PublishHistoryRecord(
            id = "hist-$idSuffix",
            contentId = input.content.id,
            contentTitleSnapshot = input.content.title,
            platform = input.platform,
            eventType = "scheduled",
            detail = "Scheduled at epoch ${input.scheduledAtEpochMs} with -${offsetMinutes}m reminder",
            timestampEpochMs = nowEpochMs,
        )

        return ScheduleBundleResult(
            schedule = schedule,
            reminder = reminder,
            historyEntry = historyEntry,
        )
    }

    fun archiveContentSafely(
        contents: List<ContentItem>,
        history: List<PublishHistoryRecord>,
        contentId: String,
        idSuffix: String,
        nowEpochMs: Long,
    ): ContentHistoryUpdate {
        val target = contents.firstOrNull { it.id == contentId }
            ?: return ContentHistoryUpdate(contents, history)

        val updatedContents = contents.map { item ->
            if (item.id == contentId) {
                item.copy(
                    isArchived = true,
                    status = ContentStatus.ARCHIVED,
                    updatedAtEpochMs = nowEpochMs,
                )
            } else {
                item
            }
        }

        // Soft delete rule: never destroy publish history.
        val entry = PublishHistoryRecord(
            id = "hist-arch-$idSuffix",
            contentId = target.id,
            contentTitleSnapshot = target.title,
            platform = PlatformType.INSTAGRAM,
            eventType = "archived",
            detail = "Soft-archived content; historical publish records preserved.",
            timestampEpochMs = nowEpochMs,
        )

        return ContentHistoryUpdate(
            contents = updatedContents,
            history = listOf(entry) + history,
        )
    }

    fun restoreContentItem(
        contents: List<ContentItem>,
        history: List<PublishHistoryRecord>,
        contentId: String,
        idSuffix: String,
        nowEpochMs: Long,
    ): ContentHistoryUpdate {
        val target = contents.firstOrNull { it.id == contentId }
            ?: return ContentHistoryUpdate(contents, history)

        val updatedContents = contents.map { item ->
            if (item.id == contentId) {
                item.copy(
                    isArchived = false,
                    status = ContentStatus.DRAFT,
                    updatedAtEpochMs = nowEpochMs,
                )
            } else {
                item
            }
        }

        val entry = PublishHistoryRecord(
            id = "hist-res-$idSuffix",
            contentId = target.id,
            contentTitleSnapshot = target.title,
            platform = PlatformType.INSTAGRAM,
            eventType = "restored",
            detail = "Restored content from archive to draft.",
            timestampEpochMs = nowEpochMs,
        )

        return ContentHistoryUpdate(
            contents = updatedContents,
            history = listOf(entry) + history,
        )
    }

    fun sortSchedulesChronologically(schedules: List<PublishSchedule>): List<PublishSchedule> =
        schedules.sortedBy { it.scheduledAtEpochMs }

    fun filterContents(
        contents: List<ContentItem>,
        query: String,
        filter: ContentFilter,
    ): List<ContentItem> {
        val q = query.trim().lowercase()
        return contents.filter { item ->
            val matchesFilter = when (filter) {
                ContentFilter.ALL -> true
                ContentFilter.ACTIVE -> !item.isArchived
                ContentFilter.ARCHIVED -> item.isArchived
                ContentFilter.DRAFT -> item.status == ContentStatus.DRAFT
                ContentFilter.READY -> item.status == ContentStatus.READY
                ContentFilter.SCHEDULED -> item.status == ContentStatus.SCHEDULED
                ContentFilter.PUBLISHED -> item.status == ContentStatus.PUBLISHED
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true

            item.title.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.tags.any { it.lowercase().contains(q) }
        }
    }

    fun buildCalendarTimeline(
        contents: List<ContentItem>,
        schedules: List<PublishSchedule>,
        reminders: List<ReminderItem>,
    ): List<CalendarTimelineItem> {
        val titleById = contents.associate { it.id to it.title }
        val scheduleItems = schedules.map { sch ->
            CalendarTimelineItem.ScheduleEntry(
                id = "tl-sch-${sch.id}",
                timestampEpochMs = sch.scheduledAtEpochMs,
                schedule = sch,
                contentTitle = titleById[sch.contentId] ?: sch.contentId,
            )
        }
        val reminderItems = reminders.map { rem ->
            CalendarTimelineItem.ReminderEntry(
                id = "tl-rem-${rem.id}",
                timestampEpochMs = rem.triggerAtEpochMs,
                reminder = rem,
            )
        }
        return (scheduleItems + reminderItems).sortedBy { it.timestampEpochMs }
    }
}
