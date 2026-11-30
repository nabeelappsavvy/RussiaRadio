package com.rs.russiaradio.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * User-added stations (Premium). Stored locally as a small JSON array in
 * SharedPreferences — name + stream URL only. They become ordinary
 * [Station]s with category [Station.CATEGORY_CUSTOM], so the grouped
 * list, search, favourites, recents and the RadioService failover path
 * all treat them exactly like catalogue stations.
 */
class CustomStationStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations

    init {
        _stations.value = load()
    }

    /** Add a station; returns false when the URL is already saved. */
    fun add(name: String, url: String): Boolean {
        val cleanName = name.trim()
        val cleanUrl = url.trim()
        if (cleanName.isEmpty() || cleanUrl.isEmpty()) return false
        if (_stations.value.any { it.streamUrl == cleanUrl }) return false
        val next = _stations.value + Station(
            name = cleanName,
            streamUrl = cleanUrl,
            language = "custom",
            country = "",
            category = Station.CATEGORY_CUSTOM,
            order = Int.MAX_VALUE
        )
        _stations.value = next
        persist(next)
        return true
    }

    fun remove(station: Station) {
        val next = _stations.value.filter { it.streamUrl != station.streamUrl }
        if (next.size == _stations.value.size) return
        _stations.value = next
        persist(next)
    }

    private fun load(): List<Station> = try {
        val raw = prefs.getString(KEY_STATIONS, null) ?: return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<Station>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            val url = o.optString("url").trim()
            if (name.isEmpty() || url.isEmpty()) continue
            out += Station(
                name = name,
                streamUrl = url,
                language = "custom",
                country = "",
                category = Station.CATEGORY_CUSTOM,
                order = Int.MAX_VALUE
            )
        }
        out
    } catch (e: Exception) {
        emptyList()
    }

    private fun persist(stations: List<Station>) {
        try {
            val arr = JSONArray()
            for (s in stations) {
                arr.put(JSONObject().apply {
                    put("name", s.name)
                    put("url", s.streamUrl)
                })
            }
            prefs.edit().putString(KEY_STATIONS, arr.toString()).apply()
        } catch (e: Exception) {
            // Best-effort; the in-memory list still works this session.
        }
    }

    companion object {
        private const val PREFS = "russia_custom_stations"
        private const val KEY_STATIONS = "stations_json"
    }
}
