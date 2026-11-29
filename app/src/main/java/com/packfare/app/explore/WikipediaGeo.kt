package com.packfare.app.explore

import java.text.Normalizer

/** Chooses the Wikipedia article that is really about a town, from articles found near its coordinates. */
object WikipediaGeo {
    /** [candidates] are (title, distance in metres), nearest first. Null when none clearly matches [placeName]. */
    fun pick(candidates: List<Pair<String, Int>>, placeName: String): String? {
        val want = norm(placeName.substringBefore(" (").substringBefore(","))
        if (want.length < 3) return null
        return candidates.firstOrNull { (title, _) -> norm(title.substringBefore(" (").substringBefore(",")) == want }?.first
            ?: candidates.firstOrNull { (title, _) -> norm(title).startsWith(want) }?.first
    }

    internal fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().filter { it.isLetterOrDigit() }
}
