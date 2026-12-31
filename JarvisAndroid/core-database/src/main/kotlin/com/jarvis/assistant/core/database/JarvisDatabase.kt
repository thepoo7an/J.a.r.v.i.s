package com.jarvis.assistant.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    @Query(
        """
        SELECT memory_items.* FROM memory_items
        JOIN memory_items_fts ON memory_items.rowid = memory_items_fts.rowid
        WHERE memory_items_fts MATCH :ftsQuery
          AND memory_items.consent_granted = 1
        LIMIT :limit
        """,
    )
    suspend fun searchConsentedFts(ftsQuery: String, limit: Int = 20): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MemoryItemEntity)

    @Query("UPDATE memory_items SET consent_granted = :granted WHERE id = :id")
    suspend fun setConsent(id: String, granted: Boolean)

    @Query("DELETE FROM memory_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memory_items WHERE layer = :layer")
    suspend fun clearLayer(layer: String)

    @Query("DELETE FROM memory_items WHERE expires_at_epoch_ms IS NOT NULL AND expires_at_epoch_ms <= :nowEpochMs")
    suspend fun purgeExpired(nowEpochMs: Long): Int
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY updated_at DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM messages WHERE conversation_id = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Query("UPDATE messages SET action_status = :status WHERE id = :messageId")
    suspend fun updateMessageActionStatus(messageId: String, status: String)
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
    @Query("SELECT * FROM contents ORDER BY updated_at DESC")
    fun observeAllContents(): Flow<List<ContentEntity>>

    @Query("SELECT * FROM contents WHERE is_archived = 0 ORDER BY updated_at DESC")
    fun observeActiveContents(): Flow<List<ContentEntity>>

    @Query("SELECT * FROM contents WHERE is_archived = 1 ORDER BY updated_at DESC")
    fun observeArchivedContents(): Flow<List<ContentEntity>>

    @Query("SELECT * FROM contents WHERE id = :id LIMIT 1")
    suspend fun getContentById(id: String): ContentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContent(item: ContentEntity)

    @Query("UPDATE contents SET is_archived = 1, status = 'archived', updated_at = :now WHERE id = :id")
    suspend fun softArchiveContent(id: String, now: Long)

    @Query("UPDATE contents SET is_archived = 0, status = 'draft', updated_at = :now WHERE id = :id")
    suspend fun restoreContent(id: String, now: Long)

    @Query("UPDATE contents SET status = :status, updated_at = :now WHERE id = :id")
    suspend fun updateContentStatus(id: String, status: String, now: Long)

    @Query("SELECT * FROM publish_schedules ORDER BY scheduled_at_epoch_ms ASC")
    fun observeSchedules(): Flow<List<PublishScheduleEntity>>

    @Query("SELECT * FROM publish_schedules WHERE content_id = :contentId ORDER BY scheduled_at_epoch_ms ASC")
    suspend fun getSchedulesForContent(contentId: String): List<PublishScheduleEntity>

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
        MemoryItemFtsEntity::class,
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
    version = 3,
    exportSchema = true,
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun memoryDao(): MemoryDao
    abstract fun conversationDao(): ConversationDao
    abstract fun actionLogDao(): ActionLogDao
    abstract fun contentAndPublishDao(): ContentAndPublishDao

    companion object {
        const val DATABASE_NAME = "jarvis_assistant.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `memory_items_fts`
                    USING FTS4(`topic` TEXT NOT NULL, `content` TEXT NOT NULL, `keywords_json` TEXT NOT NULL, content=`memory_items`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_items_fts_BEFORE_UPDATE
                    BEFORE UPDATE ON `memory_items`
                    BEGIN DELETE FROM `memory_items_fts` WHERE `docid`=OLD.`rowid`; END
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_items_fts_BEFORE_DELETE
                    BEFORE DELETE ON `memory_items`
                    BEGIN DELETE FROM `memory_items_fts` WHERE `docid`=OLD.`rowid`; END
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_items_fts_AFTER_UPDATE
                    AFTER UPDATE ON `memory_items`
                    BEGIN INSERT INTO `memory_items_fts`(`docid`, `topic`, `content`, `keywords_json`)
                    VALUES (NEW.`rowid`, NEW.`topic`, NEW.`content`, NEW.`keywords_json`); END
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_memory_items_fts_AFTER_INSERT
                    AFTER INSERT ON `memory_items`
                    BEGIN INSERT INTO `memory_items_fts`(`docid`, `topic`, `content`, `keywords_json`)
                    VALUES (NEW.`rowid`, NEW.`topic`, NEW.`content`, NEW.`keywords_json`); END
                    """.trimIndent(),
                )
                db.execSQL(
                    "INSERT INTO `memory_items_fts`(`memory_items_fts`) VALUES('rebuild')",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `memory_items` ADD COLUMN `expires_at_epoch_ms` INTEGER DEFAULT NULL",
                )
            }
        }
    }
}
