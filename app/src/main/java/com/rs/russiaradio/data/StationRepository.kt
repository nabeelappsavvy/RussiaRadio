package com.rs.russiaradio.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Station list with a three-layer fallback, so the app NEVER opens empty:
 *   1. remote stations.json (GitHub raw) — the live, editable list
 *   2. last-good cached copy on disk (survives a dead network / bad edit)
 *   3. bundled snapshot in assets (first run, no network yet)
 *
 * Favourites are a persisted set of stream URLs (streamUrl is the stable
 * identity of a station across list edits).
 */
class StationRepository(private val context: Context) {

    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations

    private val _favourites = MutableStateFlow<Set<String>>(emptySet())
    val favourites: StateFlow<Set<String>> = _favourites

    /** Recently played station URLs, most recent first, persisted locally. */
    private val _recents = MutableStateFlow<List<String>>(emptyList())
    val recents: StateFlow<List<String>> = _recents

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private val prefs by lazy {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
    private val cacheFile by lazy { File(context.filesDir, CACHE_FILE) }

    /** Synchronous first paint: bundled snapshot, then cache if it exists. */
    fun loadLocal() {
        _favourites.value = prefs.getStringSet(KEY_FAVOURITES, emptySet())?.toSet() ?: emptySet()
        _recents.value = prefs.getString(KEY_RECENTS, "")
            ?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
        val cached = readCache()
        if (cached.isNotEmpty()) {
            _stations.value = cached
            return
        }
        _stations.value = readBundled()
    }

    /** Fetch the remote list; on success replace + cache. Returns true if remote was applied. */
    suspend fun refresh(): Boolean {
        _refreshing.value = true
        try {
            val remote = fetchRemote() ?: return false
            if (remote.isEmpty()) return false
            _stations.value = remote
            writeCache(remote)
            // New-station alert: parseList keeps only active
            // stations, so the list size IS the active count.
            com.rs.russiaradio.notify.NewStationAlert
                .onCatalogueRefreshed(context, remote.size)
            return true
        } finally {
            _refreshing.value = false
        }
    }

    fun toggleFavourite(station: Station) {
        val next = _favourites.value.toMutableSet()
        if (!next.add(station.streamUrl)) next.remove(station.streamUrl)
        _favourites.value = next
        prefs.edit().putStringSet(KEY_FAVOURITES, next).apply()
    }

    fun isFavourite(station: Station): Boolean = station.streamUrl in _favourites.value

    /** Move [station] to the front of the recents list (deduped, capped, persisted). */
    fun recordRecent(station: Station) {
        val next = (listOf(station.streamUrl) + _recents.value.filter { it != station.streamUrl })
            .take(MAX_RECENTS)
        if (next == _recents.value) return
        _recents.value = next
        prefs.edit().putString(KEY_RECENTS, next.joinToString("\n")).apply()
    }

    // ---- layers ----

    private fun readBundled(): List<Station> = try {
        val json = context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        Station.parseList(json)
    } catch (e: Exception) {
        emptyList()
    }

    private fun readCache(): List<Station> = try {
        if (cacheFile.exists()) Station.parseList(cacheFile.readText()) else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    private fun writeCache(stations: List<Station>) {
        // Re-serialise from the parsed model so the cache always matches what the UI shows.
        try {
            val arr = org.json.JSONArray()
            for (s in stations) {
                arr.put(org.json.JSONObject().apply {
                    put("name", s.name)
                    put("streamUrl", s.streamUrl)
                    put("mirrors", org.json.JSONArray(s.mirrors))
                    if (s.urlBitrates.isNotEmpty()) {
                        put("urlBitrates", org.json.JSONObject(s.urlBitrates.mapValues { it.value as Any }))
                        put("mirrorBitrates", org.json.JSONArray().apply {
                            for (m in s.mirrors) {
                                val v = s.urlBitrates[m]
                                if (v != null) put(v) else put(org.json.JSONObject.NULL)
                            }
                        })
                    }
                    put("website", s.website)
                    put("logo", s.logo)
                    if (s.logoDarkTile) put("logoTile", "dark")
                    put("bitrate", s.bitrate)
                    put("codec", s.codec)
                    put("language", s.language)
                    put("country", s.country)
                    put("category", s.category)
                    put("order", s.order)
                    put("active", s.active)
                })
            }
            cacheFile.writeText(arr.toString())
        } catch (e: Exception) {
            // Cache is best-effort; the bundled snapshot still covers us.
        }
    }

    private suspend fun fetchRemote(): List<Station>? =
        fetchFrom(REMOTE_URL) ?: fetchFrom(FALLBACK_URL)

    private suspend fun fetchFrom(url: String): List<Station>? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "RussiaRadio/1.0 (Android)")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            Station.parseList(text)
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val REMOTE_URL = "https://www.appsavvy.ca/radio/ru/stations.json"
        const val FALLBACK_URL =
            "https://raw.githubusercontent.com/nabeelappsavvy/russia-radio-stations/main/stations.json"
        private const val PREFS = "russia_radio_prefs"
        private const val KEY_FAVOURITES = "favourite_urls"
        private const val KEY_RECENTS = "recent_urls"
        private const val MAX_RECENTS = 12
        private const val CACHE_FILE = "stations_cache.json"
        private const val ASSET_FILE = "stations.json"
    }
}
