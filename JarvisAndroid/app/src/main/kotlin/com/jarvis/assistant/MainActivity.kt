package com.jarvis.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.jarvis.assistant.core.model.HudCoreState
import com.jarvis.assistant.core.model.MemoryRepository
import com.jarvis.assistant.data.AgentActivityTracker
import com.jarvis.assistant.platform.device.OsPermissionChecker
import com.jarvis.assistant.platform.telemetry.DeviceTelemetryMonitor
import com.jarvis.assistant.ui.assistant.AssistantDashboardScreen
import com.jarvis.assistant.ui.calendar.CalendarScreen
import com.jarvis.assistant.ui.capabilities.CapabilitiesScreen
import com.jarvis.assistant.ui.conversations.ConversationsScreen
import com.jarvis.assistant.ui.memory.MemoryVaultScreen
import com.jarvis.assistant.ui.publish.PublishScreen
import com.jarvis.assistant.ui.settings.SettingsScreen
import com.jarvis.assistant.ui.theme.JarvisColors
import com.jarvis.assistant.ui.theme.JarvisTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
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
    @Inject lateinit var osPermissionChecker: OsPermissionChecker
    @Inject lateinit var telemetryMonitor: DeviceTelemetryMonitor
    @Inject lateinit var activityTracker: AgentActivityTracker

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                val prefs by preferences.preferencesFlow.collectAsState(initial = UserPreferences())
                val memories by memoryRepository.observeAll(null).collectAsState(initial = emptyList())
                val activities by activityTracker.events.collectAsState()
                var telemetry by remember { mutableStateOf(telemetryMonitor.capture()) }
                val scope = rememberCoroutineScope()
                val navController = rememberNavController()
                var hudState by remember { mutableStateOf(HudCoreState.IDLE) }
                var pendingCommand by remember { mutableStateOf<String?>(null) }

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
                                AssistantDashboardScreen(
                                    routerMode = prefs.routerMode,
                                    hudState = hudState,
                                    activeModelLabel = "Local Rule Engine",
                                    memoryCount = memories.size,
                                    telemetry = telemetry,
                                    latestActivity = activities.firstOrNull(),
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
