package com.jarvis.assistant.ui.capabilities

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Dangerous
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.jarvis.assistant.core.domain.ConsentPolicyEngine
import com.jarvis.assistant.core.model.ConsentGrant
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.hud.phaseColor
import com.jarvis.assistant.ui.theme.JarvisColors

@Composable
fun CapabilitiesScreen(
    viewModel: CapabilitiesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.capabilities_title),
                        color = JarvisColors.IceCyan,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.capabilities_subtitle),
                        color = JarvisColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = viewModel::refreshTelemetry) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = JarvisColors.ElectricCyan)
                }
            }
        }

        // Emergency Kill Switch
        item {
            Button(
                onClick = viewModel::triggerKillSwitch,
                shape = RectangleShape,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JarvisColors.DangerRose.copy(alpha = 0.22f),
                    contentColor = JarvisColors.DangerRose,
                ),
                border = BorderStroke(1.dp, JarvisColors.DangerRose),
            ) {
                Icon(Icons.Outlined.Dangerous, contentDescription = null)
                Spacer(Modifier.padding(start = 6.dp))
                Text(
                    text = stringResource(R.string.kill_switch_button),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
            }
        }

        // Real Hardware Telemetry Panel
        state.telemetry?.let { snap ->
            item {
                HudPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "DEVICE TELEMETRY (LIVE OS)",
                            color = JarvisColors.IceCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "RAM: ${snap.freeRamMb} / ${snap.totalRamMb} MB",
                                color = JarvisColors.TextPrimary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = "BAT: ${if (snap.batteryPercent >= 0) "${snap.batteryPercent}%" else "N/A"}${if (snap.isCharging) " ⚡" else ""}",
                                color = JarvisColors.ElectricCyan,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Text(
                            text = "THERMAL: ${snap.thermalState.name}",
                            color = JarvisColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        // Time-Limited Consent Leases
        item {
            Text(
                text = stringResource(R.string.consent_section_title),
                color = JarvisColors.IceCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        items(state.leases.values.toList(), key = { it.permission.name }) { grant ->
            ConsentLeaseCard(
                grant = grant,
                nowEpochMs = state.nowEpochMs,
                onGrant15m = { viewModel.grantLease(grant.permission, ConsentPolicyEngine.DEFAULT_LEASE_MINUTES) },
                onGrant60m = { viewModel.grantLease(grant.permission, ConsentPolicyEngine.EXTENDED_LEASE_MINUTES) },
                onRevoke = { viewModel.revokeLease(grant.permission) },
            )
        }

        // Live Agent Activity Stream
        if (state.liveActivities.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.live_activity_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(state.liveActivities.take(10), key = { it.id }) { event ->
                val color = phaseColor(event.phase)
                HudPanel(borderColor = color.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(event.label, color = JarvisColors.TextPrimary, fontSize = 13.sp)
                            Text(event.detail, color = JarvisColors.TextSecondary, fontSize = 11.sp)
                        }
                        HudStatusTag(text = event.phase.name, color = color)
                    }
                }
            }
        }

        // Persistent Audit Log
        if (state.actionLogs.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.audit_log_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(state.actionLogs.take(15), key = { it.id }) { log ->
                HudPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.label, color = JarvisColors.TextPrimary, fontSize = 13.sp)
                            Text(log.verificationNote, color = JarvisColors.TextSecondary, fontSize = 11.sp)
                        }
                        HudStatusTag(
                            text = "${log.riskLevel.name} · ${log.status}",
                            color = if (log.status == "blocked" || log.status == "denied") {
                                JarvisColors.DangerRose
                            } else {
                                JarvisColors.VerifiedGreen
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsentLeaseCard(
    grant: ConsentGrant,
    nowEpochMs: Long,
    onGrant15m: () -> Unit,
    onGrant60m: () -> Unit,
    onRevoke: () -> Unit,
) {
    val active = grant.isActive(nowEpochMs)
    val remaining = grant.remainingSeconds(nowEpochMs)
    val mins = remaining / 60
    val secs = remaining % 60

    HudPanel(
        borderColor = if (active) JarvisColors.VerifiedGreen.copy(alpha = 0.6f) else JarvisColors.CyanHairline,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = grant.permission.name,
                    color = JarvisColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                HudStatusTag(
                    text = if (active) "%02d:%02d".format(mins, secs) else "OFF",
                    color = if (active) JarvisColors.VerifiedGreen else JarvisColors.TextSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onGrant15m,
                    shape = RectangleShape,
                    border = BorderStroke(1.dp, JarvisColors.ElectricCyan),
                ) {
                    Text("15m", color = JarvisColors.ElectricCyan, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onGrant60m,
                    shape = RectangleShape,
                    border = BorderStroke(1.dp, JarvisColors.CyanMuted),
                ) {
                    Text("60m", color = JarvisColors.IceCyan, fontSize = 11.sp)
                }
                if (active) {
                    OutlinedButton(
                        onClick = onRevoke,
                        shape = RectangleShape,
                        border = BorderStroke(1.dp, JarvisColors.DangerRose),
                    ) {
                        Text(stringResource(R.string.action_revoke), color = JarvisColors.DangerRose, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
