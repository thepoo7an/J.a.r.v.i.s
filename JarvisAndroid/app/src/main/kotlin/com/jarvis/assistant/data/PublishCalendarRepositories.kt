package com.jarvis.assistant.data

import com.jarvis.assistant.core.database.ContentAndPublishDao
import com.jarvis.assistant.core.database.ContentEntity
import com.jarvis.assistant.core.database.PublishHistoryEntity
import com.jarvis.assistant.core.database.PublishScheduleEntity
import com.jarvis.assistant.core.database.ReminderDao
import com.jarvis.assistant.core.database.ReminderEntity
import com.jarvis.assistant.core.domain.CreateScheduleInput
import com.jarvis.assistant.core.domain.PublishUseCases
import com.jarvis.assistant.core.model.ContentItem
import com.jarvis.assistant.core.model.ContentStatus
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.PublishHistoryRecord
import com.jarvis.assistant.core.model.PublishSchedule
import com.jarvis.assistant.core.model.ReminderItem
import com.jarvis.assistant.platform.alarms.ReminderAlarmScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PublishRepository @Inject constructor(
    private val publishDao: ContentAndPublishDao,
    private val reminderDao: ReminderDao,
    private val alarmScheduler: ReminderAlarmScheduler,
) {
    val contents: Flow<List<ContentItem>> = publishDao.observeAllContents().map { rows ->
        rows.map { it.toDomain() }
    }

    val schedules: Flow<List<PublishSchedule>> = publishDao.observeSchedules().map { rows ->
        rows.map { it.toDomain() }
    }

    val history: Flow<List<PublishHistoryRecord>> = publishDao.observeHistory().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun createContent(
        title: String,
        description: String,
        contentType: String = "short_reel",
        tags: List<String> = emptyList(),
    ): ContentItem {
        val now = System.currentTimeMillis()
        val id = "cnt-${UUID.randomUUID().toString().take(8)}"
        val item = ContentItem(
            id = id,
            title = title.trim(),
            description = description.trim(),
            contentType = contentType,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() },
            status = ContentStatus.DRAFT,
            isArchived = false,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        publishDao.upsertContent(item.toEntity())
        publishDao.insertHistory(
            PublishHistoryEntity(
                id = "hist-${UUID.randomUUID().toString().take(8)}",
                contentId = item.id,
                contentTitleSnapshot = item.title,
                platform = PlatformType.INSTAGRAM.name.lowercase(),
                eventType = "created",
                detail = "Content created as draft",
                timestampEpochMs = now,
            ),
        )
        return item
    }

    suspend fun scheduleWithReminder(
        content: ContentItem,
        platform: PlatformType,
        scheduledAtEpochMs: Long,
        reminderOffsetMinutes: Int = PublishUseCases.DEFAULT_REMINDER_OFFSET_MINUTES,
        notes: String? = null,
    ) {
        val now = System.currentTimeMillis()
        val suffix = UUID.randomUUID().toString().take(8)
        val bundle = PublishUseCases.createScheduleWithReminder(
            input = CreateScheduleInput(
                content = content,
                platform = platform,
                scheduledAtEpochMs = scheduledAtEpochMs,
                reminderOffsetMinutes = reminderOffsetMinutes,
                notes = notes,
            ),
            idSuffix = suffix,
            nowEpochMs = now,
        )

        publishDao.upsertSchedule(bundle.schedule.toEntity())
        publishDao.updateContentStatus(content.id, ContentStatus.SCHEDULED.name.lowercase(), now)
        reminderDao.upsert(bundle.reminder.toEntity())
        publishDao.insertHistory(bundle.historyEntry.toEntity())

        // Schedule native AlarmManager trigger for the -30m linked reminder if in the future.
        if (bundle.reminder.triggerAtEpochMs > now) {
            alarmScheduler.schedule(
                reminderId = bundle.reminder.id,
                title = bundle.reminder.title,
                triggerAtEpochMs = bundle.reminder.triggerAtEpochMs,
            )
        }
    }

    suspend fun softArchive(content: ContentItem) {
        val now = System.currentTimeMillis()
        publishDao.softArchiveContent(content.id, now)
        publishDao.insertHistory(
            PublishHistoryEntity(
                id = "hist-arch-${UUID.randomUUID().toString().take(8)}",
                contentId = content.id,
                contentTitleSnapshot = content.title,
                platform = PlatformType.INSTAGRAM.name.lowercase(),
                eventType = "archived",
                detail = "Soft-archived content; historical publish records preserved.",
                timestampEpochMs = now,
            ),
        )
    }

    suspend fun restore(content: ContentItem) {
        val now = System.currentTimeMillis()
        publishDao.restoreContent(content.id, now)
        publishDao.insertHistory(
            PublishHistoryEntity(
                id = "hist-res-${UUID.randomUUID().toString().take(8)}",
                contentId = content.id,
                contentTitleSnapshot = content.title,
                platform = PlatformType.INSTAGRAM.name.lowercase(),
                eventType = "restored",
                detail = "Restored content from archive to draft.",
                timestampEpochMs = now,
            ),
        )
    }
}

@Singleton
class ReminderRepository @Inject constructor(
    private val reminderDao: ReminderDao,
    private val alarmScheduler: ReminderAlarmScheduler,
) {
    val reminders: Flow<List<ReminderItem>> = reminderDao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun addManualReminder(
        title: String,
        triggerAtEpochMs: Long,
        timezoneId: String = PublishUseCases.DEFAULT_TIMEZONE_ID,
    ): ReminderItem {
        val now = System.currentTimeMillis()
        val item = ReminderItem(
            id = "rem-${UUID.randomUUID().toString().take(8)}",
            title = title.trim(),
            triggerAtEpochMs = triggerAtEpochMs,
            timezoneId = timezoneId,
            scheduleId = null,
            isCompleted = false,
            source = "manual",
            createdAtEpochMs = now,
        )
        reminderDao.upsert(item.toEntity())
        if (item.triggerAtEpochMs > now) {
            alarmScheduler.schedule(
                reminderId = item.id,
                title = item.title,
                triggerAtEpochMs = item.triggerAtEpochMs,
            )
        }
        return item
    }

    suspend fun toggleCompleted(item: ReminderItem) {
        val nextCompleted = !item.isCompleted
        reminderDao.setCompleted(item.id, nextCompleted)
        if (nextCompleted) {
            alarmScheduler.cancel(item.id)
        } else if (item.triggerAtEpochMs > System.currentTimeMillis()) {
            alarmScheduler.schedule(item.id, item.title, item.triggerAtEpochMs)
        }
    }

    suspend fun deleteReminder(id: String) {
        alarmScheduler.cancel(id)
        reminderDao.deleteById(id)
    }
}

private fun ContentEntity.toDomain(): ContentItem = ContentItem(
    id = id,
    title = title,
    description = description,
    contentType = contentType,
    tags = tagsJson.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    status = parseContentStatus(status),
    isArchived = isArchived,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
)

private fun ContentItem.toEntity(): ContentEntity = ContentEntity(
    id = id,
    title = title,
    description = description,
    contentType = contentType,
    tagsJson = tags.joinToString(","),
    status = status.name.lowercase(),
    isArchived = isArchived,
    createdAt = createdAtEpochMs,
    updatedAt = updatedAtEpochMs,
)

private fun PublishScheduleEntity.toDomain(): PublishSchedule = PublishSchedule(
    id = id,
    contentId = contentId,
    platform = parsePlatform(platform),
    scheduledAtEpochMs = scheduledAtEpochMs,
    status = status,
    reminderOffsetMinutes = reminderOffsetMin,
    notes = notes,
)

private fun PublishSchedule.toEntity(): PublishScheduleEntity = PublishScheduleEntity(
    id = id,
    contentId = contentId,
    platform = platform.name.lowercase(),
    scheduledAtEpochMs = scheduledAtEpochMs,
    status = status,
    reminderOffsetMin = reminderOffsetMinutes,
    notes = notes,
)

private fun ReminderEntity.toDomain(): ReminderItem = ReminderItem(
    id = id,
    title = title,
    triggerAtEpochMs = triggerAtEpochMs,
    timezoneId = timezoneId,
    scheduleId = scheduleId,
    isCompleted = isCompleted,
    source = source,
    createdAtEpochMs = createdAt,
)

private fun ReminderItem.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    title = title,
    triggerAtEpochMs = triggerAtEpochMs,
    timezoneId = timezoneId,
    scheduleId = scheduleId,
    isCompleted = isCompleted,
    source = source,
    createdAt = createdAtEpochMs,
)

private fun PublishHistoryEntity.toDomain(): PublishHistoryRecord = PublishHistoryRecord(
    id = id,
    contentId = contentId,
    contentTitleSnapshot = contentTitleSnapshot,
    platform = parsePlatform(platform),
    eventType = eventType,
    detail = detail,
    timestampEpochMs = timestampEpochMs,
)

private fun PublishHistoryRecord.toEntity(): PublishHistoryEntity = PublishHistoryEntity(
    id = id,
    contentId = contentId,
    contentTitleSnapshot = contentTitleSnapshot,
    platform = platform.name.lowercase(),
    eventType = eventType,
    detail = detail,
    timestampEpochMs = timestampEpochMs,
)

private fun parsePlatform(raw: String): PlatformType =
    PlatformType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        ?: PlatformType.INSTAGRAM

private fun parseContentStatus(raw: String): ContentStatus =
    ContentStatus.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        ?: ContentStatus.DRAFT
