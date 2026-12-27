package com.jarvis.assistant

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.jarvis.assistant.core.model.HudCoreState
import com.jarvis.assistant.core.model.MemoryItem
import com.jarvis.assistant.core.model.MemoryLayer
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.data.AgentActivityTracker
import com.jarvis.assistant.data.PublishRepository
import com.jarvis.assistant.data.ReminderRepository
import com.jarvis.assistant.platform.ocr.ImageOcr
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.jarvis.assistant.ui.assistant.AssistantDashboardScreen
import com.jarvis.assistant.ui.calendar.CalendarScreen
import com.jarvis.assistant.ui.capabilities.CapabilitiesScreen
import com.jarvis.assistant.ui.conversations.ConversationsScreen
import com.jarvis.assistant.ui.memory.MemoryVaultScreen
import com.jarvis.assistant.ui.publish.PublishScreen
import com.jarvis.assistant.ui.share.ShareAssistantDialog
import com.jarvis.assistant.ui.theme.JarvisColors
import com.jarvis.assistant.ui.theme.JarvisTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

object JarvisRoutes {
    const val ASSISTANT = "assistant" // START DESTINATION (Jarvis-first identity)
    const val CONVERSATIONS = "conversations"
    const val CAPABILITIES = "capabilities"
    const val PUBLISH = "publish"
    const val CALENDAR = "calendar"
    const val MEMORY = "memory"
}

private data class HudNavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

/** One-shot entry actions produced from launcher/share/tile/widget intents. */
private sealed interface JarvisEntry {
    data class Share(val text: String) : JarvisEntry

    /** Image shared into the app — decoded and OCR'd locally (see ImageOcr). */
    data class ShareImage(val uri: Uri) : JarvisEntry
    data object AutoListen : JarvisEntry
    data object AutoBrief : JarvisEntry
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var preferences: JarvisPreferences
    @Inject lateinit var memoryRepository: MemoryRepository
    @Inject lateinit var publishRepository: PublishRepository
    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var telemetryMonitor: DeviceTelemetryMonitor
    @Inject lateinit var activityTracker: AgentActivityTracker
    @Inject lateinit var imageOcr: ImageOcr

    private val entryEvents = MutableStateFlow<JarvisEntry?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)
        setContent {
            JarvisTheme {
                val context = LocalContext.current
                val prefs by preferences.preferencesFlow.collectAsState(initial = UserPreferences())
                val memories by memoryRepository.observeAll(null).collectAsState(initial = emptyList())
                val activities by activityTracker.events.collectAsState()
                var telemetry by remember { mutableStateOf(telemetryMonitor.capture()) }
                val scope = rememberCoroutineScope()
                val navController = rememberNavController()
                var hudState by remember { mutableStateOf(HudCoreState.IDLE) }
                var pendingCommand by remember { mutableStateOf<String?>(null) }
                var pendingShare by remember { mutableStateOf<String?>(null) }
                var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
                var ocrBusy by remember { mutableStateOf(false) }
                var pendingAutoListen by remember { mutableStateOf(false) }
                var pendingAutoBrief by remember { mutableStateOf(false) }
                var bootDone by remember { mutableStateOf(false) }
                val bootAlpha by animateFloatAsState(
                    targetValue = if (bootDone) 0f else 1f,
                    animationSpec = tween(650),
                    label = "jarvisBoot",
                )

                val entry by entryEvents.collectAsState()
                LaunchedEffect(entry) {
                    when (val e = entry) {
                        is JarvisEntry.Share -> pendingShare = e.text
                        is JarvisEntry.ShareImage -> pendingImageUri = e.uri
                        JarvisEntry.AutoListen -> {
                            pendingAutoListen = true
                            navController.navigate(JarvisRoutes.CONVERSATIONS) { launchSingleTop = true }
                        }
                        JarvisEntry.AutoBrief -> {
                            pendingAutoBrief = true
                            navController.navigate(JarvisRoutes.ASSISTANT)
                        }
                        null -> Unit
                    }
                    entryEvents.value = null
                }
                LaunchedEffect(Unit) {
                    delay(1500)
                    bootDone = true
                }

                // Image shared into Jarvis: decode scaled-down, OCR fully on-device, feed the share sheet.
                LaunchedEffect(pendingImageUri) {
                    val uri = pendingImageUri ?: return@LaunchedEffect
                    ocrBusy = true
                    val bitmap = withContext(Dispatchers.IO) { decodeScaledBitmap(context, uri) }
                    if (bitmap == null) {
                        Toast.makeText(context, context.getString(R.string.ocr_failed), Toast.LENGTH_LONG).show()
                        ocrBusy = false
                        pendingImageUri = null
                        return@LaunchedEffect
                    }
                    val result = imageOcr.recognize(bitmap)
                    bitmap.recycle()
                    val text = result.getOrNull()?.trim().orEmpty()
                    when {
                        result.isFailure -> {
                            Toast.makeText(context, context.getString(R.string.ocr_failed), Toast.LENGTH_LONG).show()
                        }
                        text.isBlank() -> {
                            Toast.makeText(context, context.getString(R.string.ocr_empty), Toast.LENGTH_LONG).show()
                        }
                        else -> pendingShare = text
                    }
                    ocrBusy = false
                    pendingImageUri = null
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
                    Box(Modifier.fillMaxSize()) {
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
                                    AssistantDashboardScreen(
                                        routerMode = prefs.routerMode,
                                        hudState = hudState,
                                        activeModelLabel = "Local Rule Engine",
                                        memoryCount = memories.size,
                                        telemetry = telemetry,
                                        latestActivity = activities.firstOrNull(),
                                        autoBrief = pendingAutoBrief,
                                        onAutoBriefConsumed = { pendingAutoBrief = false },
                                        onSelectMode = { mode ->
                                            scope.launch { preferences.setRouterMode(mode) }
                                        },
                                        onActivateVoice = {
                                            hudState = if (hudState == HudCoreState.LISTENING) {
                                                HudCoreState.IDLE
                                            } else {
                                                HudCoreState.LISTENING
                                            }
                                        },
                                        onSubmitCommand = { text ->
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
                                        onConsumeInitialPrompt = {
                                            pendingCommand = null
                                            hudState = HudCoreState.IDLE
                                        },
                                        autoListen = pendingAutoListen,
                                        onAutoListenConsumed = { pendingAutoListen = false },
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
                            }
                        }

                        // "J.A.R.V.I.S. — SYSTEM ONLINE" splash, fades out on cold start
                        if (bootAlpha > 0.02f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(JarvisColors.OledBackground.copy(alpha = bootAlpha)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = JarvisColors.ElectricCyan,
                                        modifier = Modifier.size(64.dp),
                                    )
                                    Text(
                                        text = "J.A.R.V.I.S.",
                                        color = JarvisColors.IceCyan,
                                        fontSize = 26.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        letterSpacing = 8.sp,
                                    )
                                    Text(
                                        text = "SYSTEM ONLINE",
                                        color = JarvisColors.ElectricCyan.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        letterSpacing = 6.sp,
                                    )
                                }
                            }
                        }

                        if (ocrBusy) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(JarvisColors.OledBackground.copy(alpha = 0.72f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = JarvisColors.ElectricCyan,
                                        strokeWidth = 2.5.dp,
                                    )
                                    Text(
                                        text = stringResource(R.string.ocr_busy),
                                        color = JarvisColors.IceCyan,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }

                        pendingShare?.let { sharedText ->
                            ShareAssistantDialog(
                                sharedText = sharedText,
                                onSummarize = {
                                    pendingCommand = "Summarize this shared text briefly, in the same language it is written:\n\n$sharedText"
                                    hudState = HudCoreState.THINKING
                                    navigateToTab(JarvisRoutes.CONVERSATIONS)
                                    pendingShare = null
                                },
                                onSaveToMemory = {
                                    val firstLine = sharedText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
                                    scope.launch {
                                        memoryRepository.upsert(
                                            MemoryItem(
                                                id = "mem-${UUID.randomUUID().toString().take(8)}",
                                                layer = MemoryLayer.LONG_TERM,
                                                topic = (firstLine ?: "Shared from browser").take(28),
                                                content = sharedText.take(900),
                                                keywords = sharedText.split(Regex("\\s+"))
                                                    .map { it.trim() }
                                                    .filter { it.length > 3 }
                                                    .take(5),
                                                consentGranted = true,
                                                createdAtEpochMs = System.currentTimeMillis(),
                                                updatedAtEpochMs = System.currentTimeMillis(),
                                            ),
                                        )
                                        Toast.makeText(context, context.getString(R.string.toast_share_memory_saved), Toast.LENGTH_SHORT).show()
                                    }
                                    pendingShare = null
                                },
                                onRemindInTwoHours = {
                                    val title = sharedText.lineSequence()
                                        .firstOrNull { it.isNotBlank() }?.trim()?.take(80)
                                        ?: "Shared note"
                                    scope.launch {
                                        reminderRepository.addManualReminder(
                                            title = title,
                                            triggerAtEpochMs = System.currentTimeMillis() + 2 * 3_600_000L,
                                        )
                                        Toast.makeText(context, context.getString(R.string.toast_share_remind_set), Toast.LENGTH_SHORT).show()
                                    }
                                    pendingShare = null
                                },
                                onSavePublishDraft = {
                                    val title = sharedText.lineSequence()
                                        .firstOrNull { it.isNotBlank() }?.trim()?.take(60)
                                        ?: "Shared content"
                                    scope.launch {
                                        publishRepository.createContent(
                                            title = title,
                                            description = sharedText.take(900),
                                        )
                                        Toast.makeText(context, context.getString(R.string.toast_share_draft_saved), Toast.LENGTH_SHORT).show()
                                    }
                                    pendingShare = null
                                },
                                onDismiss = { pendingShare = null },
                            )
                        }
                    }
                }
            }
        }
    }

    /** Decode a shared image bounded to ~1600px on the long edge for the OCR engine. */
    private fun decodeScaledBitmap(context: android.content.Context, uri: Uri): Bitmap? {
        return try {
            val probe = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, probe) }
            var sample = 1
            while (maxOf(probe.outWidth, probe.outHeight) / sample > 1600 && sample < 32) {
                sample *= 2
            }
            val bounds = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (t: Throwable) {
            null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        when {
            intent.action == Intent.ACTION_SEND && intent.type == "text/plain" -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.take(8000)
                if (!text.isNullOrBlank()) entryEvents.value = JarvisEntry.Share(text)
            }
            intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true -> {
                @Suppress("DEPRECATION")
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (uri != null) entryEvents.value = JarvisEntry.ShareImage(uri)
            }
            intent.getBooleanExtra(JarvisActions.EXTRA_AUTO_LISTEN, false) ->
                entryEvents.value = JarvisEntry.AutoListen
            intent.getBooleanExtra(JarvisActions.EXTRA_AUTO_BRIEF, false) ->
                entryEvents.value = JarvisEntry.AutoBrief
        }
    }
}
