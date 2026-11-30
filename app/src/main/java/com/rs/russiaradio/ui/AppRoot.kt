package com.rs.russiaradio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.rs.russiaradio.BuildConfig
import com.rs.russiaradio.RussiaRadioApp
import com.rs.russiaradio.R
import com.rs.russiaradio.ads.AdsGate
import com.rs.russiaradio.ads.AdsManager
import com.rs.russiaradio.ads.BannerAdSlot
import com.rs.russiaradio.ads.NativeAdCard
import com.rs.russiaradio.ads.NativeAdSquare
import com.rs.russiaradio.ads.RewardedOfferCard
import com.rs.russiaradio.ads.RewardedStatusLine
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.data.Station
import com.rs.russiaradio.feedback.FeedbackSender
import com.rs.russiaradio.player.ConnectionState
import com.rs.russiaradio.player.RadioUiState
import com.rs.russiaradio.premium.PaywallScreen
import com.rs.russiaradio.premium.Plan
import com.rs.russiaradio.premium.PlanOffer
import com.rs.russiaradio.premium.PurchaseResult
import com.rs.russiaradio.ui.theme.SunBand
import com.rs.russiaradio.ui.theme.Palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A listening session counts as a review-funnel "good moment" once
 *  the listener has actually listened this long (v3.2, fleet #17). */
private const val LISTEN_SESSION_MS = 10 * 60 * 1000L

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRoot(vm: RadioViewModel = viewModel()) {
    val sections by vm.sections.collectAsState()
    val playback by vm.playback.collectAsState()
    val favourites by vm.favourites.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    var query by remember { mutableStateOf("") }
    var playerOpen by remember { mutableStateOf(false) }

    // ---- ads (all formats hang off the single AdsGate) ----
    val context = LocalContext.current
    val activity = context as? Activity
    val adsEnabled by AdsGate.adsEnabled.collectAsState()
    val rewardedActive = !adsEnabled && AdsGate.rewardedAdFreeActive(context)

    // ---- premium ----
    val isPremium by vm.isPremium.collectAsState()
    val offers by vm.offers.collectAsState()
    val timerPresets by vm.timerPresets.collectAsState()
    val timerFade by vm.timerFade.collectAsState()
    val dataSaver by vm.dataSaver.collectAsState()
    val premiumManager = (context.applicationContext as RussiaRadioApp).premiumManager
    var paywallSource by remember { mutableStateOf<String?>(null) }
    var paywallOpenedAt by remember { mutableStateOf(0L) }
    var addStationOpen by remember { mutableStateOf(false) }

    // ---- review funnel (v3.2, fleet spec #17/#18) ----
    // Durable cadence store + card state, mirrored from Sleep Fan
    // v6.3. The card lives IN the Home list flow (never floating,
    // never mid-playback); the NO path opens the private feedback
    // form tagged source=review_prompt.
    val reviewStore = remember { ReviewPromptStore(context) }
    var showReviewCard by remember { mutableStateOf(false) }
    var goodMomentTick by remember { mutableIntStateOf(0) }
    var reviewFeedbackOpen by remember { mutableStateOf(false) }

    // Count distinct days of use (the cadence gate reads them).
    LaunchedEffect(Unit) {
        reviewStore.recordAppOpenDay(java.time.LocalDate.now().toEpochDay())
    }

    // A COMPLETED listening session = playback was actually playing
    // for 10+ minutes and then stopped/paused — a genuinely good
    // moment, banked for the next calm Home visit. Buffering and
    // reconnects don't end the session (the service keeps isPlaying
    // intent through them); a station switch keeps the clock too.
    LaunchedEffect(Unit) {
        var playStart = 0L
        var wasPlaying = false
        snapshotFlow {
            playback.connection == ConnectionState.PLAYING && playback.isPlaying
        }.collect { playing ->
            if (playing && !wasPlaying) {
                if (playStart == 0L) playStart = System.currentTimeMillis()
            } else if (!playing && wasPlaying) {
                if (playStart != 0L &&
                    System.currentTimeMillis() - playStart >= LISTEN_SESSION_MS
                ) {
                    reviewStore.recordCompletedSession()
                    goodMomentTick += 1
                }
                playStart = 0L
            }
            wasPlaying = playing
        }
    }

    // Stamp the paywall open time for the paywall_dismissed duration.
    LaunchedEffect(paywallSource) {
        if (paywallSource != null) paywallOpenedAt = System.currentTimeMillis()
    }

    // Show the card only in a calm moment — Home list visible, no
    // player, no paywall — and only when the cadence store's gate
    // (good moment + snooze ladder + yearly cap) says yes.
    LaunchedEffect(playerOpen, paywallSource, goodMomentTick) {
        if (!playerOpen && paywallSource == null && !showReviewCard &&
            reviewStore.shouldAsk(System.currentTimeMillis(), BuildConfig.VERSION_CODE)
        ) {
            reviewStore.recordAsk(System.currentTimeMillis(), BuildConfig.VERSION_CODE)
            RadioAnalytics.ratingPromptShown()
            showReviewCard = true
        }
    }

    fun toast(msg: String) =
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    /**
     * Station tap = play + go straight to the full player (Nabeel's
     * flow call, 2026-11-23 — the old FM app behaved this way, and the
     * player carries the square native ad, the app's main ad surface).
     * Playback starts immediately; the player shows the buffering state
     * on arrival. Tapping the already-playing station just re-opens
     * the player without restarting its stream.
     *
     * v3.1: every station tap also reports the interstitial break to
     * AdsManager (station change / player open). Per the fleet rule
     * (2026-11-24) the app attempts the interstitial at EVERY break
     * with no in-app frequency control — the AdMob console cap on
     * the unit (1 per user per 5 min) governs how often one actually
     * appears; AdsManager only checks the premium gate and whether
     * an ad is loaded. (v3.0's triggers were so narrow the owner
     * never saw a single interstitial.)
     */
    fun openPlayerFor(station: Station) {
        if (station.streamUrl != playback.currentPrimaryUrl || playback.currentUrl.isEmpty()) {
            vm.play(station)
        }
        playerOpen = true
        activity?.let { AdsManager.onPlayerOpened(it) }
    }

    fun planName(plan: Plan) = if (plan == Plan.ANNUAL) "annual" else "monthly"

    fun subscribe(offer: PlanOffer) {
        val act = activity ?: return
        RadioAnalytics.subscribeTap(planName(offer.plan))
        premiumManager.purchase(act, offer) { result, message ->
            RadioAnalytics.purchaseResult(result.name, planName(offer.plan))
            when (result) {
                PurchaseResult.SUCCESS -> {
                    paywallSource = null
                    toast("Premium активирован — приятного прослушивания 🎧")
                }
                PurchaseResult.CANCELLED -> Unit // silent: the user chose to stop
                else -> message?.let { toast(it) }
            }
        }
    }

    fun restore() {
        RadioAnalytics.restoreTap()
        premiumManager.restore { success, message ->
            if (success) {
                paywallSource = null
                toast("Premium восстановлен — с возвращением 🎧")
            } else {
                toast(message ?: "Walang nakitang nakaraang pagbili.")
            }
        }
    }

    // Gate lifecycle: when a rewarded window runs out while the app is
    // open, flip the gate back on and resume ad loading; when the gate
    // turns on (any reason), make sure preloads are running.
    LaunchedEffect(adsEnabled) {
        if (adsEnabled) {
            AdsManager.onGateEnabled(context)
        } else {
            val expiry = AdsGate.rewardedAdFreeExpiry(context)
            val wait = expiry - System.currentTimeMillis()
            if (wait > 0L) {
                kotlinx.coroutines.delay(wait + 500L)
                AdsGate.refresh(context)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
    ) {
        // Meander band behind the header — the theme's cultural
        // signature, drawn at whisper alpha (see Motif.kt).
        SunBand(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Item 1 (video fixes, 2026-11-24): the whole home
                // column starts BELOW the status bar — content never
                // touches or slides under the top bar. The background
                // glow in the root Box still bleeds to the top edge.
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { vm.refresh() },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 0.dp, bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // ---- header: title + search, FIRST list item ----
                    // Item 11 (video fixes, 2026-11-24): the header is
                    // part of the scroll now — it scrolls away with the
                    // page, nothing is sticky at the top of Home.
                    item(key = "home-header") {
                        Column(modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Item 12 (video fixes, 2026-11-24):
                                // Shorter in-app header — "Радио Россия FM Live"
                                // (the Play listing title is NOT touched):
                                // the title stands alone; the Greek
                                // greeting stays under it.
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Радио Россия FM Live",
                                        style = MaterialTheme.typography.headlineLarge
                                    )
                                    Text(
                                        "Привет",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Palette.TextMuted
                                    )
                                }
                                // Thin gold-outline Premium pill — the
                                // mockup's header treatment; gold is
                                // Premium's colour only.
                                if (!isPremium) {
                                    GoldPremiumPill(text = "Premium") { paywallSource = "list_header" }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            // Playbook §4: M3 filled-pill search bar —
                            // surface-step fill, no outline border, full
                            // radius, placeholder at Body L.
                            androidx.compose.material3.TextField(
                                value = query,
                                onValueChange = { query = it; vm.setQuery(it) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        "Искать станцию",
                                        color = Palette.TextMuted,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        painterResource(R.drawable.ic_search), contentDescription = null,
                                        tint = Palette.TextMuted, modifier = Modifier.size(20.dp)
                                    )
                                },
                                shape = RoundedCornerShape(50),
                                colors = androidx.compose.material3.TextFieldDefaults.colors(
                                    focusedTextColor = Palette.TextPrimary,
                                    unfocusedTextColor = Palette.TextPrimary,
                                    cursorColor = Palette.AccentBlue,
                                    focusedContainerColor = Palette.NavyMid,
                                    unfocusedContainerColor = Palette.NavyMid,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent
                                )
                            )
                            // Premium users get a quiet gold status line;
                            // the non-premium upsell lives in the header
                            // pill above.
                            if (isPremium) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Premium — без рекламы, всё открыто 🎧",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.Gold,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }

                    // Turkish flag ribbon: in the flow now, right under
                    // the header item — edges aligned with the list content.
                    item(key = "home-ribbon") {
                        Column {
                            Spacer(Modifier.height(2.dp))
                            FlagRibbon()
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                    // Review funnel card (v3.2, fleet #17/#18): IN-FLOW
                    // under the ribbon when the cadence gate opens —
                    // never floating over an ad or content, never
                    // shown while the player is up.
                    if (showReviewCard) {
                        item(key = "review-prompt") {
                            ReviewPromptCard(
                                onYesReview = {
                                    RadioAnalytics.ratingPromptAnswered("rated")
                                    val act = activity
                                    if (act != null) {
                                        ReviewFlow.launch(act) {
                                            reviewStore.recordReviewed()
                                            showReviewCard = false
                                        }
                                    } else {
                                        reviewStore.recordReviewed()
                                        showReviewCard = false
                                    }
                                },
                                onNo = {
                                    RadioAnalytics.ratingPromptAnswered("no")
                                    reviewStore.recordNo()
                                    showReviewCard = false
                                    reviewFeedbackOpen = true
                                },
                                onDismiss = {
                                    RadioAnalytics.ratingPromptAnswered("later")
                                    reviewStore.recordDismiss()
                                    showReviewCard = false
                                }
                            )
                        }
                    }
                    val results = sections.searchResults
                    // Native ad goes in the browse flow only (never in
                    // search results), right after the FIRST group.
                    val nativeAfter = when {
                        sections.favourites.isNotEmpty() -> "fav"
                        sections.recents.isNotEmpty() -> "recent"
                        sections.categoryGroups.isNotEmpty() -> "cat-0"
                        else -> null
                    }
                    if (results != null) {
                        // ---- search: one flat, cross-group result list ----
                        item(key = "search-head") {
                            SectionHeader(
                                title = if (results.isEmpty()) "Нет результатов"
                                else "${results.size} результатов",
                                subtitle = "Искать среди всех станций"
                            )
                        }
                        if (results.isEmpty()) {
                            item { EmptyNote("Ни одна станция не соответствует вашему запросу.") }
                        } else {
                            items(results, key = { "search-" + it.streamUrl }) { station ->
                                StationRow(station, playback, favourites, vm, Modifier.animateItem(), onPlay = { s -> openPlayerFor(s) })
                            }
                        }
                    } else {
                        // ---- pinned: Favourites ----
                        if (sections.favourites.isNotEmpty()) {
                            item(key = "fav-head") {
                                SectionHeader("Избранное", count = sections.favourites.size)
                            }
                            items(sections.favourites, key = { "fav-" + it.streamUrl }) { station ->
                                StationRow(station, playback, favourites, vm, Modifier.animateItem(), onPlay = { s -> openPlayerFor(s) })
                            }
                            if (adsEnabled && nativeAfter == "fav") {
                                item(key = "native-ad") { NativeAdCard(Modifier.animateItem()) }
                            }
                        }
                        // Owned-audience card (favourites-sync email
                        // capture — DATA-PLAN.md §4): renders only when
                        // the user has favourites and hasn't answered;
                        // never a dialog, never a gate.
                        item(key = "audience-card") {
                            AudienceCard(eligible = sections.favourites.isNotEmpty())
                        }
                        // ---- pinned: Recently Played ----
                        if (sections.recents.isNotEmpty()) {
                            item(key = "recent-head") {
                                SectionHeader("Недавно слушали", count = sections.recents.size)
                            }
                            items(sections.recents, key = { "recent-" + it.streamUrl }) { station ->
                                StationRow(station, playback, favourites, vm, Modifier.animateItem(), onPlay = { s -> openPlayerFor(s) })
                            }
                            if (adsEnabled && nativeAfter == "recent") {
                                item(key = "native-ad") { NativeAdCard(Modifier.animateItem()) }
                            }
                        }
                        // ---- pinned: My Stations (premium custom stations) ----
                        item(key = "mine-head") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 14.dp, bottom = 2.dp, start = 4.dp, end = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Мои станции", style = MaterialTheme.typography.titleLarge)
                                    // Playbook §6: one fact, one place —
                                    // when the section is empty the
                                    // EmptyNote below carries the single
                                    // explanatory line; the header does
                                    // not repeat it.
                                    if (sections.myStations.isNotEmpty()) {
                                        Text(
                                            "Добавлено станций: ${sections.myStations.size} ",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    if (isPremium) addStationOpen = true
                                    else paywallSource = "add_station"
                                }) {
                                    Icon(
                                        painterResource(R.drawable.ic_add),
                                        contentDescription = "Magdagdag ng Sariling Istasyon",
                                        tint = Palette.Gold,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                        if (sections.myStations.isEmpty()) {
                            item(key = "mine-empty") {
                                // Non-premium: the whole empty-state note
                                // is a paywall door, same as the "+" button.
                                if (isPremium) {
                                    EmptyNote("Нажмите +, чтобы добавить станцию по ссылке на поток.")
                                } else {
                                    EmptyNote(
                                        "Участники Premium могут добавлять сюда свои станции.",
                                        onClick = { paywallSource = "add_station" }
                                    )
                                }
                            }
                        } else {
                            items(sections.myStations, key = { "mine-" + it.streamUrl }) { station ->
                                StationRow(
                                    station, playback, favourites, vm,
                                    Modifier.animateItem(),
                                    onPlay = { s -> openPlayerFor(s) },
                                    onDelete = { vm.deleteCustomStation(station) }
                                )
                            }
                        }
                        // ---- DFM rail (Russia differentiator block 1):
                        // the state broadcaster's services as a
                        // first-class home rail, not buried in the list.
                        // Playbook treatment: flat rows/rails — the rail
                        // cards use the same StationLogo artwork tile.
                        if (sections.bomboRail.isNotEmpty()) {
                            item(key = "ert-head") {
                                RailHeader(
                                    title = "DFM",
                                    subtitle = "Танцевальная сеть: DFM, Дискач 90-х, Russian Dance и другие",
                                    accent = Palette.AccentBlue,
                                    topPadding = 24.dp
                                )
                            }
                            item(key = "trt-rail") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    items(sections.bomboRail, key = { "ert-" + it.streamUrl }) { station ->
                                        RailStationCard(station) { s2 -> openPlayerFor(s2) }
                                    }
                                }
                            }
                        }
                        // ---- Regional rail (differentiator block 2):
                        // Ukraine's local stations, headlined with their own
                        // gold-accented rail.
                        if (sections.provincialRail.isNotEmpty()) {
                            item(key = "laika-head") {
                                RailHeader(
                                    title = "Станции твоего города",
                                    subtitle = "Местные станции со всей России — ${sections.provincialRail.size} станций",
                                    accent = Palette.Gold,
                                    topPadding = 14.dp
                                )
                            }
                            item(key = "arabesk-rail") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    items(sections.provincialRail, key = { "laika-" + it.streamUrl }) { station ->
                                        RailStationCard(station) { s2 -> openPlayerFor(s2) }
                                    }
                                }
                            }
                        }
                        // ---- full catalogue, grouped by section ----
                        if (sections.categoryGroups.isNotEmpty()) {
                            item(key = "all-head") {
                                SectionHeader(
                                    "Все станции",
                                    count = sections.allCatalogue.size,
                                    topPadding = 24.dp
                                )
                            }
                            for ((groupIndex, group) in sections.categoryGroups.withIndex()) {
                                // Plain item, not sticky — Home is one
                                // continuous scroll, nothing pins to the
                                // top. Playbook §6: single-group sections
                                // get no group header.
                                if (sections.categoryGroups.size > 1) {
                                    item(key = "cat-group-" + group.title) {
                                        GroupHeader(group.title)
                                    }
                                }
                                items(group.stations, key = { "s-" + it.streamUrl }) { station ->
                                    StationRow(station, playback, favourites, vm, Modifier.animateItem(), onPlay = { s2 -> openPlayerFor(s2) })
                                }
                                if (adsEnabled && nativeAfter == "cat-0" && groupIndex == 0) {
                                    item(key = "native-ad") { NativeAdCard(Modifier.animateItem()) }
                                }
                            }
                        } else {
                            // Playbook §5: skeleton rows in the exact
                            // geometry of real rows while the catalogue
                            // loads — never a lone "Loading…" text line.
                            items(6, key = { "skeleton-cat-$it" }) {
                                SkeletonRow()
                            }
                        }
                        item(key = "footer-datasaver") {
                            DataSaverRow(
                                enabled = dataSaver,
                                onToggle = { vm.setDataSaver(it) }
                            )
                        }
                        item(key = "footer-version") {
                            VersionLine(
                                premiumManager = premiumManager,
                                onToast = { toast(it) }
                            )
                        }
                        // Item 3 (video fixes, 2026-11-24): the rewarded
                        // "Listen ad-free for 1 hour" card lives at the
                        // very BOTTOM of Home now, after every list —
                        // the feature stays, the top-of-screen promotion
                        // goes. Premium users see neither state.
                        if (adsEnabled) {
                            item(key = "rewarded-offer") {
                                RewardedOfferCard()
                            }
                        } else if (rewardedActive) {
                            item(key = "rewarded-status") {
                                RewardedStatusLine()
                            }
                        }
                    }
                }
            }

            // Bottom bar wrapper — banner + mini player.
            // Item 4 (video fixes, 2026-11-24): the wrapper's navy
            // background extends into the navigation-bar zone, but its
            // CONTENT is inset above the system navigation bar — the
            // mini player and its buttons never render behind the nav
            // bar again. When neither element is showing, the wrapper
            // is just the inset itself (no background), so the list's
            // last row still stops above the nav bar.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (adsEnabled || playback.currentUrl.isNotEmpty()) {
                            Modifier.background(Palette.NavyMid)
                        } else {
                            Modifier
                        }
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                // Banner — anchored adaptive, directly above the mini
                // player, station list screen only. The slot's height
                // is reserved by BannerAdSlot itself, so nothing ever
                // jumps or gets covered. Premium / rewarded-window
                // users get no slot at all.
                if (adsEnabled) {
                    BannerAdSlot()
                }

                // Mini player — glides in when a stream starts
                AnimatedVisibility(
                    visible = playback.currentUrl.isNotEmpty(),
                    enter = slideInVertically(
                        animationSpec = com.rs.russiaradio.ui.theme.MotionTokens.springSpec()
                    ) { it } + fadeIn(com.rs.russiaradio.ui.theme.MotionTokens.springSpec()),
                    exit = slideOutVertically(
                        animationSpec = com.rs.russiaradio.ui.theme.MotionTokens.springSpec()
                    ) { it } + fadeOut(com.rs.russiaradio.ui.theme.MotionTokens.springSpec())
                ) {
                    MiniPlayer(
                        playback = playback,
                        onToggle = { vm.togglePlayPause() },
                        onNext = { vm.next() },
                        onPrev = { vm.prev() },
                        onOpen = {
                            playerOpen = true
                            // Interstitial break (v3.1): re-opening the
                            // player from the mini player counts as a
                            // player open too — same fleet rule (attempt
                            // at every break, console cap governs).
                            activity?.let { AdsManager.onPlayerOpened(it) }
                        }
                    )
                }
            }
        }

        // Full player overlay — slides up fluidly, no hard cut
        AnimatedVisibility(
            visible = playerOpen && playback.currentUrl.isNotEmpty(),
            enter = slideInVertically(
                animationSpec = com.rs.russiaradio.ui.theme.MotionTokens.springSpec()
            ) { it } + fadeIn(com.rs.russiaradio.ui.theme.MotionTokens.springSpec()),
            exit = slideOutVertically(
                animationSpec = com.rs.russiaradio.ui.theme.MotionTokens.springSpec()
            ) { it } + fadeOut(com.rs.russiaradio.ui.theme.MotionTokens.springSpec()),
            modifier = Modifier.fillMaxSize()
        ) {
            PlayerScreen(
                playback = playback,
                logoDarkTile = (sections.allCatalogue + sections.favourites +
                    sections.recents + sections.myStations)
                    .firstOrNull { it.streamUrl == playback.currentPrimaryUrl }
                    ?.logoDarkTile ?: false,
                isFavourite = playback.currentPrimaryUrl in favourites,
                isPremium = isPremium,
                adsEnabled = adsEnabled,
                timerPresets = timerPresets,
                timerFade = timerFade,
                onToggleTimerFade = { vm.setTimerFade(it) },
                onRemoveTimerPreset = { vm.removeTimerPreset(it) },
                onToggleFavourite = {
                    // Rebuild a Station handle from the playing item for the toggle.
                    // Identity is the PRIMARY url — a mirror may be what is playing.
                    val s = Station(
                        name = playback.currentName,
                        streamUrl = playback.currentPrimaryUrl,
                        logo = playback.currentLogo
                    )
                    vm.toggleFavourite(s)
                },
                onToggle = { vm.togglePlayPause() },
                onNext = { vm.next() },
                onPrev = { vm.prev() },
                onSetTimer = { vm.setSleepTimer(it) },
                onCancelTimer = { vm.cancelSleepTimer() },
                onPremiumGate = { source -> paywallSource = source },
                onClose = { playerOpen = false }
            )
        }

        // Paywall — rendered inside a full-screen Dialog window. As a
        // plain overlay in the root Box, the home list's NativeAdCard
        // (an AndroidView) renders ABOVE the paywall and covers the
        // plan rows + subscribe CTA whenever a native ad is loaded —
        // verified on device (Poland vc2 / Greece vc1, fleet regression
        // QA round 1). A Dialog window always draws above the
        // activity's views, so no ad can bleed over it.
        if (paywallSource != null) {
            // §3 analytics: dismissal is idempotent — every exit path
            // (X, Back, dialog dismiss) funnels through dismissPaywall,
            // which fires paywall_dismissed exactly once. The open
            // timestamp is stamped when the source is set.
            var paywallDismissFired by remember(paywallSource) { mutableStateOf(false) }
            val dismissPaywall: () -> Unit = {
                if (!paywallDismissFired) {
                    paywallDismissFired = true
                    RadioAnalytics.paywallDismissed(
                        paywallSource!!,
                        (System.currentTimeMillis() - paywallOpenedAt) / 1000L
                    )
                    paywallSource = null
                }
            }
            androidx.compose.ui.window.Dialog(
                onDismissRequest = dismissPaywall,
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false
                )
            ) {
                PaywallScreen(
                    offers = offers,
                    source = paywallSource!!,
                    onDismiss = dismissPaywall,
                    onSubscribe = { subscribe(it) },
                    onRestore = { restore() }
                )
            }
        }

        // Review funnel NO path (v3.2): the private feedback form,
        // tagged source=review_prompt in Firestore — complaints come
        // to us, not to the public listing.
        if (reviewFeedbackOpen) {
            FeedbackScreen(
                source = FeedbackSender.SOURCE_REVIEW_PROMPT,
                onClose = { reviewFeedbackOpen = false }
            )
        }

        // Add-your-own-station dialog (premium)
        if (addStationOpen) {
            AddStationDialog(
                onDismiss = { addStationOpen = false },
                onAdd = { name, url ->
                    val error = vm.addCustomStation(name, url)
                    if (error == null) {
                        addStationOpen = false
                        toast("Станция добавлена к вашим станциям")
                    }
                    error
                }
            )
        }
    }
}

/**
 * Thin gold-outline premium pill — the ONLY gold in the app chrome
 * (Rose & Onyx rule: gold is Premium's colour, never decoration).
 * Used in the list header ("Premium") and the player ("Mag-Premium"),
 * exactly as in the approved mockups. The touch target is a full
 * 48dp tall even though the visual pill is slim.
 */
@Composable
private fun GoldPremiumPill(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clickable { onClick() }
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .border(1.dp, Palette.Gold, CircleShape)
                .padding(horizontal = 15.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = Palette.Gold
            )
        }
    }
}

/**
 * Data saver row (the ASO "low-data mode" claim, made
 * true): when ON, playback prefers each station's LOWEST-bitrate
 * endpoint (Station.orderedUrls data-saver order). A real saving where
 * a station's endpoints span bitrates, no change where they don't.
 * Free for everyone — a listening preference, not a premium perk.
 */
@Composable
private fun DataSaverRow(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.CardSlate)
            .border(1.dp, Palette.GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Tipid-Data", style = MaterialTheme.typography.titleSmall)
            Text(
                if (enabled) "Включено — каждая станция играет с самым низким битрейтом"
                else "Выключено — играет лучший поток",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextMuted
            )
        }
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
}

/**
 * About/version footer line. DEBUG builds only: tapping it 5 times
 * toggles the QA premium unlock (the Sleep Fan pattern) so the Mac
 * QA can exercise every premium feature. Release builds: a plain
 * version label, taps do nothing. (The old long-press theme cycler
 * was retired with the A/B/C candidate themes — Rose & Onyx is the
 * single release identity.)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VersionLine(
    premiumManager: com.rs.russiaradio.premium.PremiumManager,
    onToast: (String) -> Unit
) {
    var taps by remember { mutableStateOf(0) }
    Text(
        "Радио Россия FM Live · Версия ${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.TextMuted,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (BuildConfig.DEBUG) {
                        taps += 1
                        if (taps >= 5) {
                            taps = 0
                            premiumManager.toggleDebugOverride()
                            onToast(
                                if (premiumManager.debugOverride.value)
                                    "QA premium unlock ON (debug only)"
                                else "QA premium unlock OFF"
                            )
                        }
                    }
                }
            )
            .padding(vertical = 18.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

// ---------------------------------------------------------------- sections

@Composable
private fun SectionHeader(
    title: String,
    count: Int? = null,
    subtitle: String? = null,
    topPadding: Dp = 8.dp
) {
    Row(
        modifier = Modifier.padding(top = topPadding, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (count != null) CountChip(count)
    }
}

/**
 * Header for the two differentiator rails (Polskie Radio + Dance i Elektronika): an
 * accent bar in the rail's own colour, a bold title and a quiet subtitle.
 * The rails are horizontal scrollers — Greece's home signature.
 * Playbook §1: the subtitle is reading text — Body M, never below 14sp.
 */
@Composable
private fun RailHeader(
    title: String,
    subtitle: String,
    accent: Color,
    topPadding: Dp = 8.dp
) {
    Row(
        modifier = Modifier.padding(top = topPadding, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextMuted
            )
        }
    }
}

/** One station card inside a differentiator rail: big artwork + name. */
@Composable
private fun RailStationCard(station: Station, onPlay: (Station) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .clickable { onPlay(station) }
            .padding(vertical = 4.dp)
    ) {
        StationLogo(station, 76.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            station.name,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * Russian flag ribbon: the tricolour's three bands — white, blue,
 * red — drawn as three equal segments, 3dp tall, spanning the list
 * content width with softly rounded ends.
 */
@Composable
private fun FlagRibbon() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(2.dp))
            .height(3.dp)
    ) {
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFF5F7FA)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF2E6BDB)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFD52B1E)))
    }
}

/**
 * Country group header — a plain in-flow row since the v3.1 scroll fix
 * (nothing pins to the top of Home anymore). Playbook §4/§6: Title M
 * in the accent, no background band, and NO count chip — the count
 * renders exactly once per screen, on the section header. Callers
 * suppress this header entirely when the section has a single group
 * or the group title repeats the section title.
 */
@Composable
private fun GroupHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = Palette.AccentBlue
        )
    }
}

@Composable
private fun CountChip(count: Int) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Palette.PillSlate)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(count.toString(), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun EmptyNote(text: String, onClick: (() -> Unit)? = null) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.TextMuted,
        modifier = if (onClick != null) {
            // Full-width so the whole empty-state area is the tap target;
            // clickable sits outside the padding so the padding taps too.
            Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp)
        } else {
            Modifier.padding(16.dp)
        }
    )
}

// ---------------------------------------------------------------- rows

/**
 * Station row — Playbook §4 redesign (2026-11-26): FLAT, borderless,
 * 68dp tall; artwork 54dp radius 12; name at Title M (17 SemiBold);
 * second line ONLY for information the grouping doesn't already give
 * (Playbook §6 whitelist — the country is NEVER repeated under the
 * name; the only state line is "Unavailable right now"). Playing row
 * = flat accent-tinted surface + EQ bars, no shadow/glow/border.
 * Swipe right = favourite/unfavourite with an accent reveal and a
 * haptic tick (Playbook §5); the heart button stays for
 * discoverability and fires the same haptic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationRow(
    station: Station,
    playback: RadioUiState,
    favourites: Set<String>,
    vm: RadioViewModel,
    modifier: Modifier = Modifier,
    onPlay: (Station) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val isCurrent = playback.currentPrimaryUrl == station.streamUrl
    val isFailed = station.streamUrl in playback.failedUrls
    val isFav = station.streamUrl in favourites
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) {
                haptics.performHapticFeedback(
                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                )
                vm.toggleFavourite(station)
            }
            // Never actually dismiss — the row snaps back; the swipe
            // is a gesture shortcut, not a removal.
            false
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Palette.AccentBlue)
                    .padding(start = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    painterResource(
                        if (isFav) R.drawable.ic_heart else R.drawable.ic_heart_filled
                    ),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isCurrent) Palette.PlayingSurface else Palette.Background)
                .clickable { onPlay(station) }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StationLogo(station, 54.dp, corner = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    station.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isFailed) Palette.TextMuted else Palette.TextPrimary
                )
                // Playbook §6: the second line exists only for a
                // state the user can't otherwise see. Country, section
                // and bitrate are never row copy.
                if (isFailed) {
                    Text(
                        "сейчас недоступно",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.TextMuted,
                        maxLines = 1
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = "Удалить эту станцию",
                        tint = Palette.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(onClick = {
                haptics.performHapticFeedback(
                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                )
                vm.toggleFavourite(station)
            }) {
                Icon(
                    painterResource(if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                    contentDescription = if (isFav) "Удалить из избранного" else "Добавить в избранное",
                    tint = if (isFav) Palette.FlagRed else Palette.TextMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
            // Trailing transport slot: the playing row shows the
            // equalizer / spinner in place of the disc; every other
            // row shows the flat accent play disc. Tapping either the
            // row or the disc opens the full player.
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isCurrent && playback.connection == ConnectionState.PLAYING && playback.isPlaying ->
                        EqualizerBars()
                    isCurrent && (playback.connection == ConnectionState.BUFFERING ||
                        playback.connection == ConnectionState.RECONNECTING) ->
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Palette.AccentBlue,
                            strokeWidth = 2.dp
                        )
                    else -> PlayDisc { onPlay(station) }
                }
            }
        }
    }
}

/**
 * Skeleton loading row (Playbook §5) — the exact geometry of a real
 * station row (54dp artwork block + two line blocks) with a soft
 * alpha pulse, shown while the catalogue loads. Never a lone
 * "Loading…" text line.
 */
@Composable
private fun SkeletonRow() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(900, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "skeleton-alpha"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.PillSlate.copy(alpha = alpha))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Palette.PillSlate.copy(alpha = alpha))
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Palette.PillSlate.copy(alpha = alpha * 0.8f))
            )
        }
    }
}

/** The rose play disc at the right edge of a station row (mockup). */
@Composable
private fun PlayDisc(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Palette.AccentBlue)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_play),
            contentDescription = "I-play",
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun StationLogo(station: Station, size: Dp, corner: Dp = 12.dp) {
    // Artwork rule (2026-11-25): a station shows its VERIFIED logo or the
    // monogram — never a wrong image and never a blank tile. A logo URL
    // that fails to load falls back to the monogram, so a bad URL pushed
    // via the remote stations.json can never render empty.
    // Playbook §4: artwork is a rounded rect (12dp in rows, 8dp in the
    // mini player, 24dp on the player hero) — never a circle.
    var logoFailed by remember(station.logo) { mutableStateOf(false) }
    val showLogo = station.logo.isNotEmpty() && !logoFailed
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(
                if (showLogo) {
                    // White-on-transparent artwork (Best FM, Kral FM)
                    // ships with a dark tile so it stays visible.
                    if (station.logoDarkTile) Color(0xFF14181D) else Color.White
                } else Palette.PillSlate
            ),
        contentAlignment = Alignment.Center
    ) {
        if (showLogo) {
            AsyncImage(
                model = station.logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = { logoFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                stationInitials(station.name),
                style = MaterialTheme.typography.titleLarge,
                color = Palette.AccentBlue
            )
        }
    }
}

// ---------------------------------------------------------------- motion bits

/** Animated equalizer bars — the living "now playing" indicator. */
@Composable
fun EqualizerBars(
    modifier: Modifier = Modifier,
    color: Color = Palette.EqColor,
    maxHeight: Dp = 16.dp
) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val bases = listOf(0.55f, 0.95f, 0.7f, 0.85f)
    val durations = listOf(430, 570, 480, 620)
    Row(
        modifier = modifier.height(maxHeight),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        bases.forEachIndexed { i, base ->
            val fraction by transition.animateFloat(
                initialValue = base * 0.3f,
                targetValue = base,
                animationSpec = infiniteRepeatable(
                    tween(durations[i], easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "eq-bar-$i"
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

/** Slim shimmer line that sweeps while a stream is connecting. */
@Composable
private fun BufferingBar() {
    val transition = rememberInfiniteTransition(label = "buffering-bar")
    val slide by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            tween(1150, easing = LinearEasing),
            RepeatMode.Restart
        ),
        label = "buffering-slide"
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(Palette.PillSlate)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.35f)
                .fillMaxHeight()
                .offset { IntOffset((maxWidth.toPx() * slide).toInt(), 0) }
                .background(Palette.AccentBlue)
        )
    }
}

// ---------------------------------------------------------------- mini player

/**
 * Mini player — Playbook §4/§5: 64dp flat bar, artwork 48dp radius 8,
 * name at Title M + state line at Body M, exactly two transport
 * buttons (it's a remote, not a player). Gestures: tap OR swipe up
 * expands to the full player; swipe ←/→ = prev/next station; swipe
 * down does nothing (playback is never dismissed by accident).
 * Play/pause fires a haptic tick.
 */
@Composable
private fun MiniPlayer(
    playback: RadioUiState,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpen: () -> Unit
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth().background(Palette.NavyMid)) {
        if (playback.connection == ConnectionState.BUFFERING ||
            playback.connection == ConnectionState.RECONNECTING
        ) {
            BufferingBar()
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .pointerInput(Unit) {
                    var totalX = 0f
                    var totalY = 0f
                    detectDragGestures(
                        onDragStart = { totalX = 0f; totalY = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalX += dragAmount.x
                            totalY += dragAmount.y
                        },
                        onDragEnd = {
                            val threshold = 48.dp.toPx()
                            when {
                                totalY < -threshold && kotlin.math.abs(totalY) > kotlin.math.abs(totalX) ->
                                    onOpen()
                                totalX < -threshold -> onNext()
                                totalX > threshold -> onPrev()
                            }
                        }
                    )
                }
                .clickable { onOpen() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StationLogo(
                Station(
                    name = playback.currentName,
                    streamUrl = playback.currentPrimaryUrl,
                    logo = playback.currentLogo
                ),
                48.dp,
                corner = 8.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playback.currentName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    connectionLabel(playback),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (playback.connection == ConnectionState.FAILED) Palette.Danger else Palette.TextMuted,
                    maxLines = 1
                )
            }
            if (playback.connection == ConnectionState.PLAYING && playback.isPlaying) {
                EqualizerBars()
                Spacer(Modifier.width(8.dp))
            }
            IconButton(onClick = {
                haptics.performHapticFeedback(
                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                )
                onToggle()
            }) {
                Icon(
                    painterResource(if (playback.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = Palette.TextPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    painterResource(R.drawable.ic_next),
                    contentDescription = "Следующая станция",
                    tint = Palette.TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- add station

@Composable
private fun AddStationDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String) -> String?
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Magdagdag ng Sariling Istasyon") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Название станции") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    label = { Text("Ссылка на поток (http…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        error!!,
                        color = Palette.Danger,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { error = onAdd(name, url) }) { Text("Добавить станцию") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Kanselahin") }
        }
    )
}

// ---------------------------------------------------------------- full player

@Composable
private fun PlayerScreen(
    playback: RadioUiState,
    logoDarkTile: Boolean = false,
    isFavourite: Boolean,
    isPremium: Boolean,
    adsEnabled: Boolean,
    timerPresets: List<Int>,
    timerFade: Boolean,
    onToggleTimerFade: (Boolean) -> Unit,
    onRemoveTimerPreset: (Int) -> Unit,
    onToggleFavourite: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSetTimer: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onPremiumGate: (String) -> Unit,
    onClose: () -> Unit
) {
    // System Back closes the player overlay (same as the chevron)
    // instead of finishing the activity.
    BackHandler { onClose() }
    // Playbook §5: drag down anywhere on the stack dismisses to the
    // mini player — the drag follows the finger, and on release the
    // sheet either springs back or completes the close by the
    // halfway/velocity rule (140dp travel = commit).
    val dragScope = rememberCoroutineScope()
    val dragOffset = remember { androidx.compose.animation.core.Animatable(0f) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
            // Item 1 (video fixes, 2026-11-24): player content starts
            // below the status bar — the background still bleeds to
            // the top edge, nothing interactive touches the top bar.
            .windowInsetsPadding(WindowInsets.statusBars)
            .offset { IntOffset(0, dragOffset.value.roundToInt()) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        dragScope.launch {
                            if (dragOffset.value > 140.dp.toPx()) {
                                haptics.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                                )
                                onClose()
                            } else {
                                dragOffset.animateTo(
                                    0f,
                                    com.rs.russiaradio.ui.theme.MotionTokens.springSpec()
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        dragScope.launch {
                            dragOffset.animateTo(
                                0f,
                                com.rs.russiaradio.ui.theme.MotionTokens.springSpec()
                            )
                        }
                    },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        dragScope.launch {
                            dragOffset.snapTo((dragOffset.value + amount).coerceAtLeast(0f))
                        }
                    }
                )
            }
    ) {
        // ---- top strip: collapse chevron at top centre, gold
        // premium DIAMOND at the right (item 10, video fixes,
        // 2026-11-24 — the pill is gone; the diamond matches the
        // Sleep Fan premium mark) ----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Icon(
                    painterResource(R.drawable.ic_chevron_down),
                    contentDescription = "Закрыть плеер",
                    tint = Palette.TextPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
            if (!isPremium) {
                PremiumDiamondButton(
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) { onPremiumGate("player_menu") }
            }
        }

        // ---- header: big station name on the left, favourite
        // add/remove toggle on the right (old app layout).
        // Item 5 (video fixes, 2026-11-24): the "Сейчас играет…" label
        // and the Paused/status lines are GONE — station name plus a
        // LIVE badge while the stream is actually playing, nothing
        // else. ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playback.currentName,
                    // Playbook §1/§4: player name is Display 34 Bold,
                    // stepping down to Headline L for long names.
                    style = if (playback.currentName.length > 22) {
                        MaterialTheme.typography.headlineLarge
                    } else {
                        MaterialTheme.typography.displayLarge
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (playback.connection == ConnectionState.PLAYING && playback.isPlaying) {
                    Spacer(Modifier.height(8.dp))
                    LiveBadge()
                }
            }
            // Favourites are for stations — a local (file://) item has
            // no station identity to favourite. Playbook §4: ONE 48dp
            // icon button next to the name — no text label under the
            // icon; the heart state + accessibility label carry it.
            if (!playback.currentPrimaryUrl.startsWith("file:")) {
                IconButton(onClick = {
                    haptics.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                    )
                    onToggleFavourite()
                }) {
                    Icon(
                        painterResource(
                            if (isFavourite) R.drawable.ic_heart_filled else R.drawable.ic_heart
                        ),
                        contentDescription = if (isFavourite) "Удалить из избранного" else "Добавить в избранное",
                        tint = if (isFavourite) Palette.FlagRed else Palette.TextMuted,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        // ---- centre of the screen (Playbook §4): the ARTWORK is
        // the hero — a square tile at min(screenWidth − 48dp, 340dp),
        // radius 24, top-aligned in the stack (no dead void). Below
        // it, for free listeners, the SQUARE native ad (the app's
        // main ad surface, full-bleed per the 2026-11-26 ruling) in
        // the same column — the artwork never shrinks below 200dp to
        // make room; on short screens the column scrolls. Premium /
        // ad-free-window listeners get the artwork alone. ----
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                // No horizontal padding: the square ad below is
                // full-bleed (edge to edge, 2026-11-26). The artwork
                // centres itself, so it is unaffected.
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val centreHeight = maxHeight
            val heroSize = minOf(
                maxWidth - 48.dp,
                340.dp,
                if (adsEnabled) (centreHeight - 360.dp).coerceAtLeast(200.dp) else centreHeight
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                PlayerHero(
                    name = playback.currentName,
                    logo = playback.currentLogo,
                    logoDarkTile = logoDarkTile,
                    isPlaying = playback.isPlaying &&
                        playback.connection == ConnectionState.PLAYING,
                    size = heroSize
                )
                if (adsEnabled) {
                    Spacer(Modifier.height(12.dp))
                    NativeAdSquare(
                        maxHeight = (centreHeight - heroSize - 34.dp).coerceIn(150.dp, 420.dp)
                    )
                }
            }
        }

        // ---- sleep timer (premium) ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Item 8 (video fixes, 2026-11-24): the sleep timer is a
            // PREMIUM feature, full stop. Premium gets the header,
            // preset chips and the fade-out toggle; a timer already
            // running shows its countdown + cancel to whoever set it;
            // free users see NO sleep-timer UI at all, and the yellow
            // "Pro timer…" upsell line is gone for everyone.
            if (playback.timerRemainingMs > 0L) {
                Spacer(Modifier.height(20.dp))
                SleepTimerHeader()
                Spacer(Modifier.height(10.dp))
                val mins = (playback.timerRemainingMs / 60_000L).toInt()
                val secs = ((playback.timerRemainingMs % 60_000L) / 1_000L).toInt()
                Text(
                    "Автовыключение через ${mins}:${secs.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.AccentBlue
                )
                Spacer(Modifier.height(8.dp))
                TimerChip("Отменить таймер", selected = false) { onCancelTimer() }
                Spacer(Modifier.height(14.dp))
            } else if (isPremium) {
                Spacer(Modifier.height(20.dp))
                SleepTimerHeader()
                Spacer(Modifier.height(10.dp))
                // Pro timer: saved presets (long-press removes one), the
                // fade-out toggle, and a custom length that saves itself as
                // a preset when used.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    timerPresets.take(4).forEach { preset ->
                        TimerChip(
                            "$preset min", selected = false,
                            onLongClick = { onRemoveTimerPreset(preset) }
                        ) { onSetTimer(preset) }
                    }
                }
                if (timerPresets.size > 4) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        timerPresets.drop(4).take(4).forEach { preset ->
                            TimerChip(
                                "$preset min", selected = false,
                                onLongClick = { onRemoveTimerPreset(preset) }
                            ) { onSetTimer(preset) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimerChip(
                        if (timerFade) "Затухание: включено" else "Затухание: выключено",
                        selected = timerFade
                    ) { onToggleTimerFade(!timerFade) }
                    CustomTimerChip { onSetTimer(it) }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Удерживайте, чтобы удалить пресет · своё время сохраняется как пресет",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted
                )
                Spacer(Modifier.height(14.dp))
            }
        }

        // ---- bottom transport (Playbook §4): centred prev /
        // play-pause / next on the flat ground — NO full-width accent
        // bar. Play-pause is a 72dp flat accent disc with a 32dp
        // white glyph; prev/next are 56dp targets. Buttons stay inset
        // ABOVE the system navigation bar (item 9, video fixes,
        // 2026-11-24). Play/pause fires a haptic tick. ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(onClick = onPrev, modifier = Modifier.size(56.dp)) {
                Icon(
                    painterResource(R.drawable.ic_prev), contentDescription = "Предыдущая станция",
                    tint = Palette.TextPrimary, modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.width(24.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Palette.AccentBlue)
                    .clickable {
                        haptics.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                        )
                        onToggle()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(if (playback.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.width(24.dp))
            IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                Icon(
                    painterResource(R.drawable.ic_next), contentDescription = "Следующая станция",
                    tint = Palette.TextPrimary, modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

/**
 * Player hero (Playbook §4, 2026-11-26): the artwork IS the screen —
 * a square tile at min(screenWidth − 48dp, 340dp), radius 24, the
 * station's logo or monogram on the app's flat identity tile. This
 * replaces the old 104dp glowing ring centred in a black void.
 * Same artwork rule as the rows: verified logo or monogram; a failed
 * load falls back to the monogram. Equalizer beneath while playing.
 */
@Composable
private fun PlayerHero(
    name: String,
    logo: String,
    isPlaying: Boolean,
    size: Dp,
    logoDarkTile: Boolean = false
) {
    var heroLogoFailed by remember(logo) { mutableStateOf(false) }
    val showLogo = logo.isNotEmpty() && !heroLogoFailed
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    if (showLogo) {
                        if (logoDarkTile) Color(0xFF14181D) else Color.White
                    } else Palette.SurfaceHigh
                ),
            contentAlignment = Alignment.Center
        ) {
            if (showLogo) {
                AsyncImage(
                    model = logo,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    onError = { heroLogoFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    stationInitials(name),
                    style = MaterialTheme.typography.displayLarge,
                    color = Palette.AccentBlue
                )
            }
        }
        // Equalizer beneath the artwork while the music plays.
        Box(
            modifier = Modifier.height(22.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isPlaying) EqualizerBars(maxHeight = 16.dp)
        }
    }
}

/** Two-letter monogram for the ring centre ("Ariana FM" -> "AF"). */
private fun stationInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "FM"
    val first = words[0].firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    val second = words.getOrNull(1)?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    return listOfNotNull(first, second).joinToString("").ifEmpty { "FM" }
}

/**
 * The player's LIVE badge (item 5, video fixes, 2026-11-24): the only
 * status shown under the station name — a small flat chip, visible
 * only while the stream is actually playing. (The old multi-state
 * status line — Buffering / Paused / Reconnecting text — is gone per
 * the video review; the mini player still carries the state label.)
 */
@Composable
private fun LiveBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Palette.Danger)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "● LIVE",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Sleep-timer section header (icon + label) — premium surface only. */
@Composable
private fun SleepTimerHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(R.drawable.ic_timer), contentDescription = null,
            tint = Palette.TextMuted, modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text("Sleep Timer", style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
    }
}

/**
 * Item 10 (video fixes, 2026-11-24): the player's premium entry is a
 * gold DIAMOND button now, not the "Mag-Premium" pill — the same flat
 * gold gem mark Sleep Fan uses (drawn, no emoji, no gradient). Full
 * 48dp touch target; the visible ring is slim.
 */
@Composable
private fun PremiumDiamondButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .border(1.dp, Palette.Gold, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            GemGlyph(modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Flat gold gem — ported from Sleep Fan's Gold.kt (the premium mark
 * across the owner's apps). Facet lines in deep gold so the stone
 * reads cut; flat colours only, no gradient, no glow.
 */
@Composable
private fun GemGlyph(modifier: Modifier = Modifier) {
    val gold = Palette.Gold
    val goldDeep = Color(0xFFA88434)
    val goldLight = Color(0xFFF0D48A)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gem = Path().apply {
            moveTo(w * 0.22f, h * 0.16f)
            lineTo(w * 0.78f, h * 0.16f)
            lineTo(w * 0.96f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.92f)
            lineTo(w * 0.04f, h * 0.44f)
            close()
        }
        drawPath(gem, color = gold)
        val facet = goldDeep.copy(alpha = 0.75f)
        val sw = w * 0.035f
        drawLine(facet, Offset(w * 0.04f, h * 0.44f), Offset(w * 0.96f, h * 0.44f), strokeWidth = sw)
        drawLine(facet, Offset(w * 0.22f, h * 0.16f), Offset(w * 0.38f, h * 0.44f), strokeWidth = sw)
        drawLine(facet, Offset(w * 0.78f, h * 0.16f), Offset(w * 0.62f, h * 0.44f), strokeWidth = sw)
        drawLine(facet, Offset(w * 0.38f, h * 0.44f), Offset(w * 0.50f, h * 0.92f), strokeWidth = sw)
        drawLine(facet, Offset(w * 0.62f, h * 0.44f), Offset(w * 0.50f, h * 0.92f), strokeWidth = sw)
        drawLine(
            goldLight.copy(alpha = 0.9f),
            Offset(w * 0.30f, h * 0.28f),
            Offset(w * 0.52f, h * 0.28f),
            strokeWidth = sw
        )
    }
}

/** Premium custom timer length: − 15 + stepper, tap the value to start. */
@Composable
private fun CustomTimerChip(onStart: (Int) -> Unit) {
    var minutes by remember { mutableStateOf(45) }
    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Palette.PillSlate)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { minutes = (minutes - 15).coerceAtLeast(15) }, modifier = Modifier.size(40.dp)) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "$minutes min",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .clickable { onStart(minutes) }
                .padding(horizontal = 4.dp, vertical = 10.dp)
        )
        IconButton(onClick = { minutes = (minutes + 15).coerceAtMost(240) }, modifier = Modifier.size(40.dp)) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimerChip(
    label: String,
    selected: Boolean,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (selected) Palette.AccentBlue else Palette.PillSlate)
            .combinedClickable(
                onClick = {
                    // Playbook §5: haptic tick on timer set.
                    haptics.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                    )
                    onClick()
                },
                onLongClick = onLongClick
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

private fun connectionLabel(playback: RadioUiState): String = when (playback.connection) {
    ConnectionState.BUFFERING -> "Kumokonekta…"
    ConnectionState.RECONNECTING -> "Повторное подключение (попытка ${playback.retryAttempt})…"
    ConnectionState.PLAYING -> "Live"
    ConnectionState.PAUSED -> "Naka-pause"
    ConnectionState.FAILED -> "Станция не отвечает"
    ConnectionState.IDLE -> ""
}
