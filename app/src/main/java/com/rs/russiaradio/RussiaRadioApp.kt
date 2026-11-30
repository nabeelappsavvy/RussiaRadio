package com.rs.russiaradio

import android.app.Application
import com.google.firebase.FirebaseApp
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.notify.RussiaNotifications
import com.rs.russiaradio.premium.PremiumManager

class RussiaRadioApp : Application() {

    /** Billing + entitlement (drives AdsGate). Same holder pattern as Sleep Fan. */
    lateinit var premiumManager: PremiumManager
        private set

    override fun onCreate() {
        super.onCreate()

        // Firebase is optional at build time: the google-services plugin
        // is only applied when app/google-services.json exists. When
        // present, FirebaseApp auto-initializes from resources; this
        // guarded call keeps the no-config build crash-free.
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            // No google-services config in this build — Analytics/FCM stay off.
        }
        // Analytics: no-ops until the FirebaseApp above exists
        // (i.e. until google-services.json lands in app/).
        RadioAnalytics.init(this)

        // Retention series' Remote Config switch + copy: starts the
        // throttled fetch; fails open to the shipped defaults when
        // Firebase is dark.
        com.rs.russiaradio.notify.RetentionRemoteSwitch.init(this)

        // Notification channels for FCM campaigns + the local nudge.
        RussiaNotifications.ensureChannels(this)

        // Billing: safe with no RevenueCat key (fallback mode — see
        // PremiumManager); also pushes the entitlement into AdsGate.
        premiumManager = PremiumManager(this)
        premiumManager.init()
    }
}
