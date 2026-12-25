package com.jarvis.assistant.ui.conversations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.hud.LiveActivityStrip
import com.jarvis.assistant.ui.theme.JarvisColors

@Composable
fun ConversationsScreen(
    initialPrompt: String? = null,
    onConsumeInitialPrompt: () -> Unit = {},
    viewModel: ConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activities by viewModel.latestActivity.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }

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
                        onApproveStep = { step -> viewModel.approveStep(bubble.id, step) },
                        onRejectStep = { step -> viewModel.rejectStep(bubble.id, step) },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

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
            Button(
                onClick = {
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
