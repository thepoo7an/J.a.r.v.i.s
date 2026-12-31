package com.jarvis.assistant.ui.conversations

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.R
import com.jarvis.assistant.core.model.ConversationBubble
import com.jarvis.assistant.core.model.ResearchSource
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.TaskPlan
import com.jarvis.assistant.core.model.TaskStep
import com.jarvis.assistant.core.model.TaskStepStatus
import com.jarvis.assistant.platform.ai.GeminiLanguageModelProvider
import com.jarvis.assistant.platform.security.BiometricGate
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.hud.LiveActivityStrip
import com.jarvis.assistant.ui.theme.JarvisColors

@Composable
fun ConversationsScreen(
    initialPrompt: String? = null,
    biometricGateEnabled: Boolean = true,
    onConsumeInitialPrompt: () -> Unit = {},
    viewModel: ConversationsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activities by viewModel.latestActivity.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var attachedImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var attachedImageMime by remember { mutableStateOf<String?>(null) }
    var attachedImageName by remember { mutableStateOf<String?>(null) }
    var visionError by remember { mutableStateOf<String?>(null) }
    var pendingFallbackApproval by remember { mutableStateOf<Pair<String, TaskStep>?>(null) }

    val invalidFormatMsg = stringResource(R.string.vision_invalid_format)
    val tooLargeMsg = stringResource(R.string.vision_too_large)
    val bioCancelLabel = stringResource(R.string.action_cancel)
    val bioSubtitle = stringResource(R.string.biometric_prompt_subtitle)

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)?.trim()?.lowercase().orEmpty()
        if (mime !in GeminiLanguageModelProvider.ALLOWED_IMAGE_MIMES) {
            visionError = invalidFormatMsg
            attachedImageBytes = null
            attachedImageMime = null
            attachedImageName = null
            return@rememberLauncherForActivityResult
        }
        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val maxAllowed = GeminiLanguageModelProvider.MAX_IMAGE_BYTES
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > maxAllowed) return@use null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            visionError = tooLargeMsg
            attachedImageBytes = null
            attachedImageMime = null
            attachedImageName = null
        } else {
            visionError = null
            attachedImageBytes = bytes
            attachedImageMime = mime
            attachedImageName = uri.lastPathSegment?.substringAfterLast('/') ?: "image"
        }
    }

    val requestStepApproval: (String, TaskStep) -> Unit = { messageId, step ->
        val highRisk = step.riskLevel == RiskLevel.L3 || step.riskLevel == RiskLevel.L4
        if (highRisk && biometricGateEnabled && hostActivity != null) {
            val promptTitle = context.getString(R.string.biometric_prompt_title, step.riskLevel.name)
            BiometricGate.authenticate(
                activity = hostActivity,
                title = promptTitle,
                subtitle = bioSubtitle,
                cancelLabel = bioCancelLabel,
                onAuthenticated = { viewModel.approveStep(messageId, step) },
                onDenied = { /* keep step paused at WAITING_APPROVAL */ },
                onFallbackRequired = { pendingFallbackApproval = messageId to step },
            )
        } else if (highRisk && biometricGateEnabled) {
            pendingFallbackApproval = messageId to step
        } else {
            viewModel.approveStep(messageId, step)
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
                        onApproveStep = { step -> requestStepApproval(bubble.id, step) },
                        onRejectStep = { step -> viewModel.rejectStep(bubble.id, step) },
                        onSaveReminder = { viewModel.saveResearchReminder(bubble.text) },
                        onSaveDraft = { viewModel.saveResearchDraft(bubble.text) },
                        onSaveMemory = {
                            viewModel.saveVisionMemory(
                                title = bubble.suggestedTitle ?: bubble.text,
                                content = bubble.text,
                            )
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (attachedImageName != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, JarvisColors.ElectricCyan.copy(alpha = 0.45f))
                    .background(JarvisColors.ElectricCyan.copy(alpha = 0.08f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = attachedImageName.orEmpty(),
                    color = JarvisColors.IceCyan,
                    fontSize = 11.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.vision_remove_image),
                    color = JarvisColors.DangerRose,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clickable {
                            attachedImageBytes = null
                            attachedImageMime = null
                            attachedImageName = null
                            visionError = null
                        }
                        .padding(start = 8.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        visionError?.let { err ->
            Text(
                text = err,
                color = JarvisColors.DangerRose,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = { imagePicker.launch("image/*") },
                enabled = !state.isProcessing,
            ) {
                Icon(
                    Icons.Outlined.Image,
                    contentDescription = stringResource(R.string.vision_attach_image),
                    tint = if (attachedImageBytes != null) JarvisColors.ElectricCyan else JarvisColors.TextSecondary,
                )
            }
            OutlinedTextField(
                value = input,
                onValueChange = {
                    if (state.isSpeaking) viewModel.stopSpeaking()
                    input = it
                },
                placeholder = {
                    Text(
                        stringResource(
                            if (attachedImageBytes != null) R.string.vision_hint else R.string.command_hint,
                        ),
                        fontSize = 13.sp,
                    )
                },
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
            Button(
                onClick = {
                    val bytes = attachedImageBytes
                    val mime = attachedImageMime
                    if (bytes != null && mime != null) {
                        viewModel.submitImageAnalysis(
                            imageBytes = bytes,
                            mimeType = mime,
                            rawPrompt = input,
                            fileName = attachedImageName ?: "image",
                        )
                        attachedImageBytes = null
                        attachedImageMime = null
                        attachedImageName = null
                        visionError = null
                    } else {
                        viewModel.submitGoal(input)
                    }
                    input = ""
                },
                enabled = (input.isNotBlank() || attachedImageBytes != null) && !state.isProcessing,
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

    pendingFallbackApproval?.let { (messageId, step) ->
        AlertDialog(
            onDismissRequest = { pendingFallbackApproval = null },
            containerColor = JarvisColors.HudSurface,
            title = {
                Text(
                    text = stringResource(R.string.biometric_prompt_title, step.riskLevel.name),
                    color = JarvisColors.IceCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.biometric_fallback_message, step.riskLevel.name, step.title),
                    color = JarvisColors.TextPrimary,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingFallbackApproval = null
                        viewModel.approveStep(messageId, step)
                    },
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JarvisColors.ElectricCyan,
                        contentColor = JarvisColors.OledBackground,
                    ),
                ) {
                    Text(stringResource(R.string.action_approve_l4), fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingFallbackApproval = null },
                    shape = RectangleShape,
                    border = BorderStroke(1.dp, JarvisColors.DangerRose),
                ) {
                    Text(stringResource(R.string.action_cancel), color = JarvisColors.DangerRose, fontSize = 11.sp)
                }
            },
        )
    }
}

@Composable
private fun ConversationHudCard(
    bubble: ConversationBubble,
    onSpeak: () -> Unit,
    onApproveStep: (TaskStep) -> Unit,
    onRejectStep: (TaskStep) -> Unit,
    onSaveReminder: () -> Unit,
    onSaveDraft: () -> Unit,
    onSaveMemory: () -> Unit,
) {
    val context = LocalContext.current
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
                    text = if (isUser) "USER" else (bubble.routeLabel ?: "JARVIS"),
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
                Text(
                    text = stringResource(R.string.research_sources_title, bubble.sources.size),
                    color = JarvisColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    bubble.sources.forEach { source ->
                        val isSafe = source.url.startsWith("https://") || source.url.startsWith("http://")
                        if (isSafe) {
                            Text(
                                text = source.title?.takeIf { it.isNotBlank() } ?: source.url,
                                color = JarvisColors.IceCyan,
                                fontSize = 11.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .border(1.dp, JarvisColors.ElectricCyan.copy(alpha = 0.4f))
                                    .background(JarvisColors.ElectricCyan.copy(alpha = 0.08f))
                                    .clickable {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url)))
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (bubble.sources.isNotEmpty() || bubble.isVision) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.action_save_reminder),
                        color = JarvisColors.ElectricCyan,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, JarvisColors.CyanHairline)
                            .clickable(onClick = onSaveReminder)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_save_publish_draft),
                        color = JarvisColors.ElectricCyan,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, JarvisColors.CyanHairline)
                            .clickable(onClick = onSaveDraft)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                    if (bubble.isVision) {
                        Text(
                            text = stringResource(R.string.action_save_memory),
                            color = JarvisColors.IceCyan,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .border(1.dp, JarvisColors.CyanHairline)
                                .clickable(onClick = onSaveMemory)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
