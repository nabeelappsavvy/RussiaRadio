package com.rs.russiaradio.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rs.russiaradio.MainActivity
import com.rs.russiaradio.R
import com.rs.russiaradio.RussiaRadioApp
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.data.CustomStationStore
import com.rs.russiaradio.data.Station
import com.rs.russiaradio.data.StationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Visible connection state — the UI never has to guess, and the stream never dies silently. */
enum class ConnectionState { IDLE, BUFFERING, PLAYING, PAUSED, RECONNECTING, FAILED }

/** Immutable snapshot the UI renders from. */
data class RadioUiState(
    val currentName: String = "",
    val currentLogo: String = "",
    /** The URL actually playing (a mirror after failover). */
    val currentUrl: String = "",
    /** The station's primary URL — its identity for favourites and the failed set. */
    val currentPrimaryUrl: String = "",
    val connection: ConnectionState = ConnectionState.IDLE,
    val isPlaying: Boolean = false,
    val retryAttempt: Int = 0,
    val timerRemainingMs: Long = 0L,
    val failedUrls: Set<String> = emptySet()
)

private data class QueueItem(
    val name: String,
    /** The station's primary URL — its stable identity (favourites, failed set). */
    val primaryUrl: String,
    /** Primary first, then every verified mirror from stations.json, in failover order. */
    val urls: List<String>,
    val logo: String,
    /** Station language from stations.json — analytics only. */
    val language: String = "urdu"
) {
    /** The URL currently in use for this station (the primary, or a mirror after failover). */
    var activeUrl: String = urls.first()
}

/**
 * Foreground media-session service whose whole job is that THE STREAM MUST
 * NOT CUT OFF. Layers of defence:
 *
 *  1. Generous buffering — 30 s minimum / 120 s maximum buffer, so brief
 *     network hiccups are absorbed before the listener hears anything.
 *  2. Patient HTTP — 15 s connect/read timeouts, cross-protocol redirects.
 *  3. Auto-reconnect — on any player error while the user wants playback,
 *     retry the same station with exponential backoff (2s, 4s, 8s, 16s, 30s),
 *     showing "Reconnecting (try N)…" instead of going silent.
 *  4. Stall watchdog — if the player sits in BUFFERING for 20 s, force a
 *     reconnect cycle (some servers hang without ever erroring).
 *  5. Mirror failover — when the working URL exhausts its retries, the
 *     station's backup URLs (stations.json `mirrors`) are tried in order
 *     under the same "Reconnecting…" state. A mirror that plays becomes
 *     the station's working URL for the rest of the session.
 *  6. Retry-then-skip — only when EVERY URL of a station is dead is the
 *     station marked failed for this session and playback auto-advances
 *     to the next station in the queue; failed stations are greyed out.
 *  7. Audio focus + becoming-noisy handled by the player; WAKE_MODE_NETWORK
 *     keeps the stream fed with the screen off.
 */
class RadioService : MediaLibraryService() {

    private var session: MediaLibrarySession? = null

    // ---- Android Auto browse catalogue (v1.1) ----
    // Loaded synchronously from the bundled/cached snapshot in onCreate so
    // the car browse tree is available the moment a controller connects.
    // The same Station objects the phone UI plays are served to the car;
    // play-from-browse expands to the station's section queue and runs
    // through the identical failover brain (see libraryCallback).
    private lateinit var stationRepo: StationRepository
    private lateinit var customStore: CustomStationStore

    private fun catalogueStations(): List<Station> =
        (stationRepo.stations.value + customStore.stations.value)
            .distinctBy { it.streamUrl }

    /** ASCII-folded slug for a category name — stable media IDs for the
     *  Android Auto browse tree ("Bombo Radyo" -> "ert"). */
    private fun categorySlug(category: String): String {
        var folded = category.lowercase()
            // Turkish diacritics (fleet template heritage).
            .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i')
            .replace('ö', 'o').replace('ş', 's').replace('ü', 'u')
            // Polish diacritics.
            .replace('ą', 'a').replace('ć', 'c').replace('ę', 'e')
            .replace('ł', 'l').replace('ń', 'n').replace('ó', 'o')
            .replace('ś', 's').replace('ź', 'z').replace('ż', 'z')
        // Greek: strip the tonos, then transliterate so section ids
        // stay stable ASCII (Polskie Radio -> "ert", Dance i Elektronika ->
        // "laika-entexna", Religijne -> "thriskeftika").
        folded = folded
            .replace('ά', 'α').replace('έ', 'ε').replace('ή', 'η')
            .replace('ί', 'ι').replace('ό', 'ο').replace('ύ', 'υ')
            .replace('ώ', 'ω').replace('ϊ', 'ι').replace('ϋ', 'υ')
            .replace("θ", "th").replace("χ", "ch").replace("ψ", "ps")
            .replace('α', 'a').replace('β', 'v').replace('γ', 'g')
            .replace('δ', 'd').replace('ε', 'e').replace('ζ', 'z')
            .replace('η', 'i').replace('ι', 'i').replace('κ', 'k')
            .replace('λ', 'l').replace('μ', 'm').replace('ν', 'n')
            .replace('ξ', 'x').replace('ο', 'o').replace('π', 'p')
            .replace('ρ', 'r').replace('σ', 's').replace('ς', 's')
            .replace('τ', 't').replace('υ', 'y').replace('φ', 'f')
            .replace('ω', 'o')
        return folded.replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }

    private fun sectionIdForCategory(category: String): String =
        SECTION_PREFIX + categorySlug(category)

    /** (sectionId, category) pairs for every section present in the catalogue. */
    private fun autoSections(): List<Pair<String, String>> {
        val present = catalogueStations().map { it.category }.toSet()
        return Station.CATEGORIES.filter { it in present }
            .map { sectionIdForCategory(it) to it }
    }

    private fun sectionStations(sectionId: String): List<Station> {
        val all = catalogueStations()
        return when {
            sectionId == SECTION_FAVOURITES -> {
                val favs = stationRepo.favourites.value
                all.filter { it.streamUrl in favs }
            }
            sectionId.startsWith(SECTION_PREFIX) -> {
                val cat = autoSections().firstOrNull { it.first == sectionId }?.second
                if (cat != null) all.filter { it.category == cat } else all
            }
            else -> all
        }
    }

    private fun sectionIdFor(station: Station): String = when {
        station.streamUrl in stationRepo.favourites.value &&
            station.category == Station.CATEGORY_CUSTOM -> SECTION_FAVOURITES
        else -> sectionIdForCategory(station.category)
    }

    private fun browsableItem(mediaId: String, title: String, subtitle: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setArtist("Радио Россия FM Live")
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

    private fun libraryItemFor(station: Station): MediaItem =
        MediaItem.Builder()
            .setMediaId(station.streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setSubtitle(
                        when (station.category) {
                            Station.CATEGORY_CUSTOM -> "Мои станции"
                            else -> station.category
                        }
                    )
                    .setArtist("Радио Россия FM Live")
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .apply { if (station.logo.isNotEmpty()) setArtworkUri(Uri.parse(station.logo)) }
                    .build()
            )
            .build()

    /**
     * Build the internal failover queue from [stations] exactly as the
     * phone path does: preferred start URL per station honours the
     * Data Saver preference and the premium quality order
     * (Station.orderedUrls), proven session mirrors win, and `this.urls`
     * qualification from the v1.0 fix is preserved.
     */
    private fun buildQueueFromStations(stations: List<Station>) {
        val dataSaver = getSharedPreferences("russia_radio_prefs", Context.MODE_PRIVATE)
            .getBoolean("data_saver_enabled", false)
        val premium = try {
            (application as? RussiaRadioApp)?.premiumManager?.isPremium?.value ?: false
        } catch (e: Exception) { false }
        queue = stations.map { st ->
            val ordered = st.orderedUrls(premium, dataSaver)
            QueueItem(
                name = st.name,
                primaryUrl = st.streamUrl,
                urls = ordered,
                logo = st.logo,
                language = st.language
            ).apply {
                val proven = sessionWorkingUrls[primaryUrl]
                val preferred = ordered.firstOrNull() ?: ""
                activeUrl = when {
                    proven != null && proven in this.urls -> proven
                    preferred.isNotEmpty() && preferred in this.urls -> preferred
                    else -> this.urls.first()
                }
            }
        }
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {

        /**
         * Grant external controllers (Android Auto above all) the full
         * default player + session command sets. Without this override
         * Media3's default ConnectionResult carries an EMPTY player
         * command set for a MediaLibrarySession controller: the car can
         * browse but every transport call (setMediaItem / play / next /
         * pause) is silently dropped — found by the v1.1 Auto harness
         * test, 2026-11-26 (availableCommands was empty, state stayed
         * IDLE). Phone-side paths never noticed: the UI drives the
         * service by intent and system key dispatch bypasses this.
         */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            return MediaSession.ConnectionResult.accept(
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS,
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            )
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableItem(MEDIA_ROOT_ID, "Радио Россия FM Live", "Радио в прямом эфире — хиты, новости и многое другое")
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items: List<MediaItem> = when {
                parentId == MEDIA_ROOT_ID -> autoSections().map { (id, cat) ->
                    browsableItem(id, cat, "Радио Россия FM Live")
                } + listOfNotNull(
                    if (stationRepo.favourites.value.isNotEmpty())
                        browsableItem(SECTION_FAVOURITES, "Избранное", "Станции, которые вы сохранили")
                    else null
                )
                parentId == SECTION_FAVOURITES || parentId.startsWith(SECTION_PREFIX) ->
                    sectionStations(parentId).map { libraryItemFor(it) }
                else -> emptyList()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(items, params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val section = autoSections().firstOrNull { it.first == mediaId }
            val item = when {
                mediaId == MEDIA_ROOT_ID -> browsableItem(MEDIA_ROOT_ID, "Радио Россия FM Live", "Радио в прямом эфире — хиты, новости и многое другое")
                mediaId == SECTION_FAVOURITES -> browsableItem(SECTION_FAVOURITES, "Избранное", "Станции, которые вы сохранили")
                section != null -> browsableItem(section.first, section.second, "Радио Россия FM Live")
                else -> catalogueStations().firstOrNull { it.streamUrl == mediaId }
                    ?.let { libraryItemFor(it) }
            }
            // Unknown ID: serve the root item rather than erroring — car
            // controllers probe IDs and an error here can drop the session.
            val fallback = item ?: browsableItem(MEDIA_ROOT_ID, "Радио Россия FM Live", "Радио в прямом эфире — хиты, новости и многое другое")
            return Futures.immediateFuture(LibraryResult.ofItem(fallback, null))
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // Play-from-browse: a single station expands to its whole
            // section queue so car next/prev walks the section, and the
            // queue runs the SAME failover path as the phone (mirrors,
            // retries, proven URLs, Data Saver order) — never a bare
            // player.setMediaItem of the requested URI.
            val first = mediaItems.firstOrNull()
            val station = first?.let { req ->
                catalogueStations().firstOrNull { it.streamUrl == req.mediaId }
                    ?: catalogueStations().firstOrNull { it.streamUrl == req.requestMetadata?.mediaUri?.toString() }
                    ?: catalogueStations().firstOrNull { st -> req.mediaMetadata.title?.toString() == st.name }
            }
            if (station != null) {
                val section = sectionStations(sectionIdFor(station)).ifEmpty { listOf(station) }
                val queueStations = if (station in section) section else listOf(station)
                val idx = queueStations.indexOf(station).coerceAtLeast(0)
                buildQueueFromStations(queueStations)
                retryCount = 0
                userIntentPlaying = true
                restoreVolume()
                armFade()
                val expanded = queue.map { q -> mediaItemFor(q) }
                publishState()
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(expanded, idx, C.TIME_UNSET)
                )
            }
            // Section tapped as playable (some car UIs do this): play its first station.
            val sectionId = first?.mediaId
            if (sectionId != null && (sectionId == SECTION_FAVOURITES || sectionId.startsWith(SECTION_PREFIX))) {
                val stations = sectionStations(sectionId)
                if (stations.isNotEmpty()) {
                    buildQueueFromStations(stations)
                    retryCount = 0
                    userIntentPlaying = true
                    restoreVolume()
                    armFade()
                    val expanded = queue.map { q -> mediaItemFor(q) }
                    publishState()
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(expanded, 0, C.TIME_UNSET)
                    )
                }
            }
            // Unknown/external items (e.g. a phone controller setting URIs
            // directly): fall back to the default session behaviour.
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> {
            val mapped = mediaItems.map { req ->
                val st = catalogueStations().firstOrNull { it.streamUrl == req.mediaId }
                if (st != null) {
                    // Resolve to a playable item carrying the failover
                    // queue item's active URL + full metadata.
                    val tmp = QueueItem(st.name, st.streamUrl, st.orderedUrls(false, false), st.logo, st.language)
                    mediaItemFor(tmp)
                } else req
            }
            return Futures.immediateFuture(mapped)
        }
    }

    private lateinit var player: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())

    private var queue: List<QueueItem> = emptyList()

    /** Mirrors that proved themselves: primaryUrl -> working URL for this session. */
    private val sessionWorkingUrls = HashMap<String, String>()
    private var userIntentPlaying = false
    private var retryCount = 0
    private var bufferingSince = 0L
    private var timerEndElapsed = 0L

    /** The station whose stream is currently in an error episode (retries /
     *  failover in flight), for the stream_error analytics event. Cleared
     *  when that station reaches READY again (recovery) or is left behind. */
    private var errorEpisodeItem: QueueItem? = null

    // ---- listening-session analytics (ANALYTICS-STANDARD §3) ----
    // A "stretch" runs from the first READY of a play spell to the next
    // user pause / queue replacement / destroy. Segments accumulate per
    // station inside the stretch; the flush fires listening_session with
    // the longest-heard station, total minutes and the switch count.
    private var segmentStation: String? = null
    private var segmentStartElapsed = 0L
    private val stretchByStation = HashMap<String, Long>()
    private var stretchSwitches = 0
    private var lastHeardStation: String? = null

    private fun beginSegment(stationName: String) {
        if (segmentStation == stationName) return
        closeSegment()
        segmentStation = stationName
        segmentStartElapsed = SystemClock.elapsedRealtime()
    }

    private fun closeSegment() {
        val name = segmentStation ?: return
        val played = SystemClock.elapsedRealtime() - segmentStartElapsed
        if (played > 0) stretchByStation[name] = (stretchByStation[name] ?: 0L) + played
        segmentStation = null
    }

    /** End the current stretch; fire listening_session when it ran ≥ 30 s. */
    private fun flushListeningSession() {
        closeSegment()
        val totalMs = stretchByStation.values.sum()
        if (totalMs >= 30_000L) {
            val top = stretchByStation.maxByOrNull { it.value }?.key ?: ""
            RadioAnalytics.listeningSession(
                stationName = top,
                minutesListened = totalMs / 60_000.0,
                switches = stretchSwitches
            )
        }
        stretchByStation.clear()
        stretchSwitches = 0
    }

    /** Pro sleep timer: fade the volume out over the last 30 s (premium). */
    private var timerFade = false

    override fun onCreate() {
        super.onCreate()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("RussiaRadio/21.0 (Android)")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)

        // Scheme-routing factory: http(s) keeps the tuned HTTP stack above,
        // while any local (file://) source goes to the file data source
        // (feeding a file URI to DefaultHttpDataSource alone dies with a
        // ClassCastException: FileURLConnection -> HttpURLConnection).
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs */ 30_000,
                /* maxBufferMs */ 120_000,
                /* bufferForPlaybackMs */ 2_500,
                /* bufferForPlaybackAfterRebufferMs */ 5_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(playerListener)

        // Android Auto catalogue: synchronous local load (bundled/cache)
        // so the browse tree is ready before any car controller asks.
        stationRepo = StationRepository(this)
        stationRepo.loadLocal()
        customStore = CustomStationStore(this)

        session = MediaLibrarySession.Builder(this, player, libraryCallback).build()

        ensureNotificationChannel()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(notificationProvider)

        handler.post(watchdog)
        handler.post(timerTick)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_QUEUE -> {
                val names = intent.getStringArrayExtra(EXTRA_NAMES) ?: emptyArray()
                val urls = intent.getStringArrayExtra(EXTRA_URLS) ?: emptyArray()
                val mirrors = intent.getStringArrayExtra(EXTRA_MIRRORS) ?: emptyArray()
                val logos = intent.getStringArrayExtra(EXTRA_LOGOS) ?: emptyArray()
                val languages = intent.getStringArrayExtra(EXTRA_LANGUAGES) ?: emptyArray()
                val startUrls = intent.getStringArrayExtra(EXTRA_START_URLS) ?: emptyArray()
                val index = intent.getIntExtra(EXTRA_INDEX, 0)
                if (urls.isNotEmpty()) {
                    startQueue(names, urls, mirrors, logos, languages, startUrls, index.coerceIn(0, urls.lastIndex))
                }
            }
            ACTION_TOGGLE -> if (userIntentPlaying) pausePlayback() else resumePlayback()
            ACTION_NEXT -> skipToOffset(+1)
            ACTION_PREV -> skipToOffset(-1)
            ACTION_SET_TIMER -> {
                val minutes = intent.getIntExtra(EXTRA_TIMER_MINUTES, 0)
                if (minutes > 0) {
                    timerEndElapsed = SystemClock.elapsedRealtime() + minutes * 60_000L
                    timerFade = intent.getBooleanExtra(EXTRA_TIMER_FADE, false)
                    restoreVolume()
                    armFade()
                }
            }
            ACTION_CANCEL_TIMER -> {
                timerEndElapsed = 0L
                timerFade = false
                handler.removeCallbacks(fadeTick)
                restoreVolume()
            }
        }
        // Started via startForegroundService(): promote immediately, inside
        // the deadline, with the same notification id the Media3 provider uses.
        promoteToForeground()
        publishState()
        return super.onStartCommand(intent, flags, startId)
    }

    // ---- queue / transport ----

    private fun startQueue(
        names: Array<String>,
        urls: Array<String>,
        mirrors: Array<String>,
        logos: Array<String>,
        languages: Array<String>,
        startUrls: Array<String>,
        index: Int
    ) {
        flushListeningSession()
        queue = urls.indices.map { i ->
            val all = ArrayList<String>()
            all += urls[i]
            // Mirrors arrive newline-joined per station (URLs never contain newlines).
            mirrors.getOrElse(i) { "" }.split('\n').map { it.trim() }
                .filter { it.isNotEmpty() && it !in all }
                .forEach { all += it }
            QueueItem(
                name = names.getOrElse(i) { "" },
                primaryUrl = urls[i],
                urls = all,
                logo = logos.getOrElse(i) { "" },
                language = languages.getOrElse(i) { "arabic" }
            ).apply {
                // Starting URL, in order of trust:
                //  1. a URL already PROVEN to work this session;
                //  2. the caller's preferred start (premium quality order —
                //     see Station.orderedUrls; equal to the primary today);
                //  3. the primary.
                // The retry/failover brain protects all three equally.
                val proven = sessionWorkingUrls[primaryUrl]
                val preferred = startUrls.getOrElse(i) { "" }
                // NOTE: `this.urls` is required here — the enclosing
                // function's `urls` parameter (every queue station's
                // primary) shadows the QueueItem's own list for the
                // simple name, which silently rejected every mirror
                // preference (Data Saver / premium quality order) and
                // fell back to the queue's FIRST station's primary.
                // Found in v1.0 emulator QA, 2026-11-26.
                activeUrl = when {
                    proven != null && proven in this.urls -> proven
                    preferred.isNotEmpty() && preferred in this.urls -> preferred
                    else -> this.urls.first()
                }
            }
        }
        val items = queue.map { q -> mediaItemFor(q) }
        retryCount = 0
        userIntentPlaying = true
        restoreVolume()
        armFade()
        player.setMediaItems(items, index, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    private fun mediaItemFor(q: QueueItem): MediaItem =
        MediaItem.Builder()
            .setMediaId(q.primaryUrl)
            .setUri(Uri.parse(q.activeUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(q.name)
                    .setArtist("Радио Россия FM Live")
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .setIsPlayable(true)
                    .apply { if (q.logo.isNotEmpty()) setArtworkUri(Uri.parse(q.logo)) }
                    .build()
            )
            .build()

    private fun pausePlayback() {
        flushListeningSession()
        userIntentPlaying = false
        cancelPendingRetry()
        handler.removeCallbacks(fadeTick)
        restoreVolume()
        player.pause()
        publishState()
    }

    private fun resumePlayback() {
        if (queue.isEmpty()) return
        userIntentPlaying = true
        restoreVolume()
        armFade()
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
            player.prepare()
        }
        player.play()
        publishState()
    }

    private fun skipToOffset(offset: Int) {
        if (queue.isEmpty()) return
        // Skip only to stations that have not failed this session; wrap around.
        val n = queue.size
        var target = player.currentMediaItemIndex
        repeat(n) {
            target = (target + offset + n) % n
            if (queue[target].primaryUrl !in _uiState.value.failedUrls) {
                retryCount = 0
                userIntentPlaying = true
                player.seekTo(target, C.TIME_UNSET)
                player.prepare()
                player.play()
                publishState()
                return
            }
        }
        // Everything failed: stay put and surface FAILED.
        publishState(connectionOverride = ConnectionState.FAILED)
    }

    // ---- reconnect brain ----

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (bufferingSince == 0L) bufferingSince = SystemClock.elapsedRealtime()
                }
                Player.STATE_READY -> {
                    bufferingSince = 0L
                    // An error episode that ends in READY = a recovery; log
                    // how it was saved (same URL vs mirror) before the
                    // retry counter resets.
                    val episode = errorEpisodeItem
                    val readyItem = currentItem()
                    if (episode != null) {
                        errorEpisodeItem = null
                        if (readyItem != null && readyItem.primaryUrl == episode.primaryUrl) {
                            RadioAnalytics.streamError(
                                stationName = episode.name,
                                language = episode.language,
                                outcome = if (readyItem.activeUrl != readyItem.primaryUrl)
                                    "recovered_mirror" else "recovered_same_url",
                                attempts = retryCount
                            )
                        }
                    }
                    retryCount = 0
                    // Listening-session segment starts once audio actually
                    // plays (READY), never on buffering.
                    if (userIntentPlaying) currentItem()?.let { beginSegment(it.name) }
                    // A station that plays again is forgiven its session failure
                    // mark, and the URL that worked becomes its session working URL.
                    val item = currentItem()
                    if (item != null) {
                        sessionWorkingUrls[item.primaryUrl] = item.activeUrl
                        if (item.primaryUrl in _uiState.value.failedUrls) {
                            _uiState.value = _uiState.value.copy(
                                failedUrls = _uiState.value.failedUrls - item.primaryUrl
                            )
                        }
                    }
                }
                else -> bufferingSince = 0L
            }
            publishState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retryCount = 0
            bufferingSince = 0L
            // §3 analytics: station_switch + close the listening segment
            // of the station being left (the next segment opens on READY).
            val now = currentItem()
            if (now != null) {
                val hadSegment = segmentStation != null
                closeSegment()
                val prev = lastHeardStation
                if (prev != null && prev != now.name) {
                    RadioAnalytics.stationSwitch(prev, now.name)
                    if (hadSegment || stretchByStation.isNotEmpty()) stretchSwitches++
                }
                lastHeardStation = now.name
            }
            publishState()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!userIntentPlaying) {
                publishState()
                return
            }
            scheduleRetryOrSkip()
        }
    }

    private var pendingRetry: Runnable? = null

    private fun cancelPendingRetry() {
        pendingRetry?.let { handler.removeCallbacks(it) }
        pendingRetry = null
    }

    /** Advance [item] to its next untried URL (primary -> mirror 1 -> mirror 2...).
     *  Returns false when every URL has been tried. */
    private fun failOverToNextUrl(item: QueueItem): Boolean {
        val idx = item.urls.indexOf(item.activeUrl)
        if (idx < 0 || idx >= item.urls.lastIndex) return false
        item.activeUrl = item.urls[idx + 1]
        return true
    }

    private fun scheduleRetryOrSkip() {
        currentItem()?.let { errorEpisodeItem = it }
        retryCount++
        if (retryCount > MAX_RETRIES) {
            // The working URL has exhausted its retries — fail over to the
            // station's next mirror before giving up on the station itself.
            val item = currentItem()
            if (item != null && failOverToNextUrl(item)) {
                retryCount = 0
                publishState(connectionOverride = ConnectionState.RECONNECTING)
                cancelPendingRetry()
                pendingRetry = Runnable {
                    pendingRetry = null
                    if (!userIntentPlaying) return@Runnable
                    // The user may have skipped to another station meanwhile.
                    if (currentItem() !== item) return@Runnable
                    player.stop()
                    player.replaceMediaItem(player.currentMediaItemIndex, mediaItemFor(item))
                    player.prepare()
                    player.play()
                    publishState()
                }
                handler.postDelayed(pendingRetry!!, MIRROR_SWITCH_DELAY_MS)
                return
            }
            // Every URL for this station is dead: mark it failed for the
            // session and move on.
            if (item != null) {
                RadioAnalytics.streamError(
                    stationName = item.name,
                    language = item.language,
                    outcome = "station_failed",
                    attempts = retryCount
                )
                errorEpisodeItem = null
                _uiState.value = _uiState.value.copy(
                    failedUrls = _uiState.value.failedUrls + item.primaryUrl
                )
            }
            retryCount = 0
            publishState(connectionOverride = ConnectionState.FAILED)
            skipToOffset(+1)
            return
        }
        val delay = backoffMs(retryCount)
        publishState(connectionOverride = ConnectionState.RECONNECTING)
        cancelPendingRetry()
        pendingRetry = Runnable {
            pendingRetry = null
            if (!userIntentPlaying) return@Runnable
            player.stop()
            player.prepare()
            player.play()
            publishState()
        }
        handler.postDelayed(pendingRetry!!, delay)
    }

    private fun backoffMs(attempt: Int): Long =
        (2_000L shl (attempt - 1)).coerceAtMost(30_000L)

    /** Some servers hang forever without erroring: BUFFERING > 20 s = treat as a drop. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (userIntentPlaying &&
                player.playbackState == Player.STATE_BUFFERING &&
                bufferingSince > 0L &&
                SystemClock.elapsedRealtime() - bufferingSince > STALL_LIMIT_MS &&
                pendingRetry == null
            ) {
                bufferingSince = 0L
                scheduleRetryOrSkip()
            }
            handler.postDelayed(this, WATCHDOG_MS)
        }
    }

    // ---- sleep timer ----

    private val timerTick = object : Runnable {
        override fun run() {
            if (timerEndElapsed > 0L) {
                val remaining = timerEndElapsed - SystemClock.elapsedRealtime()
                if (remaining <= 0L) {
                    timerEndElapsed = 0L
                    timerFade = false
                    handler.removeCallbacks(fadeTick)
                    pausePlayback()
                }
                publishState()
            }
            handler.postDelayed(this, 1_000L)
        }
    }

    /**
     * Pro-timer fade: during the last [FADE_MS] before the timer fires,
     * ramp the player volume to zero in fine steps so the stream melts
     * away instead of cutting. Armed when a fade timer is set / playback
     * resumes; any pause, cancel or new queue restores full volume.
     */
    private val fadeTick = object : Runnable {
        override fun run() {
            if (!timerFade || timerEndElapsed <= 0L || !userIntentPlaying) return
            val remaining = timerEndElapsed - SystemClock.elapsedRealtime()
            if (remaining > FADE_MS) {
                handler.postDelayed(this, remaining - FADE_MS)
                return
            }
            if (remaining <= 0L) return // timerTick handles the stop
            player.volume = (remaining.toFloat() / FADE_MS.toFloat()).coerceIn(0f, 1f)
            handler.postDelayed(this, FADE_STEP_MS)
        }
    }

    private fun armFade() {
        handler.removeCallbacks(fadeTick)
        if (timerFade && timerEndElapsed > 0L && userIntentPlaying) {
            handler.post(fadeTick)
        }
    }

    private fun restoreVolume() {
        try { player.volume = 1f } catch (e: Exception) { /* player not built yet */ }
    }

    // ---- state publishing ----

    private fun currentItem(): QueueItem? =
        queue.getOrNull(player.currentMediaItemIndex)

    private fun publishState(connectionOverride: ConnectionState? = null) {
        val item = currentItem()
        val connection = connectionOverride ?: when {
            pendingRetry != null -> ConnectionState.RECONNECTING
            !userIntentPlaying && item != null -> ConnectionState.PAUSED
            player.playbackState == Player.STATE_BUFFERING -> ConnectionState.BUFFERING
            player.playbackState == Player.STATE_READY && player.isPlaying -> ConnectionState.PLAYING
            player.playbackState == Player.STATE_READY -> ConnectionState.PAUSED
            else -> ConnectionState.IDLE
        }
        _uiState.value = _uiState.value.copy(
            currentName = item?.name ?: "",
            currentLogo = item?.logo ?: "",
            currentUrl = item?.activeUrl ?: "",
            currentPrimaryUrl = item?.primaryUrl ?: "",
            connection = connection,
            isPlaying = player.isPlaying,
            retryAttempt = retryCount,
            timerRemainingMs = if (timerEndElapsed > 0L)
                (timerEndElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L) else 0L,
        )
    }

    // ---- foreground promotion (mirrors the Sleep Fan fix) ----

    private fun promoteToForeground() {
        if (queue.isEmpty()) return
        try {
            val notification = buildForegroundNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            // Promotion refused: the Media3 notification provider still
            // covers the playing case.
        }
    }

    private fun buildForegroundNotification(): Notification {
        val contentPi = PendingIntent.getActivity(
            this, REQUEST_CONTENT,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(currentItem()?.name ?: "Радио Россия FM Live")
            .setContentText("Радио Россия FM Live")
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    /** Swipe-away: keep playing if the listener is listening (radio must not die with the task). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!userIntentPlaying) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        handler.removeCallbacks(timerTick)
        handler.removeCallbacks(fadeTick)
        cancelPendingRetry()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY_QUEUE = "com.rs.russiaradio.action.PLAY_QUEUE"
        const val ACTION_TOGGLE = "com.rs.russiaradio.action.TOGGLE"
        const val ACTION_NEXT = "com.rs.russiaradio.action.NEXT"
        const val ACTION_PREV = "com.rs.russiaradio.action.PREV"
        const val ACTION_SET_TIMER = "com.rs.russiaradio.action.SET_TIMER"
        const val ACTION_CANCEL_TIMER = "com.rs.russiaradio.action.CANCEL_TIMER"
        const val EXTRA_NAMES = "extra_names"
        const val EXTRA_URLS = "extra_urls"
        const val EXTRA_MIRRORS = "extra_mirrors"
        const val EXTRA_LOGOS = "extra_logos"
        const val EXTRA_LANGUAGES = "extra_languages"
        const val EXTRA_START_URLS = "extra_start_urls"
        const val EXTRA_INDEX = "extra_index"
        const val EXTRA_TIMER_MINUTES = "extra_timer_minutes"
        const val EXTRA_TIMER_FADE = "extra_timer_fade"

        const val MEDIA_ROOT_ID = "root"
        const val SECTION_PREFIX = "section/"
                const val SECTION_FAVOURITES = "section/favourites"

        private const val CHANNEL_ID = "russia_playback"
        private const val NOTIFICATION_ID = 1001
        private const val REQUEST_CONTENT = 1005
        private const val MAX_RETRIES = 5
        private const val FADE_MS = 30_000L
        private const val FADE_STEP_MS = 250L
        private const val MIRROR_SWITCH_DELAY_MS = 1_000L
        private const val STALL_LIMIT_MS = 20_000L
        private const val WATCHDOG_MS = 5_000L

        private val _uiState = MutableStateFlow(RadioUiState())
        /** Live playback state for the UI (station, connection, timer, failures). */
        val uiState: StateFlow<RadioUiState> = _uiState
    }
}
