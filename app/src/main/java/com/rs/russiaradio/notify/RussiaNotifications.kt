package com.rs.russiaradio.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rs.russiaradio.MainActivity
import com.rs.russiaradio.R

/**
 * Shared notification plumbing for Радіо Україна FM Live: the two channels
 * (FCM updates + the local re-engagement reminder), the permission check,
 * and the one display helper both senders use, so every notification the
 * app shows looks and behaves the same (app icon, tap opens the app).
 */
object RussiaNotifications {

    /** FCM campaigns / station news. Also the manifest default channel. */
    const val CHANNEL_UPDATES = "russia_updates"

    /** The local retention series (day 2 / 5 / 10 of inactivity). */
    const val CHANNEL_REMINDERS = "russia_reminders"

    const val FCM_NOTIFICATION_ID = 4001
    const val NUDGE_NOTIFICATION_ID = 4002
    const val NEW_STATION_NOTIFICATION_ID = 4003

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_UPDATES) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_UPDATES,
                    context.getString(R.string.notification_channel_updates),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Новости и обновления от Радио Россия FM Live" }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_REMINDERS) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_REMINDERS,
                    context.getString(R.string.notification_channel_reminders),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Лёгкие напоминания, когда вы давно не слушали" }
            )
        }
    }

    /** True when a notification posted right now would actually be shown. */
    fun notificationsAllowed(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    /** Display one notification; a tap opens the app. Silent no-op if not allowed. */
    fun show(context: Context, channelId: String, notificationId: Int, title: String, body: String) {
        if (!notificationsAllowed(context)) return
        ensureChannels(context)
        val open = PendingIntent.getActivity(
            context, notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS revoked between check and post: stay silent.
        }
    }
}
