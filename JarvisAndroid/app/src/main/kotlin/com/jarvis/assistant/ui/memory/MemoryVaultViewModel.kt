package com.jarvis.assistant.ui.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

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
) : ViewModel() {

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
