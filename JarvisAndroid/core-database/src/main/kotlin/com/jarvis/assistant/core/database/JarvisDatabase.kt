package com.jarvis.assistant.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY trigger_at_epoch_ms ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE is_completed = 0 ORDER BY trigger_at_epoch_ms ASC")
    suspend fun getActiveReminders(): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ReminderEntity)

    @Query("UPDATE reminders SET is_completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: String, completed: Boolean)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_items ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_items WHERE layer = :layer ORDER BY updated_at DESC")
    fun observeByLayer(layer: String): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_items WHERE consent_granted = 1")
    suspend fun getConsented(): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MemoryItemEntity)

    @Query("UPDATE memory_items SET consent_granted = :granted WHERE id = :id")
    suspend fun setConsent(id: String, granted: Boolean)

    @Query("DELETE FROM memory_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memory_items WHERE layer = :layer")
    suspend fun clearLayer(layer: String)
}

@Dao
interface ActionLogDao {
    @Query("SELECT * FROM action_logs ORDER BY timestamp_epoch_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ActionLogEntity)
}

@Dao
interface ContentAndPublishDao {
    @Query("SELECT * FROM contents WHERE is_archived = 0 ORDER BY updated_at DESC")
    fun observeActiveContents(): Flow<List<ContentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContent(item: ContentEntity)

    @Query("UPDATE contents SET is_archived = 1, status = 'archived', updated_at = :now WHERE id = :id")
    suspend fun softArchiveContent(id: String, now: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: PublishScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PublishHistoryEntity)

    @Query("SELECT * FROM publish_history ORDER BY timestamp_epoch_ms DESC")
    fun observeHistory(): Flow<List<PublishHistoryEntity>>
}

@Database(
    entities = [
        ContentEntity::class,
        PublishScheduleEntity::class,
        ReminderEntity::class,
        PublishHistoryEntity::class,
        MediaAssetEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        MemoryItemEntity::class,
        MemoryEmbeddingEntity::class,
        AssistantPreferenceEntity::class,
        AutomationRuleEntity::class,
        AutomationExecutionEntity::class,
        DevicePermissionEntity::class,
        ActionLogEntity::class,
        ModelRegistryEntity::class,
        ModelDownloadEntity::class,
        ProviderSettingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun memoryDao(): MemoryDao
    abstract fun actionLogDao(): ActionLogDao
    abstract fun contentAndPublishDao(): ContentAndPublishDao

    companion object {
        const val DATABASE_NAME = "jarvis_assistant.db"
    }
}
