package com.jarvis.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.datastore.UserPreferences
import com.jarvis.assistant.core.model.HudCoreState
import com.jarvis.assistant.ui.assistant.AssistantDashboardScreen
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
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var preferences: JarvisPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                val prefs by preferences.preferencesFlow.collectAsState(initial = UserPreferences())
                val scope = rememberCoroutineScope()
                val navController = rememberNavController()
                var hudState by remember { mutableStateOf(HudCoreState.IDLE) }

                val layoutDirection = if (prefs.locale.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Scaffold(containerColor = JarvisColors.OledBackground) { innerPadding ->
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
                                    memoryCount = 0,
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
                                    onSubmitCommand = { _ ->
                                        hudState = HudCoreState.THINKING
                                        navController.navigate(JarvisRoutes.CONVERSATIONS)
                                    },
                                    onOpenSection = { route ->
                                        navController.navigate(route)
                                    },
                                )
                            }
                            composable(JarvisRoutes.CONVERSATIONS) { ModulePlaceholder("Conversations & Confirmation Gate (Phase 2)") }
                            composable(JarvisRoutes.CAPABILITIES) { ModulePlaceholder("Device Control, Voice & Local Models (Phase 3–4)") }
                            composable(JarvisRoutes.PUBLISH) { ModulePlaceholder("Publish Module (Phase 1)") }
                            composable(JarvisRoutes.CALENDAR) { ModulePlaceholder("Calendar & Exact Reminders (Phase 1)") }
                            composable(JarvisRoutes.MEMORY) { ModulePlaceholder("4-Layer Memory Vault (Phase 2)") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModulePlaceholder(label: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.OledBackground),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = JarvisColors.IceCyan)
    }
}
