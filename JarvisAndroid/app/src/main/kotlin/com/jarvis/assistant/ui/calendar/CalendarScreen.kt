package com.jarvis.assistant.ui.calendar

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
import androidx.compose.material.icons.outlined.AddAlarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.R
import com.jarvis.assistant.core.domain.CalendarTimelineItem
import com.jarvis.assistant.core.domain.JalaliCalendar
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.ui.theme.JarvisColors
import androidx.compose.ui.platform.LocalContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val locale by viewModel.locale.collectAsStateWithLifecycle()
    val systemEvents by viewModel.systemEvents.collectAsStateWithLifecycle()
    val systemOverlaps by viewModel.systemOverlaps.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val calendarGranted = remember(context) {
        context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    var calendarDenied by remember { mutableStateOf(false) }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.loadSystemCalendar(context) else calendarDenied = true
    }
    var showAddDialog by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(calendarGranted) {
        if (calendarGranted) viewModel.loadSystemCalendar(context)
    }

    fun formatEpoch(ms: Long): String =
        if (locale == AppLocale.PERSIAN) {
            JalaliCalendar.formatJalaliTimestamp(ms)
        } else {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calendar_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(
                        R.string.calendar_summary,
                        state.activeReminderCount,
                        state.scheduleCount,
                    ),
                    color = JarvisColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RectangleShape,
                border = BorderStroke(1.dp, JarvisColors.ElectricCyan),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisColors.ElectricCyan),
            ) {
                Icon(Icons.Outlined.AddAlarm, contentDescription = null)
                Spacer(Modifier.padding(start = 4.dp))
                Text(stringResource(R.string.calendar_add_reminder), fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SystemCalendarSection(
                    granted = calendarGranted,
                    denied = calendarDenied,
                    events = systemEvents,
                    overlaps = systemOverlaps,
                    locale = locale,
                    onEnable = { calendarPermissionLauncher.launch(android.Manifest.permission.READ_CALENDAR) },
                    onRefresh = { viewModel.loadSystemCalendar(context) },
                )
            }

            if (state.timeline.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(JarvisColors.HudSurface)
                            .border(1.dp, JarvisColors.CyanHairline)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_empty),
                            color = JarvisColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else {
                items(state.timeline, key = { it.id }) { entry ->
                    when (entry) {
                        is CalendarTimelineItem.ReminderEntry -> {
                            val rem = entry.reminder
                            val formatted = remember(locale, rem.triggerAtEpochMs) { formatEpoch(rem.triggerAtEpochMs) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(JarvisColors.HudSurface)
                                    .border(1.dp, JarvisColors.CyanHairline)
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { viewModel.toggleCompleted(rem) }) {
                                    Icon(
                                        imageVector = if (rem.isCompleted) {
                                            Icons.Outlined.CheckCircle
                                        } else {
                                            Icons.Outlined.RadioButtonUnchecked
                                        },
                                        contentDescription = null,
                                        tint = if (rem.isCompleted) {
                                            JarvisColors.VerifiedGreen
                                        } else {
                                            JarvisColors.ElectricCyan
                                        },
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rem.title,
                                        color = if (rem.isCompleted) JarvisColors.TextSecondary else JarvisColors.TextPrimary,
                                        fontSize = 14.sp,
                                        textDecoration = if (rem.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                    )
                                    Text(
                                        text = "$formatted · ${rem.source}",
                                        color = JarvisColors.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteReminder(rem.id) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = JarvisColors.DangerRose,
                                    )
                                }
                            }
                        }

                        is CalendarTimelineItem.ScheduleEntry -> {
                            val formatted = remember(locale, entry.timestampEpochMs) { formatEpoch(entry.timestampEpochMs) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(JarvisColors.HudSurfaceElevated)
                                    .border(1.dp, JarvisColors.CyanMuted)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = JarvisColors.IceCyan,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.contentTitle,
                                        color = JarvisColors.IceCyan,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "$formatted · ${entry.schedule.platform.name.lowercase()} · -${entry.schedule.reminderOffsetMinutes}m",
                                        color = JarvisColors.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                                Text(
                                    text = "PUBLISH",
                                    color = JarvisColors.ElectricCyan,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var hoursText by remember { mutableStateOf("2") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = JarvisColors.HudSurfaceElevated,
            title = { Text(stringResource(R.string.calendar_add_reminder), color = JarvisColors.IceCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.field_title)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.field_hours_from_now)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val hours = hoursText.toIntOrNull()?.coerceAtLeast(1) ?: 2
                        viewModel.addManualReminder(title, hours)
                        showAddDialog = false
                    },
                    enabled = title.isNotBlank(),
                    shape = RectangleShape,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = JarvisColors.TextSecondary)
                }
            },
        )
    }
}

/**
 * Read-only window into the device calendar (opt-in via READ_CALENDAR runtime permission).
 * Shows today's timed events and flags time overlaps. Nothing leaves the device.
 */
@Composable
private fun SystemCalendarSection(
    granted: Boolean,
    denied: Boolean,
    events: List<com.jarvis.assistant.core.domain.SystemCalendarEvent>,
    overlaps: List<com.jarvis.assistant.core.domain.CalendarOverlap>,
    locale: AppLocale,
    onEnable: () -> Unit,
    onRefresh: () -> Unit,
) {
    fun clock(ms: Long): String {
        val raw = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
        return if (locale == AppLocale.PERSIAN) JalaliCalendar.toPersianDigits(raw) else raw
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(JarvisColors.HudSurface)
            .border(1.dp, JarvisColors.CyanHairline)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Outlined.Schedule,
                contentDescription = null,
                tint = JarvisColors.ElectricCyan,
                modifier = Modifier.height(18.dp),
            )
            Text(
                text = stringResource(R.string.calendar_system_title),
                color = JarvisColors.IceCyan,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                modifier = Modifier.weight(1f),
            )
            if (granted) {
                TextButton(onClick = onRefresh) {
                    Text(
                        stringResource(R.string.calendar_system_refresh),
                        color = JarvisColors.ElectricCyan,
                        fontSize = 10.sp,
                    )
                }
            }
        }

        if (!granted) {
            Text(
                text = stringResource(R.string.calendar_system_note),
                color = JarvisColors.TextSecondary,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            OutlinedButton(onClick = onEnable, shape = RectangleShape) {
                Text(stringResource(R.string.calendar_system_enable), fontSize = 11.sp)
            }
            if (denied) {
                Text(
                    text = stringResource(R.string.calendar_system_denied),
                    color = JarvisColors.DangerRose,
                    fontSize = 10.sp,
                )
            }
        } else {
            if (events.isEmpty()) {
                Text(
                    text = stringResource(R.string.calendar_system_empty),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                )
            } else {
                events.take(6).forEach { ev ->
                    Column {
                        Text(
                            text = "${clock(ev.startEpochMs)}–${clock(ev.endEpochMs)}  ${ev.title}",
                            color = JarvisColors.TextPrimary,
                            fontSize = 12.sp,
                        )
                        if (ev.calendarName.isNotBlank()) {
                            Text(
                                text = ev.calendarName,
                                color = JarvisColors.TextSecondary,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
                overlaps.forEach { overlap ->
                    val minutes = if (locale == AppLocale.PERSIAN) {
                        JalaliCalendar.toPersianDigits(overlap.overlapMinutes.toString())
                    } else {
                        overlap.overlapMinutes.toString()
                    }
                    Text(
                        text = stringResource(
                            R.string.calendar_overlap_warning,
                            overlap.a.title,
                            overlap.b.title,
                            minutes,
                        ),
                        color = JarvisColors.AlertAmber,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
            Text(
                text = stringResource(R.string.calendar_system_note),
                color = JarvisColors.TextSecondary,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
        }
    }
}
