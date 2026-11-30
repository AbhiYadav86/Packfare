package com.packfare.app.explore

import java.text.Normalizer

/** Chooses the Wikipedia article that is really about a town, from articles found near its coordinates. */
object WikipediaGeo {
    /** [candidates] are (title, distance in metres), nearest first. Null when none clearly matches [placeName]. */
    fun pick(candidates: List<Pair<String, Int>>, placeName: String): String? {
        val base = placeName.substringBefore(" (").substringBefore(",")
        val wants = (listOf(base) + SUFFIXES.mapNotNull { sfx -> base.takeIf { it.endsWith(sfx, ignoreCase = true) }?.dropLast(sfx.length)?.trim() })
            .map { norm(it) }.filter { it.length >= 3 }.distinct()
        if (wants.isEmpty()) return null
        return candidates.firstOrNull { (title, _) -> norm(title.substringBefore(" (").substringBefore(",")) in wants }?.first
            ?: candidates.firstOrNull { (title, _) -> wants.any { norm(title).startsWith(it) } }?.first
    }

    private val SUFFIXES = listOf(" Trek", " Trail", " Circuit", " National Park", " National Forest", " Track", " Hike")

    internal fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().filter { it.isLetterOrDigit() }
}
