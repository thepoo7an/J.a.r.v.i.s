package com.jarvis.assistant.ui.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.core.model.AgentActivityEvent
import com.jarvis.assistant.core.model.AgentActivityPhase
import com.jarvis.assistant.ui.theme.JarvisColors

/**
 * Shared Electric Cyan OLED HUD container with precision chamfered corner brackets.
 * Used across Assistant, Conversations, Capabilities, Publish, Calendar, and Memory.
 */
@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = JarvisColors.CyanHairline,
    backgroundColor: Color = JarvisColors.HudSurface,
    bracketColor: Color = JarvisColors.ElectricCyan.copy(alpha = 0.72f),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .background(backgroundColor)
            .border(1.dp, borderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            content = content,
        )
        Canvas(modifier = Modifier.matchParentSize()) {
            val len = 10.dp.toPx()
            val stroke = 1.6.dp.toPx()
            // Top-left
            drawLine(bracketColor, Offset(0f, 0f), Offset(len, 0f), stroke)
            drawLine(bracketColor, Offset(0f, 0f), Offset(0f, len), stroke)
            // Top-right
            drawLine(bracketColor, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke)
            drawLine(bracketColor, Offset(size.width, 0f), Offset(size.width, len), stroke)
            // Bottom-left
            drawLine(bracketColor, Offset(0f, size.height), Offset(len, size.height), stroke)
            drawLine(bracketColor, Offset(0f, size.height), Offset(0f, size.height - len), stroke)
            // Bottom-right
            drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke)
            drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke)
        }
    }
}

@Composable
fun HudStatusTag(
    text: String,
    color: Color = JarvisColors.ElectricCyan,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        modifier = modifier
            .border(1.dp, color.copy(alpha = 0.45f))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

fun phaseColor(phase: AgentActivityPhase): Color = when (phase) {
    AgentActivityPhase.VERIFIED -> JarvisColors.VerifiedGreen
    AgentActivityPhase.WAITING_APPROVAL -> JarvisColors.AlertAmber
    AgentActivityPhase.BLOCKED, AgentActivityPhase.EXPIRED -> JarvisColors.DangerRose
    AgentActivityPhase.RUNNING, AgentActivityPhase.PLANNING -> JarvisColors.ElectricCyan
}

@Composable
fun LiveActivityStrip(
    latestEvent: AgentActivityEvent?,
    modifier: Modifier = Modifier,
) {
    if (latestEvent == null) return
    val color = phaseColor(latestEvent.phase)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(JarvisColors.HudSurface)
            .border(1.dp, color.copy(alpha = 0.40f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Canvas(modifier = Modifier.size(6.dp)) {
                drawCircle(color = color)
            }
            Column {
                Text(
                    text = latestEvent.label,
                    color = JarvisColors.TextPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = latestEvent.detail,
                    color = JarvisColors.TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HudStatusTag(text = latestEvent.phase.name, color = color)
    }
}
