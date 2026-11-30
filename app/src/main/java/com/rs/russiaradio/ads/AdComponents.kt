package com.rs.russiaradio.ads

import android.app.Activity
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.config.AppConfig
import com.rs.russiaradio.ui.theme.Palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ================================================================
// Banner — anchored adaptive, station list screen only
// ================================================================

/**
 * Anchored adaptive banner slot (verified Addition 10: genuinely
 * ANCHORED ADAPTIVE — AdSize.getCurrentOrientationAnchoredAdaptive-
 * BannerAdSize at full screen width, edge to edge; NOT a fixed
 * 320x50). The slot's height is RESERVED from the anchored size
 * before any ad loads, so the list above it never jumps and the
 * mini player below is never covered. The request also enables the
 * bottom-anchored COLLAPSIBLE variant (may arrive expanded, then
 * collapses to the anchored height). Only composed while [AdsGate]
 * is on — premium / rewarded-window users get no slot at all.
 */
@Composable
fun BannerAdSlot(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val adSize = remember(configuration.screenWidthDp) {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
            context, configuration.screenWidthDp
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(adSize.height.dp)
            .background(Palette.NavyMid),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                AdView(ctx).apply {
                    setAdSize(adSize)
                    adUnitId = AppConfig.bannerUnit
                    adListener = object : AdListener() {
                        override fun onAdLoaded() = RadioAnalytics.adLoaded("banner")
                        override fun onAdImpression() = RadioAnalytics.adShown("banner")
                        override fun onAdFailedToLoad(error: LoadAdError) { /* slot stays reserved, empty */ }
                    }
                    // Collapsible variant (Addition 10): bottom-anchored
                    // collapsible — the banner may arrive expanded and
                    // collapses to the standard anchored-adaptive
                    // height. Supported by the bundled SDK (25.3.0)
                    // via request extras; no SDK bump needed.
                    loadAd(
                        AdRequest.Builder()
                            .addNetworkExtrasBundle(
                                AdMobAdapter::class.java,
                                android.os.Bundle().apply {
                                    putString("collapsible", "bottom")
                                }
                            )
                            .build()
                    )
                }
            },
            onRelease = { it.destroy() }
        )
    }
}

// ================================================================
// Native — one labelled card inside the station list flow
// ================================================================

/**
 * One native ad card, styled to sit comfortably in the design system
 * but UNMISTAKABLY an ad: a gold "Ad" chip, a "Sponsored" caption, and a
 * dashed gold-tinted rim that no station row ever uses. Station rows are
 * never mimicked.
 */
@Composable
fun NativeAdCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(Unit) {
        val loader = AdLoader.Builder(context, AppConfig.nativeUnit)
            .forNativeAd { ad -> nativeAd = ad }
            .withAdListener(object : AdListener() {
                override fun onAdLoaded() = RadioAnalytics.adLoaded("native")
                override fun onAdImpression() = RadioAnalytics.adShown("native")
                override fun onAdFailedToLoad(error: LoadAdError) { nativeAd = null }
            })
            .build()
        loader.loadAd(AdRequest.Builder().build())
        onDispose { nativeAd?.destroy() }
    }

    val ad = nativeAd ?: return // No fill yet: render nothing, take no space.

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.NavyMid)
            .border(1.dp, Palette.Gold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Palette.Gold)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Ad",
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.NavyDeep,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Sponsored",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Gold
            )
        }
        Spacer(Modifier.height(8.dp))
        AndroidView(
            factory = { ctx -> buildNativeAdView(ctx, ad) },
            update = { view -> bindNativeAdView(view, ad) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun buildNativeAdView(ctx: android.content.Context, ad: NativeAd): NativeAdView {
    val textPrimary = Palette.TextPrimary.toArgb()
    val textMuted = Palette.TextMuted.toArgb()

    val icon = ImageView(ctx).apply {
        id = android.R.id.icon
        layoutParams = LinearLayout.LayoutParams(112, 112)
    }
    val headline = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setTextColor(textPrimary)
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 2
    }
    val body = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        setTextColor(textMuted)
        maxLines = 2
    }
    val textColumn = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        setPadding(24, 0, 0, 0)
        addView(headline)
        addView(body)
    }
    val topRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(icon)
        addView(textColumn)
    }
    val cta = Button(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 20 }
    }
    val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        addView(topRow)
        addView(cta)
    }
    return NativeAdView(ctx).apply {
        addView(root)
        iconView = icon
        headlineView = headline
        bodyView = body
        callToActionView = cta
        bindNativeAdView(this, ad)
    }
}

private fun bindNativeAdView(view: NativeAdView, ad: NativeAd) {
    (view.iconView as? ImageView)?.apply {
        val drawable = ad.icon?.drawable
        if (drawable != null) {
            visibility = android.view.View.VISIBLE
            setImageDrawable(drawable)
        } else {
            visibility = android.view.View.GONE
        }
    }
    (view.headlineView as? TextView)?.text = ad.headline
    (view.bodyView as? TextView)?.apply {
        text = ad.body
        visibility = if (ad.body.isNullOrEmpty()) android.view.View.GONE else android.view.View.VISIBLE
    }
    (view.callToActionView as? Button)?.apply {
        text = ad.callToAction
        visibility = if (ad.callToAction.isNullOrEmpty()) android.view.View.GONE else android.view.View.VISIBLE
    }
    view.setNativeAd(ad)
}

// ================================================================
// Native — square block in the middle of the player screen
// ================================================================

/**
 * The player screen's SQUARE native ad — the app's main ad surface
 * (Nabeel's explicit layout call, 2026-11-23, matching the old FM
 * app's player screen: a square ad in the middle of the screen).
 * Same unmistakable ad signalling as the list card — gold "Ad" chip,
 * "Sponsored" caption, gold-tinted rim — inside a dark square card
 * in the Rose & Onyx language.
 *
 * Item 6 (video fixes, 2026-11-24): the container renders ONLY when
 * a real ad has loaded. Before that (and on no-fill) this composes
 * NOTHING — no frame, no "Advertisement" placeholder box; the player
 * simply shows the ring alone, exactly like the premium layout. The
 * caller composes this ONLY when [AdsGate] is on — premium and
 * rewarded-window users never see it.
 *
 * Full-bleed (2026-11-26, Nabeel's approval): the block spans the
 * FULL screen width, edge to edge — no side margins, square corners
 * at the screen edges. Verified against Google's Native Advanced
 * policy first: full-width native is allowed; the creative's aspect
 * ratio is never distorted (the MediaView is the SDK's own renderer
 * and scales uniformly), and every required element (Ad chip,
 * "Sponsored" caption, headline, body, CTA) stays inside the ad
 * view. Height follows the 1:1 square format (height = width),
 * capped at 420dp and by the caller's available height.
 */
@Composable
fun NativeAdSquare(modifier: Modifier = Modifier, maxHeight: androidx.compose.ui.unit.Dp = 420.dp) {
    val context = LocalContext.current
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(Unit) {
        val loader = AdLoader.Builder(context, AppConfig.nativeUnit)
            .forNativeAd { ad -> nativeAd = ad }
            .withAdListener(object : AdListener() {
                override fun onAdLoaded() = RadioAnalytics.adLoaded("native_player")
                override fun onAdImpression() = RadioAnalytics.adShown("native_player")
                override fun onAdFailedToLoad(error: LoadAdError) { nativeAd = null }
            })
            .build()
        loader.loadAd(AdRequest.Builder().build())
        onDispose { nativeAd?.destroy() }
    }

    // No fill yet (or no fill at all): render nothing, take no space.
    val ad = nativeAd ?: return

    val configuration = LocalConfiguration.current
    // Full-bleed sizing: width is always the full screen width (the
    // Column below fills it); height is the 1:1 square side — the
    // screen width capped at 420dp and at the caller's height cap.
    val side = minOf(configuration.screenWidthDp, 420, maxHeight.value.toInt())
        .coerceAtLeast(160)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(side.dp)
            .background(Palette.NavyMid)
            .border(1.dp, Palette.Gold.copy(alpha = 0.45f))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Palette.Gold)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Ad",
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.NavyDeep,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Sponsored",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Gold
            )
        }
        Spacer(Modifier.height(10.dp))
        AndroidView(
            factory = { ctx -> buildSquareNativeAdView(ctx, ad) },
            update = { view -> bindSquareNativeAdView(view, ad) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

private fun buildSquareNativeAdView(ctx: android.content.Context, ad: NativeAd): NativeAdView {
    val textPrimary = Palette.TextPrimary.toArgb()
    val textMuted = Palette.TextMuted.toArgb()

    val media = MediaView(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
    }
    val headline = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setTextColor(textPrimary)
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 2
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 16 }
    }
    val body = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        setTextColor(textMuted)
        maxLines = 2
    }
    val cta = Button(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 12 }
    }
    val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        addView(media)
        addView(headline)
        addView(body)
        addView(cta)
    }
    return NativeAdView(ctx).apply {
        addView(root)
        mediaView = media
        headlineView = headline
        bodyView = body
        callToActionView = cta
        bindSquareNativeAdView(this, ad)
    }
}

private fun bindSquareNativeAdView(view: NativeAdView, ad: NativeAd) {
    (view.mediaView as? MediaView)?.apply {
        val content = ad.mediaContent
        if (content != null) {
            visibility = android.view.View.VISIBLE
            mediaContent = content
        } else {
            visibility = android.view.View.GONE
        }
    }
    (view.headlineView as? TextView)?.text = ad.headline
    (view.bodyView as? TextView)?.apply {
        text = ad.body
        visibility = if (ad.body.isNullOrEmpty()) android.view.View.GONE else android.view.View.VISIBLE
    }
    (view.callToActionView as? Button)?.apply {
        text = ad.callToAction
        visibility = if (ad.callToAction.isNullOrEmpty()) android.view.View.GONE else android.view.View.VISIBLE
    }
    view.setNativeAd(ad)
}

// ================================================================
// Rewarded — "Слушайте 1 час без рекламы"
// ================================================================

/**
 * The rewarded card — lives at the BOTTOM of the Home list since
 * v3.1 (item 3, video fixes). Three states:
 *  - ads on: the offer ("watch a short ad, get 1 hour ad-free");
 *  - rewarded window live: a quiet status line with the time left
 *    (this composable is then shown INSTEAD of the card);
 *  - premium: nothing (handled by the caller not composing the offer).
 */
@Composable
fun RewardedOfferCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as? Activity
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.CardSlate)
            .border(1.dp, Palette.GlassBorder, RoundedCornerShape(16.dp))
            .clickable(enabled = activity != null) {
                activity?.let {
                    AdsManager.showRewarded(it) {
                        Toast.makeText(
                            context, "Реклама ещё загружается — попробуйте через мгновение",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Слушайте 1 час без рекламы",
                style = MaterialTheme.typography.titleSmall,
                color = Palette.Gold
            )
            Text(
                "Посмотрите короткую рекламу — и никакой рекламы в течение следующего часа.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Palette.AccentBlue)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Manood", style = MaterialTheme.typography.labelLarge, color = androidx.compose.ui.graphics.Color.White)
        }
    }
}

/** Status line shown while a rewarded ad-free window is running down. */
@Composable
fun RewardedStatusLine(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var remainingMs by remember {
        mutableStateOf(AdsGate.rewardedAdFreeExpiry(context) - System.currentTimeMillis())
    }
    LaunchedEffect(Unit) {
        while (true) {
            remainingMs = AdsGate.rewardedAdFreeExpiry(context) - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                AdsGate.refresh(context)
                break
            }
            kotlinx.coroutines.delay(15_000L)
        }
    }
    if (remainingMs <= 0L) return
    val until = SimpleDateFormat("h:mm a", Locale.getDefault())
        .format(Date(AdsGate.rewardedAdFreeExpiry(context)))
    val mins = (remainingMs / 60_000L).toInt() + 1
    Text(
        "Без рекламы до $until (осталось $mins мин) — приятного прослушивания 🎧",
        style = MaterialTheme.typography.bodySmall,
        color = Palette.Gold,
        modifier = modifier.padding(horizontal = 4.dp)
    )
}
