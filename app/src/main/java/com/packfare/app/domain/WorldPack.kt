package com.packfare.app.domain

/**
 * The generated world packs: thousands of towns and cities from GeoNames (CC BY 4.0, geonames.org),
 * shipped as a plain-text resource so they cost no source-code size and parse in one pass.
 *
 * Line format: geonameId|name|ISO|lat|lon|tier|airport IATA|km to airport|flags (x no rail, f few ATMs)|population|landmass id
 * then, from pack 2: kind|days|difficulty|season|gateway|gateway km|note (kind TOWN leaves the rest empty).
 * geonameId 0 = a hand-written park or trek, or a small town taken from the GeoNames 1,000+ list (no population).
 * Airports are the nearest likely-commercial airport and are estimates; see README.
 */
object WorldPack {
    private val FILES = listOf("/packfare/places_pack1.txt", "/packfare/places_pack2.txt")

    /** Landmass ids for the hand-made places (name|id), so they can be compared with pack places. */
    val handLandmass: Map<String, Int> by lazy {
        val stream = WorldPack::class.java.getResourceAsStream("/packfare/landmass_hand.txt") ?: return@lazy emptyMap()
        val m = HashMap<String, Int>(4_000)
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                val i = line.lastIndexOf('|')
                if (i > 0) line.substring(i + 1).toIntOrNull()?.let { m[line.substring(0, i)] = it }
            }
        }
        m
    }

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
        if (p.size < 11) return null
        val c = World.country(p[2]) ?: return null
        val lat = p[3].toDoubleOrNull() ?: return null
        val lon = p[4].toDoubleOrNull() ?: return null
        val name = p[1]
        val kind = if (p.size > 11) runCatching { PlaceKind.valueOf(p[11]) }.getOrDefault(PlaceKind.TOWN) else PlaceKind.TOWN
        val spot = if (kind != PlaceKind.TOWN) SpotInfo(
            days = p.getOrElse(12) { "" }.toIntOrNull() ?: 0,
            difficulty = p.getOrElse(13) { "" },
            season = p.getOrElse(14) { "" },
            gateway = p.getOrElse(15) { "" }.ifEmpty { null },
            gatewayKm = p.getOrElse(16) { "" }.toIntOrNull(),
            note = p.getOrElse(17) { "" }.ifEmpty { null },
        ) else null
        return Destination(
            name = name,
            region = c.name,
            lat = lat,
            lon = lon,
            tier = runCatching { CostTier.valueOf(p[5]) }.getOrDefault(CostTier.MID),
            rail = 'x' !in p[8],
            fewAtms = 'f' in p[8],
            hills = kind == PlaceKind.TREK,
            airport = p[6].ifEmpty { null },
            hub = false,
            iso = c.iso,
            country = c.name,
            costFactor = c.factor,
            airportKm = p[7].toIntOrNull(),
            geonameId = p[0].toLongOrNull() ?: 0,
            pop = p[9].toIntOrNull() ?: 0,
            bulk = true,
            landmass = p[10].toIntOrNull() ?: 0,
            kind = kind,
            spot = spot,
            score = p.getOrElse(18) { "" }.toIntOrNull() ?: 0,
            permitNote = spot?.note ?: World.countryNote(c.iso),
        )
    }
}
