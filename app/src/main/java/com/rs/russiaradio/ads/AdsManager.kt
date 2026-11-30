package com.rs.russiaradio.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.config.AppConfig
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob via the Google Mobile Ads SDK — all five Pashto FM formats.
 *
 * Policy discipline (learned on Sleep Fan, which was restricted before
 * for ads obscuring content): ads live only in fixed slots and at
 * natural breaks. The interstitial is ATTEMPTED at every natural
 * break — every station change, every full-player open, including
 * the session's first play — with NO in-app frequency control at
 * all: no timers, no intervals, no session caps (FLEET RULE,
 * Nabeel, 2026-11-24). Frequency is governed ONLY by the AdMob
 * console frequency cap on the unit (FM: 1 impression per user per
 * 5 minutes). The app just preloads (at SDK start, and again after
 * every show / dismiss / failure) and shows whenever a break finds
 * an ad loaded. Never for premium: every load and every show
 * consults [AdsGate] first — premium users and users in a rewarded
 * ad-free window never trigger a single ad call. (History: v3.0's
 * triggers were so narrow the owner never saw one interstitial on
 * his own phone; the in-app caps that followed were removed the
 * same day by the fleet rule above.)
 */
object AdsManager {

    // ---- app open discipline ----
    private const val APP_OPEN_AWAY_THRESHOLD_MS = 4L * 60L * 60L * 1000L // 4+ hours away
    private const val APP_OPEN_CACHE_MS = 4L * 60L * 60L * 1000L // loaded ads expire after 4h
    private const val FULL_SCREEN_QUIET_MS = 10_000L // no app-open right after another full-screen ad

    private val initialized = AtomicBoolean(false)
    @Volatile private var consentReady = false

    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var appOpen: AppOpenAd? = null
    private var appOpenLoadedAt = 0L

    // No interstitial session state at all — the fleet rule forbids
    // in-app frequency state. Break outcomes are Log.d'd (tag
    // "AdsManager") purely so QA can prove from logcat what happened
    // at each break.

    // Full-screen coordination: while any full-screen ad is up (or just
    // dismissed), the app-open controller stays quiet.
    @Volatile private var fullScreenShowing = false
    @Volatile private var lastFullScreenDismissedAt = 0L

    // App-open lifecycle state.
    private var currentActivity: WeakReference<Activity>? = null
    private var processStartedOnce = false
    private var lastBackgroundedAt = 0L
    private var pendingColdStartShow = false
    private var processStartAt = 0L

    /** UMP consent first, then SDK init, then preloads. Safe to call repeatedly. */
    fun init(activity: Activity) {
        registerActivityTracking(activity.application)
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()
        consentInfo.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                startSdk(activity)
            }
        }, {
            // Consent update failed: still try the SDK (it self-gates by region).
            startSdk(activity)
        })
    }

    private fun startSdk(activity: Activity) {
        if (!initialized.compareAndSet(false, true)) return
        consentReady = true
        val appContext = activity.applicationContext
        MobileAds.initialize(appContext) { initStatus ->
            // Mediation visibility (2026-11-26): one logcat line per
            // adapter (tag "AdsManager") so signup-time verification can
            // prove each partner initialized. Until the networks are
            // signed up + mapped in the AdMob console, only the AdMob
            // adapter reports READY and the rest are simply absent —
            // expected, not an error. See MEDIATION.md.
            initStatus.adapterStatusMap.forEach { (adapterClass, status) ->
                Log.d(
                    "AdsManager",
                    "adapter $adapterClass: ${status.initializationState} (${status.description})"
                )
            }
            if (AdsGate.isAdsEnabledNow(appContext)) {
                preloadInterstitial(appContext)
                preloadRewarded(appContext)
                preloadAppOpen(appContext)
            }
        }
    }

    /** Called when the gate flips back ON (rewarded window expired): resume loading. */
    fun onGateEnabled(context: Context) {
        if (!consentReady) return
        val appContext = context.applicationContext
        preloadInterstitial(appContext)
        preloadRewarded(appContext)
        preloadAppOpen(appContext)
    }

    private fun request() = AdRequest.Builder().build()

    // ================================================================
    // Interstitial — natural breaks only; frequency is console-capped
    // (AdMob unit setting), never capped in code (fleet rule).
    // ================================================================

    fun preloadInterstitial(context: Context) {
        if (interstitial != null || !consentReady) return
        if (!AdsGate.isAdsEnabledNow(context)) return
        InterstitialAd.load(context, AppConfig.interstitialUnit, request(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    RadioAnalytics.adLoaded("interstitial")
                    Log.d("AdsManager", "interstitial: loaded and ready for the next break")
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitial = null
                    Log.d("AdsManager", "interstitial: load failed (${error.code})")
                }
            })
    }

    /**
     * THE interstitial break (fleet rule, 2026-11-24): called on
     * every station change / full-player open, INCLUDING the first
     * play of a session. No in-app frequency control whatsoever —
     * the AdMob console cap on the unit decides how often a user
     * actually sees one. If no ad is loaded yet, the break simply
     * triggers a preload so the next break can show; that is the
     * only "skip" that exists, and it is logged, never silent.
     */
    fun onPlayerOpened(activity: Activity) {
        tryShowInterstitial(activity)
    }

    private fun tryShowInterstitial(activity: Activity) {
        if (!AdsGate.isAdsEnabledNow(activity)) {
            Log.d("AdsManager", "interstitial: break not attempted — ads gate off (premium / rewarded window)")
            return
        }
        if (fullScreenShowing) {
            Log.d("AdsManager", "interstitial: break not attempted — another full-screen ad is up")
            return
        }
        val ad = interstitial
        if (ad == null) {
            Log.d("AdsManager", "interstitial: break arrived with no ad loaded yet — preloading for the next break")
            preloadInterstitial(activity.applicationContext)
            return
        }
        interstitial = null
        Log.d("AdsManager", "interstitial: showing at station-change / player-open break")
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                fullScreenShowing = true
                RadioAnalytics.adShown("interstitial")
            }
            override fun onAdDismissedFullScreenContent() {
                fullScreenShowing = false
                lastFullScreenDismissedAt = System.currentTimeMillis()
                preloadInterstitial(activity.applicationContext)
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                fullScreenShowing = false
                preloadInterstitial(activity.applicationContext)
            }
        }
        ad.show(activity)
    }

    // ================================================================
    // Rewarded — "Listen ad-free for 1 hour"
    // ================================================================

    fun preloadRewarded(context: Context) {
        if (rewarded != null || !consentReady) return
        if (!AdsGate.isAdsEnabledNow(context)) return
        RewardedAd.load(context, AppConfig.rewardedUnit, request(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewarded = ad
                    RadioAnalytics.adLoaded("rewarded")
                }
                override fun onAdFailedToLoad(error: LoadAdError) { rewarded = null }
            })
    }

    fun isRewardedReady(): Boolean = rewarded != null

    /**
     * Shows the preloaded rewarded ad. A completed watch grants the
     * ad-free hour through [AdsGate] (which logs rewarded_unlock).
     * [onUnavailable] fires when nothing is loaded yet.
     */
    fun showRewarded(activity: Activity, onUnavailable: () -> Unit) {
        if (!AdsGate.isAdsEnabledNow(activity)) return
        val ad = rewarded
        if (ad == null) {
            preloadRewarded(activity.applicationContext)
            onUnavailable()
            return
        }
        rewarded = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                fullScreenShowing = true
                RadioAnalytics.adShown("rewarded")
                RadioAnalytics.rewardedWatch()
            }
            override fun onAdDismissedFullScreenContent() {
                fullScreenShowing = false
                lastFullScreenDismissedAt = System.currentTimeMillis()
                preloadRewarded(activity.applicationContext)
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                fullScreenShowing = false
                preloadRewarded(activity.applicationContext)
            }
        }
        ad.show(activity) {
            // Reward earned: 1 x "Premium Hour" = 60 minutes, all ads off.
            AdsGate.grantRewardedAdFree(activity.applicationContext)
        }
    }

    // ================================================================
    // App Open — cold start + return after 4+ hours away
    // ================================================================

    private fun preloadAppOpen(context: Context) {
        if (appOpen != null || !consentReady) return
        if (!AdsGate.isAdsEnabledNow(context)) return
        AppOpenAd.load(context, AppConfig.appOpenUnit, request(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpen = ad
                    appOpenLoadedAt = System.currentTimeMillis()
                    RadioAnalytics.adLoaded("app_open")
                    // A cold start that raced the load still gets its ad,
                    // but only if the app is still in its first moments.
                    if (pendingColdStartShow &&
                        System.currentTimeMillis() - processStartAt < 30_000L
                    ) {
                        pendingColdStartShow = false
                        currentActivity?.get()?.let { tryShowAppOpen(it) }
                    }
                }
                override fun onAdFailedToLoad(error: LoadAdError) { appOpen = null }
            })
    }

    private fun tryShowAppOpen(activity: Activity) {
        if (!AdsGate.isAdsEnabledNow(activity)) return
        if (fullScreenShowing) return
        if (System.currentTimeMillis() - lastFullScreenDismissedAt < FULL_SCREEN_QUIET_MS) return
        val ad = appOpen
        if (ad == null || System.currentTimeMillis() - appOpenLoadedAt > APP_OPEN_CACHE_MS) {
            appOpen = null
            preloadAppOpen(activity.applicationContext)
            return
        }
        appOpen = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                fullScreenShowing = true
                RadioAnalytics.adShown("app_open")
            }
            override fun onAdDismissedFullScreenContent() {
                fullScreenShowing = false
                lastFullScreenDismissedAt = System.currentTimeMillis()
                preloadAppOpen(activity.applicationContext)
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                fullScreenShowing = false
                preloadAppOpen(activity.applicationContext)
            }
        }
        ad.show(activity)
    }

    /**
     * Process-level foreground/background tracking (the standard AdMob
     * app-open pattern). Registered once, from the first [init] call.
     * Coming back from a full-screen ad or a system dialog does NOT move
     * the process through stop/start, and the 4-hour rule + the
     * post-dismiss quiet window suppress those returns regardless.
     */
    private val activityTrackingRegistered = AtomicBoolean(false)

    private fun registerActivityTracking(application: Application) {
        if (!activityTrackingRegistered.compareAndSet(false, true)) return
        processStartAt = System.currentTimeMillis()
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    currentActivity = WeakReference(activity)
                }
                override fun onActivityPaused(activity: Activity) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityDestroyed(activity: Activity) {
                    if (currentActivity?.get() === activity) currentActivity = null
                }
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            }
        )
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                val activity = currentActivity?.get() ?: return
                if (!processStartedOnce) {
                    // Cold start.
                    processStartedOnce = true
                    if (appOpen != null) tryShowAppOpen(activity)
                    else pendingColdStartShow = true
                } else if (System.currentTimeMillis() - lastBackgroundedAt >= APP_OPEN_AWAY_THRESHOLD_MS) {
                    // Back after 4+ hours away.
                    tryShowAppOpen(activity)
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                lastBackgroundedAt = System.currentTimeMillis()
                pendingColdStartShow = false
            }
        })
    }
}
