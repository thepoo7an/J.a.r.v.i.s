package com.jarvis.assistant.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.domain.DailyPulseComposer
import com.jarvis.assistant.core.domain.MorningBriefComposer
import com.jarvis.assistant.core.domain.SolarCalculator
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import com.jarvis.assistant.platform.alarms.NightlyBriefScheduler
import com.jarvis.assistant.platform.cloud.CloudChatCoordinator
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import com.jarvis.assistant.platform.telemetry.NetworkCapabilityProbe
import com.jarvis.assistant.platform.voice.AndroidTtsProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import javax.inject.Inject

data class BriefUiState(
    val busy: Boolean = false,
    val text: String? = null,
    val nightlyEnabled: Boolean = false,
)

data class DailyPulseState(
    val busy: Boolean = false,
    val text: String? = null,
    val city: String = "تهران",
    val latitude: Double = 35.6892,
    val longitude: Double = 51.3890,
    val locationError: Boolean = false,
)

/**
 * Builds the Persian/English morning brief on demand:
 * today's reminders + today's scheduled publishes (local, offline-capable),
 * plus — only when online — a single grounded tech headline via the research path.
 * Speaks the result through the local TTS. Never runs in the background.
 */
@HiltViewModel
class AssistantBriefViewModel @Inject constructor(
    private val reminderRepository: ReminderRepository,
    private val publishRepository: PublishRepository,
    private val networkProbe: NetworkCapabilityProbe,
    private val preferences: JarvisPreferences,
    private val cloudCoordinator: CloudChatCoordinator,
    private val ttsProvider: AndroidTtsProvider,
    private val nightlyScheduler: NightlyBriefScheduler,
    private val telemetryMonitor: DeviceTelemetryMonitor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BriefUiState())
    val uiState: StateFlow<BriefUiState> = _uiState.asStateFlow()

    private val _dailyPulse = MutableStateFlow(DailyPulseState())
    val dailyPulse: StateFlow<DailyPulseState> = _dailyPulse.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = preferences.preferencesFlow.first()
            _uiState.update { it.copy(nightlyEnabled = prefs.nightlyBriefEnabled) }
            _dailyPulse.update {
                it.copy(city = prefs.dailyCity, latitude = prefs.dailySunsetLat, longitude = prefs.dailySunsetLng)
            }
        }
    }

    fun buildBrief() {
        viewModelScope.launch {
            if (_uiState.value.busy) return@launch
            _uiState.update { it.copy(busy = true) }
            val prefs = preferences.preferencesFlow.first()
            val locale = prefs.locale
            val now = System.currentTimeMillis()
            val (dayStart, dayEnd) = dayRange(now)
            val reminders = reminderRepository.reminders.first()
                .filter { it.triggerAtEpochMs in dayStart until dayEnd }
            val schedules = publishRepository.schedules.first()
                .filter { it.scheduledAtEpochMs in dayStart until dayEnd }

            // Grounded headline only when online; total absence is fine — the brief works offline.
            var headline: String? = null
            if (networkProbe.isOnline()) {
                val prompt = if (locale == com.jarvis.assistant.core.model.AppLocale.PERSIAN) {
                    "فقط مهم‌ترین خبر امروز حوزهٔ تکنولوژی و فناوری را در یک جملهٔ خبری کوتاه به فارسی بگو. بدون مقدمه و بدون توضیح اضافه."
                } else {
                    "In one short news sentence, state the single most important tech story today. No preamble, no extra explanation."
                }
                headline = runCatching {
                    cloudCoordinator.complete(
                        languageHint = locale,
                        userText = prompt,
                        memorySnippets = emptyList(),
                        includeMemory = false,
                        planSummary = null,
                        maxTokens = 90,
                        requiresResearch = true,
                    )?.text
                        ?.lineSequence()
                        ?.firstOrNull { it.isNotBlank() }
                        ?.trim()
                        ?.take(220)
                }.getOrNull()
            }

            val text = MorningBriefComposer.build(
                nowEpochMs = now,
                locale = locale,
                remindersToday = reminders,
                publishToday = schedules,
                researchHeadline = headline,
            )
            _uiState.update { it.copy(busy = false, text = text) }
            ttsProvider.speak(text, voiceId = locale.tag, rate = 1.0f, volume = 0.9f)
        }
    }

    /** «امروز چه خبر؟» — fully offline: device health + reminders + publishes + local sunset. */
    fun buildDailyPulse() {
        viewModelScope.launch {
            if (_dailyPulse.value.busy) return@launch
            _dailyPulse.update { it.copy(busy = true, locationError = false) }
            val prefs = preferences.preferencesFlow.first()
            val locale = prefs.locale
            val now = System.currentTimeMillis()
            val telemetry = runCatching { telemetryMonitor.capture() }.getOrNull()
            val (dayStart, dayEnd) = dayRange(now)
            val reminders = reminderRepository.reminders.first()
                .filter { it.triggerAtEpochMs in dayStart until dayEnd }
            val publishToday = publishRepository.schedules.first()
                .count { it.scheduledAtEpochMs in dayStart until dayEnd }
            val tz = TimeZone.getDefault()
            val offsetMin = tz.getOffset(now) / 60_000
            val sunset = SolarCalculator.sunTimesForDate(
                now, prefs.dailySunsetLat, prefs.dailySunsetLng, offsetMin, tz,
            ).sunsetEpochMs
            val text = DailyPulseComposer.build(
                nowEpochMs = now,
                locale = locale,
                telemetry = telemetry,
                remindersToday = reminders,
                publishTodayCount = publishToday,
                sunsetTodayMs = sunset,
                sunsetCity = prefs.dailyCity,
            )
            _dailyPulse.update { it.copy(busy = false, text = text) }
            ttsProvider.speak(text, voiceId = locale.tag, rate = 1.0f, volume = 0.9f)
        }
    }

    fun dismissDailyPulse() {
        _dailyPulse.update { it.copy(text = null) }
    }

    fun speakDailyPulseAgain() {
        val text = _dailyPulse.value.text ?: return
        viewModelScope.launch {
            val locale = preferences.preferencesFlow.first().locale
            ttsProvider.speak(text, voiceId = locale.tag, rate = 1.0f, volume = 0.9f)
        }
    }

    /** Validates + saves the sunset location used by the offline calculation. */
    fun saveSunsetLocation(city: String, latText: String, lngText: String) {
        val lat = latText.trim().toDoubleOrNull()
        val lng = lngText.trim().toDoubleOrNull()
        val cleanCity = city.trim().take(40)
        val valid = cleanCity.isNotEmpty() && lat != null && lng != null &&
            lat in -90.0..90.0 && lng in -180.0..180.0
        if (!valid) {
            _dailyPulse.update { it.copy(locationError = true) }
            return
        }
        viewModelScope.launch {
            preferences.setDailySunsetLocation(cleanCity, lat!!, lng!!)
            _dailyPulse.update {
                it.copy(city = cleanCity, latitude = lat, longitude = lng, locationError = false)
            }
        }
    }

    fun speakAgain() {
        val text = _uiState.value.text ?: return
        viewModelScope.launch {
            val locale = preferences.preferencesFlow.first().locale
            ttsProvider.speak(text, voiceId = locale.tag, rate = 1.0f, volume = 0.9f)
        }
    }

    fun dismissBrief() {
        _uiState.update { it.copy(text = null) }
    }

    /** Toggles the fixed 23:00 nightly routine. Only ever posts a notification; TTS still requires a tap. */
    fun toggleNightly(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setNightlyBriefEnabled(enabled)
            if (enabled) nightlyScheduler.scheduleNext() else nightlyScheduler.cancel()
            _uiState.update { it.copy(nightlyEnabled = enabled) }
        }
    }

    private fun dayRange(nowEpochMs: Long): Pair<Long, Long> {
        val start = Calendar.getInstance().apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = start.timeInMillis
        start.add(Calendar.DAY_OF_YEAR, 1)
        return startMs to start.timeInMillis
    }
}
