package com.jarvis.assistant.ui.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.domain.MemoryAnswerComposer
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.core.datastore.JarvisPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class MemoryAskState(
    val busy: Boolean = false,
    val answer: String? = null,
)

data class MemoryVaultUiState(
    val items: List<MemoryItem> = emptyList(),
    val searchQuery: String = "",
    val selectedLayer: MemoryLayer? = null,
    val totalCount: Int = 0,
    val consentedCount: Int = 0,
)

@HiltViewModel
class MemoryVaultViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val preferences: JarvisPreferences,
) : ViewModel() {

    private val _askState = MutableStateFlow(MemoryAskState())
    val askState: StateFlow<MemoryAskState> = _askState.asStateFlow()

    private val searchQuery = MutableStateFlow("")
    private val selectedLayer = MutableStateFlow<MemoryLayer?>(null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val searchSnapshot = combine(
        memoryRepository.observeAll(null),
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
    ) { (allItems, query, bm25Hits), layer ->
        val filtered = if (query.isNotBlank() && bm25Hits != null) {
            bm25Hits.filter { layer == null || it.layer == layer }
        } else {
            allItems.filter { layer == null || it.layer == layer }
        }
        MemoryVaultUiState(
            items = filtered,
            searchQuery = query,
            selectedLayer = layer,
            totalCount = allItems.size,
            consentedCount = allItems.count { it.consentGranted },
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
     * «Ask your memory» — extractive answer from consented LOCAL memory only.
     * No LLM anywhere in this path, so nothing that is not in the user's memory can be invented.
     */
    fun askMemory(query: String) {
        val clean = query.trim()
        if (clean.isBlank() || _askState.value.busy) return
        viewModelScope.launch {
            _askState.value = MemoryAskState(busy = true, answer = _askState.value.answer)
            val locale = runCatching { preferences.preferencesFlow.first().locale }.getOrDefault(AppLocale.PERSIAN)
            val hits = runCatching {
                memoryRepository.searchConsented(
                    query = clean,
                    layers = MemoryLayer.entries.toSet(),
                    limit = 5,
                )
            }.getOrDefault(emptyList())
            _askState.value = MemoryAskState(
                busy = false,
                answer = MemoryAnswerComposer.buildAnswer(clean, hits, locale),
            )
        }
    }

    fun clearAskAnswer() {
        _askState.value = MemoryAskState()
    }

    fun addMemory(
        topic: String,
        content: String,
        layer: MemoryLayer,
        keywordsRaw: String,
    ) {
        if (topic.isBlank() || content.isBlank()) return
        val now = System.currentTimeMillis()
        val keywords = keywordsRaw.split(",", "،").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            memoryRepository.upsert(
                MemoryItem(
                    id = "mem-${UUID.randomUUID().toString().take(8)}",
                    layer = layer,
                    topic = topic.trim(),
                    content = content.trim(),
                    keywords = keywords,
                    consentGranted = true,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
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
}
