package com.rs.russiaradio.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * 3-stage retention series — Sleep Fan's proven inactivity-nudge
 * pattern, FM timing (replaces the old single 7-day nudge):
 *
 *  - Stages at day 2 / day 5 / day 10 of inactivity, each firing at
 *    19:00 local (prime listening time), each at most ONCE per idle
 *    stretch. Any app open resets all stages; after day 10, silence.
 *  - One pending alarm at a time (the next unfired stage). Inexact
 *    allow-while-idle alarms — no exact-alarm permission needed.
 *  - Copy + the master switch come from Firebase Remote Config at
 *    ARM and FIRE time ([RetentionRemoteSwitch]) — a console flip to
 *    OFF silences even an already-pending stage; copy edits reach
 *    devices whose alarms were armed days ago. Shipped defaults ride
 *    in res/xml/remote_config_defaults.xml; everything fails open.
 *  - Never armed or fired when notifications are not allowed.
 *
 * State lives in the same prefs file the old 7-day nudge used, and
 * the old nudge's pending alarm (request code 3001) is cancelled on
 * every reschedule so an update can never double-nudge.
 */
object RetentionSeries {

    private const val PREFS = "russia_nudge_prefs"
    private const val KEY_LAST_OPEN_MS = "last_open_ms"
    private const val KEY_STAGE_MASK = "retention_stage_mask"
    private const val KEY_MASK_FOR_OPEN_MS = "retention_mask_for_open_ms"
    private const val REQUEST_CODE_BASE = 3100
    private const val LEGACY_REQUEST_CODE = 3001
    private const val FIRE_HOUR = 19 // 19:00 local — prime listening time
    private const val DAY_MILLIS: Long = 24L * 60 * 60 * 1000

    /** Idle days per stage, in firing order. Bit i of the fired-mask = stage i. */
    val STAGE_DAYS: List<Int> = listOf(2, 5, 10)

    private const val EXTRA_STAGE_DAYS = "stage_days"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun lastOpenMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_OPEN_MS, 0L)

    /** Stages already fired for the CURRENT idle stretch (0 if the
     *  stored mask belongs to an older last-open — i.e. sequence reset). */
    private fun stagesFiredMask(context: Context): Int {
        val p = prefs(context)
        return if (p.getLong(KEY_MASK_FOR_OPEN_MS, -1L) == lastOpenMs(context))
            p.getInt(KEY_STAGE_MASK, 0)
        else 0
    }

    private fun markStageFired(context: Context, stageIndex: Int) {
        val p = prefs(context)
        p.edit()
            .putInt(KEY_STAGE_MASK, stagesFiredMask(context) or (1 shl stageIndex))
            .putLong(KEY_MASK_FOR_OPEN_MS, lastOpenMs(context))
            .apply()
    }

    private fun eligible(context: Context): Boolean =
        RussiaNotifications.notificationsAllowed(context) &&
            RetentionRemoteSwitch.isEnabled(context)

    /**
     * Call on every app open: stamps the open time (resetting the
     * whole sequence — the stage mask no longer matches the new
     * last-open) and arms the next stage, or cancels if ineligible.
     */
    fun onAppOpen(context: Context) {
        prefs(context).edit()
            .putLong(KEY_LAST_OPEN_MS, System.currentTimeMillis())
            .apply()
        reschedule(context)
    }

    /** Re-evaluate eligibility without stamping a new open time (e.g.
     *  Remote Config just activated a new master-switch value). */
    fun refreshEligibility(context: Context) {
        reschedule(context)
    }

    /** Re-arm after reboot from the stored last-open time (no new stamp). */
    fun rescheduleFromStoredState(context: Context) {
        if (lastOpenMs(context) > 0L) reschedule(context)
    }

    private fun reschedule(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // One pending alarm at a time: cancel every stage's intent,
        // plus the legacy single-shot 7-day alarm an older build may
        // have left pending (its receiver class no longer exists).
        for (days in STAGE_DAYS) am.cancel(pendingIntent(context, days))
        am.cancel(legacyPendingIntent(context))
        if (!eligible(context)) return
        val lastOpen = lastOpenMs(context)
        if (lastOpen <= 0L) return
        val fired = stagesFiredMask(context)
        val nextIndex = STAGE_DAYS.indices.firstOrNull { fired and (1 shl it) == 0 } ?: return
        val stageDays = STAGE_DAYS[nextIndex]
        val trigger = fireMoment(lastOpen, stageDays, System.currentTimeMillis())
        try {
            // Inexact is fine for a win-back nudge and needs no
            // exact-alarm permission; allow-while-idle so Doze
            // doesn't swallow it.
            am.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, trigger, pendingIntent(context, stageDays)
            )
        } catch (e: SecurityException) {
            // Stay silent — a nudge is never worth a crash.
        }
    }

    /**
     * First 19:00 local on/after (lastOpen + stageDays); if that
     * moment is already past at arming time, roll to the next day's
     * 19:00 (same rule the old single nudge used).
     */
    private fun fireMoment(lastOpen: Long, stageDays: Int, now: Long): Long {
        val target = lastOpen + stageDays * DAY_MILLIS
        val cal = Calendar.getInstance().apply {
            timeInMillis = target
            set(Calendar.HOUR_OF_DAY, FIRE_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        while (cal.timeInMillis < target || cal.timeInMillis <= now) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /** Cancel every pending stage (master switch flipped off, etc.). */
    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (days in STAGE_DAYS) am.cancel(pendingIntent(context, days))
        am.cancel(legacyPendingIntent(context))
    }

    private fun pendingIntent(context: Context, stageDays: Int): PendingIntent {
        val intent = Intent(context, RetentionSeriesReceiver::class.java)
            .putExtra(EXTRA_STAGE_DAYS, stageDays)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE_BASE + stageDays, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun legacyPendingIntent(context: Context): PendingIntent {
        val intent = Intent().setComponent(
            ComponentName(context, "com.rs.russiaradio.notify.ReengagementNudgeReceiver")
        )
        return PendingIntent.getBroadcast(
            context, LEGACY_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Receiver entry point, kept here so the receiver class stays thin. */
    fun onStageAlarm(context: Context, stageDays: Int) {
        val lastOpen = lastOpenMs(context)
        if (lastOpen <= 0L) return
        val stageIndex = STAGE_DAYS.indexOf(stageDays)
        if (stageIndex < 0) return
        // The user came back after this alarm was armed: sequence
        // reset — whatever is armed for the new stretch handles it.
        if (System.currentTimeMillis() - lastOpen < stageDays * DAY_MILLIS - 60_000L) return
        // At most once per stage per idle stretch.
        if (stagesFiredMask(context) and (1 shl stageIndex) != 0) {
            reschedule(context)
            return
        }
        if (!eligible(context)) return

        markStageFired(context, stageIndex)
        // Copy resolved at fire time from Remote Config (defaults shipped).
        val (title, body) = RetentionRemoteSwitch.retentionCopy(context, stageDays)
        RussiaNotifications.show(
            context = context,
            channelId = RussiaNotifications.CHANNEL_REMINDERS,
            notificationId = RussiaNotifications.NUDGE_NOTIFICATION_ID,
            title = title,
            body = body
        )
        // Arm the next stage of the sequence (if any remain).
        reschedule(context)
    }
}

class RetentionSeriesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val stageDays = intent?.getIntExtra("stage_days", -1) ?: -1
        if (stageDays > 0) RetentionSeries.onStageAlarm(context, stageDays)
    }
}

/** Alarms don't survive a reboot: re-arm the series from stored state. */
class RetentionBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            RetentionSeries.rescheduleFromStoredState(context)
        }
    }
}
