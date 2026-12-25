package com.jarvis.assistant.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.domain.CalendarTimelineItem
import com.jarvis.assistant.core.domain.PublishUseCases
import com.jarvis.assistant.core.model.ReminderItem
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CalendarUiState(
    val timeline: List<CalendarTimelineItem> = emptyList(),
    val activeReminderCount: Int = 0,
    val scheduleCount: Int = 0,
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val publishRepository: PublishRepository,
    private val reminderRepository: ReminderRepository,
) : ViewModel() {

    val uiState: StateFlow<CalendarUiState> = combine(
        publishRepository.contents,
        publishRepository.schedules,
        reminderRepository.reminders,
    ) { contents, schedules, reminders ->
        CalendarUiState(
            timeline = PublishUseCases.buildCalendarTimeline(contents, schedules, reminders),
            activeReminderCount = reminders.count { !it.isCompleted },
            scheduleCount = schedules.size,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(),
    )

    fun addManualReminder(title: String, hoursFromNow: Int = 2) {
        if (title.isBlank()) return
        val triggerAt = System.currentTimeMillis() + (hoursFromNow.coerceAtLeast(1) * 3_600_000L)
        viewModelScope.launch {
            reminderRepository.addManualReminder(
                title = title,
                triggerAtEpochMs = triggerAt,
            )
        }
    }

    fun toggleCompleted(reminder: ReminderItem) {
        viewModelScope.launch {
            reminderRepository.toggleCompleted(reminder)
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            reminderRepository.deleteReminder(reminderId)
        }
    }
}
