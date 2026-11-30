package com.rs.russiaradio.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rs.russiaradio.RussiaRadioApp
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.data.CustomStationStore
import com.rs.russiaradio.data.Station
import com.rs.russiaradio.data.StationRepository
import com.rs.russiaradio.player.RadioService
import com.rs.russiaradio.premium.PlanOffer
import com.rs.russiaradio.premium.PremiumManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One country group inside a category, rendered under a sticky header. */
data class StationGroup(
    val title: String,
    val stations: List<Station> = emptyList()
)

/**
 * The home list, organised so the catalogue is never one long scroll:
 * pinned Favourites, pinned Recently Played, the Polskie Radio rail and the
 * Dance i Elektronika rail (Greece's two differentiator blocks), then the
 * full catalogue grouped by section in [Station.CATEGORIES] order.
 */
data class StationSections(
    val favourites: List<Station> = emptyList(),
    val recents: List<Station> = emptyList(),
    val myStations: List<Station> = emptyList(),
    val categoryGroups: List<StationGroup> = emptyList(),
    val bomboRail: List<Station> = emptyList(),
    val provincialRail: List<Station> = emptyList(),
    val searchResults: List<Station>? = null
) {
    val allCatalogue: List<Station> get() = categoryGroups.flatMap { it.stations }
}

class RadioViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = StationRepository(app)
    private val customStore = CustomStationStore(app)
    private val query = MutableStateFlow("")

    /** Billing/entitlement owner (created by the Application). */
    val premiumManager: PremiumManager = (app as RussiaRadioApp).premiumManager
    val isPremium: StateFlow<Boolean> = premiumManager.isPremium
    val offers: StateFlow<List<PlanOffer>> = premiumManager.offers

    // ---- pro sleep timer prefs (presets + fade toggle) ----
    private val timerPrefs by lazy {
        app.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE)
    }
    private val _timerPresets = MutableStateFlow(loadTimerPresets())
    val timerPresets: StateFlow<List<Int>> = _timerPresets
    private val _timerFade = MutableStateFlow(
        timerPrefs.getBoolean(KEY_TIMER_FADE, true)
    )
    val timerFade: StateFlow<Boolean> = _timerFade

    // Data saver: persisted listener preference; when ON the
    // queue start URL is each station's lowest-bitrate endpoint.
    private val settingsPrefs by lazy {
        app.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
    }
    private val _dataSaver = MutableStateFlow(
        settingsPrefs.getBoolean(KEY_DATA_SAVER, false)
    )
    val dataSaver: StateFlow<Boolean> = _dataSaver

    fun setDataSaver(enabled: Boolean) {
        _dataSaver.value = enabled
        settingsPrefs.edit().putBoolean(KEY_DATA_SAVER, enabled).apply()
    }

    val refreshing: StateFlow<Boolean> = repo.refreshing
    val favourites: StateFlow<Set<String>> = repo.favourites
    val playback = RadioService.uiState

    val sections: StateFlow<StationSections> = combine(
        repo.stations, customStore.stations, repo.favourites, repo.recents, query
    ) { catalogue, custom, favourites, recents, q ->
        val stations = catalogue + custom
        if (q.isNotBlank()) {
            val needle = q.trim().lowercase()
            StationSections(
                searchResults = stations.filter {
                    it.name.lowercase().contains(needle) ||
                        normalizeCountry(it.country).lowercase().contains(needle)
                }
            )
        } else {
            val byUrl = stations.associateBy { it.streamUrl }
            StationSections(
                favourites = stations.filter { it.streamUrl in favourites },
                recents = recents.mapNotNull { byUrl[it] },
                myStations = custom,
                // Greece: one group per catalogue section, in the
                // canonical order; anything uncategorised lands in a
                // trailing "Другие станции" group rather than vanishing.
                categoryGroups = Station.CATEGORIES.mapNotNull { cat ->
                    val inCat = catalogue.filter { it.category == cat }
                    if (inCat.isEmpty()) null else StationGroup(cat, inCat)
                } + listOfNotNull(
                    catalogue.filter {
                        it.category !in Station.CATEGORIES &&
                            it.category != Station.CATEGORY_CUSTOM
                    }.takeIf { it.isNotEmpty() }
                        ?.let { StationGroup("Другие станции", it) }
                ),
                // DFM home block: the dance network's services
                // (DFM, Дискач 90-х, Russian Dance), surfaced here as a presentation grouping
                // (each station stays catalogued once, in its own
                // section — prep-report network-block differentiator).
                bomboRail = catalogue.filter {
                    it.name.startsWith("DFM")
                },
                // "Станции твоего города": the full provincial spine.
                provincialRail = catalogue.filter { it.category == Station.CATEGORY_REGIONAL }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StationSections())

    private val allStations: List<Station>
        get() = sections.value.let { s ->
            s.searchResults
                ?: (s.favourites + s.recents + s.myStations + s.allCatalogue)
                    .distinctBy { it.streamUrl }
        }

    init {
        repo.loadLocal()
        viewModelScope.launch { repo.refresh() }
        // Recents also follow service-driven changes (next / prev / auto-skip),
        // not just taps in the list. Catalogue + custom stations both count.
        viewModelScope.launch {
            var lastUrl = ""
            playback.collect { state ->
                val url = state.currentPrimaryUrl
                if (url.isNotEmpty() && url != lastUrl) {
                    lastUrl = url
                    (repo.stations.value + customStore.stations.value)
                        .firstOrNull { it.streamUrl == url }
                        ?.let { repo.recordRecent(it) }
                }
            }
        }
    }

    fun setQuery(q: String) {
        query.value = q
    }

    fun refresh() {
        viewModelScope.launch { repo.refresh() }
    }

    fun toggleFavourite(station: Station) {
        val wasFavourite = repo.isFavourite(station)
        repo.toggleFavourite(station)
        RadioAnalytics.setFavouriteCount(repo.favourites.value.size)
        if (wasFavourite) RadioAnalytics.stationFavouriteRemove(station)
        else RadioAnalytics.stationFavouriteAdd(station)
    }

    fun isFavourite(station: Station): Boolean = repo.isFavourite(station)

    fun favouritesNow(): Set<String> = repo.favourites.value

    // ---- transport commands (service intents) ----

    /** Play [station] with the currently visible list as the queue (enables next/prev/auto-skip). */
    fun play(station: Station) {
        val visible = allStations
        val queue = if (station in visible) visible else listOf(station)
        val index = queue.indexOf(station).coerceAtLeast(0)
        startQueue(queue, index)
        RadioAnalytics.stationPlay(station)
        repo.recordRecent(station)
    }

    private fun startQueue(queue: List<Station>, index: Int) {
        val ctx = getApplication<Application>()
        // Quality order: the preferred START URL per station (identity
        // stays the listed primary — see Station.orderedUrls). Premium
        // gets the best endpoint; data saver gets the lightest.
        val premium = isPremium.value
        val intent = Intent(ctx, RadioService::class.java).apply {
            action = RadioService.ACTION_PLAY_QUEUE
            putExtra(RadioService.EXTRA_NAMES, queue.map { it.name }.toTypedArray())
            putExtra(RadioService.EXTRA_URLS, queue.map { it.streamUrl }.toTypedArray())
            putExtra(RadioService.EXTRA_MIRRORS, queue.map { it.mirrors.joinToString("\n") }.toTypedArray())
            putExtra(RadioService.EXTRA_LOGOS, queue.map { it.logo }.toTypedArray())
            putExtra(RadioService.EXTRA_LANGUAGES, queue.map { it.language }.toTypedArray())
            putExtra(
                RadioService.EXTRA_START_URLS,
                queue.map { it.orderedUrls(premium, _dataSaver.value).first() }.toTypedArray()
            )
            putExtra(RadioService.EXTRA_INDEX, index)
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    private fun send(action: String, block: Intent.() -> Unit = {}) {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, RadioService::class.java).apply {
            this.action = action
            block()
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun togglePlayPause() = send(RadioService.ACTION_TOGGLE)
    fun next() = send(RadioService.ACTION_NEXT)
    fun prev() = send(RadioService.ACTION_PREV)

    /**
     * Set the sleep timer. Premium listeners get the pro fade-out (when
     * their fade toggle is on); free listeners get the basic hard stop —
     * the basic timer itself is free and unchanged. A custom premium
     * length is saved as a preset for next time.
     */
    fun setSleepTimer(minutes: Int) {
        RadioAnalytics.sleepTimerSet(minutes)
        val fade = isPremium.value && _timerFade.value
        if (isPremium.value) saveTimerPreset(minutes)
        send(RadioService.ACTION_SET_TIMER) {
            putExtra(RadioService.EXTRA_TIMER_MINUTES, minutes)
            putExtra(RadioService.EXTRA_TIMER_FADE, fade)
        }
    }
    fun cancelSleepTimer() = send(RadioService.ACTION_CANCEL_TIMER)

    fun setTimerFade(enabled: Boolean) {
        _timerFade.value = enabled
        timerPrefs.edit().putBoolean(KEY_TIMER_FADE, enabled).apply()
    }

    fun removeTimerPreset(minutes: Int) {
        val next = _timerPresets.value.filter { it != minutes }
        if (next.isEmpty()) return // keep at least one preset
        _timerPresets.value = next
        persistTimerPresets(next)
    }

    private fun loadTimerPresets(): List<Int> {
        val raw = timerPrefs.getString(KEY_TIMER_PRESETS, null)
        val parsed = raw?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it > 0 }?.distinct()?.sorted()
        return if (parsed.isNullOrEmpty()) DEFAULT_TIMER_PRESETS else parsed
    }

    private fun saveTimerPreset(minutes: Int) {
        if (minutes in _timerPresets.value) return
        val next = (_timerPresets.value + minutes).sorted()
        _timerPresets.value = next
        persistTimerPresets(next)
    }

    private fun persistTimerPresets(presets: List<Int>) {
        timerPrefs.edit().putString(KEY_TIMER_PRESETS, presets.joinToString(",")).apply()
    }

    // ---- custom stations (premium) ----

    /** Returns an error string for the dialog, or null on success. */
    fun addCustomStation(name: String, url: String): String? {
        val cleanUrl = url.trim()
        if (name.isBlank()) return "Дайте станции название."
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
            return "Ссылка должна начинаться с http:// или https://"
        }
        if (!customStore.add(name, cleanUrl)) return "Ссылка этой станции уже сохранена."
        RadioAnalytics.customStationAdd(name.trim())
        return null
    }

    fun deleteCustomStation(station: Station) = customStore.remove(station)

    companion object {
        private const val TIMER_PREFS = "russia_timer_prefs"
        private const val SETTINGS_PREFS = "russia_radio_prefs"
        private const val KEY_DATA_SAVER = "data_saver_enabled"
        private const val KEY_TIMER_PRESETS = "presets"
        private const val KEY_TIMER_FADE = "fade_enabled"
        private val DEFAULT_TIMER_PRESETS = listOf(15, 30, 45, 60, 90)
    }
}

/**
 * Display-normalise the country strings in stations.json (the data file
 * itself is untouched — e.g. one entry carries the UK's long formal name).
 */
private fun normalizeCountry(raw: String): String {
    val c = raw.trim()
    return when {
        c.contains("United Kingdom", ignoreCase = true) ||
            c.contains("Great Britain", ignoreCase = true) -> "United Kingdom"
        c.contains("United States", ignoreCase = true) -> "United States"
        c.contains("Czech", ignoreCase = true) -> "Czechia"
        else -> c
    }
}

/**
 * Group one category by country: [priority] countries first in the given
 * order, then any other country with 2+ stations alphabetically, and the
 * one-station leftovers folded into a single [restLabel] (diaspora) group
 * so the list never sprouts a dozen one-item headers.
 */
private fun groupByCountry(
    stations: List<Station>,
    priority: List<String>,
    restLabel: String
): List<StationGroup> {
    if (stations.isEmpty()) return emptyList()
    val byCountry = stations.groupBy { normalizeCountry(it.country) }
    val groups = ArrayList<StationGroup>()
    val used = HashSet<String>()
    for (country in priority) {
        byCountry[country]?.let {
            groups += StationGroup(country, it)
            used += country
        }
    }
    val remaining = byCountry.keys - used
    for (country in remaining.filter { (byCountry[it]?.size ?: 0) >= 2 }.sorted()) {
        groups += StationGroup(country, byCountry.getValue(country))
        used += country
    }
    val leftovers = (byCountry.keys - used)
        .flatMap { byCountry.getValue(it) }
        .sortedBy { it.name }
    if (leftovers.isNotEmpty()) groups += StationGroup(restLabel, leftovers)
    return groups
}
