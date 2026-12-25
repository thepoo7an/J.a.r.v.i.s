package com.jarvis.assistant.ui.publish

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.domain.ContentFilter
import com.jarvis.assistant.core.domain.PublishUseCases
import com.jarvis.assistant.core.model.ContentItem
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.PublishHistoryRecord
import com.jarvis.assistant.core.model.PublishSchedule
import com.jarvis.assistant.data.PublishRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PublishUiState(
    val contents: List<ContentItem> = emptyList(),
    val schedules: List<PublishSchedule> = emptyList(),
    val history: List<PublishHistoryRecord> = emptyList(),
    val searchQuery: String = "",
    val filter: ContentFilter = ContentFilter.ACTIVE,
)

@HiltViewModel
class PublishViewModel @Inject constructor(
    private val publishRepository: PublishRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow(ContentFilter.ACTIVE)

    val uiState: StateFlow<PublishUiState> = combine(
        publishRepository.contents,
        publishRepository.schedules,
        publishRepository.history,
        searchQuery,
        activeFilter,
    ) { allContents, schedules, history, query, filter ->
        PublishUiState(
            contents = PublishUseCases.filterContents(allContents, query, filter),
            schedules = PublishUseCases.sortSchedulesChronologically(schedules),
            history = history,
            searchQuery = query,
            filter = filter,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PublishUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterChange(filter: ContentFilter) {
        activeFilter.value = filter
    }

    fun createContent(
        title: String,
        description: String,
        tagsRaw: String,
    ) {
        if (title.isBlank()) return
        val tags = tagsRaw.split(",", "،").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            publishRepository.createContent(
                title = title,
                description = description,
                tags = tags,
            )
        }
    }

    fun scheduleContent(
        content: ContentItem,
        platform: PlatformType,
        hoursFromNow: Int = 24,
        reminderOffsetMinutes: Int = PublishUseCases.DEFAULT_REMINDER_OFFSET_MINUTES,
        notes: String? = null,
    ) {
        val scheduledAt = System.currentTimeMillis() + (hoursFromNow.coerceAtLeast(1) * 3_600_000L)
        viewModelScope.launch {
            publishRepository.scheduleWithReminder(
                content = content,
                platform = platform,
                scheduledAtEpochMs = scheduledAt,
                reminderOffsetMinutes = reminderOffsetMinutes,
                notes = notes,
            )
        }
    }

    fun archiveContent(content: ContentItem) {
        viewModelScope.launch {
            publishRepository.softArchive(content)
        }
    }

    fun restoreContent(content: ContentItem) {
        viewModelScope.launch {
            publishRepository.restore(content)
        }
    }
}
