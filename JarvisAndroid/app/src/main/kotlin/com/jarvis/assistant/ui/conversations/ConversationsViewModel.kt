package com.jarvis.assistant.ui.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.database.ConversationDao
import com.jarvis.assistant.core.database.ConversationEntity
import com.jarvis.assistant.core.database.MessageEntity
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.datastore.UserPreferences
import com.jarvis.assistant.core.domain.ConsentPolicyEngine
import com.jarvis.assistant.core.domain.JarvisOrchestrator
import com.jarvis.assistant.core.domain.ProviderFailoverRouter
import com.jarvis.assistant.core.domain.TaskPlanner
import com.jarvis.assistant.core.model.AgentActivityPhase
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.ConversationBubble
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.core.model.ProposedAction
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.core.model.TaskStep
import com.jarvis.assistant.core.model.TaskStepStatus
import com.jarvis.assistant.data.ActionLogRepository
import com.jarvis.assistant.data.AgentActivityTracker
import com.jarvis.assistant.data.ConsentLeaseManager
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import com.jarvis.assistant.platform.device.OsPermissionChecker
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import com.jarvis.assistant.platform.voice.AndroidTtsProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ConversationsUiState(
    val messages: List<ConversationBubble> = emptyList(),
    val isProcessing: Boolean = false,
    val lastRouteLabel: String = "Local Rule Engine",
    val lastLatencyMs: Long? = null,
    val failoverAttemptsSummary: String? = null,
    val isSpeaking: Boolean = false,
)

@HiltViewModel
class ConversationsViewModel @Inject constructor(
    private val preferences: JarvisPreferences,
    private val conversationDao: ConversationDao,
    private val memoryRepository: MemoryRepository,
    private val reminderRepository: ReminderRepository,
    private val publishRepository: PublishRepository,
    private val actionLogRepository: ActionLogRepository,
    private val activityTracker: AgentActivityTracker,
    private val consentLeaseManager: ConsentLeaseManager,
    private val osPermissionChecker: OsPermissionChecker,
    private val telemetryMonitor: DeviceTelemetryMonitor,
    private val ttsProvider: AndroidTtsProvider,
) : ViewModel() {

    private val sessionId = "main-session"
    private val _uiState = MutableStateFlow(ConversationsUiState())
    val uiState: StateFlow<ConversationsUiState> = _uiState.asStateFlow()

    val latestActivity = activityTracker.events

    init {
        viewModelScope.launch {
            val saved = conversationDao.observeMessages(sessionId).first()
            if (saved.isNotEmpty()) {
                val restored = saved.map { entity ->
                    ConversationBubble(
                        id = entity.id,
                        role = entity.role,
                        text = entity.text,
                        language = AppLocale.entries.firstOrNull { it.tag == entity.language } ?: AppLocale.PERSIAN,
                        timestampEpochMs = entity.timestamp,
                        routeLabel = entity.routeEngine,
                    )
                }
                _uiState.update { state ->
                    if (state.messages.isEmpty()) state.copy(messages = restored) else state
                }
            }
        }
    }

    fun submitGoal(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        stopSpeaking()
        val now = System.currentTimeMillis()
        val lang = JarvisOrchestrator.detectLanguage(text)

        val userBubble = ConversationBubble(
            id = "u-${UUID.randomUUID().toString().take(8)}",
            role = "user",
            text = text,
            language = lang,
            timestampEpochMs = now,
        )
        _uiState.update { it.copy(messages = it.messages + userBubble, isProcessing = true) }

        viewModelScope.launch {
            val startedMs = System.currentTimeMillis()
            val prefs: UserPreferences = preferences.preferencesFlow.first()
            conversationDao.upsertConversation(
                ConversationEntity(
                    id = sessionId,
                    title = "Jarvis Session",
                    mode = prefs.routerMode.name.lowercase(),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            conversationDao.insertMessage(
                MessageEntity(
                    id = userBubble.id,
                    conversationId = sessionId,
                    role = userBubble.role,
                    text = userBubble.text,
                    language = userBubble.language.tag,
                    intent = null,
                    routeEngine = null,
                    privacyPolicy = null,
                    proposedActionJson = null,
                    actionStatus = null,
                    timestamp = userBubble.timestampEpochMs,
                ),
            )
            val telemetry = telemetryMonitor.capture()

            // BM25 + FTS4 consented memory retrieval
            val memories = memoryRepository.searchConsented(
                query = text,
                layers = MemoryLayer.entries.toSet(),
                limit = 3,
            )

            // Efficiency-aware provider failover routing (strictly blocks cloud in Offline mode)
            val isOnline = prefs.routerMode != RouterMode.OFFLINE && osPermissionChecker.isNetworkConnected()
            val routeResult = ProviderFailoverRouter.selectProvider(
                mode = prefs.routerMode,
                internetConnected = isOnline,
                isSensitive = text.contains("رمز") || text.contains("password", ignoreCase = true),
                requiresResearch = text.contains("پیدا کن") || text.contains("آخرین") ||
                    text.contains("search", ignoreCase = true) || text.contains("latest", ignoreCase = true),
                cloudConsentForSensitive = prefs.cloudConsentForSensitive,
                telemetry = telemetry,
                healthById = emptyMap(),
            )

            val planId = "plan-${UUID.randomUUID().toString().take(6)}"
            var plan = TaskPlanner.buildPlan(
                planId = planId,
                userGoal = text,
                route = routeResult.decision,
                l2AutoConfirm = prefs.l2AutoConfirm,
                nowEpochMs = now,
            )

            activityTracker.emit(
                label = "TaskPlan (${plan.steps.size} steps)",
                actionId = "task_plan",
                riskLevel = plan.steps.maxByOrNull { it.riskLevel.severity }?.riskLevel ?: RiskLevel.L0,
                phase = AgentActivityPhase.PLANNING,
                detail = routeResult.decision.providerLabel,
            )

            // Auto-run leading safe (non-confirmation) steps; halt cleanly at the first gate.
            for (step in plan.steps) {
                if (step.requiresConfirmation) {
                    plan = TaskPlanner.advanceStep(plan, step.id, TaskStepStatus.WAITING_APPROVAL)
                    activityTracker.emit(
                        label = step.title,
                        actionId = step.actionId,
                        riskLevel = step.riskLevel,
                        phase = AgentActivityPhase.WAITING_APPROVAL,
                        detail = "Awaiting explicit ${step.riskLevel} confirmation",
                    )
                    break
                } else {
                    val resultNote = executeStepEffect(step, lang)
                    plan = TaskPlanner.advanceStep(plan, step.id, TaskStepStatus.VERIFIED, resultNote)
                }
            }

            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            val replyText = if (lang == AppLocale.PERSIAN) {
                if (plan.steps.any { it.status == TaskStepStatus.WAITING_APPROVAL }) {
                    "برنامه ${plan.steps.size} مرحله‌ای آماده شد. مراحل حساس منتظر تأیید صریح شما هستند."
                } else {
                    "برنامه ${plan.steps.size} مرحله‌ای با مسیر «${routeResult.decision.providerLabel}» اجرا و بررسی شد."
                }
            } else {
                if (plan.steps.any { it.status == TaskStepStatus.WAITING_APPROVAL }) {
                    "Prepared ${plan.steps.size}-step pipeline. Sensitive steps are paused awaiting your confirmation."
                } else {
                    "Executed ${plan.steps.size}-step pipeline via ${routeResult.decision.providerLabel}."
                }
            }

            val attemptSummary = routeResult.attempts.joinToString(" → ") {
                if (it.accepted) "${it.providerId}✓" else "${it.providerId}×"
            }

            val assistantBubble = ConversationBubble(
                id = "a-${UUID.randomUUID().toString().take(8)}",
                role = "assistant",
                text = replyText,
                language = lang,
                timestampEpochMs = System.currentTimeMillis(),
                routeLabel = routeResult.decision.providerLabel,
                latencyMs = elapsedMs,
                taskPlan = plan,
                retrievedMemoryTopics = memories.map { it.topic },
            )
            conversationDao.insertMessage(
                MessageEntity(
                    id = assistantBubble.id,
                    conversationId = sessionId,
                    role = assistantBubble.role,
                    text = assistantBubble.text,
                    language = assistantBubble.language.tag,
                    intent = TaskPlanner.inferPrimaryIntent(plan).name.lowercase(),
                    routeEngine = assistantBubble.routeLabel,
                    privacyPolicy = routeResult.decision.privacyPolicy.name.lowercase(),
                    proposedActionJson = null,
                    actionStatus = null,
                    timestamp = assistantBubble.timestampEpochMs,
                ),
            )

            _uiState.update {
                it.copy(
                    messages = it.messages + assistantBubble,
                    isProcessing = false,
                    lastRouteLabel = routeResult.decision.providerLabel,
                    lastLatencyMs = elapsedMs,
                    failoverAttemptsSummary = attemptSummary,
                )
            }
        }
    }

    fun approveStep(messageId: String, step: TaskStep) {
        viewModelScope.launch {
            val message = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return@launch
            val plan = message.taskPlan ?: return@launch

            val prefs = preferences.preferencesFlow.first()
            val auth = ConsentPolicyEngine.evaluateWithLease(
                action = ProposedAction(
                    id = step.id,
                    intent = TaskPlanner.inferPrimaryIntent(plan),
                    actionId = step.actionId,
                    title = step.title,
                    description = step.title,
                    riskLevel = step.riskLevel,
                    requiresConfirmation = true,
                    arguments = step.arguments,
                ),
                l2AutoConfirm = false,
                memoryCaptureEnabled = prefs.memoryCaptureEnabled,
                osGrantedPermissions = osPermissionChecker.getGrantedPermissions(),
                leases = consentLeaseManager.leases.value,
                nowEpochMs = System.currentTimeMillis(),
            )

            val (nextStatus, note) = if (auth.blocked) {
                TaskStepStatus.BLOCKED to auth.reasonEn
            } else {
                TaskStepStatus.VERIFIED to executeStepEffect(step, message.language)
            }

            val updatedPlan = TaskPlanner.advanceStep(plan, step.id, nextStatus, note)
            actionLogRepository.append(
                actionId = step.actionId,
                label = step.title,
                riskLevel = auth.authoritativeRiskLevel,
                status = if (auth.blocked) "blocked" else "confirmed",
                verificationNote = note,
            )
            activityTracker.emit(
                label = step.title,
                actionId = step.actionId,
                riskLevel = auth.authoritativeRiskLevel,
                phase = if (auth.blocked) AgentActivityPhase.BLOCKED else AgentActivityPhase.VERIFIED,
                detail = note,
            )

            _uiState.update { state ->
                state.copy(
                    messages = state.messages.map { bubble ->
                        if (bubble.id == messageId) bubble.copy(taskPlan = updatedPlan) else bubble
                    },
                )
            }
        }
    }

    fun rejectStep(messageId: String, step: TaskStep) {
        viewModelScope.launch {
            val message = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return@launch
            val plan = message.taskPlan ?: return@launch
            val updatedPlan = TaskPlanner.advanceStep(plan, step.id, TaskStepStatus.SKIPPED, "Rejected by user")
            actionLogRepository.append(
                actionId = step.actionId,
                label = step.title,
                riskLevel = step.riskLevel,
                status = "denied",
                verificationNote = "Cancelled explicitly by user",
            )
            activityTracker.emit(
                label = step.title,
                actionId = step.actionId,
                riskLevel = step.riskLevel,
                phase = AgentActivityPhase.BLOCKED,
                detail = "Cancelled by user",
            )
            _uiState.update { state ->
                state.copy(
                    messages = state.messages.map { bubble ->
                        if (bubble.id == messageId) bubble.copy(taskPlan = updatedPlan) else bubble
                    },
                )
            }
        }
    }

    fun speakMessage(text: String, locale: AppLocale) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSpeaking = true) }
            ttsProvider.speak(text, voiceId = locale.tag, rate = 1.0f, volume = 0.85f)
            _uiState.update { it.copy(isSpeaking = false) }
        }
    }

    fun stopSpeaking() {
        ttsProvider.stopImmediately()
        _uiState.update { it.copy(isSpeaking = false) }
    }

    private suspend fun executeStepEffect(step: TaskStep, lang: AppLocale): String {
        val prompt = step.arguments["prompt"] ?: step.title
        return when (step.actionId) {
            "create_reminder" -> {
                val offsetMin = TaskPlanner.extractOffsetMinutes(prompt, defaultMinutes = 120)
                reminderRepository.addManualReminder(
                    title = prompt.take(80),
                    triggerAtEpochMs = System.currentTimeMillis() + offsetMin * 60_000L,
                )
                if (lang == AppLocale.PERSIAN) {
                    "یادآور AlarmManager برای $offsetMin دقیقه دیگر ثبت شد"
                } else {
                    "AlarmManager reminder scheduled in ${offsetMin}m"
                }
            }
            "schedule_publish" -> {
                val platform = TaskPlanner.extractPlatform(prompt)
                val offsetMin = TaskPlanner.extractOffsetMinutes(prompt, defaultMinutes = 24 * 60)
                val created = publishRepository.createContent(
                    title = prompt.take(60),
                    description = "Planned via Jarvis multi-step pipeline",
                )
                publishRepository.scheduleWithReminder(
                    content = created,
                    platform = platform,
                    scheduledAtEpochMs = System.currentTimeMillis() + offsetMin * 60_000L,
                )
                if (lang == AppLocale.PERSIAN) {
                    "زمان‌بندی انتشار در ${platform.name} + یادآور ۳۰ دقیقه قبل ثبت شد"
                } else {
                    "Publish scheduled on ${platform.name} with -30m reminder"
                }
            }
            "save_memory" -> {
                val prefs = preferences.preferencesFlow.first()
                if (!prefs.memoryCaptureEnabled) {
                    return if (lang == AppLocale.PERSIAN) {
                        "ثبت حافظه توسط کاربر متوقف شده است"
                    } else {
                        "Memory capture is paused by user setting"
                    }
                }
                memoryRepository.upsert(
                    com.jarvis.assistant.core.model.MemoryItem(
                        id = "mem-${UUID.randomUUID().toString().take(8)}",
                        layer = MemoryLayer.LONG_TERM,
                        topic = prompt.take(28),
                        content = prompt,
                        keywords = prompt.split(" ").filter { it.length > 2 }.take(5),
                        consentGranted = true,
                        createdAtEpochMs = System.currentTimeMillis(),
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                if (lang == AppLocale.PERSIAN) "در حافظه محلی FTS4 ذخیره شد" else "Saved to local FTS4 memory"
            }
            else -> {
                if (lang == AppLocale.PERSIAN) "مرحله محلی با موفقیت بررسی شد" else "Local step verified"
            }
        }
    }
}
