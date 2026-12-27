package com.jarvis.assistant.ui.conversations

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.R
import com.jarvis.assistant.core.model.ConversationBubble
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.TaskPlan
import com.jarvis.assistant.core.model.TaskStep
import com.jarvis.assistant.core.model.TaskStepStatus
import com.jarvis.assistant.platform.voice.VoiceError
import com.jarvis.assistant.platform.voice.VoiceInputState
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.hud.LiveActivityStrip
import com.jarvis.assistant.ui.theme.JarvisColors

@Composable
fun ConversationsScreen(
    initialPrompt: String? = null,
    onConsumeInitialPrompt: () -> Unit = {},
    autoListen: Boolean = false,
    onAutoListenConsumed: () -> Unit = {},
    viewModel: ConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activities by viewModel.latestActivity.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceRms by viewModel.voiceRms.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }

    val waveSamples = remember { FloatArray(56) { 0.04f } }
    val waveTransition = rememberInfiniteTransition(label = "micWave")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2832f,
        animationSpec = infiniteRepeatable(animation = tween(1500, easing = LinearEasing)),
        label = "wavePhase",
    )
    LaunchedEffect(voiceRms) {
        val norm = ((voiceRms.coerceIn(-2f, 12f) + 2f) / 14f).coerceIn(0f, 1f)
        for (i in 0 until waveSamples.size - 1) waveSamples[i] = waveSamples[i + 1]
        waveSamples[waveSamples.size - 1] = 0.08f + 0.92f * norm
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.startVoiceInput() else viewModel.onVoicePermissionDenied()
    }

    // Push-to-talk: live partials stream into the field; the final transcript replaces it.
    // The user always reviews/edits before send — voice never auto-executes commands.
    // Deep link from Quick Settings tile / home-screen widget: open already listening
    LaunchedEffect(autoListen) {
        if (autoListen) {
            onAutoListenConsumed()
            if (
                context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.startVoiceInput()
            } else {
                audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(voiceState) {
        when (val voice = voiceState) {
            is VoiceInputState.Listening -> if (voice.partial.isNotBlank()) input = voice.partial
            is VoiceInputState.Final -> {
                input = voice.text
                viewModel.clearVoiceTransient()
            }
            else -> Unit
        }
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            viewModel.submitGoal(initialPrompt)
            onConsumeInitialPrompt()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Unified OLED HUD header with latency & failover readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.conversations_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = buildString {
                        append(state.lastRouteLabel)
                        state.lastLatencyMs?.let { append(" · ${it}ms") }
                        state.failoverAttemptsSummary?.let { append(" · $it") }
                    },
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            IconButton(
                onClick = viewModel::openAiProviderDialog,
                modifier = Modifier.padding(end = 2.dp),
            ) {
                Icon(
                    Icons.Outlined.VpnKey,
                    contentDescription = stringResource(R.string.ai_provider_title),
                    tint = JarvisColors.IceCyan,
                )
            }
            if (state.isSpeaking) {
                IconButton(onClick = viewModel::stopSpeaking) {
                    Icon(Icons.Outlined.Stop, contentDescription = null, tint = JarvisColors.ElectricCyan)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        LiveActivityStrip(latestEvent = activities.firstOrNull())
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.messages.isEmpty()) {
                item {
                    HudPanel {
                        Text(
                            text = stringResource(R.string.conversations_empty),
                            color = JarvisColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else {
                items(state.messages, key = { it.id }) { bubble ->
                    ConversationHudCard(
                        bubble = bubble,
                        onSpeak = { viewModel.speakMessage(bubble.text, bubble.language) },
                        onApproveStep = { step -> viewModel.approveStep(bubble.id, step) },
                        onRejectStep = { step -> viewModel.rejectStep(bubble.id, step) },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        AiProviderDialog(
            dialog = state.aiProviderDialog,
            onDismiss = viewModel::closeAiProviderDialog,
            onProviderChange = viewModel::onAiProviderChanged,
            onGeminiModelChange = { viewModel.onAiProviderField(geminiModel = it) },
            onOpenAiBaseUrlChange = { viewModel.onAiProviderField(openAiBaseUrl = it) },
            onOpenAiModelChange = { viewModel.onAiProviderField(openAiModel = it) },
            onApiKeyChange = viewModel::onAiApiKeyChanged,
            onCloudConsentChange = viewModel::onCloudConsentChanged,
            onSave = viewModel::saveAiProvider,
            onClear = viewModel::clearAiProviderKey,
            onTest = viewModel::testAiProvider,
            onPresetSelect = { url, model -> viewModel.onAiProviderField(openAiBaseUrl = url, openAiModel = model) },
        )

        when (val voice = voiceState) {
            is VoiceInputState.Listening -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .padding(horizontal = 2.dp),
                ) {
                    val bars = waveSamples.size
                    val slot = size.width / bars
                    val barWidth = slot * 0.62f
                    for (i in 0 until bars) {
                        val sample = waveSamples[i]
                        val undulate = 0.55f + 0.45f * kotlin.math.sin(i * 0.38f - wavePhase)
                        val barHeight = (size.height * (0.14f + 0.86f * sample * undulate))
                            .coerceIn(2f, size.height)
                        val x = i * slot + (slot - barWidth) / 2f
                        val top = (size.height - barHeight) / 2f
                        drawRect(
                            color = JarvisColors.ElectricCyan.copy(alpha = 0.35f + 0.65f * sample),
                            topLeft = Offset(x, top),
                            size = Size(barWidth, barHeight),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.voice_listening),
                    color = JarvisColors.ElectricCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            is VoiceInputState.Error -> Text(
                text = stringResource(voiceErrorRes(voice.kind)),
                color = JarvisColors.DangerRose,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            else -> Unit
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    if (state.isSpeaking) viewModel.stopSpeaking()
                    input = it
                },
                placeholder = { Text(stringResource(R.string.command_hint), fontSize = 13.sp) },
                singleLine = true,
                shape = RectangleShape,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JarvisColors.ElectricCyan,
                    unfocusedBorderColor = JarvisColors.CyanHairline,
                    focusedTextColor = JarvisColors.TextPrimary,
                    unfocusedTextColor = JarvisColors.TextPrimary,
                ),
            )
            val isListening = voiceState is VoiceInputState.Listening
            IconButton(
                onClick = {
                    if (isListening) {
                        viewModel.toggleVoiceInput()
                    } else if (
                        context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.startVoiceInput()
                    } else {
                        audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                },
            ) {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = stringResource(R.string.voice_input),
                    tint = if (isListening) JarvisColors.DangerRose else JarvisColors.IceCyan,
                )
            }
            Button(
                onClick = {
                    if (voiceState is VoiceInputState.Listening) viewModel.toggleVoiceInput()
                    viewModel.submitGoal(input)
                    input = ""
                },
                enabled = input.isNotBlank() && !state.isProcessing,
                shape = RectangleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = JarvisColors.ElectricCyan,
                    contentColor = JarvisColors.OledBackground,
                ),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
            }
        }
    }
}

@Composable
private fun ConversationHudCard(
    bubble: ConversationBubble,
    onSpeak: () -> Unit,
    onApproveStep: (TaskStep) -> Unit,
    onRejectStep: (TaskStep) -> Unit,
) {
    val isUser = bubble.role == "user"
    HudPanel(
        backgroundColor = if (isUser) JarvisColors.HudSurfaceElevated else JarvisColors.HudSurface,
        borderColor = if (isUser) JarvisColors.CyanMuted else JarvisColors.CyanHairline,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudStatusTag(
                    text = if (isUser) "USER" else "JARVIS",
                    color = if (isUser) JarvisColors.IceCyan else JarvisColors.ElectricCyan,
                )
                if (!isUser) {
                    IconButton(onClick = onSpeak) {
                        Icon(
                            Icons.Outlined.VolumeUp,
                            contentDescription = null,
                            tint = JarvisColors.ElectricCyan,
                        )
                    }
                }
            }

            Text(
                text = bubble.text,
                color = JarvisColors.TextPrimary,
                fontSize = 14.sp,
            )

            if (bubble.retrievedMemoryTopics.isNotEmpty()) {
                Text(
                    text = "BM25 Memory: ${bubble.retrievedMemoryTopics.joinToString(" · ")}",
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }

            if (bubble.sources.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "SOURCES //",
                        color = JarvisColors.IceCyan,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    bubble.sources.forEachIndexed { index, source ->
                        Text(
                            text = "${index + 1}. ${source.title?.take(64) ?: "link"} — ${source.url.take(110)}",
                            color = JarvisColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }

            bubble.taskPlan?.let { plan ->
                TaskPlanPipelineCard(
                    plan = plan,
                    onApproveStep = onApproveStep,
                    onRejectStep = onRejectStep,
                )
            }
        }
    }
}

@Composable
private fun TaskPlanPipelineCard(
    plan: TaskPlan,
    onApproveStep: (TaskStep) -> Unit,
    onRejectStep: (TaskStep) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(JarvisColors.OledBackground)
            .border(1.dp, JarvisColors.CyanHairline)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "PIPELINE // ${plan.steps.size} STEPS · ${plan.route.privacyPolicy.name}",
            color = JarvisColors.IceCyan,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
        )
        plan.steps.forEach { step ->
            val statusColor = when (step.status) {
                TaskStepStatus.VERIFIED -> JarvisColors.VerifiedGreen
                TaskStepStatus.WAITING_APPROVAL -> JarvisColors.AlertAmber
                TaskStepStatus.BLOCKED, TaskStepStatus.FAILED -> JarvisColors.DangerRose
                else -> JarvisColors.TextSecondary
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, statusColor.copy(alpha = 0.35f))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${step.order}. ${step.title}",
                        color = JarvisColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    HudStatusTag(
                        text = "${step.riskLevel.name} · ${step.status.name}",
                        color = if (step.riskLevel == RiskLevel.L4) JarvisColors.DangerRose else statusColor,
                    )
                }
                step.outputSummary?.let { note ->
                    Text(text = note, color = JarvisColors.TextSecondary, fontSize = 11.sp)
                }
                if (step.status == TaskStepStatus.WAITING_APPROVAL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApproveStep(step) },
                            shape = RectangleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JarvisColors.ElectricCyan,
                                contentColor = JarvisColors.OledBackground,
                            ),
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                            Text(
                                text = if (step.riskLevel == RiskLevel.L4) {
                                    stringResource(R.string.action_approve_l4)
                                } else {
                                    stringResource(R.string.action_approve)
                                },
                                fontSize = 11.sp,
                            )
                        }
                        OutlinedButton(
                            onClick = { onRejectStep(step) },
                            shape = RectangleShape,
                            border = BorderStroke(1.dp, JarvisColors.DangerRose),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null, tint = JarvisColors.DangerRose)
                            Text(
                                text = stringResource(R.string.action_cancel),
                                color = JarvisColors.DangerRose,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class FreePlanPreset(val labelRes: Int, val noteRes: Int, val baseUrl: String, val model: String)

/**
 * BYOM free-tier presets for the OpenAI-compatible slot. URLs/models come from the
 * community-maintained awesome-free-llm-apis list (GitHub, probed Aug–Oct 2026) plus DeepSeek's
 * official OpenAI-compatible endpoint. Nothing is embedded here except public endpoints —
 * every key is user-supplied. Reachability from Iran is NOT verified from this codebase;
 * each row carries an honest label.
 */
private val FREE_PLAN_PRESETS = listOf(
    FreePlanPreset(R.string.preset_deepseek_direct, R.string.preset_deepseek_direct_note, "https://api.deepseek.com/v1", "deepseek-chat"),
    FreePlanPreset(R.string.preset_deepseek_gonka, R.string.preset_deepseek_gonka_note, "https://proxy.gonkabroker.com/v1", "deepseek-ai/DeepSeek-V4-Flash-0731"),
    FreePlanPreset(R.string.preset_deepseek_vaaya, R.string.preset_deepseek_vaaya_note, "https://vaaya.ai/api/llm/v1", "deepseek/deepseek-v4-flash:free"),
    FreePlanPreset(R.string.preset_deepseek_runcrate, R.string.preset_deepseek_runcrate_note, "https://api.runcrate.ai/v1", "deepseek-ai/DeepSeek-V4.1-Flash"),
    FreePlanPreset(R.string.preset_groq_oss, R.string.preset_groq_oss_note, "https://api.groq.com/openai/v1", "openai/gpt-oss-120b"),
)

@Composable
private fun AiProviderDialog(
    dialog: AiProviderDialogState,
    onDismiss: () -> Unit,
    onProviderChange: (String) -> Unit,
    onGeminiModelChange: (String) -> Unit,
    onOpenAiBaseUrlChange: (String) -> Unit,
    onOpenAiModelChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onCloudConsentChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onTest: () -> Unit,
    onPresetSelect: (baseUrl: String, model: String) -> Unit,
) {
    if (!dialog.visible) return
    val isOpenAi = dialog.provider == "openai_compat"
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = JarvisColors.ElectricCyan,
        unfocusedBorderColor = JarvisColors.CyanHairline,
        focusedTextColor = JarvisColors.TextPrimary,
        unfocusedTextColor = JarvisColors.TextPrimary,
        cursorColor = JarvisColors.ElectricCyan,
    )

    AlertDialog(
        onDismissRequest = { if (!dialog.busy) onDismiss() },
        shape = RectangleShape,
        containerColor = JarvisColors.HudSurface,
        title = {
            Text(
                text = stringResource(R.string.ai_provider_title),
                color = JarvisColors.IceCyan,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = !isOpenAi,
                        onClick = { onProviderChange("gemini") },
                        enabled = !dialog.busy,
                        colors = androidx.compose.material3.RadioButtonDefaults.colors(
                            selectedColor = JarvisColors.ElectricCyan,
                            unselectedColor = JarvisColors.TextSecondary,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.provider_gemini),
                        color = JarvisColors.TextPrimary,
                        fontSize = 13.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = isOpenAi,
                        onClick = { onProviderChange("openai_compat") },
                        enabled = !dialog.busy,
                        colors = androidx.compose.material3.RadioButtonDefaults.colors(
                            selectedColor = JarvisColors.ElectricCyan,
                            unselectedColor = JarvisColors.TextSecondary,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.provider_openai_compat),
                        color = JarvisColors.TextPrimary,
                        fontSize = 13.sp,
                    )
                }

                if (!isOpenAi) {
                    OutlinedTextField(
                        value = dialog.geminiModel,
                        onValueChange = onGeminiModelChange,
                        singleLine = true,
                        shape = RectangleShape,
                        label = { Text(stringResource(R.string.gemini_model_label), fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                } else {
                    OutlinedTextField(
                        value = dialog.openAiBaseUrl,
                        onValueChange = onOpenAiBaseUrlChange,
                        singleLine = true,
                        shape = RectangleShape,
                        label = { Text(stringResource(R.string.base_url_label), fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = dialog.openAiModel,
                        onValueChange = onOpenAiModelChange,
                        singleLine = true,
                        shape = RectangleShape,
                        label = { Text(stringResource(R.string.openai_model_label), fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    Text(
                        text = stringResource(R.string.free_presets_title),
                        color = JarvisColors.IceCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (preset in FREE_PLAN_PRESETS) {
                            OutlinedButton(
                                onClick = { onPresetSelect(preset.baseUrl, preset.model) },
                                enabled = !dialog.busy,
                                shape = RectangleShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(preset.labelRes),
                                        color = JarvisColors.ElectricCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(preset.noteRes),
                                        color = JarvisColors.TextSecondary,
                                        fontSize = 9.sp,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.free_presets_hint),
                        color = JarvisColors.TextSecondary,
                        fontSize = 9.sp,
                    )
                }

                OutlinedTextField(
                    value = dialog.apiKey,
                    onValueChange = onApiKeyChange,
                    singleLine = true,
                    shape = RectangleShape,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.api_key_label), fontSize = 11.sp) },
                    placeholder = {
                        Text(
                            text = stringResource(
                                if (dialog.hasSavedKey) R.string.api_key_hint_saved else R.string.api_key_hint_empty,
                            ),
                            fontSize = 11.sp,
                            color = JarvisColors.TextSecondary,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onTest,
                        enabled = !dialog.busy && dialog.hasSavedKey,
                        shape = RectangleShape,
                    ) {
                        Text(stringResource(R.string.action_test), color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onClear,
                        enabled = !dialog.busy && dialog.hasSavedKey,
                        shape = RectangleShape,
                        border = BorderStroke(1.dp, JarvisColors.DangerRose),
                    ) {
                        Text(stringResource(R.string.action_clear_key), color = JarvisColors.DangerRose, fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cloud_consent_label),
                            color = JarvisColors.TextPrimary,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = stringResource(R.string.cloud_consent_hint),
                            color = JarvisColors.TextSecondary,
                            fontSize = 10.sp,
                        )
                    }
                    Switch(
                        checked = dialog.cloudConsentSensitive,
                        onCheckedChange = onCloudConsentChange,
                        enabled = !dialog.busy,
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = JarvisColors.OledBackground,
                            checkedTrackColor = JarvisColors.ElectricCyan,
                            uncheckedThumbColor = JarvisColors.TextSecondary,
                            uncheckedTrackColor = JarvisColors.HudSurfaceElevated,
                            uncheckedBorderColor = JarvisColors.CyanHairline,
                        ),
                    )
                }

                dialog.feedback?.let { feedback ->
                    Text(
                        text = feedback,
                        color = if (dialog.feedbackIsError) JarvisColors.DangerRose else JarvisColors.VerifiedGreen,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = !dialog.busy,
            ) {
                Text(stringResource(R.string.action_save), color = JarvisColors.ElectricCyan)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !dialog.busy,
            ) {
                Text(stringResource(R.string.action_cancel), color = JarvisColors.TextSecondary)
            }
        },
    )
}

/** Map a voice failure to the closest honest user-facing message. */
private fun voiceErrorRes(kind: VoiceError): Int = when (kind) {
    VoiceError.PERMISSION -> R.string.voice_error_permission
    VoiceError.UNAVAILABLE -> R.string.voice_error_unavailable
    VoiceError.NO_MATCH -> R.string.voice_error_no_match
    VoiceError.NETWORK -> R.string.voice_error_network
    VoiceError.BUSY, VoiceError.SERVER, VoiceError.CLIENT, VoiceError.UNKNOWN ->
        R.string.voice_error_generic
}
