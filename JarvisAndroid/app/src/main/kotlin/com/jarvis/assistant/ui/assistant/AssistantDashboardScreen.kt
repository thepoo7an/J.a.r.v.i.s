package com.jarvis.assistant.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.R
import com.jarvis.assistant.core.model.AgentActivityEvent
import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.core.model.HudCoreState
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.ui.hud.JarvisRadialHud
import com.jarvis.assistant.ui.hud.LiveActivityStrip
import com.jarvis.assistant.ui.theme.JarvisColors
import java.util.Calendar

@Composable
fun AssistantDashboardScreen(
    routerMode: RouterMode,
    hudState: HudCoreState,
    activeModelLabel: String,
    memoryCount: Int,
    audioLevel: Float = 0f,
    dueRemindersCount: Int = 0,
    upcomingSchedulesCount: Int = 0,
    consentedMemoryCount: Int = memoryCount,
    telemetry: DeviceTelemetrySnapshot? = null,
    latestActivity: AgentActivityEvent? = null,
    onSelectMode: (RouterMode) -> Unit,
    onActivateVoice: () -> Unit,
    onSpeakBrief: (String) -> Unit = {},
    onSubmitCommand: (String) -> Unit,
    onOpenSection: (String) -> Unit,
) {
    var commandText by remember { mutableStateOf("") }
    val updateViewModel: UpdateViewModel = hiltViewModel()
    val updateState by updateViewModel.updateState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Main HUD Cockpit Container
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, JarvisColors.CyanHairline)
                .background(JarvisColors.HudSurface)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Identity + Telemetry Line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "ICY",
                            color = JarvisColors.IceCyan,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = routerMode.name,
                            color = JarvisColors.ElectricCyan.copy(alpha = 0.82f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                    Text(
                        text = buildString {
                            append("$activeModelLabel · MEM $memoryCount")
                            telemetry?.let { snap ->
                                append(" · RAM ${snap.freeRamMb / 1024}G")
                                if (snap.batteryPercent >= 0) append(" · BAT ${snap.batteryPercent}%")
                                append(" · ${snap.thermalState.name}")
                            }
                        },
                        color = JarvisColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.nav_settings),
                    tint = JarvisColors.ElectricCyan,
                    modifier = Modifier
                        .size(28.dp)
                        .border(1.dp, JarvisColors.CyanHairline)
                        .clickable { onOpenSection("settings") }
                        .padding(5.dp),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Offline / Auto / Online Mode Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, JarvisColors.CyanHairline)
                    .background(JarvisColors.OledBackground)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    RouterMode.OFFLINE to stringResource(R.string.mode_offline),
                    RouterMode.AUTO to stringResource(R.string.mode_auto),
                    RouterMode.ONLINE to stringResource(R.string.mode_online),
                ).forEach { (mode, label) ->
                    val selected = routerMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                width = 1.dp,
                                color = if (selected) JarvisColors.ElectricCyan.copy(alpha = 0.65f) else JarvisColors.OledBackground,
                            )
                            .background(if (selected) JarvisColors.ElectricCyan.copy(alpha = 0.16f) else JarvisColors.OledBackground)
                            .clickable { onSelectMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) JarvisColors.IceCyan else JarvisColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Central Live Cyan Radial Arc HUD Core (reactive to real AudioRecord RMS)
            JarvisRadialHud(
                coreState = hudState,
                onActivate = onActivateVoice,
                size = 286.dp,
                audioLevel = audioLevel,
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = when (hudState) {
                    HudCoreState.LISTENING -> stringResource(R.string.hud_listening)
                    HudCoreState.THINKING -> stringResource(R.string.hud_thinking)
                    HudCoreState.SPEAKING -> stringResource(R.string.hud_speaking)
                    HudCoreState.IDLE -> stringResource(R.string.hud_standby)
                },
                color = JarvisColors.IceCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )

            Spacer(Modifier.height(18.dp))

            // Hairline Command Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, JarvisColors.ElectricCyan.copy(alpha = 0.40f))
                    .background(JarvisColors.OledBackground)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = JarvisColors.ElectricCyan,
                    modifier = Modifier
                        .size(34.dp)
                        .clickable { onActivateVoice() }
                        .padding(6.dp),
                )
                BasicTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    singleLine = true,
                    textStyle = TextStyle(color = JarvisColors.TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(JarvisColors.ElectricCyan),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    decorationBox = { inner ->
                        if (commandText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.command_hint),
                                color = JarvisColors.TextSecondary.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                            )
                        }
                        inner()
                    },
                )
                Box(
                    modifier = Modifier
                        .border(1.dp, JarvisColors.ElectricCyan.copy(alpha = 0.55f))
                        .background(JarvisColors.ElectricCyan.copy(alpha = 0.16f))
                        .clickable {
                            val trimmed = commandText.trim()
                            if (trimmed.isNotEmpty()) {
                                onSubmitCommand(trimmed)
                                commandText = ""
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.send_command),
                        tint = JarvisColors.IceCyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Smart Daily Brief Card
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour < 12 -> stringResource(R.string.brief_greeting_morning)
            hour < 17 -> stringResource(R.string.brief_greeting_afternoon)
            else -> stringResource(R.string.brief_greeting_evening)
        }
        val briefTitle = stringResource(R.string.brief_title)
        val briefSpeakLabel = stringResource(R.string.brief_read_aloud)
        val spokenBrief = "$greeting. $dueRemindersCount ${stringResource(R.string.brief_reminders)}, $upcomingSchedulesCount ${stringResource(R.string.brief_schedules)}, $consentedMemoryCount ${stringResource(R.string.brief_memories)}."

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, JarvisColors.CyanHairline)
                .background(JarvisColors.HudSurface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$greeting · $briefTitle",
                    color = JarvisColors.IceCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = briefSpeakLabel,
                    color = JarvisColors.ElectricCyan,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .border(1.dp, JarvisColors.CyanHairline)
                        .clickable { onSpeakBrief(spokenBrief) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DailyStatBox(dueRemindersCount.toString(), stringResource(R.string.brief_reminders), Modifier.weight(1f))
                DailyStatBox(upcomingSchedulesCount.toString(), stringResource(R.string.brief_schedules), Modifier.weight(1f))
                DailyStatBox(consentedMemoryCount.toString(), stringResource(R.string.brief_memories), Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(12.dp))

        // Quick Capability Strip (Publish is one peer module among others)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickHudTile(Icons.Rounded.Alarm, stringResource(R.string.quick_remind), Modifier.weight(1f)) {
                onOpenSection("calendar")
            }
            QuickHudTile(Icons.Rounded.Public, stringResource(R.string.quick_research), Modifier.weight(1f)) {
                onOpenSection("conversations")
            }
            QuickHudTile(Icons.Rounded.Security, stringResource(R.string.quick_device), Modifier.weight(1f)) {
                onOpenSection("capabilities")
            }
            QuickHudTile(Icons.Rounded.Memory, stringResource(R.string.quick_memory), Modifier.weight(1f)) {
                onOpenSection("memory")
            }
            QuickHudTile(Icons.Rounded.Publish, stringResource(R.string.quick_publish), Modifier.weight(1f)) {
                onOpenSection("publish")
            }
        }

        Spacer(Modifier.height(8.dp))

        // In-app update: banner appears when the public GitHub Releases feed carries a newer APK.
        // Download streams to cache; install is always confirmed by the system installer.
        if (updateState.visible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, JarvisColors.ElectricCyan)
                    .background(JarvisColors.HudSurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.FileDownload,
                        contentDescription = null,
                        tint = JarvisColors.ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.update_available_title, updateState.tag),
                            color = JarvisColors.TextPrimary,
                            fontSize = 11.5.sp,
                        )
                        if (updateState.sizeBytes > 0L) {
                            Text(
                                text = stringResource(
                                    R.string.update_size,
                                    "%.1f".format(updateState.sizeBytes / 1_048_576.0),
                                ),
                                color = JarvisColors.TextSecondary,
                                fontSize = 9.5.sp,
                            )
                        }
                        Text(
                            text = stringResource(R.string.update_source_hint),
                            color = JarvisColors.TextSecondary,
                            fontSize = 8.5.sp,
                        )
                    }
                }
                if (updateState.downloading) {
                    val progress = updateState.progress
                    if (progress != null) {
                        Text(
                            text = stringResource(R.string.update_downloading, (progress * 100).toInt()),
                            color = JarvisColors.ElectricCyan,
                            fontSize = 10.sp,
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = JarvisColors.ElectricCyan,
                            trackColor = JarvisColors.HudSurface,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = JarvisColors.ElectricCyan,
                            trackColor = JarvisColors.HudSurface,
                        )
                    }
                    Text(
                        text = stringResource(R.string.update_install_hint),
                        color = JarvisColors.TextSecondary,
                        fontSize = 8.5.sp,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(onClick = { updateViewModel.startUpdateDownload() }) {
                            Text(stringResource(R.string.update_download_install), fontSize = 10.sp)
                        }
                        Text(
                            text = stringResource(R.string.update_later),
                            color = JarvisColors.TextSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clickable { updateViewModel.dismissUpdate() }
                                .padding(6.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Auto-update check toggle — anonymous, read-only GET to GitHub Releases when enabled
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, JarvisColors.CyanHairline)
                .background(JarvisColors.HudSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.FileDownload,
                contentDescription = null,
                tint = JarvisColors.ElectricCyan,
                modifier = Modifier.size(16.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.update_auto_check),
                    color = JarvisColors.TextPrimary,
                    fontSize = 10.5.sp,
                )
                when (updateState.messageKind) {
                    UpdateMessageKind.UP_TO_DATE -> Text(
                        text = stringResource(R.string.update_up_to_date),
                        color = JarvisColors.VerifiedGreen,
                        fontSize = 8.5.sp,
                        modifier = Modifier.clickable { updateViewModel.clearUpdateMessage() },
                    )
                    UpdateMessageKind.ERROR -> Text(
                        text = stringResource(R.string.update_error, updateState.errorDetail.orEmpty()),
                        color = JarvisColors.DangerRose,
                        fontSize = 8.5.sp,
                        modifier = Modifier.clickable { updateViewModel.clearUpdateMessage() },
                    )
                    null -> Unit
                }
            }
            Switch(
                checked = updateState.autoCheck,
                onCheckedChange = { updateViewModel.setAutoUpdateCheck(it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = JarvisColors.OledBackground,
                    checkedTrackColor = JarvisColors.ElectricCyan,
                    uncheckedThumbColor = JarvisColors.TextSecondary,
                    uncheckedTrackColor = JarvisColors.HudSurfaceElevated,
                    uncheckedBorderColor = JarvisColors.CyanHairline,
                ),
            )
        }

        latestActivity?.let { event ->
            Spacer(Modifier.height(12.dp))
            LiveActivityStrip(latestEvent = event)
        }
    }
}

@Composable
private fun QuickHudTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .border(1.dp, JarvisColors.CyanHairline)
            .background(JarvisColors.HudSurface)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = JarvisColors.ElectricCyan,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = JarvisColors.TextPrimary,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun DailyStatBox(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .border(1.dp, JarvisColors.CyanHairline)
            .background(JarvisColors.OledBackground)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = JarvisColors.ElectricCyan,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
        Text(
            text = label,
            color = JarvisColors.TextSecondary,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}
