package com.rs.russiaradio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.rs.russiaradio.ads.AdsGate
import com.rs.russiaradio.ads.AdsManager
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.notify.FcmTopics
import com.rs.russiaradio.notify.RetentionSeries
import com.rs.russiaradio.player.ConnectionState
import com.rs.russiaradio.player.RadioService
import com.rs.russiaradio.ui.AppRoot
import com.rs.russiaradio.ui.theme.RussiaRadioTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Result is read live wherever it matters (RetentionSeries). */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v3.2 (his screenshot review of v3.1): the clock + status
        // icons rendered BLACK over the dark Home header. The app is
        // dark-themed on every screen, so force LIGHT (white) status
        // bar icons app-wide — SystemBarStyle.dark() + the insets
        // controller flag as belt-and-braces for OEM skins.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        // Analytics: one app_open per cold start (the SDK also collects
        // its own once Firebase is live; this keeps the debug mirror true).
        RadioAnalytics.appOpen()
        RadioAnalytics.recordOpen(this)

        // Ads: refresh the gate (a rewarded window may have expired while
        // away), then UMP consent -> SDK init -> preloads. AdsManager
        // self-guards on repeat calls and on the gate.
        AdsGate.refresh(this)
        AdsManager.init(this)

        // Retention series: stamp this open — an open resets all
        // stages and re-arms the day-2 stage of the 2/5/10 series.
        RetentionSeries.onAppOpen(this)

        observeFirstPlaybackForPermission()

        setContent {
            RussiaRadioTheme {
                AppRoot()
            }
        }
    }

    /**
     * POST_NOTIFICATIONS is asked exactly once, and only after the first
     * SUCCESSFUL station playback — the listener has just heard the app
     * work, which is the moment a notification ask makes sense. Never at
     * cold start, never twice (system settings remain the user's door).
     */
    private fun observeFirstPlaybackForPermission() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                RadioService.uiState.collect { state ->
                    if (state.connection == ConnectionState.PLAYING) {
                        // Same proven moment: join the FCM "all" topic
                        // (once) so server campaigns can reach this
                        // install, and ask the permission once.
                        FcmTopics.subscribeAllOnce(this@MainActivity)
                        maybeRequestNotificationPermission()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The rewarded ad-free window may have run out while the app sat
        // in the background — re-evaluate the gate so slots come back.
        AdsGate.refresh(this)
        // Re-check the entitlement (a purchase made elsewhere, a lapsed
        // sub) — no-op until a RevenueCat key exists.
        (application as RussiaRadioApp).premiumManager.refresh()
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = getSharedPreferences(PERMISSION_PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED, false)) return
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val PERMISSION_PREFS = "russia_permission_prefs"
        const val KEY_ASKED = "post_notifications_asked"
    }
}
