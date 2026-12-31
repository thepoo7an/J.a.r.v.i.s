package com.jarvis.assistant.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.R
import com.jarvis.assistant.core.datastore.UserPreferences
import com.jarvis.assistant.core.domain.OfflineModelReadiness
import com.jarvis.assistant.core.domain.OnDeviceModelPolicy
import com.jarvis.assistant.core.domain.PersonaPolicy
import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.domain.GeminiModelRanker
import com.jarvis.assistant.core.model.AssistantTone
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.platform.device.OsPermissionChecker
import com.jarvis.assistant.platform.security.BiometricGate
import com.jarvis.assistant.ui.hud.HudPanel
import com.jarvis.assistant.ui.hud.HudStatusTag
import com.jarvis.assistant.ui.theme.JarvisColors
import java.util.Calendar

/** UI state for the Gemini "List models for this key" dialog (read-only ListModels via the user's saved key). */
data class GeminiModelsDialogState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val models: List<Pair<String, String>> = emptyList(), // id to displayName
)

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    osPermissionChecker: OsPermissionChecker,
    onSelectLocale: (AppLocale) -> Unit,
    onSelectMode: (RouterMode) -> Unit,
    onToggleMemoryCapture: (Boolean) -> Unit,
    onToggleL2AutoConfirm: (Boolean) -> Unit,
    onToggleCloudConsent: (Boolean) -> Unit,
    onToggleBiometricGate: (Boolean) -> Unit = {},
    onSelectAssistantTone: (AssistantTone) -> Unit = {},
    onSelectTtsRate: (Float) -> Unit = {},
    onToggleQuietHours: (Boolean) -> Unit = {},
    onChangeQuietHoursWindow: (Int, Int) -> Unit = { _, _ -> },
    onTestVoice: (Float) -> Unit = {},
    offlineModelReadiness: OfflineModelReadiness = OfflineModelReadiness.NOT_INSTALLED,
    offlineModelStatusText: String = "",
    onToggleOfflineModel: (Boolean) -> Unit = {},
    onSelectOfflineProfile: (String) -> Unit = {},
    onImportOfflineModel: (Uri, String) -> Unit = { _, _ -> },
    onBenchmarkOfflineModel: () -> Unit = {},
    onRemoveOfflineModel: () -> Unit = {},
    onSaveGeminiKey: (String) -> Unit,
    onClearGeminiKey: () -> Unit,
    onSaveGeminiModel: (String) -> Unit,
    onSaveGeminiBackendUrl: (String) -> Unit,
    onBack: () -> Unit,
    geminiModels: GeminiModelsDialogState = GeminiModelsDialogState(),
    onListGeminiModels: () -> Unit = {},
    onSelectGeminiModel: (String) -> Unit = {},
    onDismissGeminiModels: () -> Unit = {},
) {
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var granted by remember { mutableStateOf(osPermissionChecker.getGrantedPermissions()) }
    var apiKeyInput by remember { mutableStateOf("") }
    var modelInput by remember(prefs.geminiModelId) { mutableStateOf(prefs.geminiModelId) }
    var backendUrlInput by remember(prefs.geminiBackendUrl) { mutableStateOf(prefs.geminiBackendUrl) }

    val refreshPermissions = {
        granted = osPermissionChecker.getGrantedPermissions()
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        refreshPermissions()
    }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = resolveDocumentName(context.contentResolver, uri)
            onImportOfflineModel(uri, fileName)
        }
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

        // Persona & Voice Profile + Quiet Hours
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_persona_title),
                    color = JarvisColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Text(
                    text = stringResource(R.string.settings_tone_label),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistantTone.entries.forEach { tone ->
                        val selected = prefs.assistantTone == tone
                        Text(
                            text = if (isRtl) tone.labelFa else tone.labelEn,
                            color = if (selected) JarvisColors.OledBackground else JarvisColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .background(if (selected) JarvisColors.ElectricCyan else JarvisColors.HudSurface)
                                .border(1.dp, JarvisColors.CyanHairline)
                                .clickable { onSelectAssistantTone(tone) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_tts_rate_label),
                        color = JarvisColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                    Text(
                        text = stringResource(R.string.settings_test_voice),
                        color = JarvisColors.ElectricCyan,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, JarvisColors.CyanHairline)
                            .clickable { onTestVoice(prefs.ttsSpeechRate) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PersonaPolicy.ALLOWED_TTS_RATES.forEach { rate ->
                        val selected = kotlin.math.abs(prefs.ttsSpeechRate - rate) < 0.01f
                        Text(
                            text = "${rate}x",
                            color = if (selected) JarvisColors.OledBackground else JarvisColors.TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .background(if (selected) JarvisColors.ElectricCyan else JarvisColors.HudSurface)
                                .border(1.dp, JarvisColors.CyanHairline)
                                .clickable { onSelectTtsRate(rate) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                val currentHour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
                val isQuietNow = PersonaPolicy.isWithinQuietHours(
                    hourOfDay = currentHour,
                    startHour = prefs.quietStartHour,
                    endHour = prefs.quietEndHour,
                    enabled = prefs.quietHoursEnabled,
                )
                PreferenceToggleRow(
                    title = stringResource(R.string.settings_quiet_hours_title),
                    description = buildString {
                        append(stringResource(R.string.settings_quiet_hours_desc))
                        if (isQuietNow) {
                            append(" · ")
                            append(stringResource(R.string.settings_quiet_active_now))
                        }
                    },
                    checked = prefs.quietHoursEnabled,
                    onCheckedChange = onToggleQuietHours,
                )
                if (prefs.quietHoursEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HourStepper(
                            label = stringResource(R.string.settings_quiet_start),
                            hour = prefs.quietStartHour,
                            onChange = { onChangeQuietHoursWindow(it, prefs.quietEndHour) },
                            modifier = Modifier.weight(1f),
                        )
                        HourStepper(
                            label = stringResource(R.string.settings_quiet_end),
                            hour = prefs.quietEndHour,
                            onChange = { onChangeQuietHoursWindow(prefs.quietStartHour, it) },
                            modifier = Modifier.weight(1f),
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

        // Offline On-Device LLM (MediaPipe / LiteRT-LM — zero bundled weights in APK)
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_offline_model_title),
                        color = JarvisColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                    val (badgeText, badgeColor) = when (offlineModelReadiness) {
                        OfflineModelReadiness.READY -> stringResource(R.string.settings_offline_ready) to JarvisColors.VerifiedGreen
                        OfflineModelReadiness.DISABLED -> stringResource(R.string.settings_offline_disabled) to JarvisColors.TextSecondary
                        OfflineModelReadiness.LOW_RAM -> stringResource(R.string.settings_offline_low_ram) to JarvisColors.AlertAmber
                        OfflineModelReadiness.LOW_STORAGE -> stringResource(R.string.settings_offline_low_storage) to JarvisColors.AlertAmber
                        OfflineModelReadiness.THERMAL_THROTTLED -> stringResource(R.string.settings_offline_thermal) to JarvisColors.DangerRose
                        OfflineModelReadiness.NOT_INSTALLED -> stringResource(R.string.settings_offline_not_installed) to JarvisColors.TextSecondary
                    }
                    HudStatusTag(text = badgeText, color = badgeColor)
                }
                Text(
                    text = stringResource(R.string.settings_offline_model_desc),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                )
                PreferenceToggleRow(
                    title = stringResource(R.string.settings_offline_enable_label),
                    description = if (prefs.offlineModelName.isNotBlank()) {
                        "${prefs.offlineModelName} · ${OnDeviceModelPolicy.formatBytesCompact(prefs.offlineModelSizeBytes)}"
                    } else {
                        stringResource(R.string.settings_offline_no_file_hint)
                    },
                    checked = prefs.offlineModelEnabled,
                    onCheckedChange = onToggleOfflineModel,
                )
                Text(
                    text = stringResource(R.string.settings_offline_profiles_label),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OnDeviceModelPolicy.RECOMMENDED_PROFILES.forEach { profile ->
                        val selected = prefs.offlineModelProfileId == profile.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) JarvisColors.ElectricCyan.copy(alpha = 0.14f) else JarvisColors.OledBackground)
                                .border(1.dp, if (selected) JarvisColors.ElectricCyan else JarvisColors.CyanHairline)
                                .clickable { onSelectOfflineProfile(profile.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    color = if (selected) JarvisColors.IceCyan else JarvisColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "~${profile.approxSizeMb} MB · RAM ≥ ${(profile.minFreeRamMb / 1000f)} GB · ${profile.fileNameHint}",
                                    color = JarvisColors.TextSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_offline_import),
                        color = JarvisColors.OledBackground,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .background(JarvisColors.ElectricCyan)
                            .clickable { modelPickerLauncher.launch(arrayOf("*/*")) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                    if (prefs.offlineModelName.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.settings_offline_benchmark),
                            color = JarvisColors.ElectricCyan,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .border(1.dp, JarvisColors.CyanHairline)
                                .clickable(onClick = onBenchmarkOfflineModel)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_offline_remove),
                            color = JarvisColors.DangerRose,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .border(1.dp, JarvisColors.DangerRose)
                                .clickable(onClick = onRemoveOfflineModel)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
                if (offlineModelStatusText.isNotBlank()) {
                    Text(
                        text = offlineModelStatusText,
                        color = JarvisColors.IceCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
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
                val bioReady = remember(context) { BiometricGate.isStrongAuthAvailable(context) }
                PreferenceToggleRow(
                    title = stringResource(R.string.settings_biometric_gate),
                    description = buildString {
                        append(stringResource(R.string.settings_biometric_gate_desc))
                        append(" · ")
                        append(
                            if (bioReady) {
                                stringResource(R.string.settings_biometric_ready)
                            } else {
                                stringResource(R.string.settings_biometric_fallback)
                            },
                        )
                    },
                    checked = prefs.biometricGateEnabled,
                    onCheckedChange = onToggleBiometricGate,
                )
            }
        }

        // Native Android Gemini AI (Keystore AES-256-GCM BYOM)
        HudPanel {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_gemini_title),
                        color = JarvisColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                    HudStatusTag(
                        text = if (prefs.hasGeminiApiKey || prefs.geminiBackendUrl.isNotBlank()) {
                            stringResource(R.string.settings_gemini_ready)
                        } else {
                            stringResource(R.string.settings_gemini_unconfigured)
                        },
                        color = if (prefs.hasGeminiApiKey || prefs.geminiBackendUrl.isNotBlank()) {
                            JarvisColors.VerifiedGreen
                        } else {
                            JarvisColors.TextSecondary
                        },
                    )
                }
                Text(
                    text = stringResource(R.string.settings_gemini_desc),
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                )
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JarvisColors.ElectricCyan,
                    unfocusedBorderColor = JarvisColors.CyanHairline,
                    focusedTextColor = JarvisColors.TextPrimary,
                    unfocusedTextColor = JarvisColors.TextPrimary,
                    cursorColor = JarvisColors.ElectricCyan,
                    focusedLabelColor = JarvisColors.IceCyan,
                    unfocusedLabelColor = JarvisColors.TextSecondary,
                )
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text(stringResource(R.string.settings_gemini_key_label), fontSize = 11.sp) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.action_save),
                        color = JarvisColors.OledBackground,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .background(JarvisColors.ElectricCyan)
                            .clickable {
                                if (apiKeyInput.isNotBlank()) {
                                    onSaveGeminiKey(apiKeyInput)
                                    apiKeyInput = ""
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                    if (prefs.hasGeminiApiKey) {
                        Text(
                            text = stringResource(R.string.settings_gemini_clear_key),
                            color = JarvisColors.DangerRose,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .border(1.dp, JarvisColors.DangerRose)
                                .clickable(onClick = onClearGeminiKey)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text(stringResource(R.string.settings_gemini_model_label), fontSize = 11.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.gemini_models_load),
                        color = JarvisColors.ElectricCyan,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.dp, JarvisColors.CyanHairline)
                            .clickable(onClick = onListGeminiModels)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    if (geminiModels.loading) {
                        Text(text = "…", color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                    }
                }
                OutlinedTextField(
                    value = backendUrlInput,
                    onValueChange = { backendUrlInput = it },
                    label = { Text(stringResource(R.string.settings_gemini_proxy_label), fontSize = 11.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.settings_gemini_apply_config),
                    color = JarvisColors.ElectricCyan,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .border(1.dp, JarvisColors.CyanHairline)
                        .clickable {
                            onSaveGeminiModel(modelInput)
                            onSaveGeminiBackendUrl(backendUrlInput)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        if (geminiModels.visible) {
            AlertDialog(
                onDismissRequest = onDismissGeminiModels,
                title = { Text(stringResource(R.string.settings_gemini_title), fontSize = 13.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            geminiModels.loading -> Text("…", color = JarvisColors.ElectricCyan)
                            geminiModels.error != null -> Text(
                                stringResource(R.string.gemini_models_error, geminiModels.error),
                                color = JarvisColors.DangerRose,
                                fontSize = 11.sp,
                            )
                            geminiModels.models.isEmpty() -> Text(
                                stringResource(R.string.gemini_models_empty),
                                color = JarvisColors.TextSecondary,
                                fontSize = 11.sp,
                            )
                            else -> {
                                Text(
                                    stringResource(R.string.gemini_models_best_hint),
                                    color = JarvisColors.TextSecondary,
                                    fontSize = 9.sp,
                                )
                                Text(
                                    text = stringResource(R.string.gemini_models_best) + " → ${GeminiModelRanker.bestOf(geminiModels.models.map { it.first }) ?: ""}",
                                    color = JarvisColors.ElectricCyan,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.clickable {
                                        GeminiModelRanker.bestOf(geminiModels.models.map { it.first })?.let(onSelectGeminiModel)
                                    },
                                )
                                geminiModels.models.forEach { (id, displayName) ->
                                    Text(
                                        text = displayName,
                                        color = JarvisColors.TextPrimary,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectGeminiModel(id) }
                                            .padding(vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Text(
                        text = stringResource(R.string.gemini_helium_chip),
                        color = JarvisColors.AlertAmber,
                        fontSize = 10.5.sp,
                        modifier = Modifier.clickable { onSelectGeminiModel("gemini-helium") },
                    )
                },
                dismissButton = {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = JarvisColors.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clickable(onClick = onDismissGeminiModels),
                    )
                },
                containerColor = JarvisColors.HudSurfaceElevated,
            )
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

@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = JarvisColors.TextSecondary, fontSize = 11.sp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "−",
                color = JarvisColors.ElectricCyan,
                fontSize = 14.sp,
                modifier = Modifier
                    .border(1.dp, JarvisColors.CyanHairline)
                    .clickable { onChange(PersonaPolicy.normalizeHour(hour - 1)) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Text(
                text = PersonaPolicy.formatHourLabel(hour),
                color = JarvisColors.TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "+",
                color = JarvisColors.ElectricCyan,
                fontSize = 14.sp,
                modifier = Modifier
                    .border(1.dp, JarvisColors.CyanHairline)
                    .clickable { onChange(PersonaPolicy.normalizeHour(hour + 1)) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

private fun resolveDocumentName(contentResolver: android.content.ContentResolver, uri: Uri): String {
    runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val value = cursor.getString(idx)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "model.task"
}
