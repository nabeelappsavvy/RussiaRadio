package com.rs.russiaradio.data

import org.json.JSONArray

/**
 * One radio station, mirroring stations.json in the public
 * `russia-radio-stations` GitHub repo (the app's serving layer).
 *
 * Schema is deliberately Airtable-friendly: the planned flow is
 * Airtable (editing surface) -> sync/checker -> stations.json -> app.
 * [order] is the display order and [active] is a soft on/off switch —
 * the app sorts by [order] and never shows inactive stations.
 */
data class Station(
    val name: String,
    val streamUrl: String,
    /** Backup stream URLs for the SAME station (stations.json `mirrors`).
     *  Playback fails over primary -> mirrors in order before giving up. */
    val mirrors: List<String> = emptyList(),
    /** Measured per-URL bitrates in kbps (stations.json `urlBitrates`,
     *  keyed by the exact stream URL; mirrors also mirrored positionally in
     *  `mirrorBitrates`). Published by the weekly station hunter from real
     *  ffprobe measurements — never estimates. Absent = not measured. */
    val urlBitrates: Map<String, Int> = emptyMap(),
    val website: String = "",
    val logo: String = "",
    /** True when the verified logo is white/light artwork on transparency
     *  (stations.json `logoTile: "dark"` — Best FM, Kral FM): the logo tile
     *  renders dark instead of white so the artwork stays visible. */
    val logoDarkTile: Boolean = false,
    val bitrate: Int = 0,
    val codec: String = "",
    val language: String = "russian",
    val country: String = "",
    val category: String = CATEGORY_POP,
    val order: Int = 0,
    val active: Boolean = true
) {
    /**
     * The failover URL list for playback: primary first, then mirrors —
     * EXCEPT for premium listeners, who get the highest-quality endpoint
     * first WHERE THE DATA SHOWS A QUALITY CHOICE, and data-saver
     * listeners (the ASO "low-data mode" claim made true),
     * who get the LOWEST-bitrate endpoint first by the same evidence.
     *
     * Quality evidence, best first: the hunter's MEASURED per-URL bitrate
     * ([urlBitrates], from ffprobe) wins; [inferredUrlBitrateKbps] (bitrate
     * explicitly encoded in the URL — "128kbps", "stream128", "/64k") is
     * only a fallback for unmeasured URLs. Stations whose endpoints all
     * measure the same keep their listed order — premium order == listed
     * order unless the data shows a real quality choice. No "HQ" badge is
     * rendered anywhere off the back of this — see [hasQualityChoice].
     */
    fun orderedUrls(premium: Boolean, dataSaver: Boolean = false): List<String> {
        val all = listOf(streamUrl) + mirrors
        if (all.size < 2) return all
        if (!premium && !dataSaver) return all
        val scored = all.map { it to qualityKbps(it) }
        val known = scored.mapNotNull { it.second }
        if (known.size < 2 || known.max() == known.min()) return all
        return if (dataSaver) {
            // Lowest bitrate first; unknown-quality endpoints keep their
            // listed relative order after the known ones (stable sort).
            scored
                .sortedBy { it.second ?: Int.MAX_VALUE }
                .map { it.first }
        } else {
            // Highest quality first; unknown-quality endpoints keep their
            // listed relative order after the known ones (stable sort).
            scored
                .sortedByDescending { it.second ?: -1 }
                .map { it.first }
        }
    }

    /** True only when this station's URL set demonstrably spans qualities. */
    fun hasQualityChoice(): Boolean {
        val known = (listOf(streamUrl) + mirrors).mapNotNull { qualityKbps(it) }
        return known.size >= 2 && known.max() != known.min()
    }

    /** Best quality evidence for one URL: measured, else URL-inferred. */
    private fun qualityKbps(url: String): Int? =
        urlBitrates[url] ?: inferredUrlBitrateKbps(url)

    companion object {
        // Russia catalogue sections (display names, Russian — the
        // JSON `category` field carries these verbatim; order below is
        // the home-list + Android Auto browse order).
        const val CATEGORY_NEWS = "Новости и разговоры"
        const val CATEGORY_POP = "Поп и хиты"
        const val CATEGORY_RUS = "Русские хиты"
        const val CATEGORY_ROCK = "Рок"
        const val CATEGORY_DANCE = "Танцевальная"
        const val CATEGORY_EASY = "Релакс и джаз"
        const val CATEGORY_REGIONAL = "Региональные"
        const val CATEGORY_RELIGIOUS = "Духовные"
        const val CATEGORY_CUSTOM = "custom"

        /** All catalogue sections in display order. */
        val CATEGORIES: List<String> = listOf(
            CATEGORY_NEWS, CATEGORY_POP, CATEGORY_RUS, CATEGORY_ROCK,
            CATEGORY_DANCE, CATEGORY_EASY, CATEGORY_REGIONAL,
            CATEGORY_RELIGIOUS
        )

        private val PLAUSIBLE_KBPS = setOf(24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 256, 320)
        private val KBPS_PATTERN = Regex("""(\d{2,3})\s*kbps""", RegexOption.IGNORE_CASE)
        private val STREAM_PATTERN = Regex("""stream[-_]?(\d{2,3})(?!\d)""", RegexOption.IGNORE_CASE)
        private val SUFFIX_K_PATTERN = Regex("""[-_/](\d{2,3})k(?![a-z0-9])""", RegexOption.IGNORE_CASE)

        /**
         * Bitrate explicitly encoded in a stream URL, or null when the URL
         * says nothing about quality. Deliberately conservative — a port
         * number or station id must never be mistaken for a bitrate.
         */
        fun inferredUrlBitrateKbps(url: String): Int? {
            for (pattern in listOf(KBPS_PATTERN, STREAM_PATTERN, SUFFIX_K_PATTERN)) {
                val v = pattern.find(url)?.groupValues?.get(1)?.toIntOrNull()
                if (v != null && v in PLAUSIBLE_KBPS) return v
            }
            return null
        }

        /** Parse a stations.json document; malformed entries are skipped, never fatal. */
        fun parseList(json: String): List<Station> {
            val out = ArrayList<Station>()
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    val url = o.optString("streamUrl").ifEmpty { o.optString("url") }.trim()
                    if (name.isEmpty() || url.isEmpty()) continue
                    val mirrors = ArrayList<String>()
                    val mirrorsArr = o.optJSONArray("mirrors")
                    if (mirrorsArr != null) {
                        for (j in 0 until mirrorsArr.length()) {
                            val m = mirrorsArr.optString(j).trim()
                            if (m.isNotEmpty() && m != url && m !in mirrors) mirrors += m
                        }
                    }
                    // Per-URL measured bitrates: `urlBitrates` object keyed
                    // by URL is canonical; the positional `mirrorBitrates`
                    // array (parallel to `mirrors`) fills any gaps.
                    val urlBitrates = HashMap<String, Int>()
                    val ubObj = o.optJSONObject("urlBitrates")
                    if (ubObj != null) {
                        val keys = ubObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = ubObj.optInt(k, 0)
                            if (v > 0) urlBitrates[k] = v
                        }
                    }
                    val mbArr = o.optJSONArray("mirrorBitrates")
                    if (mbArr != null) {
                        for (j in 0 until minOf(mbArr.length(), mirrors.size)) {
                            val v = mbArr.optInt(j, 0)
                            if (v > 0) urlBitrates.putIfAbsent(mirrors[j], v)
                        }
                    }
                    out += Station(
                        name = name,
                        streamUrl = url,
                        mirrors = mirrors,
                        urlBitrates = urlBitrates,
                        website = o.optString("website"),
                        logo = o.optString("logo"),
                        logoDarkTile = o.optString("logoTile") == "dark",
                        bitrate = o.optInt("bitrate", 0),
                        codec = o.optString("codec"),
                        language = o.optString("language", "russian"),
                        country = o.optString("country"),
                        category = o.optString("category", CATEGORY_POP),
                        order = o.optInt("order", i),
                        active = o.optBoolean("active", true)
                    )
                }
            } catch (e: Exception) {
                return emptyList()
            }
            return out.filter { it.active }.sortedWith(compareBy({ it.order }, { it.name }))
        }
    }
}
