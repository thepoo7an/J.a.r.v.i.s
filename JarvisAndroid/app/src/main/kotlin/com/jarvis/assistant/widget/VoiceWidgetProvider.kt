package com.jarvis.assistant.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.jarvis.assistant.JarvisActions
import com.jarvis.assistant.MainActivity
import com.jarvis.assistant.R

/**
 * Home-screen mic tile: one tap opens Jarvis straight into listening mode.
 * No data leaves the device; it is just a launcher shortcut with a visible icon.
 */
class VoiceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.voice_widget)
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(JarvisActions.EXTRA_AUTO_LISTEN, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            77101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.voice_widget_root, pendingIntent)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, VoiceWidgetProvider::class.java)
    }
}
