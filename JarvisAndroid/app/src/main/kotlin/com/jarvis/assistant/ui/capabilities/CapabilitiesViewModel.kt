package com.jarvis.assistant.ui.capabilities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.model.ActionLogRecord
import com.jarvis.assistant.core.model.AgentActivityEvent
import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.ConsentGrant
import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.data.ActionLogRepository
import com.jarvis.assistant.data.AgentActivityTracker
import com.jarvis.assistant.data.ConsentLeaseManager
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CapabilitiesUiState(
    val leases: Map<AndroidPermissionType, ConsentGrant> = emptyMap(),
    val telemetry: DeviceTelemetrySnapshot? = null,
    val liveActivities: List<AgentActivityEvent> = emptyList(),
    val actionLogs: List<ActionLogRecord> = emptyList(),
    val nowEpochMs: Long = System.currentTimeMillis(),
)

@HiltViewModel
class CapabilitiesViewModel @Inject constructor(
    private val consentLeaseManager: ConsentLeaseManager,
    private val telemetryMonitor: DeviceTelemetryMonitor,
    private val activityTracker: AgentActivityTracker,
    actionLogRepository: ActionLogRepository,
) : ViewModel() {

    private val tickerNow = MutableStateFlow(System.currentTimeMillis())
    private val telemetry = MutableStateFlow(telemetryMonitor.capture())

    val uiState: StateFlow<CapabilitiesUiState> = combine(
        consentLeaseManager.leases,
        telemetry,
        activityTracker.events,
        actionLogRepository.recentLogs,
        tickerNow,
    ) { leases, snap, events, logs, now ->
        CapabilitiesUiState(
            leases = leases,
            telemetry = snap,
            liveActivities = events,
            actionLogs = logs,
            nowEpochMs = now,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CapabilitiesUiState(),
    )

    init {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                tickerNow.value = System.currentTimeMillis()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                telemetry.value = telemetryMonitor.capture()
            }
        }
    }

    fun grantLease(permission: AndroidPermissionType, minutes: Int) {
        consentLeaseManager.grant(permission, minutes)
    }

    fun revokeLease(permission: AndroidPermissionType) {
        consentLeaseManager.revoke(permission)
    }

    fun triggerKillSwitch() {
        consentLeaseManager.triggerKillSwitch()
    }

    fun refreshTelemetry() {
        telemetry.value = telemetryMonitor.capture()
    }
}
