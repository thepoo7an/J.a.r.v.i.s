package com.jarvis.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object JarvisColors {
    val OledBackground = Color(0xFF040812)
    val HudSurface = Color(0xFF060E1B)
    val HudSurfaceElevated = Color(0xFF081529)
    val ElectricCyan = Color(0xFF00E5FF)
    val IceCyan = Color(0xFF7DEFFF)
    val CyanMuted = Color(0x6600E5FF)
    val CyanHairline = Color(0x3300E5FF)
    val TextPrimary = Color(0xFFE6FAFF)
    val TextSecondary = Color(0xFF8FB7C7)
    val AlertAmber = Color(0xFFFBBF24)
    val DangerRose = Color(0xFFFB7185)
    val VerifiedGreen = Color(0xFF34D399)
}

private val JarvisDarkScheme = darkColorScheme(
    primary = JarvisColors.ElectricCyan,
    onPrimary = JarvisColors.OledBackground,
    secondary = JarvisColors.IceCyan,
    onSecondary = JarvisColors.OledBackground,
    background = JarvisColors.OledBackground,
    onBackground = JarvisColors.TextPrimary,
    surface = JarvisColors.HudSurface,
    onSurface = JarvisColors.TextPrimary,
    error = JarvisColors.DangerRose,
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisDarkScheme,
        content = content,
    )
}
