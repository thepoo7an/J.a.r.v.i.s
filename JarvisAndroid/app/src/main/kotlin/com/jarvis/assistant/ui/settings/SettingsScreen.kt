package com.jarvis.assistant.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.R
import com.jarvis.assistant.core.datastore.UserPreferences
import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.platform.device.OsPermissionChecker
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.theme.JarvisColors

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    osPermissionChecker: OsPermissionChecker,
    onSelectLocale: (AppLocale) -> Unit,
    onSelectMode: (RouterMode) -> Unit,
    onToggleMemoryCapture: (Boolean) -> Unit,
    onToggleL2AutoConfirm: (Boolean) -> Unit,
    onToggleCloudConsent: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(osPermissionChecker.getGrantedPermissions()) }

    val refreshPermissions = {
        granted = osPermissionChecker.getGrantedPermissions()
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        refreshPermissions()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    color = JarvisColors.IceCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = stringResource(R.string.action_back),
                color = JarvisColors.ElectricCyan,
                fontSize = 12.sp,
                modifier = Modifier
                    .border(1.dp, JarvisColors.CyanHairline)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        // Language selector
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_language),
                    color = JarvisColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLocale.entries.forEach { locale ->
                        val selected = prefs.locale == locale
                        Text(
                            text = if (locale == AppLocale.PERSIAN) "فارسی (RTL)" else "English (LTR)",
                            color = if (selected) JarvisColors.OledBackground else JarvisColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .background(if (selected) JarvisColors.ElectricCyan else JarvisColors.HudSurface)
                                .border(1.dp, JarvisColors.CyanHairline)
                                .clickable { onSelectLocale(locale) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // Routing Mode selector
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_mode),
                    color = JarvisColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RouterMode.entries.forEach { mode ->
                        val selected = prefs.routerMode == mode
                        Text(
                            text = mode.name,
                            color = if (selected) JarvisColors.OledBackground else JarvisColors.TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(if (selected) JarvisColors.ElectricCyan else JarvisColors.HudSurface)
                                .border(1.dp, JarvisColors.CyanHairline)
                                .clickable { onSelectMode(mode) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // Privacy & authorization toggles
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PreferenceToggleRow(
                    title = stringResource(R.string.settings_memory_capture),
                    description = stringResource(R.string.settings_memory_capture_desc),
                    checked = prefs.memoryCaptureEnabled,
                    onCheckedChange = onToggleMemoryCapture,
                )
                PreferenceToggleRow(
                    title = stringResource(R.string.settings_l2_auto),
                    description = stringResource(R.string.settings_l2_auto_desc),
                    checked = prefs.l2AutoConfirm,
                    onCheckedChange = onToggleL2AutoConfirm,
                )
                PreferenceToggleRow(
                    title = stringResource(R.string.settings_cloud_consent),
                    description = stringResource(R.string.settings_cloud_consent_desc),
                    checked = prefs.cloudConsentForSensitive,
                    onCheckedChange = onToggleCloudConsent,
                )
            }
        }

        // Real OS runtime permissions panel
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_os_permissions),
                    color = JarvisColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )

                PermissionRow(
                    label = "RECORD_AUDIO",
                    isGranted = AndroidPermissionType.RECORD_AUDIO in granted,
                    actionLabel = stringResource(R.string.settings_grant),
                    onAction = { runtimeLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                )

                PermissionRow(
                    label = "POST_NOTIFICATIONS",
                    isGranted = AndroidPermissionType.NOTIFICATIONS in granted,
                    actionLabel = stringResource(R.string.settings_grant),
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            runtimeLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            refreshPermissions()
                        }
                    },
                )

                PermissionRow(
                    label = "SCHEDULE_EXACT_ALARM",
                    isGranted = AndroidPermissionType.EXACT_ALARM in granted,
                    actionLabel = stringResource(R.string.settings_open_settings),
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }
                    },
                )

                PermissionRow(
                    label = "ACCESSIBILITY_SERVICE (Opt-in)",
                    isGranted = AndroidPermissionType.ACCESSIBILITY_SERVICE in granted,
                    actionLabel = stringResource(R.string.settings_open_settings),
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                )

                PermissionRow(
                    label = "NOTIFICATION_LISTENER (Opt-in)",
                    isGranted = AndroidPermissionType.NOTIFICATION_LISTENER in granted,
                    actionLabel = stringResource(R.string.settings_open_settings),
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = JarvisColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(text = description, color = JarvisColors.TextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = JarvisColors.OledBackground,
                checkedTrackColor = JarvisColors.ElectricCyan,
                uncheckedThumbColor = JarvisColors.TextSecondary,
                uncheckedTrackColor = JarvisColors.OledBackground,
            ),
        )
    }
}

@Composable
private fun PermissionRow(
    label: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = JarvisColors.TextPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
        if (isGranted) {
            HudStatusTag(
                text = stringResource(R.string.settings_granted),
                color = JarvisColors.VerifiedGreen,
            )
        } else {
            Text(
                text = actionLabel,
                color = JarvisColors.ElectricCyan,
                fontSize = 11.sp,
                modifier = Modifier
                    .border(1.dp, JarvisColors.ElectricCyan.copy(alpha = 0.6f))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
