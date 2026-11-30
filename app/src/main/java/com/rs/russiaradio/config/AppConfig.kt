package com.rs.russiaradio.config

import com.rs.russiaradio.BuildConfig

/**
 * All integration constants in one place (same pattern as Sleep Fan's
 * AppConfig). Debug builds ALWAYS use Google's official test ad units.
 *
 * RUSSIA v1.0 (2026-11-30): real AdMob app + units and the real
 * RevenueCat key flipped in (console prep 2026-11-30, see CONSOLE.md).
 * Release slots carry the real unit IDs; debug slots keep Google's
 * official TEST units so QA always sees ads fill. Interstitial cap
 * 1/5 min is set console-side in AdMob.
 */
object AppConfig {

    // ---- AdMob ----
    /** Real Russia AdMob app ID (ca-app-pub-8563560653288486~7367285203).
     *  Also in the manifest as APPLICATION_ID; both change together. */
    const val ADMOB_APP_ID = "ca-app-pub-8563560653288486~7367285203"

    // Release = real Russia units; debug = Google TEST units.
    private const val INTERSTITIAL_UNIT_RELEASE = "ca-app-pub-8563560653288486/8402707264"
    private const val INTERSTITIAL_UNIT_TEST = "ca-app-pub-3940256099942544/1033173712"

    private const val APP_OPEN_UNIT_RELEASE = "ca-app-pub-8563560653288486/4655033944"
    private const val APP_OPEN_UNIT_TEST = "ca-app-pub-3940256099942544/9257395921"

    private const val NATIVE_UNIT_RELEASE = "ca-app-pub-8563560653288486/5667577768"
    private const val NATIVE_UNIT_TEST = "ca-app-pub-3940256099942544/2247696110"

    private const val BANNER_UNIT_RELEASE = "ca-app-pub-8563560653288486/7496819707"
    private const val BANNER_UNIT_TEST = "ca-app-pub-3940256099942544/6300978111"

    /** Reward: 1 x "Premium Hour" (60 minutes with all ads off). */
    private const val REWARDED_UNIT_RELEASE = "ca-app-pub-8563560653288486/2090907797"
    private const val REWARDED_UNIT_TEST = "ca-app-pub-3940256099942544/5224354917"

    // ---- RevenueCat / Premium ----
    /**
     * RevenueCat public API key for the Russia Radio Android app
     * (RC app app987d85fd37, com.rs.russiaradio, project
     * projc51ffe9f). Wired 2026-11-30; see RC-KEY.md.
     */
    const val REVENUECAT_API_KEY = "goog_ombkQxgSUfTrcuBRRIRTufsqbTT"
    const val PREMIUM_ENTITLEMENT = "premium"
    const val PRODUCT_MONTHLY = "premium_monthly"
    const val PRODUCT_ANNUAL = "premium_annual"

    /** Fallback prices (the approved plans, same as Sleep Fan). All
     *  paywall TEXT around these prices resolves through PaywallStrings
     *  (device-language rule) — no language lives in this file. */
    const val FALLBACK_MONTHLY_PRICE = "$2.99"
    const val FALLBACK_ANNUAL_PRICE = "$19.99"

    // ---- AdMob mediation (adapters built in 2026-11-26; signups later) ----
    /**
     * Mediation partner IDs — ALL EMPTY until the network accounts are
     * created (signup pass happens with Nabeel; see MEDIATION.md).
     *
     * How bidding mediation actually turns on: the adapters are already
     * in the binary, and each network is activated from the AdMob
     * console — a mediation group mapping that carries these IDs
     * server-side. Nothing in the app reads these constants to decide
     * behaviour; they are the single in-repo record of what gets
     * entered in the console at signup (and the hook for any future
     * direct-init path). While a constant is empty, that network is
     * INACTIVE: it never bids, and the app runs AdMob-only exactly as
     * before — no crashes, no behaviour change.
     */
    const val MEDIATION_APPLOVIN_SDK_KEY = "" // AppLovin account SDK key
    const val MEDIATION_UNITY_GAME_ID = "" // Unity Ads Game ID (Android)
    const val MEDIATION_VUNGLE_APP_ID = "" // Liftoff Monetize (Vungle) App ID
    const val MEDIATION_META_APP_ID = "" // Meta Audience Network app / property ID
    const val MEDIATION_PANGLE_APP_ID = "" // Pangle App ID
    const val MEDIATION_MINTEGRAL_APP_ID = "" // Mintegral App ID
    const val MEDIATION_MINTEGRAL_APP_KEY = "" // Mintegral App Key

    /** True once at least one mediation partner ID has been filled in. */
    val mediationConfigured: Boolean
        get() = listOf(
            MEDIATION_APPLOVIN_SDK_KEY, MEDIATION_UNITY_GAME_ID,
            MEDIATION_VUNGLE_APP_ID, MEDIATION_META_APP_ID,
            MEDIATION_PANGLE_APP_ID, MEDIATION_MINTEGRAL_APP_ID
        ).any { it.isNotEmpty() }

    val interstitialUnit: String get() = if (BuildConfig.DEBUG) INTERSTITIAL_UNIT_TEST else INTERSTITIAL_UNIT_RELEASE
    val appOpenUnit: String get() = if (BuildConfig.DEBUG) APP_OPEN_UNIT_TEST else APP_OPEN_UNIT_RELEASE
    val nativeUnit: String get() = if (BuildConfig.DEBUG) NATIVE_UNIT_TEST else NATIVE_UNIT_RELEASE
    val bannerUnit: String get() = if (BuildConfig.DEBUG) BANNER_UNIT_TEST else BANNER_UNIT_RELEASE
    val rewardedUnit: String get() = if (BuildConfig.DEBUG) REWARDED_UNIT_TEST else REWARDED_UNIT_RELEASE
}
