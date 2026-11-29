package com.packfare.app.domain

/**
 * The generated world packs: thousands of towns and cities from GeoNames (CC BY 4.0, geonames.org),
 * shipped as a plain-text resource so they cost no source-code size and parse in one pass.
 *
 * Line format: geonameId|name|ISO|lat|lon|tier|airport IATA|km to airport|flags (x = no useful rail)|population
 * Airports are the nearest likely-commercial airport and are estimates; see README.
 */
object WorldPack {
    private val FILES = listOf("/packfare/places_pack1.txt")

    /** Parses every pack once. Lines for countries Packfare does not know are skipped. */
    val places: List<Destination> by lazy { FILES.flatMap { load(it) } }

    private fun load(path: String): List<Destination> {
        val stream = WorldPack::class.java.getResourceAsStream(path) ?: return emptyList()
        val out = ArrayList<Destination>(20_000)
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) parse(line)?.let { out.add(it) }
        }
        return out
    }

    internal fun parse(line: String): Destination? {
        val p = line.split('|')
        if (p.size < 10) return null
        val c = World.country(p[2]) ?: return null
        val lat = p[3].toDoubleOrNull() ?: return null
        val lon = p[4].toDoubleOrNull() ?: return null
        val name = p[1]
        return Destination(
            name = name,
            region = c.name,
            lat = lat,
            lon = lon,
            tier = runCatching { CostTier.valueOf(p[5]) }.getOrDefault(CostTier.MID),
            rail = 'x' !in p[8],
            airport = p[6].ifEmpty { null },
            hub = false,
            iso = c.iso,
            country = c.name,
            costFactor = c.factor,
            airportKm = p[7].toIntOrNull(),
            geonameId = p[0].toLongOrNull() ?: 0,
            pop = p[9].toIntOrNull() ?: 0,
            bulk = true,
            permitNote = World.countryNote(c.iso),
        )
    }
}
