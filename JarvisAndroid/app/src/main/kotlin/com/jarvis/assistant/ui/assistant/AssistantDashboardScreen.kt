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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
fun AssistantDashboardScreen(
    routerMode: RouterMode,
    hudState: HudCoreState,
    activeModelLabel: String,
    memoryCount: Int,
    telemetry: DeviceTelemetrySnapshot? = null,
    latestActivity: AgentActivityEvent? = null,
    autoBrief: Boolean = false,
    onAutoBriefConsumed: () -> Unit = {},
    onSelectMode: (RouterMode) -> Unit,
    onActivateVoice: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onOpenSection: (String) -> Unit,
    briefViewModel: AssistantBriefViewModel = hiltViewModel(),
) {
    var commandText by remember { mutableStateOf("") }
    val briefState by briefViewModel.uiState.collectAsState()

    LaunchedEffect(autoBrief) {
        if (autoBrief) {
            briefViewModel.buildBrief()
            onAutoBriefConsumed()
        }
    }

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
                            text = "JARVIS",
                            color = JarvisColors.IceCyan,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "// ${routerMode.name}",
                            color = JarvisColors.ElectricCyan.copy(alpha = 0.78f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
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

            // Central Live Cyan Radial Arc HUD Core
            JarvisRadialHud(
                coreState = hudState,
                onActivate = onActivateVoice,
                size = 286.dp,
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

        Spacer(Modifier.height(14.dp))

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

        Spacer(Modifier.height(14.dp))

        // Morning Brief — Persian/English TTS read of today's plan + grounded headline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, JarvisColors.CyanHairline)
                .background(JarvisColors.HudSurface)
                .clickable { briefViewModel.buildBrief() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = JarvisColors.ElectricCyan, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.brief_title),
                        color = JarvisColors.IceCyan,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                    )
                    Text(
                        text = stringResource(R.string.brief_hint),
                        color = JarvisColors.TextSecondary,
                        fontSize = 9.5.sp,
                    )
                }
                Text(
                    text = if (briefState.busy) stringResource(R.string.brief_building) else "GO",
                    color = JarvisColors.ElectricCyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                )
            }
        }

        // «امروز چه خبر؟» — fully offline: device health + reminders + publishes + local sunset
        val dailyState by briefViewModel.dailyPulse.collectAsState()
        var dailyEditorOpen by remember { mutableStateOf(false) }
        var dailyCity by remember(dailyState.city) { mutableStateOf(dailyState.city) }
        var dailyLat by remember(dailyState.latitude) { mutableStateOf(dailyState.latitude.toString()) }
        var dailyLng by remember(dailyState.longitude) { mutableStateOf(dailyState.longitude.toString()) }
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, JarvisColors.CyanHairline)
                .background(JarvisColors.HudSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = JarvisColors.ElectricCyan, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.daily_title),
                        color = JarvisColors.IceCyan,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                    )
                    Text(
                        text = stringResource(R.string.daily_hint),
                        color = JarvisColors.TextSecondary,
                        fontSize = 9.5.sp,
                    )
                }
                androidx.compose.material3.TextButton(onClick = { dailyEditorOpen = !dailyEditorOpen }) {
                    Text(
                        text = stringResource(R.string.daily_edit_location).uppercase(),
                        color = JarvisColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                    )
                }
                Text(
                    text = if (dailyState.busy) stringResource(R.string.brief_building) else "GO",
                    color = JarvisColors.ElectricCyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { briefViewModel.buildDailyPulse() },
                )
            }
            if (dailyEditorOpen) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = dailyCity,
                    onValueChange = { dailyCity = it },
                    label = { Text(stringResource(R.string.daily_city_label), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = dailyLat,
                        onValueChange = { dailyLat = it },
                        label = { Text(stringResource(R.string.daily_lat_label), fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = dailyLng,
                        onValueChange = { dailyLng = it },
                        label = { Text(stringResource(R.string.daily_lng_label), fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (dailyState.locationError) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.daily_location_invalid),
                        color = JarvisColors.DangerRose,
                        fontSize = 10.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    briefViewModel.saveSunsetLocation(dailyCity, dailyLat, dailyLng)
                    dailyEditorOpen = false
                }) {
                    Text(stringResource(R.string.daily_save), fontSize = 11.sp)
                }
            }
        }

        dailyState.text?.let { pulse ->
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, JarvisColors.CyanHairline)
                    .background(JarvisColors.HudSurface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.daily_title),
                        color = JarvisColors.IceCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        androidx.compose.material3.IconButton(onClick = { briefViewModel.speakDailyPulseAgain() }) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = stringResource(R.string.brief_speak), tint = JarvisColors.ElectricCyan)
                        }
                        androidx.compose.material3.IconButton(onClick = { briefViewModel.dismissDailyPulse() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.brief_close), tint = JarvisColors.TextSecondary)
                        }
                    }
                }
                Text(
                    text = pulse,
                    color = JarvisColors.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
            }
        }

        briefState.text?.let { briefText ->
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, JarvisColors.CyanHairline)
                    .background(JarvisColors.HudSurface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.brief_title),
                        color = JarvisColors.IceCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        androidx.compose.material3.IconButton(onClick = { briefViewModel.speakAgain() }) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = stringResource(R.string.brief_speak), tint = JarvisColors.ElectricCyan)
                        }
                        androidx.compose.material3.IconButton(onClick = { briefViewModel.dismissBrief() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.brief_close), tint = JarvisColors.TextSecondary)
                        }
                    }
                }
                Text(
                    text = briefText,
                    color = JarvisColors.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Nightly 23:00 routine — posts a notification only; TTS still needs a tap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, JarvisColors.CyanHairline)
                .background(JarvisColors.HudSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = JarvisColors.ElectricCyan, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.routine_title),
                    color = JarvisColors.TextPrimary,
                    fontSize = 11.5.sp,
                )
                Text(
                    text = stringResource(R.string.routine_hint),
                    color = JarvisColors.TextSecondary,
                    fontSize = 9.5.sp,
                )
            }
            Switch(
                checked = briefState.nightlyEnabled,
                onCheckedChange = { briefViewModel.toggleNightly(it) },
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
