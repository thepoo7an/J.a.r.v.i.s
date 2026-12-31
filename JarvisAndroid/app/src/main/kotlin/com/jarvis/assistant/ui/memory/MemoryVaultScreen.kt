package com.jarvis.assistant.ui.memory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.R
import com.jarvis.assistant.core.domain.MemoryExpiryPreset
import com.jarvis.assistant.core.domain.MemoryIntelligence
import com.jarvis.assistant.core.domain.MemoryIssueType
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.theme.JarvisColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryVaultScreen(
    viewModel: MemoryVaultViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.memory_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.memory_subtitle, state.consentedCount, state.totalCount),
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
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.padding(start = 4.dp))
                Text(stringResource(R.string.publish_new_content), fontSize = 12.sp)
            }
        }

        if (state.expiredCount > 0 || state.compactableCount >= 4) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.expiredCount > 0) {
                    OutlinedButton(
                        onClick = viewModel::purgeExpired,
                        shape = RectangleShape,
                        border = BorderStroke(1.dp, JarvisColors.DangerRose),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisColors.DangerRose),
                    ) {
                        Text(
                            text = stringResource(R.string.memory_purge_expired, state.expiredCount),
                            fontSize = 11.sp,
                        )
                    }
                }
                if (state.compactableCount >= 4) {
                    OutlinedButton(
                        onClick = { viewModel.compactOlder(isPersian = isRtl) },
                        shape = RectangleShape,
                        border = BorderStroke(1.dp, JarvisColors.ElectricCyan),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = JarvisColors.IceCyan),
                    ) {
                        Text(
                            text = stringResource(R.string.memory_compact_older),
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.memory_search_hint), fontSize = 13.sp) },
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

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val active = state.selectedLayer == null
                LayerChip(
                    label = stringResource(R.string.filter_all),
                    selected = active,
                    onClick = { viewModel.onLayerSelected(null) },
                )
            }
            items(MemoryLayer.entries) { layer ->
                LayerChip(
                    label = layer.name,
                    selected = state.selectedLayer == layer,
                    onClick = { viewModel.onLayerSelected(layer) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.items.isEmpty()) {
                item {
                    HudPanel {
                        Text(
                            text = stringResource(R.string.memory_empty),
                            color = JarvisColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else {
                items(state.items, key = { it.id }) { item ->
                    val expired = MemoryIntelligence.isExpired(item, state.nowEpochMs)
                    MemoryHudCard(
                        item = item,
                        expired = expired,
                        nowEpochMs = state.nowEpochMs,
                        onToggleConsent = { viewModel.toggleConsent(item) },
                        onDelete = { viewModel.deleteMemory(item.id) },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var topic by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var keywords by remember { mutableStateOf("") }
        var layer by remember { mutableStateOf(MemoryLayer.LONG_TERM) }
        var expiryPreset by remember { mutableStateOf(MemoryExpiryPreset.NEVER) }
        val conflict = state.pendingConflict

        AlertDialog(
            onDismissRequest = {
                viewModel.dismissConflict()
                showAddDialog = false
            },
            containerColor = JarvisColors.HudSurfaceElevated,
            title = { Text(stringResource(R.string.memory_add_title), color = JarvisColors.IceCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = topic,
                        onValueChange = {
                            topic = it
                            if (conflict != null) viewModel.dismissConflict()
                        },
                        label = { Text(stringResource(R.string.field_title)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = {
                            content = it
                            if (conflict != null) viewModel.dismissConflict()
                        },
                        label = { Text(stringResource(R.string.field_description)) },
                    )
                    OutlinedTextField(
                        value = keywords,
                        onValueChange = { keywords = it },
                        label = { Text(stringResource(R.string.field_tags)) },
                        singleLine = true,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MemoryLayer.entries) { candidate ->
                            LayerChip(
                                label = candidate.name,
                                selected = layer == candidate,
                                onClick = { layer = candidate },
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.memory_expiry_label),
                        color = JarvisColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MemoryExpiryPreset.entries) { preset ->
                            LayerChip(
                                label = if (isRtl) preset.labelFa else preset.labelEn,
                                selected = expiryPreset == preset,
                                onClick = { expiryPreset = preset },
                            )
                        }
                    }
                    if (conflict != null) {
                        val accent = if (conflict.type == MemoryIssueType.CONFLICT) {
                            JarvisColors.DangerRose
                        } else {
                            JarvisColors.AlertAmber
                        }
                        Surface(
                            shape = RectangleShape,
                            color = accent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (conflict.type == MemoryIssueType.CONFLICT) {
                                        stringResource(R.string.memory_conflict_detected)
                                    } else {
                                        stringResource(R.string.memory_duplicate_detected)
                                    },
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isRtl) conflict.reasonFa else conflict.reasonEn,
                                    color = JarvisColors.TextPrimary,
                                    fontSize = 11.sp,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            viewModel.resolveConflictReplace()
                                            showAddDialog = false
                                        },
                                        shape = RectangleShape,
                                    ) {
                                        Text(stringResource(R.string.memory_replace_existing), fontSize = 11.sp)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.resolveConflictSaveAnyway()
                                            showAddDialog = false
                                        },
                                        shape = RectangleShape,
                                        border = BorderStroke(1.dp, accent),
                                    ) {
                                        Text(stringResource(R.string.memory_save_anyway), color = accent, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val saved = viewModel.addMemory(
                            topic = topic,
                            content = content,
                            layer = layer,
                            keywordsRaw = keywords,
                            expiryPreset = expiryPreset,
                        )
                        if (saved) showAddDialog = false
                    },
                    enabled = topic.isNotBlank() && content.isNotBlank() && conflict == null,
                    shape = RectangleShape,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissConflict()
                        showAddDialog = false
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = JarvisColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun LayerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RectangleShape,
        color = if (selected) JarvisColors.ElectricCyan.copy(alpha = 0.16f) else JarvisColors.HudSurface,
        border = BorderStroke(1.dp, if (selected) JarvisColors.ElectricCyan else JarvisColors.CyanHairline),
    ) {
        Text(
            text = label,
            color = if (selected) JarvisColors.IceCyan else JarvisColors.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MemoryHudCard(
    item: MemoryItem,
    expired: Boolean,
    nowEpochMs: Long,
    onToggleConsent: () -> Unit,
    onDelete: () -> Unit,
) {
    HudPanel {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.topic,
                    color = if (expired) JarvisColors.TextSecondary else JarvisColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (expired) {
                        HudStatusTag(
                            text = stringResource(R.string.memory_expired_badge),
                            color = JarvisColors.DangerRose,
                        )
                    } else {
                        val expiry = item.expiresAtEpochMs
                        if (expiry != null) {
                            val daysLeft = ((expiry - nowEpochMs) / (24L * 3_600_000L)).coerceAtLeast(1L)
                        HudStatusTag(
                            text = stringResource(R.string.memory_expires_in_days, daysLeft.toInt()),
                            color = JarvisColors.AlertAmber,
                        )
                        }
                    }
                    HudStatusTag(
                        text = item.layer.name,
                        color = if (item.consentGranted && !expired) JarvisColors.ElectricCyan else JarvisColors.AlertAmber,
                    )
                }
            }
            Text(text = item.content, color = JarvisColors.TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Switch(
                        checked = item.consentGranted,
                        onCheckedChange = { onToggleConsent() },
                    )
                    Text(
                        text = if (item.consentGranted) {
                            stringResource(R.string.memory_consent_on)
                        } else {
                            stringResource(R.string.memory_consent_off)
                        },
                        color = if (item.consentGranted) JarvisColors.VerifiedGreen else JarvisColors.AlertAmber,
                        fontSize = 11.sp,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = JarvisColors.DangerRose)
                }
            }
        }
    }
}
