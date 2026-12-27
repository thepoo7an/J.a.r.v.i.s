package com.jarvis.assistant.ui.calendar

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.domain.CalendarOverlap
import com.jarvis.assistant.core.domain.CalendarOverlapDetector
import com.jarvis.assistant.core.domain.CalendarTimelineItem
import com.jarvis.assistant.core.domain.PublishUseCases
import com.jarvis.assistant.core.domain.SystemCalendarEvent
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.ReminderItem
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import com.jarvis.assistant.platform.calendar.SystemCalendarReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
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
    private val preferences: JarvisPreferences,
) : ViewModel() {

    val locale: StateFlow<AppLocale> = preferences.preferencesFlow
        .map { it.locale }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLocale.PERSIAN)

    private val _systemEvents = MutableStateFlow<List<SystemCalendarEvent>>(emptyList())
    /** Today's timed events from the device calendar — only after an explicit user action + permission. */
    val systemEvents: StateFlow<List<SystemCalendarEvent>> = _systemEvents.asStateFlow()

    private val _systemOverlaps = MutableStateFlow<List<CalendarOverlap>>(emptyList())
    val systemOverlaps: StateFlow<List<CalendarOverlap>> = _systemOverlaps.asStateFlow()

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

    /** Reads today's timed events from the system calendar. Requires READ_CALENDAR at runtime. */
    fun loadSystemCalendar(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val events = runCatching { SystemCalendarReader.todaysTimedEvents(context) }
                .getOrDefault(emptyList())
            _systemEvents.value = events
            _systemOverlaps.value = CalendarOverlapDetector.findOverlaps(events)
        }
    }

    fun clearSystemCalendar() {
        _systemEvents.value = emptyList()
        _systemOverlaps.value = emptyList()
    }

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
