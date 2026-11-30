package com.packfare.app.domain

import java.util.Locale

/** A short, factual description built only from Packfare's own data, for places with no guide article. */
object PlaceBlurb {
    fun of(d: Destination): String = if (d.kind == PlaceKind.TOWN) town(d) else spot(d)

    private fun town(d: Destination): String {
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
        airportLine(d, sb)
        if (!d.rail) sb.append(" Train services are limited here; expect to travel by bus or road.")
        sb.append(" Packfare has no travel guide for it yet, so daily costs are estimated from the ").append(where).append(" price level.")
        return sb.toString()
    }

    private fun spot(d: Destination): String {
        val s = d.spot
        val what = when (d.kind) {
            PlaceKind.PARK -> "a national park or reserve"
            PlaceKind.TREK -> "a trek"
            else -> "a natural or historic sight"
        }
        val sb = StringBuilder(d.name).append(" is ").append(what).append(" in ").append(d.country).append(".")
        if (s != null) {
            if (d.kind == PlaceKind.TREK && s.days > 0) {
                sb.append(" Allow about ").append(s.days).append(if (s.days == 1) " day" else " days")
                difficultyWord(s.difficulty)?.let { sb.append(" (").append(it).append(")") }
                sb.append(" on the trail.")
            }
            if (s.season.isNotBlank()) sb.append(" Best months: ").append(s.season.replace(",", ", ")).append(".")
            if (s.gateway != null) {
                sb.append(" Base yourself in ").append(s.gateway)
                s.gatewayKm?.takeIf { it > 0 }?.let { sb.append(" (about ").append(it).append(" km away)") }
                sb.append(".")
            }
            s.note?.let { sb.append(" ").append(it.trimEnd('.')).append(".") }
        }
        if (d.kind == PlaceKind.TREK) TrekStages.of(d.name)?.let {
            sb.append(" Typical plan: ").append(it.stages.size).append(" days on the trail. ").append(it.reminder())
        }
        airportLine(d, sb)
        if (d.fewAtms) sb.append(" Carry cash: cash machines are scarce on and near the route.")
        sb.append(" Prices, permits and opening times change: check the official site before you go.")
        return sb.toString()
    }

    private fun airportLine(d: Destination, sb: StringBuilder) {
        d.airport?.let { a ->
            sb.append(" Nearest airport: ").append(a)
            d.airportKm?.let { sb.append(" (about ").append(it).append(" km away)") }
            sb.append(".")
        }
    }

    internal fun difficultyWord(code: String): String? = when (code) {
        "E" -> "easy"
        "M" -> "moderate"
        "H" -> "hard"
        "X" -> "extreme"
        else -> null
    }

    private fun people(n: Int): String = when {
        n >= 1_000_000 -> String.format(Locale.US, "%.1f million", n / 1_000_000.0)
        n >= 10_000 -> String.format(Locale.US, "%,d", (n / 1_000) * 1_000)
        else -> String.format(Locale.US, "%,d", n)
    }
}
