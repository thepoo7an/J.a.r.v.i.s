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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.R
import com.jarvis.assistant.core.domain.CalendarTimelineItem
import com.jarvis.assistant.ui.theme.JarvisColors
import java.text.DateFormat
import java.util.Date

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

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
                            val formatted = remember(rem.triggerAtEpochMs) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(rem.triggerAtEpochMs))
                            }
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
                            val formatted = remember(entry.timestampEpochMs) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(entry.timestampEpochMs))
                            }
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
