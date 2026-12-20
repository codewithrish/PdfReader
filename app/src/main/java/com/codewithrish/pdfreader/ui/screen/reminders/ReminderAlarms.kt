package com.codewithrish.pdfreader.ui.screen.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.codewithrish.pdfreader.MainActivity
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.AnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.track
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal const val OPEN_REMINDER_EXTRA = "com.codewithrish.pdfreader.OPEN_REMINDER"
private const val ActionDeliver = "com.codewithrish.pdfreader.REMINDER_DELIVER"
private const val ActionComplete = "com.codewithrish.pdfreader.REMINDER_COMPLETE"
private const val ActionSnooze = "com.codewithrish.pdfreader.REMINDER_SNOOZE"
private const val AlertTime = "alert_time"
private const val Channel = "task_reminders"
private const val NotificationId = 2

internal class ReminderAlarms @Inject constructor(@ApplicationContext private val context: Context) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    fun canUseExact() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun notificationsEnabled(): Boolean {
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(Channel)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun schedule(reminder: Reminder) {
        val due = reminder.alertAt
        if (!reminder.active || due == null || reminder.notifiedAt == due) {
            cancel(reminder.id)
            return
        }
        val pending = broadcast(reminder.id, ActionDeliver, due, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val trigger = due.coerceAtLeast(System.currentTimeMillis() + 1000)
        if (canUseExact()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                return
            } catch (_: SecurityException) {
                // Android can revoke access between checking permission and creating the alarm.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
    }

    fun cancel(id: String) {
        broadcast(id, ActionDeliver, 0L, PendingIntent.FLAG_NO_CREATE)?.let {
            alarms.cancel(it)
            it.cancel()
        }
    }

    fun dismiss(id: String) {
        notifications.cancel(id, NotificationId)
    }

    fun notify(reminder: Reminder, due: Long): Boolean {
        notifications.createNotificationChannel(
            NotificationChannel(Channel, "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        if (!notificationsEnabled()) return false
        val open = Intent(context, MainActivity::class.java).setData(uri(reminder.id))
            .putExtra(OPEN_REMINDER_EXTRA, reminder.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, Channel)
            .setSmallIcon(R.drawable.ic_one_app_monochrome)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentTitle(reminder.title)
            .setContentText("One App reminder")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(content)
            .addAction(0, "Done", broadcast(reminder.id, ActionComplete, due, PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(0, "Snooze 10 min", broadcast(reminder.id, ActionSnooze, due, PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        notifications.notify(reminder.id, NotificationId, notification)
        return true
    }

    private fun broadcast(id: String, action: String, due: Long, flags: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ReminderReceiver::class.java).setAction(action).setData(uri(id)).putExtra(AlertTime, due),
            PendingIntent.FLAG_IMMUTABLE or flags,
        )

    private fun uri(id: String) = Uri.Builder().scheme("oneapp").authority("reminder").appendPath(id).build()
}

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject internal lateinit var reminders: ReminderRepository
    @Inject lateinit var analytics: AnalyticsHelper

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> reminders.reschedule()
                    else -> {
                        val id = intent.data?.lastPathSegment ?: return@launch
                        val time = intent.getLongExtra(AlertTime, 0L).takeIf { it > 0 } ?: return@launch
                        when (intent.action) {
                            ActionDeliver -> reminders.deliver(id, time)
                            ActionComplete -> if (reminders.toggleDone(id, time)) analytics.track(GrowthEvent.REMINDER_COMPLETE)
                            ActionSnooze -> if (reminders.snooze(id, time)) analytics.track(GrowthEvent.REMINDER_SNOOZE)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                NonFatal.report("reminder_alarm", error)
            } finally {
                result.finish()
            }
        }
    }
}
