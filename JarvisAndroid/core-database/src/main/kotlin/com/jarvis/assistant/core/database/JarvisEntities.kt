package com.jarvis.assistant.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "contents")
data class ContentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "tags_json") val tagsJson: String,
    val status: String,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "expires_at_epoch_ms") val expiresAtEpochMs: Long? = null,
)

@Entity(
    tableName = "publish_schedules",
    foreignKeys = [
        ForeignKey(
            entity = ContentEntity::class,
            parentColumns = ["id"],
            childColumns = ["content_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("content_id")],
)
data class PublishScheduleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "content_id") val contentId: String,
    val platform: String,
    @ColumnInfo(name = "scheduled_at_epoch_ms") val scheduledAtEpochMs: Long,
    val status: String,
    @ColumnInfo(name = "reminder_offset_min") val reminderOffsetMin: Int,
    val notes: String?,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = PublishScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("schedule_id")],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "trigger_at_epoch_ms") val triggerAtEpochMs: Long,
    @ColumnInfo(name = "timezone_id") val timezoneId: String,
    @ColumnInfo(name = "schedule_id") val scheduleId: String?,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean,
    val source: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

// Intentionally no ForeignKey CASCADE so publish history survives content archiving/purging.
@Entity(tableName = "publish_history")
data class PublishHistoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "content_title_snapshot") val contentTitleSnapshot: String,
    val platform: String,
    @ColumnInfo(name = "event_type") val eventType: String,
    val detail: String,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
)

@Entity(
    tableName = "media_assets",
    foreignKeys = [
        ForeignKey(
            entity = ContentEntity::class,
            parentColumns = ["id"],
            childColumns = ["content_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("content_id")],
)
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "content_id") val contentId: String,
    @ColumnInfo(name = "asset_type") val assetType: String,
    @ColumnInfo(name = "content_uri") val contentUri: String,
    @ColumnInfo(name = "display_label") val displayLabel: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "is_thumbnail") val isThumbnail: Boolean,
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mode: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("conversation_id")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    val role: String,
    val text: String,
    val language: String,
    val intent: String?,
    @ColumnInfo(name = "route_engine") val routeEngine: String?,
    @ColumnInfo(name = "privacy_policy") val privacyPolicy: String?,
    @ColumnInfo(name = "proposed_action_json") val proposedActionJson: String?,
    @ColumnInfo(name = "action_status") val actionStatus: String?,
    val timestamp: Long,
)

@Entity(tableName = "memory_items")
data class MemoryItemEntity(
    @PrimaryKey val id: String,
    val layer: String,
    val topic: String,
    val content: String,
    @ColumnInfo(name = "keywords_json") val keywordsJson: String,
    @ColumnInfo(name = "consent_granted") val consentGranted: Boolean,
    @ColumnInfo(name = "source_conversation_id") val sourceConversationId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "expires_at_epoch_ms") val expiresAtEpochMs: Long? = null,
)

/**
 * Room @Fts4 virtual table indexing consented & local memories without requiring
 * external vector databases or SQLite FTS5 extensions unavailable on older OEM builds.
 */
@Fts4(contentEntity = MemoryItemEntity::class)
@Entity(tableName = "memory_items_fts")
data class MemoryItemFtsEntity(
    val topic: String,
    val content: String,
    @ColumnInfo(name = "keywords_json") val keywordsJson: String,
)

@Entity(
    tableName = "memory_embeddings",
    foreignKeys = [
        ForeignKey(
            entity = MemoryItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["memory_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MemoryEmbeddingEntity(
    @PrimaryKey @ColumnInfo(name = "memory_id") val memoryId: String,
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "vector_blob") val vectorBlob: ByteArray,
    val dimension: Int,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    override fun equals(other: Any?): Boolean =
        other is MemoryEmbeddingEntity && memoryId == other.memoryId && updatedAt == other.updatedAt

    override fun hashCode(): Int = 31 * memoryId.hashCode() + updatedAt.hashCode()
}

@Entity(tableName = "assistant_preferences")
data class AssistantPreferenceEntity(
    @PrimaryKey @ColumnInfo(name = "pref_key") val prefKey: String,
    @ColumnInfo(name = "pref_value") val prefValue: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "automation_rules")
data class AutomationRuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "trigger_type") val triggerType: String,
    @ColumnInfo(name = "trigger_json") val triggerJson: String,
    @ColumnInfo(name = "action_id") val actionId: String,
    @ColumnInfo(name = "action_args_json") val actionArgsJson: String,
    @ColumnInfo(name = "risk_level") val riskLevel: String,
    val enabled: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "automation_executions",
    foreignKeys = [
        ForeignKey(
            entity = AutomationRuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["rule_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("rule_id")],
)
data class AutomationExecutionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "rule_id") val ruleId: String,
    val status: String,
    @ColumnInfo(name = "verification_note") val verificationNote: String,
    @ColumnInfo(name = "executed_at") val executedAt: Long,
)

@Entity(tableName = "device_permissions")
data class DevicePermissionEntity(
    @PrimaryKey @ColumnInfo(name = "permission_id") val permissionId: String,
    @ColumnInfo(name = "granted_last_checked") val grantedLastChecked: Boolean,
    @ColumnInfo(name = "risk_level") val riskLevel: String,
    @ColumnInfo(name = "user_note") val userNote: String?,
    @ColumnInfo(name = "last_checked_at") val lastCheckedAt: Long,
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "action_id") val actionId: String,
    val label: String,
    @ColumnInfo(name = "risk_level") val riskLevel: String,
    val status: String,
    @ColumnInfo(name = "verification_note") val verificationNote: String,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
)

@Entity(tableName = "model_registry")
data class ModelRegistryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val runtime: String,
    val quantization: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "ram_required_mb") val ramRequiredMb: Int,
    @ColumnInfo(name = "persian_tier") val persianTier: String,
    val version: String,
    @ColumnInfo(name = "sha256_hash") val sha256Hash: String,
    @ColumnInfo(name = "local_path") val localPath: String?,
    @ColumnInfo(name = "is_installed") val isInstalled: Boolean,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
)

@Entity(
    tableName = "model_downloads",
    foreignKeys = [
        ForeignKey(
            entity = ModelRegistryEntity::class,
            parentColumns = ["id"],
            childColumns = ["model_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ModelDownloadEntity(
    @PrimaryKey @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "work_manager_id") val workManagerId: String?,
    @ColumnInfo(name = "bytes_downloaded") val bytesDownloaded: Long,
    @ColumnInfo(name = "total_bytes") val totalBytes: Long,
    val state: String,
    @ColumnInfo(name = "error_message") val errorMessage: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "provider_settings")
data class ProviderSettingEntity(
    @PrimaryKey @ColumnInfo(name = "provider_id") val providerId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "base_url") val baseUrl: String?,
    @ColumnInfo(name = "model_name") val modelName: String,
    val enabled: Boolean,
    @ColumnInfo(name = "privacy_policy") val privacyPolicy: String,
    @ColumnInfo(name = "keystore_alias") val keystoreAlias: String?, // Never store plaintext API keys in Room
)
