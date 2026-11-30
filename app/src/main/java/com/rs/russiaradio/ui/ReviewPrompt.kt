package com.rs.russiaradio.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.play.core.review.ReviewManagerFactory
import com.rs.russiaradio.BuildConfig
import com.rs.russiaradio.R
import com.rs.russiaradio.ui.theme.Palette

/**
 * Review funnel (v3.2 — fleet spec #17 + #18, mirrored from Sleep Fan
 * v6.3's proven implementation). Durable in its own SharedPreferences
 * file, so the cadence survives app updates exactly like favourites.
 *
 * THE RULES (his words, 2026-11-24):
 *  - Ask ONLY at a fresh good moment: a listening session actually
 *    COMPLETED (10+ minutes of playing, then playback stops), or the
 *    3rd+ distinct day of use. Never on first launch, never on the
 *    first day, never mid-playback, never merely because a timer ran.
 *  - Dismiss ("Not now" / X): re-ask after 14 days; a 2nd dismiss →
 *    30 days; a 3rd → 60–90 days (75 here) and after that at most
 *    once per app version.
 *  - NO ("not enjoying"): the listener is sent to the private
 *    feedback form (tagged source=review_prompt) and is NEVER
 *    re-asked on a timer — the door re-opens only after 5+ more
 *    completed sessions (clearly happy usage since).
 *  - Review flow completed: never ask again.
 *  - Hard cap: at most 4 asks per rolling 365 days, whatever happens.
 */
class ReviewPromptStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---- durable state ----

    /** Every ask ever shown, millis — drives the rolling-year cap. */
    private var askTimestamps: List<Long>
        get() = prefs.getString(KEY_ASKS, null)
            ?.split(",")?.mapNotNull { it.toLongOrNull() } ?: emptyList()
        set(value) = prefs.edit()
            .putString(KEY_ASKS, value.joinToString(",")).apply()

    /** Consecutive dismissals — drives the 14 / 30 / 75-day ladder. */
    private var dismissStreak: Int
        get() = prefs.getInt(KEY_DISMISS_STREAK, 0)
        set(value) = prefs.edit().putInt(KEY_DISMISS_STREAK, value).apply()

    /** Last path taken: "", "dismissed", "no", "reviewed". */
    private var path: String
        get() = prefs.getString(KEY_PATH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PATH, value).apply()

    private var reviewed: Boolean
        get() = prefs.getBoolean(KEY_REVIEWED, false)
        set(value) = prefs.edit().putBoolean(KEY_REVIEWED, value).apply()

    /** A session completed since the last ask — the "fresh good moment". */
    private var pendingGoodMoment: Boolean
        get() = prefs.getBoolean(KEY_PENDING_GOOD, false)
        set(value) = prefs.edit().putBoolean(KEY_PENDING_GOOD, value).apply()

    /** Completed sessions accumulated since a NO (the only way back). */
    private var happySessionsSinceNo: Int
        get() = prefs.getInt(KEY_HAPPY_SINCE_NO, 0)
        set(value) = prefs.edit().putInt(KEY_HAPPY_SINCE_NO, value).apply()

    /** Distinct days the app was opened (epoch days). */
    private var useDays: Set<Long>
        get() = prefs.getString(KEY_USE_DAYS, null)
            ?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        set(value) = prefs.edit()
            .putString(KEY_USE_DAYS, value.joinToString(",")).apply()

    private var lastVersionAsked: Int
        get() = prefs.getInt(KEY_LAST_VERSION, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_VERSION, value).apply()

    // ---- events ----

    fun recordAppOpenDay(epochDay: Long) {
        val days = useDays
        if (epochDay !in days) useDays = days + epochDay
    }

    /** A listening session ran its course (10+ min, then stopped). */
    fun recordCompletedSession() {
        pendingGoodMoment = true
        if (path == PATH_NO) happySessionsSinceNo += 1
    }

    fun recordAsk(now: Long, versionCode: Int) {
        askTimestamps = askTimestamps + now
        pendingGoodMoment = false
        lastVersionAsked = versionCode
    }

    fun recordDismiss() {
        dismissStreak += 1
        path = PATH_DISMISSED
    }

    fun recordNo() {
        path = PATH_NO
        happySessionsSinceNo = 0
    }

    fun recordReviewed() {
        reviewed = true
        path = PATH_REVIEWED
    }

    // ---- the gate ----

    fun shouldAsk(now: Long, versionCode: Int): Boolean {
        if (reviewed) return false
        // DEBUG-ONLY QA force trigger (release builds never read it):
        // QA sets force_ask in this prefs file via run-as and the card
        // appears on Home regardless of cadence. The real logic below
        // is what ships.
        if (BuildConfig.DEBUG && prefs.getBoolean(KEY_FORCE, false)) return true

        val days = useDays.size
        if (days < 2) return false // never the first day / first launch

        // A fresh good moment is mandatory: a completed session since
        // the last ask, or the 3rd+ distinct day of use.
        if (!pendingGoodMoment && days < 3) return false

        // Hard cap: 4 asks per rolling year.
        val yearAgo = now - YEAR_MS
        if (askTimestamps.count { it > yearAgo } >= MAX_ASKS_PER_YEAR) return false

        if (path == PATH_NO) {
            // Never re-asked on a timer: only 5+ completed (happy)
            // sessions since the NO re-open the door — and one of them
            // is the fresh good moment required above.
            return happySessionsSinceNo >= HAPPY_SESSIONS_AFTER_NO
        }

        val lastAsk = askTimestamps.lastOrNull() ?: return true
        return when {
            dismissStreak <= 0 -> true
            dismissStreak == 1 -> now - lastAsk >= DISMISS_1_MS
            dismissStreak == 2 -> now - lastAsk >= DISMISS_2_MS
            else -> now - lastAsk >= DISMISS_3_MS && lastVersionAsked != versionCode
        }
    }

    companion object {
        private const val PREFS = "review_prompt"
        private const val KEY_ASKS = "ask_timestamps"
        private const val KEY_DISMISS_STREAK = "dismiss_streak"
        private const val KEY_PATH = "path"
        private const val KEY_REVIEWED = "reviewed"
        private const val KEY_PENDING_GOOD = "pending_good_moment"
        private const val KEY_HAPPY_SINCE_NO = "happy_sessions_since_no"
        private const val KEY_USE_DAYS = "use_days"
        private const val KEY_LAST_VERSION = "last_version_asked"
        private const val KEY_FORCE = "force_ask"

        private const val PATH_DISMISSED = "dismissed"
        private const val PATH_NO = "no"
        private const val PATH_REVIEWED = "reviewed"

        private const val DAY_MS = 86_400_000L
        private const val YEAR_MS = 365 * DAY_MS
        private const val DISMISS_1_MS = 14 * DAY_MS
        private const val DISMISS_2_MS = 30 * DAY_MS
        private const val DISMISS_3_MS = 75 * DAY_MS // his "60–90 days"
        private const val MAX_ASKS_PER_YEAR = 4
        private const val HAPPY_SESSIONS_AFTER_NO = 5
    }
}

/**
 * Google Play In-App Review flow (fleet spec #17). The API decides
 * whether a dialog actually appears (it silently no-ops when
 * quota-capped); either way a successful launch counts as the flow
 * completed. If the API itself fails, fall back to the app's Play
 * listing page.
 */
object ReviewFlow {

    private const val TAG = "ReviewFlow"
    private const val LISTING_URL =
        "https://play.google.com/store/apps/details?id=com.rs.russiaradio"

    fun launch(activity: Activity, onFinished: () -> Unit) {
        try {
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    if (BuildConfig.DEBUG) Log.d(TAG, "review info OK — launching flow")
                    manager.launchReviewFlow(activity, task.result)
                        .addOnCompleteListener {
                            if (BuildConfig.DEBUG) Log.d(TAG, "review flow completed")
                            onFinished()
                        }
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "review API declined (${task.exception}) — listing fallback")
                    }
                    openListing(activity)
                    onFinished()
                }
            }
        } catch (t: Throwable) {
            if (BuildConfig.DEBUG) Log.d(TAG, "review API unavailable — listing fallback", t)
            openListing(activity)
            onFinished()
        }
    }

    private fun openListing(activity: Activity) {
        try {
            activity.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(LISTING_URL))
            )
        } catch (t: Throwable) {
            // No browser/store on the device — nothing more we can do.
        }
    }
}

/**
 * The funnel card, in the app's Rose & Onyx flat style: one calm
 * card in the Home flow, shown only at a genuinely good moment (the
 * cadence lives in [ReviewPromptStore]). Two steps:
 *
 *  1. "Как вам Радио Россия FM Live?" — [Not yet] [Yes]. The X (and
 *     only the X) is a plain dismiss; "Not really" is the NO path to
 *     private feedback, never a dead end.
 *  2. After Yes: "Leave us a review" — one rose button launches the
 *     Play In-App Review flow.
 *
 * Copy NEVER asks for a specific star count (his rule, and store
 * policy). Nothing here nags: one card, two clear buttons, done.
 */
@Composable
fun ReviewPromptCard(
    onYesReview: () -> Unit,
    onNo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by remember { mutableStateOf(1) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color.Black.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.30f)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.CardSlate)
            .border(1.dp, Palette.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.padding(18.dp)) {
            if (step == 1) {
                Text(
                    "Как вам Радио Россия FM Live?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(end = 40.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Дома, в машине, в дороге — мы хотим быть с вами, где бы вы ни слушали.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted
                )
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    ReviewGhostButton(
                        text = "Не сейчас",
                        onClick = onNo,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.size(10.dp))
                    ReviewAccentButton(
                        text = "Да",
                        onClick = { step = 2 },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    "Поделитесь отзывом в Google Play",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(end = 40.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Ваш отзыв помогает другим слушателям найти нас.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted
                )
                Spacer(Modifier.height(14.dp))
                ReviewAccentButton(
                    text = "Оставить отзыв",
                    onClick = onYesReview,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        // Dismiss: 40dp tap target in the top-right corner (snooze —
        // the cadence store decides when, if ever, it returns).
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(40.dp)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "Не сейчас",
                tint = Palette.TextMuted,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun ReviewAccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Palette.AccentBlue)
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ReviewGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Palette.PillSlate)
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Palette.TextPrimary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}
