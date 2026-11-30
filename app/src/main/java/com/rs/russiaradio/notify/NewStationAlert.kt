package com.rs.russiaradio.notify

import android.content.Context

/**
 * New-station alert (local): the catalogue grows server-side
 * (stations.json, maintained by the weekly hunter) — when a remote
 * fetch shows MORE active stations than the last fetch this device
 * saw, post ONE local notification so listeners discover the fresh
 * stations. The stored count updates either way, and the very first
 * fetch on an install only sets the baseline — it never fires.
 *
 * Display goes through [RussiaNotifications.show], which already
 * no-ops when notification permission isn't granted.
 */
object NewStationAlert {

    private const val PREFS = "russia_new_station_prefs"
    private const val KEY_LAST_COUNT = "last_active_count"

    const val TITLE = "Новые станции 🎉"
    const val BODY = "В списке появились новые станции — посмотрите, что нового."

    /** Call after a successful remote catalogue fetch is applied. */
    fun onCatalogueRefreshed(context: Context, activeCount: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getInt(KEY_LAST_COUNT, -1)
        prefs.edit().putInt(KEY_LAST_COUNT, activeCount).apply()
        if (last < 0) return // First fetch on this install: baseline only.
        if (activeCount > last) {
            RussiaNotifications.show(
                context = context,
                channelId = RussiaNotifications.CHANNEL_UPDATES,
                notificationId = RussiaNotifications.NEW_STATION_NOTIFICATION_ID,
                title = TITLE,
                body = BODY
            )
        }
    }
}
