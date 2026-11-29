package com.packfare.app.explore

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SearchHit(val title: String, val snippet: String)

data class PlacePage(
    val title: String,
    val summary: String,
    val lat: Double?,
    val lon: Double?,
    val wikitext: String,
)

/**
 * Tiny client for the public Wikivoyage (MediaWiki) API. No backend, no key.
 *
 * Wikimedia's API etiquette: identify the app in the User-Agent with a way to contact you,
 * make requests one at a time, and cache results (we cache every place in Room).
 * Content is CC BY-SA 4.0: the UI shows attribution and a link to the article.
 */
class WikivoyageClient(
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val baseUrl: String = "https://en.wikivoyage.org/w/api.php",
) {

    suspend fun search(query: String, limit: Int = 10): List<SearchHit> {
        val json = get(
            "action" to "query",
            "list" to "search",
            "srsearch" to query,
            "srnamespace" to "0",
            "srlimit" to limit.toString(),
        )
        val results = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return (0 until results.length()).map { i ->
            val o = results.getJSONObject(i)
            SearchHit(o.getString("title"), stripHtml(o.optString("snippet")))
        }
    }

    /** Summary, coordinates and full wikitext for one article (follows redirects). */
    suspend fun page(title: String): PlacePage? {
        val info = get(
            "action" to "query",
            "prop" to "extracts|coordinates",
            "exintro" to "1",
            "explaintext" to "1",
            "redirects" to "1",
            "titles" to title,
        )
        val page = info.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0) ?: return null
        if (page.optBoolean("missing", false)) return null
        val realTitle = page.optString("title", title)
        val coords = page.optJSONArray("coordinates")?.optJSONObject(0)

        val parsed = get("action" to "parse", "page" to realTitle, "prop" to "wikitext", "redirects" to "1")
        val wikitext = parsed.optJSONObject("parse")?.optString("wikitext").orEmpty()
        val geo = WikivoyageParser.coordinates(wikitext)

        return PlacePage(
            title = realTitle,
            summary = page.optString("extract").trim(),
            lat = coords?.optDouble("lat")?.takeIf { !it.isNaN() } ?: geo?.first,
            lon = coords?.optDouble("lon")?.takeIf { !it.isNaN() } ?: geo?.second,
            wikitext = wikitext,
        )
    }

    /**
     * For a town with no Wikivoyage article: the intro of the Wikipedia article about it, found by
     * coordinates (use a client pointed at en.wikipedia.org). Returns (title, intro) or null.
     */
    suspend fun geoSummary(name: String, lat: Double, lon: Double): Pair<String, String>? {
        val found = get(
            "action" to "query",
            "list" to "geosearch",
            "gscoord" to "$lat|$lon",
            "gsradius" to "10000",
            "gslimit" to "15",
            "gsprimary" to "primary",
        ).optJSONObject("query")?.optJSONArray("geosearch") ?: return null
        val candidates = (0 until found.length()).map { i ->
            val o = found.getJSONObject(i)
            o.getString("title") to o.optInt("dist", 0)
        }
        val title = WikipediaGeo.pick(candidates, name) ?: return null
        val page = get(
            "action" to "query", "prop" to "extracts", "exintro" to "1", "explaintext" to "1",
            "redirects" to "1", "titles" to title,
        ).optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0) ?: return null
        val text = page.optString("extract").trim()
        return if (text.length < 40) null else title to text.take(1_200)
    }

    private suspend fun get(vararg params: Pair<String, String>): JSONObject = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < pausedUntil) error("Wikimedia asked us to slow down; paused")
        val query = (params.toList() + ("format" to "json") + ("formatversion" to "2"))
            .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val conn = URL("$baseUrl?$query").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code == 429 || code == 503) {
                // Asked to slow down: stop calling for a while (Retry-After if given, else 10 minutes).
                val wait = conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(30L, 3_600L) ?: 600L
                pausedUntil = System.currentTimeMillis() + wait * 1_000
            }
            if (code !in 200..299) error("Wikimedia returned HTTP $code")
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private fun stripHtml(s: String) = s.replace(Regex("<[^>]+>"), "").replace("&quot;", "\"").replace("&amp;", "&")

    companion object {
        /** Shared by every client: set when Wikimedia answers 429/503, so the app backs off instead of retrying. */
        @Volatile
        var pausedUntil = 0L

        // TODO before release: put a real contact (website or support email) here, per Wikimedia's User-Agent policy.
        const val DEFAULT_USER_AGENT = "Packfare/0.3 (Android travel budget app; contact: packfare.app)"

        fun articleUrl(title: String) = "https://en.wikivoyage.org/wiki/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
    }
}
