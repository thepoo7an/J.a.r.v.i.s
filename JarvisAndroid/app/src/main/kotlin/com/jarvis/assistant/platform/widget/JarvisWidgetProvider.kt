package com.jarvis.assistant.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.jarvis.assistant.MainActivity
import com.jarvis.assistant.R

object JarvisWidgetUpdater {
    private const val PREFS_NAME = "jarvis_widget_cache"
    private const val KEY_REMINDERS = "due_reminders"
    private const val KEY_SCHEDULES = "upcoming_schedules"
    private const val KEY_MEMORIES = "consented_memories"

    const val EXTRA_LAUNCH_ACTION = "com.jarvis.assistant.extra.LAUNCH_ACTION"
    const val ACTION_VOICE = "voice"
    const val ACTION_ASSISTANT = "assistant"

    fun updateStats(
        context: Context,
        dueReminders: Int,
        upcomingSchedules: Int,
        consentedMemories: Int,
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_REMINDERS, dueReminders)
            .putInt(KEY_SCHEDULES, upcomingSchedules)
            .putInt(KEY_MEMORIES, consentedMemories)
            .apply()
        refreshAll(context)
    }

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, JarvisWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val reminders = prefs.getInt(KEY_REMINDERS, 0)
        val schedules = prefs.getInt(KEY_SCHEDULES, 0)
        val memories = prefs.getInt(KEY_MEMORIES, 0)

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_jarvis)
            views.setTextViewText(R.id.widget_reminders_count, reminders.toString())
            views.setTextViewText(R.id.widget_schedules_count, schedules.toString())
            views.setTextViewText(R.id.widget_memories_count, memories.toString())

            val voiceIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_LAUNCH_ACTION, ACTION_VOICE)
            }
            val voicePending = PendingIntent.getActivity(
                context,
                101,
                voiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_btn_voice, voicePending)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_LAUNCH_ACTION, ACTION_ASSISTANT)
            }
            val openPending = PendingIntent.getActivity(
                context,
                102,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_btn_open, openPending)

            manager.updateAppWidget(id, views)
        }
    }
}

class JarvisWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        JarvisWidgetUpdater.refreshAll(context)
    }
}
