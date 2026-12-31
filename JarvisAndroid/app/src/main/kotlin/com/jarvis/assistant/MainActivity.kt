package com.jarvis.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.datastore.UserPreferences
import com.jarvis.assistant.core.domain.OfflineModelReadiness
import com.jarvis.assistant.core.model.AndroidPermissionType
import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.HudCoreState
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.core.model.RouterMode
import com.jarvis.assistant.data.AgentActivityTracker
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import com.jarvis.assistant.platform.ai.LocalOnDeviceModelProvider
import com.jarvis.assistant.platform.cloud.GeminiModelsApi
import com.jarvis.assistant.platform.device.OsPermissionChecker
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import com.jarvis.assistant.platform.voice.AndroidTtsProvider
import com.jarvis.assistant.platform.voice.VoiceCaptureState
import com.jarvis.assistant.platform.voice.VoiceForegroundService
import com.jarvis.assistant.platform.widget.JarvisWidgetUpdater
import com.jarvis.assistant.ui.assistant.AssistantDashboardScreen
import com.jarvis.assistant.ui.calendar.CalendarScreen
import com.jarvis.assistant.ui.capabilities.CapabilitiesScreen
import com.jarvis.assistant.ui.conversations.ConversationsScreen
import com.jarvis.assistant.ui.memory.MemoryVaultScreen
import com.jarvis.assistant.ui.publish.PublishScreen
import com.jarvis.assistant.ui.settings.GeminiModelsDialogState
import com.jarvis.assistant.ui.settings.SettingsScreen
import com.jarvis.assistant.ui.theme.JarvisColors
import com.jarvis.assistant.ui.theme.JarvisTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

object JarvisRoutes {
    const val ASSISTANT = "assistant" // START DESTINATION (Jarvis-first identity)
    const val CONVERSATIONS = "conversations"
    const val CAPABILITIES = "capabilities"
    const val PUBLISH = "publish"
    const val CALENDAR = "calendar"
    const val MEMORY = "memory"
    const val SETTINGS = "settings"
}

private data class HudNavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var preferences: JarvisPreferences
    @Inject lateinit var memoryRepository: MemoryRepository
    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var publishRepository: PublishRepository
    @Inject lateinit var ttsProvider: AndroidTtsProvider
    @Inject lateinit var osPermissionChecker: OsPermissionChecker
    @Inject lateinit var telemetryMonitor: DeviceTelemetryMonitor
    @Inject lateinit var activityTracker: AgentActivityTracker
    @Inject lateinit var localOnDeviceProvider: LocalOnDeviceModelProvider

    private var launchVoiceRequested = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getStringExtra(JarvisWidgetUpdater.EXTRA_LAUNCH_ACTION) == JarvisWidgetUpdater.ACTION_VOICE) {
            launchVoiceRequested.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getStringExtra(JarvisWidgetUpdater.EXTRA_LAUNCH_ACTION) == JarvisWidgetUpdater.ACTION_VOICE) {
            launchVoiceRequested.value = true
        }
        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                val prefs by preferences.preferencesFlow.collectAsState(initial = UserPreferences())
                val memories by memoryRepository.observeAll(null).collectAsState(initial = emptyList())
                val reminders by reminderRepository.reminders.collectAsState(initial = emptyList())
                val schedules by publishRepository.schedules.collectAsState(initial = emptyList())
                val activities by activityTracker.events.collectAsState()
                var telemetry by remember { mutableStateOf(telemetryMonitor.capture()) }
                val scope = rememberCoroutineScope()
                val navController = rememberNavController()
                val isCapturingVoice by VoiceCaptureState.isCapturing.collectAsState()
                val audioLevel by VoiceCaptureState.rmsLevel.collectAsState()
                var hudState by remember { mutableStateOf(HudCoreState.IDLE) }
                var pendingCommand by remember { mutableStateOf<String?>(null) }
                var offlineReadiness by remember { mutableStateOf(OfflineModelReadiness.NOT_INSTALLED) }
                var offlineStatusText by remember { mutableStateOf("") }
                var geminiModels by remember { mutableStateOf(GeminiModelsDialogState()) }

                LaunchedEffect(
                    prefs.offlineModelEnabled,
                    prefs.offlineModelPath,
                    prefs.offlineModelSizeBytes,
                    prefs.offlineModelProfileId,
                ) {
                    offlineReadiness = localOnDeviceProvider.currentReadiness()
                }

                val shouldAutoStartVoice by launchVoiceRequested

                LaunchedEffect(isCapturingVoice) {
                    if (!isCapturingVoice && hudState == HudCoreState.LISTENING) {
                        hudState = HudCoreState.IDLE
                    } else if (isCapturingVoice && hudState == HudCoreState.IDLE) {
                        hudState = HudCoreState.LISTENING
                    }
                }

                val nowSnapshot = System.currentTimeMillis()
                val dueRemindersCount = reminders.count {
                    !it.isCompleted && it.triggerAtEpochMs <= nowSnapshot + 24 * 3_600_000L
                }
                val upcomingSchedulesCount = schedules.count {
                    it.scheduledAtEpochMs in (nowSnapshot - 3_600_000L)..(nowSnapshot + 72 * 3_600_000L)
                }
                val consentedMemoryCount = memories.count { item ->
                    val expiry = item.expiresAtEpochMs
                    item.consentGranted && (expiry == null || expiry > nowSnapshot)
                }

                LaunchedEffect(dueRemindersCount, upcomingSchedulesCount, consentedMemoryCount) {
                    JarvisWidgetUpdater.updateStats(
                        context = this@MainActivity,
                        dueReminders = dueRemindersCount,
                        upcomingSchedules = upcomingSchedulesCount,
                        consentedMemories = consentedMemoryCount,
                    )
                }

                LaunchedEffect(shouldAutoStartVoice) {
                    if (shouldAutoStartVoice) {
                        launchVoiceRequested.value = false
                        ttsProvider.stopImmediately()
                        val hasMic = AndroidPermissionType.RECORD_AUDIO in osPermissionChecker.getGrantedPermissions()
                        if (hasMic) {
                            val startIntent = Intent(this@MainActivity, VoiceForegroundService::class.java).apply {
                                action = VoiceForegroundService.ACTION_START
                            }
                            ContextCompat.startForegroundService(this@MainActivity, startIntent)
                            hudState = HudCoreState.LISTENING
                        }
                    }
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: JarvisRoutes.ASSISTANT
                val layoutDirection = if (prefs.locale.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

                val navigateToTab: (String) -> Unit = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                LaunchedEffect(currentRoute) {
                    if (currentRoute == JarvisRoutes.ASSISTANT) {
                        telemetry = telemetryMonitor.capture()
                    }
                }

                val navItems = remember {
                    listOf(
                        HudNavItem(JarvisRoutes.ASSISTANT, R.string.nav_assistant, Icons.Outlined.AutoAwesome),
                        HudNavItem(JarvisRoutes.CONVERSATIONS, R.string.nav_conversations, Icons.Outlined.ChatBubbleOutline),
                        HudNavItem(JarvisRoutes.CAPABILITIES, R.string.nav_capabilities, Icons.Outlined.Security),
                        HudNavItem(JarvisRoutes.PUBLISH, R.string.nav_publish, Icons.Outlined.Send),
                        HudNavItem(JarvisRoutes.CALENDAR, R.string.nav_calendar, Icons.Outlined.CalendarMonth),
                        HudNavItem(JarvisRoutes.MEMORY, R.string.nav_memory, Icons.Outlined.Memory),
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Scaffold(
                        containerColor = JarvisColors.OledBackground,
                        bottomBar = {
                            NavigationBar(
                                containerColor = JarvisColors.HudSurface,
                                tonalElevation = 0.dp,
                                modifier = Modifier.border(1.dp, JarvisColors.CyanHairline),
                            ) {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(item.route) },
                                        icon = { Icon(item.icon, contentDescription = null) },
                                        label = {
                                            Text(
                                                text = stringResource(item.labelRes),
                                                maxLines = 1,
                                                softWrap = false,
                                                fontSize = 9.5.sp,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = JarvisColors.ElectricCyan,
                                            selectedTextColor = JarvisColors.IceCyan,
                                            unselectedIconColor = JarvisColors.TextSecondary,
                                            unselectedTextColor = JarvisColors.TextSecondary,
                                            indicatorColor = JarvisColors.ElectricCyan.copy(alpha = 0.14f),
                                        ),
                                    )
                                }
                            }
                        },
                    ) { innerPadding ->
                        NavHost(
                            navController = navController,
                            startDestination = JarvisRoutes.ASSISTANT,
                            modifier = Modifier.padding(innerPadding),
                        ) {
                            composable(JarvisRoutes.ASSISTANT) {
                                val geminiConfigured = prefs.hasGeminiApiKey || prefs.geminiBackendUrl.isNotBlank()
                                val modelLabel = when {
                                    prefs.routerMode != RouterMode.OFFLINE && geminiConfigured ->
                                        "Gemini (${prefs.geminiModelId})"
                                    offlineReadiness == OfflineModelReadiness.READY ->
                                        "Icy Local (${prefs.offlineModelName.substringBeforeLast('.')})"
                                    else -> "Local Rule Engine"
                                }
                                AssistantDashboardScreen(
                                    routerMode = prefs.routerMode,
                                    hudState = hudState,
                                    activeModelLabel = modelLabel,
                                    memoryCount = memories.size,
                                    audioLevel = audioLevel,
                                    dueRemindersCount = dueRemindersCount,
                                    upcomingSchedulesCount = upcomingSchedulesCount,
                                    consentedMemoryCount = consentedMemoryCount,
                                    telemetry = telemetry,
                                    latestActivity = activities.firstOrNull(),
                                    onSelectMode = { mode ->
                                        scope.launch { preferences.setRouterMode(mode) }
                                    },
                                    onActivateVoice = {
                                        // Instant Barge-in: halt any active TTS playback before starting or stopping voice capture.
                                        ttsProvider.stopImmediately()
                                        if (hudState == HudCoreState.LISTENING || isCapturingVoice) {
                                            val stopIntent = Intent(this@MainActivity, VoiceForegroundService::class.java).apply {
                                                action = VoiceForegroundService.ACTION_STOP
                                            }
                                            startService(stopIntent)
                                            hudState = HudCoreState.IDLE
                                        } else {
                                            val hasMic = AndroidPermissionType.RECORD_AUDIO in osPermissionChecker.getGrantedPermissions()
                                            if (hasMic) {
                                                val startIntent = Intent(this@MainActivity, VoiceForegroundService::class.java).apply {
                                                    action = VoiceForegroundService.ACTION_START
                                                }
                                                ContextCompat.startForegroundService(this@MainActivity, startIntent)
                                                hudState = HudCoreState.LISTENING
                                            } else {
                                                navigateToTab(JarvisRoutes.SETTINGS)
                                            }
                                        }
                                    },
                                    onSpeakBrief = { text ->
                                        scope.launch {
                                            hudState = HudCoreState.SPEAKING
                                            ttsProvider.speak(text, prefs.locale.tag, prefs.ttsSpeechRate, 0.85f)
                                            if (!isCapturingVoice) {
                                                hudState = HudCoreState.IDLE
                                            }
                                        }
                                    },
                                    onSubmitCommand = { text ->
                                        ttsProvider.stopImmediately()
                                        pendingCommand = text
                                        hudState = HudCoreState.THINKING
                                        navigateToTab(JarvisRoutes.CONVERSATIONS)
                                    },
                                    onOpenSection = { route ->
                                        navigateToTab(route)
                                    },
                                )
                            }
                            composable(JarvisRoutes.CONVERSATIONS) {
                                ConversationsScreen(
                                    initialPrompt = pendingCommand,
                                    biometricGateEnabled = prefs.biometricGateEnabled,
                                    onConsumeInitialPrompt = {
                                        pendingCommand = null
                                        hudState = HudCoreState.IDLE
                                    },
                                )
                            }
                            composable(JarvisRoutes.CAPABILITIES) {
                                CapabilitiesScreen()
                            }
                            composable(JarvisRoutes.PUBLISH) {
                                PublishScreen()
                            }
                            composable(JarvisRoutes.CALENDAR) {
                                CalendarScreen()
                            }
                            composable(JarvisRoutes.MEMORY) {
                                MemoryVaultScreen()
                            }
                            composable(JarvisRoutes.SETTINGS) {
                                SettingsScreen(
                                    prefs = prefs,
                                    osPermissionChecker = osPermissionChecker,
                                    onSelectLocale = { locale ->
                                        scope.launch { preferences.setLocale(locale) }
                                    },
                                    onSelectMode = { mode ->
                                        scope.launch { preferences.setRouterMode(mode) }
                                    },
                                    onToggleMemoryCapture = { enabled ->
                                        scope.launch { preferences.setMemoryCaptureEnabled(enabled) }
                                    },
                                    onToggleL2AutoConfirm = { enabled ->
                                        scope.launch { preferences.setL2AutoConfirm(enabled) }
                                    },
                                    onToggleCloudConsent = { enabled ->
                                        scope.launch { preferences.setCloudConsentForSensitive(enabled) }
                                    },
                                    onToggleBiometricGate = { enabled ->
                                        scope.launch { preferences.setBiometricGateEnabled(enabled) }
                                    },
                                    onSelectAssistantTone = { tone ->
                                        scope.launch { preferences.setAssistantTone(tone) }
                                    },
                                    onSelectTtsRate = { rate ->
                                        scope.launch { preferences.setTtsSpeechRate(rate) }
                                    },
                                    onToggleQuietHours = { enabled ->
                                        scope.launch { preferences.setQuietHoursEnabled(enabled) }
                                    },
                                    onChangeQuietHoursWindow = { start, end ->
                                        scope.launch { preferences.setQuietHoursWindow(start, end) }
                                    },
                                    onTestVoice = { rate ->
                                        scope.launch {
                                            val sample = if (prefs.locale == AppLocale.PERSIAN) {
                                                "سلام، این سرعت و صدای فعلی آیسی است."
                                            } else {
                                                "Hello, this is your current Icy voice speed."
                                            }
                                            ttsProvider.speak(sample, prefs.locale.tag, rate, 0.85f)
                                        }
                                    },
                                    offlineModelReadiness = offlineReadiness,
                                    offlineModelStatusText = offlineStatusText,
                                    onToggleOfflineModel = { enabled ->
                                        scope.launch {
                                            preferences.setOfflineModelEnabled(enabled)
                                            offlineReadiness = localOnDeviceProvider.currentReadiness()
                                        }
                                    },
                                    onSelectOfflineProfile = { profileId ->
                                        scope.launch {
                                            preferences.setOfflineModelProfileId(profileId)
                                            offlineReadiness = localOnDeviceProvider.currentReadiness()
                                        }
                                    },
                                    onImportOfflineModel = { uri, fileName ->
                                        scope.launch {
                                            offlineStatusText = if (prefs.locale == AppLocale.PERSIAN) "در حال کپی امن مدل..." else "Importing model..."
                                            val res = localOnDeviceProvider.importModelFromUri(uri, fileName)
                                            offlineReadiness = localOnDeviceProvider.currentReadiness()
                                            offlineStatusText = res.fold(
                                                onSuccess = { name -> "Imported: $name" },
                                                onFailure = { err -> err.message ?: "Import failed" },
                                            )
                                        }
                                    },
                                    onBenchmarkOfflineModel = {
                                        scope.launch {
                                            offlineStatusText = if (prefs.locale == AppLocale.PERSIAN) "در حال تست سرعت..." else "Running speed check..."
                                            val res = localOnDeviceProvider.benchmarkQuick(prefs.locale == AppLocale.PERSIAN)
                                            offlineStatusText = res.fold(
                                                onSuccess = { b -> "${b.latencyMs}ms · ~${String.format(java.util.Locale.US, "%.1f", b.estimatedTokensPerSec)} tok/s" },
                                                onFailure = { err -> err.message ?: "Benchmark failed" },
                                            )
                                        }
                                    },
                                    onRemoveOfflineModel = {
                                        scope.launch {
                                            localOnDeviceProvider.removeImportedModel()
                                            offlineReadiness = localOnDeviceProvider.currentReadiness()
                                            offlineStatusText = if (prefs.locale == AppLocale.PERSIAN) "مدل محلی حذف شد" else "Offline model removed"
                                        }
                                    },
                                    onSaveGeminiKey = { rawKey ->
                                        scope.launch { preferences.saveGeminiApiKey(rawKey) }
                                    },
                                    onClearGeminiKey = {
                                        scope.launch { preferences.clearGeminiApiKey() }
                                    },
                                    onSaveGeminiModel = { modelId ->
                                        scope.launch { preferences.setGeminiModelId(modelId) }
                                    },
                                    onSaveGeminiBackendUrl = { url ->
                                        scope.launch { preferences.setGeminiBackendUrl(url) }
                                    },
                                    geminiModels = geminiModels,
                                    onListGeminiModels = {
                                        geminiModels = geminiModels.copy(visible = true, loading = true, error = null)
                                        scope.launch {
                                            val key = preferences.getDecryptedGeminiApiKey()
                                            val result = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    GeminiModelsApi.listModels(key.orEmpty())
                                                }
                                            }
                                            geminiModels = result.fold(
                                                onSuccess = { models ->
                                                    geminiModels.copy(
                                                        loading = false,
                                                        error = null,
                                                        models = models.map { it.id to it.displayName },
                                                    )
                                                },
                                                onFailure = { e ->
                                                    geminiModels.copy(loading = false, models = emptyList(), error = e.message ?: "unknown")
                                                },
                                            )
                                        }
                                    },
                                    onSelectGeminiModel = { id ->
                                        scope.launch { preferences.setGeminiModelId(id) }
                                        geminiModels = geminiModels.copy(visible = false)
                                    },
                                    onDismissGeminiModels = { geminiModels = geminiModels.copy(visible = false) },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
