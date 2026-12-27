package com.jarvis.assistant.ui.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.core.database.ConversationDao
import com.jarvis.assistant.core.database.ConversationEntity
import com.jarvis.assistant.core.database.MessageEntity
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.datastore.UserPreferences
import com.jarvis.assistant.core.domain.CloudPromptComposer
import com.jarvis.assistant.core.domain.ConsentPolicyEngine
import com.jarvis.assistant.core.domain.JarvisOrchestrator
import com.jarvis.assistant.core.domain.ProviderFailoverRouter
import com.jarvis.assistant.core.domain.TaskPlanner
import com.jarvis.assistant.core.model.AgentActivityPhase
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.ConversationBubble
import com.jarvis.assistant.core.model.GroundingStatus
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.ProposedAction
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.RouteEngine
import com.jarvis.assistant.core.model.TaskStep
import com.jarvis.assistant.core.model.TaskStepStatus
import com.jarvis.assistant.core.security.CloudProviderSlot
import com.jarvis.assistant.core.security.ProviderKeyStore
import com.jarvis.assistant.data.ActionLogRepository
import com.jarvis.assistant.data.AgentActivityTracker
import com.jarvis.assistant.data.ConsentLeaseManager
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import com.jarvis.assistant.platform.cloud.CloudChatCoordinator
import com.jarvis.assistant.platform.cloud.CloudCompletion
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import com.jarvis.assistant.platform.telemetry.NetworkCapabilityProbe
import com.jarvis.assistant.platform.voice.AndroidTtsProvider
import com.jarvis.assistant.platform.voice.VoiceInputController
import com.jarvis.assistant.platform.voice.VoiceInputState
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
    val aiProviderDialog: AiProviderDialogState = AiProviderDialogState(),
)

data class AiProviderDialogState(
    val visible: Boolean = false,
    val provider: String = "gemini",
    val geminiModel: String = "gemini-2.5-flash",
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    /** Transient only — never persisted, cleared whenever the dialog closes or a key is saved. */
    val apiKey: String = "",
    val hasSavedKey: Boolean = false,
    /** Whether sensitive text may leave the device for cloud AI. Off by default, always shown explicitly. */
    val cloudConsentSensitive: Boolean = false,
    val busy: Boolean = false,
    val feedback: String? = null,
    val feedbackIsError: Boolean = false,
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
    private val telemetryMonitor: DeviceTelemetryMonitor,
    private val ttsProvider: AndroidTtsProvider,
    private val networkProbe: NetworkCapabilityProbe,
    private val cloudCoordinator: CloudChatCoordinator,
    private val keyStore: ProviderKeyStore,
    private val voiceInput: VoiceInputController,
) : ViewModel() {

    /** Push-to-talk speech state streamed from the device speech service. */
    val voiceState: StateFlow<VoiceInputState> = voiceInput.state

    /** Live microphone level in dB while push-to-talk is listening (0 otherwise). */
    val voiceRms: StateFlow<Float> = voiceInput.rmsDb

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

            val isSensitive = text.contains("رمز") || text.contains("password", ignoreCase = true)
            val requiresResearch = text.contains("پیدا کن") || text.contains("آخرین") ||
                text.contains("search", ignoreCase = true) || text.contains("latest", ignoreCase = true)
            val networkOnline = networkProbe.isOnline()
            val routerHealth = cloudCoordinator.healthForRouter()

            // Efficiency-aware provider failover routing (strictly blocks cloud in Offline mode)
            val routeResult = ProviderFailoverRouter.selectProvider(
                mode = prefs.routerMode,
                internetConnected = networkOnline,
                isSensitive = isSensitive,
                requiresResearch = requiresResearch,
                cloudConsentForSensitive = prefs.cloudConsentForSensitive,
                telemetry = telemetry,
                healthById = routerHealth,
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

            // Cloud BYOM turn: only when the failover router selected a cloud engine.
            // The LLM never executes tools/apps — it only composes the assistant reply.
            val isCloudRoute = routeResult.selected.engine == RouteEngine.CLOUD_LLM ||
                routeResult.selected.engine == RouteEngine.CLOUD_RESEARCH
            var cloudCompletion: CloudCompletion? = null
            if (isCloudRoute) {
                val includeMemory = !isSensitive || prefs.cloudConsentForSensitive
                val snippets = CloudPromptComposer.snippetsFromMemory(
                    memories.map { "${it.topic}: ${it.content}" },
                )
                val planSummary = plan.steps.joinToString("; ") { "#${it.order}:${it.actionId}->${it.status}" }
                cloudCompletion = cloudCoordinator.complete(
                    languageHint = lang,
                    userText = text,
                    memorySnippets = snippets,
                    includeMemory = includeMemory,
                    planSummary = planSummary,
                    requiresResearch = requiresResearch,
                )
            }

            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            val localReply = if (lang == AppLocale.PERSIAN) {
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
            val groundingNote: String? = if (requiresResearch && cloudCompletion != null &&
                cloudCompletion.groundingStatus != null &&
                cloudCompletion.groundingStatus != GroundingStatus.GROUNDED
            ) {
                if (lang == AppLocale.PERSIAN) {
                    "(بدون دسترسی زنده به وب — این توضیحِ بدون منبعِ مدل است، نه فکت جاری.)"
                } else {
                    "(No live web access — this is the model's ungrounded explanation, not verified current fact.)"
                }
            } else {
                null
            }
            val replyText = ((cloudCompletion?.text ?: if (isCloudRoute) {
                localReply + if (lang == AppLocale.PERSIAN) {
                    "\n\n(مسیر ابری در دسترس نبود؛ با قواعد محلی پاسخ داده شد.)"
                } else {
                    "\n\n(Cloud path unavailable; answered by local rules.)"
                }
            } else {
                localReply
            }) + (groundingNote?.let { "\n\n$it" } ?: ""))
            val routeLabel = cloudCompletion?.providerLabel ?: routeResult.decision.providerLabel
            val attemptSummary = cloudCompletion?.attemptsSummary
                ?: routeResult.attempts.joinToString(" → ") {
                    if (it.accepted) "${it.providerId}✓" else "${it.providerId}×"
                }

            val assistantBubble = ConversationBubble(
                id = "a-${UUID.randomUUID().toString().take(8)}",
                role = "assistant",
                text = replyText,
                language = lang,
                timestampEpochMs = System.currentTimeMillis(),
                routeLabel = routeLabel,
                latencyMs = elapsedMs,
                taskPlan = plan,
                retrievedMemoryTopics = memories.map { it.topic },
                sources = cloudCompletion?.sources ?: emptyList(),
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
                    lastRouteLabel = routeLabel,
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
                memoryCaptureEnabled = true,
                osGrantedPermissions = consentLeaseManager.leases.value.keys,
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

    fun openAiProviderDialog() {
        viewModelScope.launch {
            val prefs = preferences.preferencesFlow.first()
            val slot = if (prefs.cloudProvider == SLOT_OPENAI) {
                CloudProviderSlot.OPENAI_COMPAT
            } else {
                CloudProviderSlot.GEMINI
            }
            _uiState.update {
                it.copy(
                    aiProviderDialog = AiProviderDialogState(
                        visible = true,
                        provider = prefs.cloudProvider,
                        geminiModel = prefs.geminiModel,
                        openAiBaseUrl = prefs.openAiBaseUrl,
                        openAiModel = prefs.openAiModel,
                        hasSavedKey = keyStore.hasKey(slot),
                        cloudConsentSensitive = prefs.cloudConsentForSensitive,
                    ),
                )
            }
        }
    }

    fun closeAiProviderDialog() {
        // Resets transient key material and feedback; nothing sensitive survives the dialog.
        _uiState.update { it.copy(aiProviderDialog = AiProviderDialogState()) }
    }

    fun onAiProviderChanged(provider: String) {
        viewModelScope.launch {
            val slot = if (provider == SLOT_OPENAI) {
                CloudProviderSlot.OPENAI_COMPAT
            } else {
                CloudProviderSlot.GEMINI
            }
            val hasKey = keyStore.hasKey(slot)
            _uiState.update {
                it.copy(
                    aiProviderDialog = it.aiProviderDialog.copy(
                        provider = provider,
                        hasSavedKey = hasKey,
                        apiKey = "",
                        feedback = null,
                        feedbackIsError = false,
                    ),
                )
            }
        }
    }

    fun onAiProviderField(geminiModel: String? = null, openAiBaseUrl: String? = null, openAiModel: String? = null) {
        _uiState.update {
            it.copy(
                aiProviderDialog = it.aiProviderDialog.copy(
                    geminiModel = geminiModel ?: it.aiProviderDialog.geminiModel,
                    openAiBaseUrl = openAiBaseUrl ?: it.aiProviderDialog.openAiBaseUrl,
                    openAiModel = openAiModel ?: it.aiProviderDialog.openAiModel,
                ),
            )
        }
    }

    fun onAiApiKeyChanged(rawKey: String) {
        _uiState.update { it.copy(aiProviderDialog = it.aiProviderDialog.copy(apiKey = rawKey)) }
    }

    /** Persists the sensitive-cloud consent immediately (never part of a half-saved dialog). */
    fun onCloudConsentChanged(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setCloudConsentForSensitive(enabled)
            _uiState.update {
                it.copy(aiProviderDialog = it.aiProviderDialog.copy(cloudConsentSensitive = enabled))
            }
        }
    }

    fun saveAiProvider() {
        viewModelScope.launch {
            val dialog = _uiState.value.aiProviderDialog
            val slot = selectedSlot(dialog.provider)
            _uiState.update { it.copy(aiProviderDialog = it.aiProviderDialog.copy(busy = true)) }
            preferences.setCloudProvider(dialog.provider)
            preferences.setGeminiModel(dialog.geminiModel.trim())
            preferences.setOpenAiBaseUrl(dialog.openAiBaseUrl.trim())
            preferences.setOpenAiModel(dialog.openAiModel.trim())
            // Empty key field means "keep the saved key" — never silently wipe it.
            if (dialog.apiKey.isNotBlank()) {
                keyStore.saveKey(slot, dialog.apiKey)
            }
            val hasKey = keyStore.hasKey(slot)
            val isPersian = preferences.preferencesFlow.first().locale == AppLocale.PERSIAN
            val message = if (isPersian) {
                "تنظیمات سرویس هوش مصنوعی ذخیره شد."
            } else {
                "Provider configuration saved."
            }
            _uiState.update {
                it.copy(
                    aiProviderDialog = it.aiProviderDialog.copy(
                        busy = false,
                        apiKey = "",
                        hasSavedKey = hasKey,
                        feedback = message,
                        feedbackIsError = false,
                    ),
                )
            }
        }
    }

    fun clearAiProviderKey() {
        viewModelScope.launch {
            val dialog = _uiState.value.aiProviderDialog
            val slot = selectedSlot(dialog.provider)
            keyStore.clearKey(slot)
            val isPersian = preferences.preferencesFlow.first().locale == AppLocale.PERSIAN
            val message = if (isPersian) {
                "کلید API ذخیره‌شده پاک شد."
            } else {
                "Saved API key cleared."
            }
            _uiState.update {
                it.copy(
                    aiProviderDialog = it.aiProviderDialog.copy(
                        apiKey = "",
                        hasSavedKey = false,
                        feedback = message,
                        feedbackIsError = false,
                    ),
                )
            }
        }
    }

    fun testAiProvider() {
        viewModelScope.launch {
            val dialog = _uiState.value.aiProviderDialog
            val slot = selectedSlot(dialog.provider)
            _uiState.update { it.copy(aiProviderDialog = it.aiProviderDialog.copy(busy = true, feedback = null)) }
            val (ok, detail) = cloudCoordinator.testConnection(slot)
            val isPersian = preferences.preferencesFlow.first().locale == AppLocale.PERSIAN
            val message = when {
                ok -> (if (isPersian) "اتصال موفق بود: " else "Connection OK: ") + detail
                detail == "no-key" -> if (isPersian) {
                    "ابتدا کلید را ذخیره کن."
                } else {
                    "Save a key first."
                }
                else -> (if (isPersian) "اتصال ناموفق: " else "Connection failed: ") + detail
            }
            _uiState.update {
                it.copy(
                    aiProviderDialog = it.aiProviderDialog.copy(
                        busy = false,
                        feedback = message,
                        feedbackIsError = !ok,
                    ),
                )
            }
        }
    }

    private fun selectedSlot(provider: String): CloudProviderSlot =
        if (provider == SLOT_OPENAI) CloudProviderSlot.OPENAI_COMPAT else CloudProviderSlot.GEMINI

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

    /**
     * Push-to-talk: open the mic via the device speech service.
     * Persian → fa-IR, English → en-US. No background listening; user holds the turn.
     */
    fun startVoiceInput() {
        stopSpeaking()
        viewModelScope.launch {
            val tag = preferences.preferencesFlow.first().locale
            voiceInput.start(if (tag == AppLocale.PERSIAN) "fa-IR" else "en-US")
        }
    }

    /** Toggle from the mic button: stop when listening, start otherwise (permission handled by UI). */
    fun toggleVoiceInput() {
        if (voiceInput.state.value is VoiceInputState.Listening) {
            voiceInput.stopListening()
        } else {
            startVoiceInput()
        }
    }

    fun onVoicePermissionDenied() {
        voiceInput.reportPermissionDenied()
    }

    /** Called by the UI once it consumed a Final/Error event so it doesn't re-apply on recomposition. */
    fun clearVoiceTransient() {
        voiceInput.clearTransient()
    }

    override fun onCleared() {
        voiceInput.release()
        super.onCleared()
    }

    private suspend fun executeStepEffect(step: TaskStep, lang: AppLocale): String {
        val prompt = step.arguments["prompt"] ?: step.title
        return when (step.actionId) {
            "create_reminder" -> {
                reminderRepository.addManualReminder(
                    title = prompt.take(80),
                    triggerAtEpochMs = System.currentTimeMillis() + 2 * 3_600_000L,
                )
                if (lang == AppLocale.PERSIAN) "یادآور AlarmManager ثبت شد" else "AlarmManager reminder scheduled"
            }
            "schedule_publish" -> {
                val created = publishRepository.createContent(
                    title = prompt.take(60),
                    description = "Planned via Jarvis multi-step pipeline",
                )
                publishRepository.scheduleWithReminder(
                    content = created,
                    platform = PlatformType.INSTAGRAM,
                    scheduledAtEpochMs = System.currentTimeMillis() + 24 * 3_600_000L,
                )
                if (lang == AppLocale.PERSIAN) "زمان‌بندی انتشار + یادآور ۳۰ دقیقه قبل ثبت شد" else "Publish scheduled with -30m reminder"
            }
            "save_memory" -> {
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

    private companion object {
        const val SLOT_OPENAI = "openai_compat"
    }
}
