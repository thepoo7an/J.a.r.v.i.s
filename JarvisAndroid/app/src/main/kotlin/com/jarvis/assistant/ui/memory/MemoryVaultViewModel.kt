package com.jarvis.assistant.ui.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.domain.MemoryExpiryPreset
import com.jarvis.assistant.core.domain.MemoryIntelligence
import com.jarvis.assistant.core.domain.MemoryIssue
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class PendingMemoryDraft(
    val topic: String,
    val content: String,
    val layer: MemoryLayer,
    val keywords: List<String>,
    val expiryPreset: MemoryExpiryPreset,
)

data class MemoryVaultUiState(
    val items: List<MemoryItem> = emptyList(),
    val searchQuery: String = "",
    val selectedLayer: MemoryLayer? = null,
    val totalCount: Int = 0,
    val consentedCount: Int = 0,
    val expiredCount: Int = 0,
    val compactableCount: Int = 0,
    val nowEpochMs: Long = 0L,
    val pendingConflict: MemoryIssue? = null,
)

@HiltViewModel
class MemoryVaultViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedLayer = MutableStateFlow<MemoryLayer?>(null)
    private val pendingConflict = MutableStateFlow<MemoryIssue?>(null)
    private val pendingDraft = MutableStateFlow<PendingMemoryDraft?>(null)
    private val latestAllItems = MutableStateFlow<List<MemoryItem>>(emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val searchSnapshot = combine(
        memoryRepository.observeAll(null).onEach { latestAllItems.value = it },
        searchQuery,
    ) { allItems, query ->
        allItems to query
    }.mapLatest { (allItems, query) ->
        val hits = if (query.isBlank()) {
            null
        } else {
            memoryRepository.searchConsented(
                query = query,
                layers = MemoryLayer.entries.toSet(),
                limit = 20,
            )
        }
        Triple(allItems, query, hits)
    }

    val uiState: StateFlow<MemoryVaultUiState> = combine(
        searchSnapshot,
        selectedLayer,
        pendingConflict,
    ) { (allItems, query, bm25Hits), layer, conflict ->
        val now = System.currentTimeMillis()
        val filtered = if (query.isNotBlank() && bm25Hits != null) {
            bm25Hits.filter { layer == null || it.layer == layer }
        } else {
            allItems.filter { layer == null || it.layer == layer }
        }
        val activeItems = MemoryIntelligence.filterActive(allItems, now)
        val compactable = activeItems.count {
            !it.topic.startsWith(MemoryIntelligence.COMPACTED_PREFIX_EN) &&
                !it.topic.startsWith(MemoryIntelligence.COMPACTED_PREFIX_FA)
        }
        MemoryVaultUiState(
            items = filtered,
            searchQuery = query,
            selectedLayer = layer,
            totalCount = allItems.size,
            consentedCount = activeItems.count { it.consentGranted },
            expiredCount = allItems.size - activeItems.size,
            compactableCount = compactable,
            nowEpochMs = now,
            pendingConflict = conflict,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MemoryVaultUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onLayerSelected(layer: MemoryLayer?) {
        selectedLayer.value = layer
    }

    /**
     * Checks for duplicate/conflict issues against active memories before saving.
     * Returns true when saved immediately, or false when paused awaiting user confirmation.
     */
    fun addMemory(
        topic: String,
        content: String,
        layer: MemoryLayer,
        keywordsRaw: String,
        expiryPreset: MemoryExpiryPreset = MemoryExpiryPreset.NEVER,
        allowDuplicate: Boolean = false,
    ): Boolean {
        val cleanTopic = topic.trim()
        val cleanContent = content.trim()
        if (cleanTopic.isEmpty() || cleanContent.isEmpty()) return false
        val keywords = keywordsRaw.split(",", "،").map { it.trim() }.filter { it.isNotEmpty() }
        val draft = PendingMemoryDraft(cleanTopic, cleanContent, layer, keywords, expiryPreset)
        val now = System.currentTimeMillis()

        if (!allowDuplicate) {
            val issues = MemoryIntelligence.detectIssues(
                topic = cleanTopic,
                content = cleanContent,
                existing = latestAllItems.value,
                nowEpochMs = now,
            )
            if (issues.isNotEmpty()) {
                pendingDraft.value = draft
                pendingConflict.value = issues.first()
                return false
            }
        }

        persistDraft(draft, replaceExisting = null, now = now)
        return true
    }

    fun resolveConflictReplace() {
        val draft = pendingDraft.value ?: return
        val existing = pendingConflict.value?.existingItem ?: return
        persistDraft(draft, replaceExisting = existing, now = System.currentTimeMillis())
        dismissConflict()
    }

    fun resolveConflictSaveAnyway() {
        val draft = pendingDraft.value ?: return
        persistDraft(draft, replaceExisting = null, now = System.currentTimeMillis())
        dismissConflict()
    }

    fun dismissConflict() {
        pendingConflict.value = null
        pendingDraft.value = null
    }

    private fun persistDraft(
        draft: PendingMemoryDraft,
        replaceExisting: MemoryItem?,
        now: Long,
    ) {
        viewModelScope.launch {
            memoryRepository.upsert(
                MemoryItem(
                    id = replaceExisting?.id ?: "mem-${UUID.randomUUID().toString().take(8)}",
                    layer = draft.layer,
                    topic = draft.topic,
                    content = draft.content,
                    keywords = draft.keywords,
                    consentGranted = replaceExisting?.consentGranted ?: true,
                    createdAtEpochMs = replaceExisting?.createdAtEpochMs ?: now,
                    updatedAtEpochMs = now,
                    sourceConversationId = replaceExisting?.sourceConversationId,
                    expiresAtEpochMs = draft.expiryPreset.expiresAtFrom(now),
                ),
            )
        }
    }

    fun toggleConsent(item: MemoryItem) {
        viewModelScope.launch {
            memoryRepository.setConsent(item.id, !item.consentGranted)
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            memoryRepository.delete(id)
        }
    }

    fun purgeExpired() {
        viewModelScope.launch {
            memoryRepository.purgeExpired(System.currentTimeMillis())
        }
    }

    fun compactOlder(isPersian: Boolean) {
        val now = System.currentTimeMillis()
        val plan = MemoryIntelligence.buildLocalCompactionSummary(
            items = latestAllItems.value,
            nowEpochMs = now,
            maxItems = 5,
            isPersian = isPersian,
        ) ?: return
        viewModelScope.launch {
            memoryRepository.upsert(plan.summaryItem)
            for (sourceId in plan.sourceIds) {
                memoryRepository.delete(sourceId)
            }
        }
    }
}
