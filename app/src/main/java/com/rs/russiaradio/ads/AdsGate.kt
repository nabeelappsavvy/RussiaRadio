package com.rs.russiaradio.ads

import android.content.Context
import com.rs.russiaradio.analytics.RadioAnalytics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * THE single ads switch for the whole app.
 *
 * Ads are ON only when both of these are false:
 *  - [premium] — the Premium entitlement. Today this is a local flag;
 *    the Premium pass drives it from RevenueCat (call [setPremium]).
 *  - a live rewarded ad-free window — watching a rewarded ad grants
 *    60 minutes with every format off ([grantRewardedAdFree]).
 *
 * Every format consults this gate before loading AND before showing:
 * when ads are off there are no loads, no banner slot is reserved in
 * the layout, and no interstitial / app-open can appear. UI observes
 * [adsEnabled] so slots appear/disappear the moment the state flips
 * (reward earned, premium bought, window expiring).
 */
object AdsGate {

    private const val PREFS = "russia_ads_gate"
    private const val KEY_PREMIUM = "premium_entitlement"
    private const val KEY_REWARDED_EXPIRY = "rewarded_adfree_expiry_ms"

    /** How long one rewarded watch keeps every ad off. */
    const val REWARDED_AD_FREE_MS = 60L * 60L * 1000L

    private val _adsEnabled = MutableStateFlow(true)
    val adsEnabled: StateFlow<Boolean> = _adsEnabled

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---- premium entitlement (RevenueCat will own this next pass) ----

    fun isPremium(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PREMIUM, false)

    fun setPremium(context: Context, premium: Boolean) {
        prefs(context).edit().putBoolean(KEY_PREMIUM, premium).apply()
        refresh(context)
    }

    // ---- rewarded ad-free window ----

    /** Epoch ms when the rewarded ad-free window ends; 0 when none was granted. */
    fun rewardedAdFreeExpiry(context: Context): Long =
        prefs(context).getLong(KEY_REWARDED_EXPIRY, 0L)

    fun rewardedAdFreeActive(context: Context): Boolean =
        rewardedAdFreeExpiry(context) > System.currentTimeMillis()

    /** Grant the rewarded hour: all formats off for [REWARDED_AD_FREE_MS]. */
    fun grantRewardedAdFree(context: Context) {
        val expiry = System.currentTimeMillis() + REWARDED_AD_FREE_MS
        prefs(context).edit().putLong(KEY_REWARDED_EXPIRY, expiry).apply()
        RadioAnalytics.rewardedUnlock(expiry)
        refresh(context)
    }

    // ---- the gate itself ----

    /** Live check (never cached) — the one show/load paths must call. */
    fun isAdsEnabledNow(context: Context): Boolean =
        !isPremium(context) && !rewardedAdFreeActive(context)

    /** Recompute the observable flow after any state change / resume / expiry. */
    fun refresh(context: Context) {
        _adsEnabled.value = isAdsEnabledNow(context)
    }
}
