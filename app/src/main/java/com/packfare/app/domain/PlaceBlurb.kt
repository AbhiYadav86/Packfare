package com.packfare.app.domain

import java.util.Locale

/** A short, factual description built only from Packfare's own data, for places with no guide article. */
object PlaceBlurb {
    fun of(d: Destination): String {
        val where = if (d.isIndia) "India" else d.country
        val size = when {
            d.pop >= 5_000_000 -> "a very large city"
            d.pop >= 1_000_000 -> "a large city"
            d.pop >= 250_000 -> "a city"
            d.pop >= 50_000 -> "a town"
            else -> "a small town"
        }
        val sb = StringBuilder(d.name.substringBefore(" (").substringBefore(",")).append(" is ").append(size)
        if (d.pop > 0) sb.append(" of about ").append(people(d.pop)).append(" people")
        sb.append(" in ").append(where).append(".")
        d.airport?.let { a ->
            sb.append(" Nearest airport: ").append(a)
            d.airportKm?.let { sb.append(" (about ").append(it).append(" km away)") }
            sb.append(".")
        }
        if (!d.rail) sb.append(" Train services are limited here; expect to travel by bus or road.")
        sb.append(" Packfare has no travel guide for it yet, so daily costs are estimated from the ").append(where).append(" price level.")
        return sb.toString()
    }

    private fun people(n: Int): String = when {
        n >= 1_000_000 -> String.format(Locale.US, "%.1f million", n / 1_000_000.0)
        n >= 10_000 -> String.format(Locale.US, "%,d", (n / 1_000) * 1_000)
        else -> String.format(Locale.US, "%,d", n)
    }
}
