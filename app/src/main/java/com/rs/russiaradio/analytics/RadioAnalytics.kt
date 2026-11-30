package com.rs.russiaradio.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.rs.russiaradio.BuildConfig
import com.rs.russiaradio.data.Station

/**
 * Single measurement point for the whole app (same pattern as Sleep Fan's
 * Analytics). Every call site is a one-liner; every call is a safe no-op
 * until Firebase is live.
 *
 * Firebase Analytics is the GA4 pipeline for native apps: events logged
 * here surface in the Firebase console + GA4 with no Tag Manager in
 * between. The SDK is on the classpath (firebase-bom), but it only
 * activates once the real google-services.json is dropped into app/ —
 * until then [init] finds no FirebaseApp and all events are silently
 * dropped (in DEBUG builds they are mirrored to logcat instead, so the
 * events are verifiable on the emulator before the config file lands).
 *
 * No personal data is ever logged: station names/languages, a timer
 * length, and stream-health outcomes only.
 */
object RadioAnalytics {

    private const val TAG = "RussiaAnalytics"

    @Volatile
    private var fa: FirebaseAnalytics? = null

    /** Call once from Application.onCreate, after the Firebase init attempt. */
    fun init(context: Context) {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                fa = FirebaseAnalytics.getInstance(context)
            }
        } catch (e: Exception) {
            fa = null // No google-services config in this build — stay dark.
        }
    }

    /** The app was opened (also auto-collected by the SDK once live; logged explicitly for the no-config debug mirror). */
    fun appOpen() = log("app_open")

    /**
     * Per-open user properties (ANALYTICS-STANDARD §3): lifetime_opens
     * increments every open; install_cohort_week is stamped once.
     * Counters live in prefs so they survive with Firebase dark — the
     * properties land the moment Firebase lights up.
     */
    fun recordOpen(context: Context) {
        try {
            val prefs = context.getSharedPreferences("russia_analytics_prefs", Context.MODE_PRIVATE)
            val opens = prefs.getInt("lifetime_opens", 0) + 1
            var cohort = prefs.getString("install_cohort_week", null)
            if (cohort == null) {
                val now = java.time.LocalDate.now()
                val week = now.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
                cohort = "%d-W%02d".format(now.get(java.time.temporal.WeekFields.ISO.weekBasedYear()), week)
            }
            prefs.edit().putInt("lifetime_opens", opens).putString("install_cohort_week", cohort).apply()
            setUserProperty("lifetime_opens", opens.toString())
            setUserProperty("install_cohort_week", cohort)
            setUserProperty("country", "RU")
            setUserProperty("ui_language", "ru")
        } catch (e: Exception) {
            // Analytics must never take the app down.
        }
    }

    fun setFavouriteCount(count: Int) = setUserProperty("favourite_count", count.toString())

    fun setPremium(premium: Boolean) = setUserProperty("is_premium", premium.toString())

    private fun setUserProperty(name: String, value: String) {
        try {
            fa?.setUserProperty(name, value)
        } catch (e: Exception) {
            // Analytics must never take the app down.
        }
    }

    /** A user tapped play on [station] (queue start). */
    fun stationPlay(station: Station) = log(
        "station_play",
        "station_name" to station.name,
        "station_language" to station.language,
        "station_country" to station.country,
        "station_category" to station.category
    )

    /** [station] was added to favourites. */
    fun stationFavouriteAdd(station: Station) = log(
        "station_favourite_add",
        "station_name" to station.name,
        "station_language" to station.language
    )

    /** [station] was removed from favourites. */
    fun stationFavouriteRemove(station: Station) = log(
        "station_favourite_remove",
        "station_name" to station.name,
        "station_language" to station.language
    )

    /** The sleep timer was set for [minutes]. */
    fun sleepTimerSet(minutes: Int) = log("sleep_timer_set", "minutes" to minutes)

    /**
     * A stream error episode resolved. [outcome]:
     *  - "recovered_same_url" — retries on the same URL got it back
     *  - "recovered_mirror"   — failover to a backup URL saved the station
     *  - "station_failed"     — every URL was dead; station skipped
     * [attempts] is how many retries the working URL burned first.
     */
    fun streamError(stationName: String, language: String, outcome: String, attempts: Int) = log(
        "stream_error",
        "station_name" to stationName,
        "station_language" to language,
        "failover_outcome" to outcome,
        "attempts" to attempts
    )

    // ---- ads (format: interstitial / app_open / banner / native / rewarded) ----

    /** An ad of [format] finished loading. */
    fun adLoaded(format: String) = log("ad_loaded", "ad_format" to format)

    /** An ad of [format] was actually shown/impressed on screen. */
    fun adShown(format: String) = log("ad_shown", "ad_format" to format)

    /** The user started watching a rewarded ad. */
    fun rewardedWatch() = log("rewarded_watch")

    /** A rewarded watch completed: all ads are off until [expiryMs] (epoch ms). */
    fun rewardedUnlock(expiryMs: Long) = log("rewarded_unlock", "expiry" to expiryMs)

    // ---- listening (ANALYTICS-STANDARD §3 radio delta) ----

    /**
     * A continuous listening stretch ended (pause / queue replaced /
     * service destroy) after ≥ 30 s of actual play. [stationName] is the
     * longest-heard station of the stretch; [switches] counts the station
     * changes inside it.
     */
    fun listeningSession(stationName: String, minutesListened: Double, switches: Int) = log(
        "listening_session",
        "station_name" to stationName,
        "minutes_listened" to minutesListened,
        "switches" to switches
    )

    /** Playback moved from one station to another (skip / tap / failover-skip). */
    fun stationSwitch(fromStation: String, toStation: String) = log(
        "station_switch",
        "from_station" to fromStation,
        "to_station" to toStation
    )

    // ---- rating prompt ----

    fun ratingPromptShown() = log("rating_prompt_shown")

    /** [answer]: "rated" / "later" / "dismissed". */
    fun ratingPromptAnswered(answer: String) = log("rating_prompt_answered", "answer" to answer)

    // ---- owned-audience card (favourites-sync email capture) ----

    fun audienceCardShown() = log("audience_card_shown")

    /** The email itself is NEVER a param — it lives only in Firestore. */
    fun audienceEmailSubmit() = log("audience_email_submit")

    fun audienceCardDismissed() = log("audience_card_dismissed")

    // ---- premium funnel ----

    /** The paywall was shown; [source] names the entry point that opened it. */
    fun paywallView(source: String) = log("paywall_view", "source" to source)

    /** The paywall was closed without purchasing (funnel completion). */
    fun paywallDismissed(source: String, secondsOnScreen: Long) = log(
        "paywall_dismissed", "source" to source, "seconds_on_screen" to secondsOnScreen
    )

    /** A plan card was selected on the paywall ("monthly" / "annual"). */
    fun planSelected(plan: String) = log("plan_selected", "plan" to plan)

    /** The subscribe button was tapped for [plan]. */
    fun subscribeTap(plan: String) = log("subscribe_tap", "plan" to plan)

    /** A purchase attempt ended: SUCCESS / CANCELLED / FAILURE / NOT_CONFIGURED. */
    fun purchaseResult(result: String, plan: String) = log(
        "purchase_result", "result" to result, "plan" to plan
    )

    /** The Restore Purchase link was tapped. */
    fun restoreTap() = log("restore_tap")

    // ---- premium features ----

    /** A user-added custom station was saved (premium). Name only — never the URL. */
    fun customStationAdd(stationName: String) = log(
        "custom_station_add", "station_name" to stationName
    )

    // ---- feedback ("Your Voice") ----

    /**
     * A feedback submission left the device (or was queued for retry).
     * Category only — the message text itself is NEVER logged here;
     * it lives solely in the Firestore `feedback` collection.
     */
    fun feedbackSubmit(category: String, delivered: Boolean) = log(
        "feedback_submit", "category" to category, "delivered" to delivered.toString()
    )

    // ---- plumbing ----

    private fun log(event: String, vararg params: Pair<String, Any?>) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "$event ${params.joinToString { "${it.first}=${it.second}" }}")
        }
        val analytics = fa ?: return
        try {
            val bundle = Bundle()
            for ((key, value) in params) {
                when (value) {
                    is String -> bundle.putString(key, value)
                    is Int -> bundle.putLong(key, value.toLong())
                    is Long -> bundle.putLong(key, value)
                    is Double -> bundle.putDouble(key, value)
                    null -> Unit
                    else -> bundle.putString(key, value.toString())
                }
            }
            analytics.logEvent(event, bundle)
        } catch (e: Exception) {
            // Analytics must never take the app down.
        }
    }
}
