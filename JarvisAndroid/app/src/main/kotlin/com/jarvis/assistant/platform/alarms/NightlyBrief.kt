package com.jarvis.assistant.platform.alarms

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.jarvis.assistant.JarvisActions
import com.jarvis.assistant.MainActivity
import com.jarvis.assistant.R
import com.jarvis.assistant.core.datastore.JarvisPreferences
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

const val NIGHTLY_BRIEF_CHANNEL_ID = "jarvis_nightly_brief"
const val ACTION_NIGHTLY_BRIEF = "com.jarvis.assistant.action.NIGHTLY_BRIEF"
private const val NIGHTLY_BRIEF_REQUEST_CODE = 77031

/**
 * Schedules the nightly "read my day back" briefing at 23:00.
 *
 * Honesty contract: the alarm only posts a notification with a «بخوان / Read it» action.
 * Nothing is spoken in the background and nothing is sent anywhere — the user must tap it.
 */
@Singleton
class NightlyBriefScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleNext(hour: Int = 23, minute: Int = 0) {
        val triggerAt = nextTriggerEpochMs(hour, minute)
        val pendingIntent = pendingIntent()
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel() {
        alarmManager.cancel(pendingIntent())
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, NightlyBriefReceiver::class.java).apply {
            action = ACTION_NIGHTLY_BRIEF
        }
        return PendingIntent.getBroadcast(
            context,
            NIGHTLY_BRIEF_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun nextTriggerEpochMs(hour: Int, minute: Int): Long {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }
}

@AndroidEntryPoint
class NightlyBriefReceiver : BroadcastReceiver() {

    @Inject lateinit var preferences: JarvisPreferences
    @Inject lateinit var scheduler: NightlyBriefScheduler

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_NIGHTLY_BRIEF -> {
                postNotification(context)
                scheduler.scheduleNext()
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (preferences.preferencesFlow.first().nightlyBriefEnabled) {
                            scheduler.scheduleNext()
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun postNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    NIGHTLY_BRIEF_CHANNEL_ID,
                    context.getString(R.string.routine_notif_channel),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            )
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(JarvisActions.EXTRA_AUTO_BRIEF, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NIGHTLY_BRIEF_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, NIGHTLY_BRIEF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_jarvis_notification)
            .setContentTitle(context.getString(R.string.routine_notif_title))
            .setContentText(context.getString(R.string.routine_notif_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(
                android.R.drawable.ic_lock_idle_alarm,
                context.getString(R.string.routine_listen),
                contentIntent,
            )
            .build()
        manager.notify(NIGHTLY_BRIEF_REQUEST_CODE, notification)
    }
}
