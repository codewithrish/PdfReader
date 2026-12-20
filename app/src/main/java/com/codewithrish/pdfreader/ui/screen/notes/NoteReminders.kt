package com.codewithrish.pdfreader.ui.screen.notes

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
import com.codewithrish.pdfreader.core.analytics.NonFatal
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal const val NOTE_REMINDER_EXTRA = "com.codewithrish.pdfreader.OPEN_REMINDER_NOTE"

internal class NoteReminders @Inject constructor(@ApplicationContext private val context: Context) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    fun update(note: Note) {
        cancel(note.id)
        val time = note.reminderAt ?: return
        if (note.location == NoteLocation.ACTIVE && time > System.currentTimeMillis()) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm(note.id))
        }
    }

    fun cancel(id: String) {
        val operation = alarm(id)
        alarms.cancel(operation)
        operation.cancel()
        notifications.cancel(id, 1)
    }

    private fun alarm(id: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, NoteReminderReceiver::class.java).setData(noteUri(id)),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun notify(note: Note) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val channel = "note_reminders"
        notifications.createNotificationChannel(NotificationChannel(channel, "Note reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java)
            .setData(noteUri(note.id))
            .putExtra(NOTE_REMINDER_EXTRA, note.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_one_app_monochrome)
            .setContentTitle("Note reminder")
            .setContentText(note.displayTitle)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        notifications.notify(note.id, 1, notification)
    }

    private fun noteUri(id: String) = Uri.Builder().scheme("oneapp").authority("note").appendPath(id).build()
}

class NoteReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = NotesStore(context.applicationContext)
                val reminders = NoteReminders(context.applicationContext)
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                    store.load().forEach(reminders::update)
                } else {
                    val note = intent.data?.lastPathSegment?.let(store::read)
                    if (note?.location == NoteLocation.ACTIVE && note.reminderAt?.let { it <= System.currentTimeMillis() } == true) {
                        reminders.notify(note)
                    }
                }
            } catch (error: Exception) {
                NonFatal.report("note_reminder", error)
            } finally {
                result.finish()
            }
        }
    }
}
