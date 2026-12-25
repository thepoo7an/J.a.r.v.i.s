package com.jarvis.assistant.ui.publish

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.R
import com.jarvis.assistant.core.domain.ContentFilter
import com.jarvis.assistant.core.model.ContentItem
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.PublishHistoryRecord
import com.jarvis.assistant.ui.theme.JarvisColors
import java.text.DateFormat
import java.util.Date

@Composable
fun PublishScreen(
    viewModel: PublishViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }
    var scheduleTarget by remember { mutableStateOf<ContentItem?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Header strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.publish_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.publish_subtitle),
                    color = JarvisColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(
                onClick = { showCreateDialog = true },
                shape = RectangleShape,
                border = BorderStroke(1.dp, JarvisColors.ElectricCyan),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisColors.ElectricCyan),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.height(0.dp).padding(start = 4.dp))
                Text(text = stringResource(R.string.publish_new_content), fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Search input
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.publish_search_hint), fontSize = 13.sp) },
            singleLine = true,
            shape = RectangleShape,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = JarvisColors.ElectricCyan,
                unfocusedBorderColor = JarvisColors.CyanHairline,
                focusedTextColor = JarvisColors.TextPrimary,
                unfocusedTextColor = JarvisColors.TextPrimary,
            ),
        )

        Spacer(Modifier.height(10.dp))

        // Filter row (Active / Archived / All)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val filters = listOf(
                ContentFilter.ACTIVE to R.string.filter_active,
                ContentFilter.SCHEDULED to R.string.filter_scheduled,
                ContentFilter.ARCHIVED to R.string.filter_archived,
                ContentFilter.ALL to R.string.filter_all,
            )
            items(filters) { (filter, labelRes) ->
                val selected = state.filter == filter
                Surface(
                    onClick = { viewModel.onFilterChange(filter) },
                    shape = RectangleShape,
                    color = if (selected) JarvisColors.ElectricCyan.copy(alpha = 0.16f) else JarvisColors.HudSurface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) JarvisColors.ElectricCyan else JarvisColors.CyanHairline,
                    ),
                ) {
                    Text(
                        text = stringResource(labelRes),
                        color = if (selected) JarvisColors.IceCyan else JarvisColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.contents.isEmpty()) {
                item {
                    HudEmptyPanel(stringResource(R.string.publish_empty))
                }
            } else {
                items(state.contents, key = { it.id }) { item ->
                    ContentHudCard(
                        item = item,
                        onSchedule = { scheduleTarget = item },
                        onArchive = { viewModel.archiveContent(item) },
                        onRestore = { viewModel.restoreContent(item) },
                    )
                }
            }

            if (state.history.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Outlined.History,
                            contentDescription = null,
                            tint = JarvisColors.ElectricCyan,
                        )
                        Text(
                            text = stringResource(R.string.publish_history_title),
                            color = JarvisColors.IceCyan,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                items(state.history.take(12), key = { it.id }) { entry ->
                    HistoryHudRow(entry)
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateContentDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, desc, tags ->
                viewModel.createContent(title, desc, tags)
                showCreateDialog = false
            },
        )
    }

    scheduleTarget?.let { target ->
        ScheduleContentDialog(
            content = target,
            onDismiss = { scheduleTarget = null },
            onConfirm = { platform, hoursFromNow ->
                viewModel.scheduleContent(target, platform, hoursFromNow)
                scheduleTarget = null
            },
        )
    }
}

@Composable
private fun ContentHudCard(
    item: ContentItem,
    onSchedule: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(JarvisColors.HudSurface)
            .border(1.dp, JarvisColors.CyanHairline)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.title,
                color = JarvisColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = item.status.name,
                color = if (item.isArchived) JarvisColors.AlertAmber else JarvisColors.ElectricCyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        if (item.description.isNotBlank()) {
            Text(
                text = item.description,
                color = JarvisColors.TextSecondary,
                fontSize = 12.sp,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!item.isArchived) {
                TextButton(onClick = onSchedule) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = JarvisColors.ElectricCyan)
                    Spacer(Modifier.padding(start = 4.dp))
                    Text(stringResource(R.string.publish_schedule_action), color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                }
                TextButton(onClick = onArchive) {
                    Icon(Icons.Outlined.Archive, contentDescription = null, tint = JarvisColors.AlertAmber)
                    Spacer(Modifier.padding(start = 4.dp))
                    Text(stringResource(R.string.publish_archive_action), color = JarvisColors.AlertAmber, fontSize = 12.sp)
                }
            } else {
                TextButton(onClick = onRestore) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, tint = JarvisColors.VerifiedGreen)
                    Spacer(Modifier.padding(start = 4.dp))
                    Text(stringResource(R.string.publish_restore_action), color = JarvisColors.VerifiedGreen, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun HistoryHudRow(entry: PublishHistoryRecord) {
    val formatted = remember(entry.timestampEpochMs) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.timestampEpochMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(JarvisColors.HudSurface.copy(alpha = 0.7f))
            .border(1.dp, JarvisColors.CyanHairline.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = entry.contentTitleSnapshot, color = JarvisColors.TextPrimary, fontSize = 13.sp)
            Text(text = "$formatted · ${entry.platform.name.lowercase()}", color = JarvisColors.TextSecondary, fontSize = 11.sp)
        }
        Text(
            text = entry.eventType.uppercase(),
            color = JarvisColors.IceCyan,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun HudEmptyPanel(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(JarvisColors.HudSurface)
            .border(1.dp, JarvisColors.CyanHairline)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = message, color = JarvisColors.TextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun CreateContentDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, desc: String, tags: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JarvisColors.HudSurfaceElevated,
        title = { Text(stringResource(R.string.publish_new_content), color = JarvisColors.IceCyan) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.field_title)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.field_description)) },
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text(stringResource(R.string.field_tags)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, description, tags) },
                enabled = title.isNotBlank(),
                shape = RectangleShape,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = JarvisColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun ScheduleContentDialog(
    content: ContentItem,
    onDismiss: () -> Unit,
    onConfirm: (platform: PlatformType, hoursFromNow: Int) -> Unit,
) {
    var selectedPlatform by remember { mutableStateOf(PlatformType.INSTAGRAM) }
    var hoursText by remember { mutableStateOf("24") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JarvisColors.HudSurfaceElevated,
        title = { Text(stringResource(R.string.publish_schedule_title), color = JarvisColors.IceCyan) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = content.title, color = JarvisColors.TextPrimary, fontSize = 14.sp)
                Text(
                    text = stringResource(R.string.publish_reminder_note),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PlatformType.entries) { platform ->
                        val active = selectedPlatform == platform
                        Surface(
                            onClick = { selectedPlatform = platform },
                            shape = RectangleShape,
                            color = if (active) JarvisColors.ElectricCyan.copy(alpha = 0.2f) else JarvisColors.HudSurface,
                            border = BorderStroke(1.dp, if (active) JarvisColors.ElectricCyan else JarvisColors.CyanHairline),
                        ) {
                            Text(
                                text = platform.name.lowercase(),
                                color = if (active) JarvisColors.IceCyan else JarvisColors.TextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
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
                    val hours = hoursText.toIntOrNull()?.coerceAtLeast(1) ?: 24
                    onConfirm(selectedPlatform, hours)
                },
                shape = RectangleShape,
            ) {
                Text(stringResource(R.string.publish_schedule_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = JarvisColors.TextSecondary)
            }
        },
    )
}
