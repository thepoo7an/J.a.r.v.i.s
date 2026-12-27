package com.jarvis.assistant.platform.voice

import android.content.Intent
import android.service.quicksettings.TileService
import com.jarvis.assistant.JarvisActions
import com.jarvis.assistant.MainActivity

/**
 * Quick Settings «Jarvis Voice» tile: one tap opens the assistant already listening.
 * Respects the same mic-permission flow as in-app push-to-talk (no audio is captured
 * before the permission grant dialog has run).
 */
class VoiceLaunchTileService : TileService() {

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(JarvisActions.EXTRA_AUTO_LISTEN, true)
        }
        // Deprecated on API 34 in favor of unlockAndRun, but remains the compatible path on older devices.
        startActivityAndCollapse(intent)
    }
}
