package com.codewithrish.pdfreader.core.analytics

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.codewithrish.pdfreader.MainActivity
import com.codewithrish.pdfreader.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

internal object GrowthNotifications {
    const val CHANNEL = "app_updates"

    fun canPost(context: Context): Boolean {
        val hasPermission = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return hasPermission && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.app_notifications), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
}

class GrowthMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        if (GrowthNotifications.canPost(this)) GrowthProviders.registerToken(this, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if ("af-uninstall-tracking" in message.data || !GrowthNotifications.canPost(this)) return
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = (message.notification?.body ?: message.data["body"])?.takeIf(String::isNotBlank) ?: return

        try {
            GrowthNotifications.createChannel(this)
            val id = (message.messageId ?: "$title:$body").hashCode()
            val open = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                message.data["af_push_link"]?.let { putExtra("af_push_link", it) }
            }
            val notification = NotificationCompat.Builder(this, GrowthNotifications.CHANNEL)
                .setSmallIcon(R.drawable.ic_studio_splash)
                .setContentTitle(title.take(120))
                .setContentText(body.take(400))
                .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(400)))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(this, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build()
            getSystemService(NotificationManager::class.java).notify(id, notification)
        } catch (error: Exception) {
            NonFatal.report("fcm_show_notification", error)
        }
    }
}
