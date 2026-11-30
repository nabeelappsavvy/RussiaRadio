package com.rs.russiaradio.notify

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * FCM topic enrolment: on the first successful playback the app
 * subscribes to the "all" topic, so server campaigns can reach every
 * install from the Firebase console without a token registry. Once
 * per install (flag in prefs); guarded like all Firebase here — no
 * config, no-op.
 */
object FcmTopics {

    private const val PREFS = "russia_fcm_prefs"
    private const val KEY_SUBSCRIBED_ALL = "subscribed_all"

    fun subscribeAllOnce(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SUBSCRIBED_ALL, false)) return
        try {
            if (FirebaseApp.getApps(context).isEmpty()) return
            FirebaseMessaging.getInstance().subscribeToTopic("all")
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        prefs.edit().putBoolean(KEY_SUBSCRIBED_ALL, true).apply()
                    }
                }
        } catch (e: Exception) {
            // Firebase dark in this build — nothing to subscribe.
        }
    }
}

/**
 * FCM service. Only active when google-services.json is present in the
 * build (Firebase is guarded at init — see RussiaRadioApp).
 *
 * Notification payloads: the SDK displays them automatically while the
 * app is in the background (using the manifest default icon + the
 * [RussiaNotifications.CHANNEL_UPDATES] channel); when the app is in the
 * foreground they land here and we display them ourselves so a campaign
 * is never silently swallowed. Data payloads carrying title/body keys
 * are displayed the same way; any other data message is dropped.
 */
class RadioMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"]
        val body = message.notification?.body ?: message.data["body"]
        if (title == null && body == null) return // Nothing displayable.
        RussiaNotifications.show(
            context = this,
            channelId = RussiaNotifications.CHANNEL_UPDATES,
            notificationId = RussiaNotifications.FCM_NOTIFICATION_ID,
            title = title ?: getString(com.rs.russiaradio.R.string.app_name),
            body = body ?: ""
        )
    }

    override fun onNewToken(token: String) {
        // No backend token registry for launch: FCM topic/console
        // targeting works without one. Hook for a future server.
    }
}
