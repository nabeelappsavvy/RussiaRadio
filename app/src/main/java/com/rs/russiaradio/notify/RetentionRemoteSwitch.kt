package com.rs.russiaradio.notify

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.rs.russiaradio.BuildConfig
import com.rs.russiaradio.R

/**
 * Remote on/off switch + copy for the 3-stage retention series —
 * the exact pattern Sleep Fan proved with its NudgeRemoteSwitch.
 *
 * Backed by Firebase Remote Config (see
 * res/xml/remote_config_defaults.xml): master switch
 * [PARAM_RETENTION_ENABLED] (`retention_enabled`, Boolean, default
 * TRUE) plus per-stage copy parameters `retention_day<N>_title/body`.
 * The defaults ship inside the app, so with no network, no console
 * template, or no Firebase config at all, the series behaves exactly
 * as designed (fail-open to ON, shipped copy).
 *
 * Purpose: when a server-side retention plan takes over win-back
 * messaging, flipping this one console parameter to false silences
 * the local series fleet-wide — [RetentionSeries] checks it both
 * when arming an alarm and when firing, so a flip to OFF also
 * suppresses an alarm that is already pending. No app update needed.
 */
object RetentionRemoteSwitch {

    const val PARAM_RETENTION_ENABLED = "retention_enabled"

    /** Stage copy parameters (String), read at fire time — see [retentionCopy]. */
    private fun titleParam(stageDays: Int) = "retention_day${stageDays}_title"
    private fun bodyParam(stageDays: Int) = "retention_day${stageDays}_body"

    /** Shipped copy, identical to res/xml/remote_config_defaults.xml. Used
     *  when Firebase is absent or a parameter comes back blank. */
    private val DEFAULT_COPY: Map<Int, Pair<String, String>> = mapOf(
        2 to ("Скучаете по своему радио? 📻" to
            "Европа Плюс, Русское Радио, DFM и ещё 70+ станций — уже в эфире."),
        5 to ("Ваша любимая станция ждёт 🎶" to
            "Ваши избранные станции сохранены — возвращайтесь слушать."),
        10 to ("Ваше место всё ещё здесь 🌙" to
            "Все ваши станции на месте. Слушаем снова.")
    )

    /**
     * Copy for a retention stage, resolved NOW (fire time) from Remote
     * Config — a console edit reaches devices whose alarms were armed
     * days ago. Falls back to the shipped copy when Firebase is dark
     * or the parameter is blank.
     */
    fun retentionCopy(context: Context, stageDays: Int): Pair<String, String> {
        val fallback = DEFAULT_COPY[stageDays] ?: DEFAULT_COPY.getValue(5)
        val rc = config ?: try {
            if (FirebaseApp.getApps(context).isEmpty()) return fallback
            FirebaseRemoteConfig.getInstance().also {
                it.setDefaultsAsync(R.xml.remote_config_defaults)
                config = it
            }
        } catch (e: Exception) {
            return fallback
        }
        return try {
            val title = rc.getString(titleParam(stageDays))
            val body = rc.getString(bodyParam(stageDays))
            (title.ifBlank { fallback.first }) to (body.ifBlank { fallback.second })
        } catch (e: Exception) {
            fallback
        }
    }

    @Volatile
    private var config: FirebaseRemoteConfig? = null

    /**
     * Call once from Application.onCreate, after the Firebase init
     * attempt. Starts a throttled fetch + activate (12 h minimum
     * interval in release, unthrottled in debug). Safe no-op when
     * this build has no google-services.json (Firebase stays dark,
     * flag reads default).
     */
    fun init(context: Context) {
        val appContext = context.applicationContext
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) return
            val rc = FirebaseRemoteConfig.getInstance()
            val settings = FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(
                    if (BuildConfig.DEBUG) 0L else 12L * 60 * 60
                )
                .build()
            rc.setConfigSettingsAsync(settings)
            rc.setDefaultsAsync(R.xml.remote_config_defaults)
            config = rc
            rc.fetchAndActivate().addOnCompleteListener { task ->
                // A fresh value may have just flipped the switch OFF
                // while a stage alarm was already pending: re-evaluate
                // arming (refreshEligibility cancels when disabled).
                if (task.isSuccessful) {
                    RetentionSeries.refreshEligibility(appContext)
                }
            }
        } catch (e: Exception) {
            config = null // No Firebase in this build — flag stays default ON.
        }
    }

    /**
     * Current value of the switch. TRUE unless Remote Config has
     * fetched an explicit `false`. Never throws.
     */
    fun isEnabled(context: Context): Boolean {
        val rc = config ?: try {
            if (FirebaseApp.getApps(context).isEmpty()) return true
            FirebaseRemoteConfig.getInstance().also {
                it.setDefaultsAsync(R.xml.remote_config_defaults)
                config = it
            }
        } catch (e: Exception) {
            return true
        }
        return try {
            val value = rc.getValue(PARAM_RETENTION_ENABLED)
            // VALUE_SOURCE_STATIC = neither a fetched remote value nor
            // a registered default has landed yet. Remote Config would
            // read that as `false`; we must fail OPEN to the shipped
            // default.
            if (value.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC) true
            else value.asBoolean()
        } catch (e: Exception) {
            true
        }
    }
}
