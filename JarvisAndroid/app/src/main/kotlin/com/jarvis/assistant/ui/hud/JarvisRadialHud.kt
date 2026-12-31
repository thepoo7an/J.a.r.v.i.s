package com.jarvis.assistant.ui.hud

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.core.model.HudCoreState
import com.jarvis.assistant.ui.theme.JarvisColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native 60fps Jetpack Compose Canvas implementation of the Electric Cyan Radial Arc HUD.
 * Counter-rotating concentric arcs, 72 degree ticks, reactive radial audio spikes,
 * precision crosshair reticle, and tactile Push-to-Talk center iris.
 */
@Composable
fun JarvisRadialHud(
    coreState: HudCoreState,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 310.dp,
    audioLevel: Float = 0f,
) {
    val transition = rememberInfiniteTransition(label = "jarvis_hud")
    val clampedRms = audioLevel.coerceIn(0f, 1f)

    val primaryDuration = when (coreState) {
        HudCoreState.LISTENING -> 7000
        HudCoreState.THINKING -> 9000
        HudCoreState.SPEAKING -> 8000
        HudCoreState.IDLE -> 32000
    }
    val counterDuration = when (coreState) {
        HudCoreState.LISTENING -> 9000
        HudCoreState.THINKING -> 11000
        HudCoreState.SPEAKING -> 10000
        HudCoreState.IDLE -> 24000
    }

    val cwAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(primaryDuration, easing = LinearEasing)),
        label = "cw_angle",
    )
    val ccwAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(counterDuration, easing = LinearEasing)),
        label = "ccw_angle",
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(if (coreState == HudCoreState.LISTENING) 900 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )

    val cyan = JarvisColors.ElectricCyan
    val ice = JarvisColors.IceCyan

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = this.size.minDimension / 2f

            // Volumetric ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyan.copy(
                            alpha = if (coreState == HudCoreState.LISTENING) {
                                (0.20f + clampedRms * 0.22f).coerceIn(0f, 0.45f)
                            } else {
                                0.14f
                            },
                        ),
                        cyan.copy(alpha = 0.04f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxR * 0.92f,
                ),
                radius = maxR * 0.92f,
                center = center,
            )

            // Outer hairline calibration arcs
            val outerR = maxR * 0.94f
            listOf(22f to 96f, 152f to 88f, 268f to 76f).forEach { (start, sweep) ->
                drawArc(
                    color = cyan.copy(alpha = 0.34f),
                    startAngle = start - 90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2, outerR * 2),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // 72 rotating degree tick marks
            rotate(degrees = cwAngle, pivot = center) {
                for (i in 0 until 72) {
                    val deg = i * 5f - 90f
                    val rad = Math.toRadians(deg.toDouble())
                    val isMajor = i % 6 == 0
                    val isMid = i % 3 == 0
                    val inner = maxR * if (isMajor) 0.76f else if (isMid) 0.78f else 0.795f
                    val outer = maxR * 0.825f
                    drawLine(
                        color = cyan.copy(alpha = if (isMajor) 0.82f else if (isMid) 0.48f else 0.24f),
                        start = Offset(
                            center.x + (inner * cos(rad)).toFloat(),
                            center.y + (inner * sin(rad)).toFloat(),
                        ),
                        end = Offset(
                            center.x + (outer * cos(rad)).toFloat(),
                            center.y + (outer * sin(rad)).toFloat(),
                        ),
                        strokeWidth = if (isMajor) 1.6.dp.toPx() else 0.9.dp.toPx(),
                    )
                }
            }

            // Reactive 56-bar radial audio spectrum ring (driven by real AudioRecord RMS while listening)
            val waveBase = maxR * 0.70f
            val waveAmp = maxR * when (coreState) {
                HudCoreState.LISTENING -> 0.06f + clampedRms * 0.13f
                HudCoreState.SPEAKING -> 0.095f
                HudCoreState.THINKING -> 0.065f
                HudCoreState.IDLE -> 0.035f
            }
            for (i in 0 until 56) {
                val deg = (i * 360f / 56f) - 90f
                val rad = Math.toRadians(deg.toDouble())
                val envelope = 0.45f + 0.55f * abs(sin(i * 0.24f + wavePhase))
                val mod = abs(cos(i * 0.7f - wavePhase * 2f) * 0.6f + sin(i * 1.1f + wavePhase) * 0.4f)
                val len = maxR * 0.015f + waveAmp * envelope * mod
                drawLine(
                    color = cyan.copy(alpha = (0.28f + mod * 0.62f).coerceIn(0f, 1f)),
                    start = Offset(
                        center.x + (waveBase * cos(rad)).toFloat(),
                        center.y + (waveBase * sin(rad)).toFloat(),
                    ),
                    end = Offset(
                        center.x + ((waveBase + len) * cos(rad)).toFloat(),
                        center.y + ((waveBase + len) * sin(rad)).toFloat(),
                    ),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Precision crosshair reticle with inner cutout
            val cut = maxR * 0.26f
            val arm = maxR * 0.87f
            val retColor = cyan.copy(alpha = 0.30f)
            drawLine(retColor, Offset(center.x, center.y - arm), Offset(center.x, center.y - cut), 1.dp.toPx())
            drawLine(retColor, Offset(center.x, center.y + cut), Offset(center.x, center.y + arm), 1.dp.toPx())
            drawLine(retColor, Offset(center.x - arm, center.y), Offset(center.x - cut, center.y), 1.dp.toPx())
            drawLine(retColor, Offset(center.x + cut, center.y), Offset(center.x + arm, center.y), 1.dp.toPx())

            // Heavy counter-rotating segmented engineering arc ring
            val midR = maxR * 0.62f
            rotate(degrees = ccwAngle, pivot = center) {
                listOf(
                    Triple(10f, 102f, 5.5f),
                    Triple(134f, 64f, 3.2f),
                    Triple(218f, 86f, 5.5f),
                    Triple(322f, 30f, 2.4f),
                ).forEach { (start, sweep, strokeDp) ->
                    drawArc(
                        color = cyan.copy(alpha = 0.85f),
                        startAngle = start - 90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - midR, center.y - midR),
                        size = Size(midR * 2, midR * 2),
                        style = Stroke(width = strokeDp.dp.toPx()),
                    )
                }
            }

            // Dashed mechanical gear ring
            val gearR = maxR * 0.54f
            rotate(degrees = cwAngle, pivot = center) {
                drawCircle(
                    color = ice.copy(alpha = 0.50f),
                    radius = gearR,
                    center = center,
                    style = Stroke(
                        width = 4.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 9f, 5f, 9f), 0f),
                    ),
                )
            }

            // Inner high-precision iris arcs
            val innerArcR = maxR * 0.45f
            rotate(degrees = ccwAngle * 1.25f, pivot = center) {
                listOf(0f to 74f, 104f to 74f, 200f to 86f, 312f to 32f).forEach { (start, sweep) ->
                    drawArc(
                        color = ice.copy(alpha = 0.86f),
                        startAngle = start - 90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - innerArcR, center.y - innerArcR),
                        size = Size(innerArcR * 2, innerArcR * 2),
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                }
            }

            drawCircle(
                color = cyan.copy(alpha = 0.65f),
                radius = maxR * 0.34f,
                center = center,
                style = Stroke(width = 1.8.dp.toPx()),
            )
        }

        // Tactile central Push-to-Talk core button
        val badgeText = when (coreState) {
            HudCoreState.LISTENING -> "ACTIVE"
            HudCoreState.THINKING -> "SYNC"
            HudCoreState.SPEAKING -> "VOICE"
            HudCoreState.IDLE -> "PTT"
        }

        Box(
            modifier = Modifier
                .size(size * 0.32f)
                .clip(CircleShape)
                .background(
                    if (coreState == HudCoreState.LISTENING) cyan.copy(alpha = 0.20f)
                    else JarvisColors.OledBackground.copy(alpha = 0.90f),
                )
                .border(
                    width = if (coreState == HudCoreState.LISTENING) 2.dp else 1.2.dp,
                    color = if (coreState == HudCoreState.LISTENING) cyan else cyan.copy(alpha = 0.55f),
                    shape = CircleShape,
                )
                .clickable(onClick = onActivate),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (coreState == HudCoreState.LISTENING) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = badgeText,
                    tint = cyan,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = badgeText,
                    color = ice,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.sp,
                    letterSpacing = 1.8.sp,
                )
            }
        }
    }
}
