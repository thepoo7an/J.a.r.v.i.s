package com.jarvis.assistant.data

import com.jarvis.assistant.core.database.ActionLogDao
import com.jarvis.assistant.core.database.ActionLogEntity
import com.jarvis.assistant.core.database.MemoryDao
import com.jarvis.assistant.core.database.MemoryItemEntity
import com.jarvis.assistant.core.domain.ConsentPolicyEngine
import com.jarvis.assistant.core.domain.MemoryIntelligence
import com.jarvis.assistant.core.domain.MemorySearchEngine
import com.jarvis.assistant.core.domain.SemanticRetriever
import com.jarvis.assistant.core.model.ActionLogRecord
import com.jarvis.assistant.core.model.AgentActivityEvent
import com.jarvis.assistant.core.model.AgentActivityPhase
import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.ConsentGrant
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.core.model.RiskLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed MemoryRepository using FTS4 pre-filtering, pure Kotlin BM25 ranking,
 * plus a local char n-gram semantic re-rank (RRF fusion).
 * Always enforces consentGranted == true before surfacing any item to the orchestrator.
 */
@Singleton
class RoomMemoryRepository @Inject constructor(
    private val memoryDao: MemoryDao,
) : MemoryRepository {

    override fun observeAll(layer: MemoryLayer?): Flow<List<MemoryItem>> {
        val source = if (layer == null) {
            memoryDao.observeAll()
        } else {
            memoryDao.observeByLayer(layer.name.lowercase())
        }
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun upsert(item: MemoryItem): Result<Unit> = runCatching {
        memoryDao.upsert(item.toEntity())
    }

    override suspend fun setConsent(id: String, granted: Boolean): Result<Unit> = runCatching {
        memoryDao.setConsent(id, granted)
    }

    override suspend fun delete(id: String): Result<Unit> = runCatching {
        memoryDao.deleteById(id)
    }

    override suspend fun searchConsented(
        query: String,
        layers: Set<MemoryLayer>,
        limit: Int,
    ): List<MemoryItem> {
        val now = System.currentTimeMillis()
        val ftsQuery = MemorySearchEngine.buildFtsMatchQuery(query)
        val candidates = if (ftsQuery.isNotEmpty()) {
            runCatching { memoryDao.searchConsentedFts(ftsQuery, limit = 30) }
                .getOrElse { memoryDao.getConsented() }
        } else {
            memoryDao.getConsented()
        }.map { it.toDomain() }
            .let { MemoryIntelligence.filterActive(it, now) }

        return SemanticRetriever.rankHybrid(
            query = query,
            candidates = candidates,
            allowedLayers = layers,
            limit = limit,
            nowEpochMs = now,
        )
    }

    override suspend fun clearLayer(layer: MemoryLayer): Result<Unit> = runCatching {
        memoryDao.clearLayer(layer.name.lowercase())
    }

    override suspend fun purgeExpired(nowEpochMs: Long): Result<Int> = runCatching {
        memoryDao.purgeExpired(nowEpochMs)
    }
}

@Singleton
class ActionLogRepository @Inject constructor(
    private val actionLogDao: ActionLogDao,
) {
    val recentLogs: Flow<List<ActionLogRecord>> = actionLogDao.observeRecent(50).map { rows ->
        rows.map { row ->
            ActionLogRecord(
                id = row.id,
                actionId = row.actionId,
                label = row.label,
                riskLevel = RiskLevel.entries.firstOrNull { it.name == row.riskLevel } ?: RiskLevel.L2,
                status = row.status,
                verificationNote = row.verificationNote,
                timestampEpochMs = row.timestampEpochMs,
            )
        }
    }

    suspend fun append(
        actionId: String,
        label: String,
        riskLevel: RiskLevel,
        status: String,
        verificationNote: String,
    ) {
        actionLogDao.insert(
            ActionLogEntity(
                id = "log-${UUID.randomUUID().toString().take(8)}",
                actionId = actionId,
                label = label,
                riskLevel = riskLevel.name,
                status = status,
                verificationNote = verificationNote,
                timestampEpochMs = System.currentTimeMillis(),
            ),
        )
    }
}

/**
 * In-memory live stream of agent activity phases displayed in the OLED HUD strip
 * and Capabilities live feed (Planning / Waiting Approval / Running / Verified / Blocked).
 */
@Singleton
class AgentActivityTracker @Inject constructor() {
    private val _events = MutableStateFlow<List<AgentActivityEvent>>(emptyList())
    val events: StateFlow<List<AgentActivityEvent>> = _events.asStateFlow()

    fun emit(
        label: String,
        actionId: String,
        riskLevel: RiskLevel,
        phase: AgentActivityPhase,
        detail: String,
    ) {
        val event = AgentActivityEvent(
            id = "act-${UUID.randomUUID().toString().take(8)}",
            label = label,
            actionId = actionId,
            riskLevel = riskLevel,
            phase = phase,
            detail = detail,
            timestampEpochMs = System.currentTimeMillis(),
        )
        _events.update { current -> (listOf(event) + current).take(40) }
    }

    fun clear() {
        _events.value = emptyList()
    }
}

/**
 * Holds active time-limited consent leases for sensitive device capabilities.
 * All leases start revoked (fail-closed) and can be killed instantly via Kill Switch.
 */
@Singleton
class ConsentLeaseManager @Inject constructor(
    private val activityTracker: AgentActivityTracker,
) {
    private val initialGrants = ConsentPolicyEngine.SENSITIVE_CAPABILITIES.associateWith { perm ->
        ConsentGrant(permission = perm)
    }

    private val _leases = MutableStateFlow(initialGrants)
    val leases: StateFlow<Map<AndroidPermissionType, ConsentGrant>> = _leases.asStateFlow()

    fun grant(permission: AndroidPermissionType, durationMinutes: Int) {
        val grant = ConsentPolicyEngine.grantLease(
            permission = permission,
            durationMinutes = durationMinutes,
            nowEpochMs = System.currentTimeMillis(),
        )
        _leases.update { it + (permission to grant) }
        activityTracker.emit(
            label = "${permission.name} lease (${durationMinutes}m)",
            actionId = "consent_grant",
            riskLevel = RiskLevel.L3,
            phase = AgentActivityPhase.VERIFIED,
            detail = "Temporary lease activated for $durationMinutes minutes",
        )
    }

    fun revoke(permission: AndroidPermissionType) {
        _leases.update { it + (permission to ConsentPolicyEngine.revokeLease(permission)) }
        activityTracker.emit(
            label = "${permission.name} revoked",
            actionId = "consent_revoke",
            riskLevel = RiskLevel.L2,
            phase = AgentActivityPhase.EXPIRED,
            detail = "Lease revoked manually",
        )
    }

    fun triggerKillSwitch() {
        _leases.update { ConsentPolicyEngine.killAll(it) }
        activityTracker.emit(
            label = "EMERGENCY KILL SWITCH",
            actionId = "kill_switch",
            riskLevel = RiskLevel.L4,
            phase = AgentActivityPhase.BLOCKED,
            detail = "All temporary sensitive device leases immediately revoked",
        )
    }

    fun isActive(permission: AndroidPermissionType): Boolean =
        _leases.value[permission]?.isActive(System.currentTimeMillis()) == true
}

private fun MemoryItemEntity.toDomain(): MemoryItem = MemoryItem(
    id = id,
    layer = MemoryLayer.entries.firstOrNull { it.name.equals(layer, ignoreCase = true) }
        ?: MemoryLayer.LONG_TERM,
    topic = topic,
    content = content,
    keywords = keywordsJson.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    consentGranted = consentGranted,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
    sourceConversationId = sourceConversationId,
    expiresAtEpochMs = expiresAtEpochMs,
)

private fun MemoryItem.toEntity(): MemoryItemEntity = MemoryItemEntity(
    id = id,
    layer = layer.name.lowercase(),
    topic = topic,
    content = content,
    keywordsJson = keywords.joinToString(","),
    consentGranted = consentGranted,
    sourceConversationId = sourceConversationId,
    createdAt = createdAtEpochMs,
    updatedAt = updatedAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
)
