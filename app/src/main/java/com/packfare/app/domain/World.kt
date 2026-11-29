package com.packfare.app.domain

/** The look of a place, used to pick a background photo (and the drawn fallback when offline). */
enum class Scene { OLDTOWN, TEMPLES, COAST, ISLAND, CITY, MOUNTAINS, DESERT, COUNTRYSIDE }

/** One country in the bundled world set. [factor] is its price level vs India (1.0 = India). */
data class Country(
    val iso: String,
    val name: String,
    val currency: String,
    val factor: Double,
    val group: String,
    val scene: Scene,
)

/** Parses [WorldData] once: countries plus ~150 well-known places outside India. */
object World {
    val countries: List<Country> = WorldData.COUNTRIES.lines().mapNotNull { line ->
        val p = line.split("|")
        if (p.size < 6) return@mapNotNull null
        Country(
            iso = p[0].trim(),
            name = p[1].trim(),
            currency = p[2].trim(),
            factor = p[3].trim().toDoubleOrNull() ?: 1.0,
            group = p[4].trim(),
            scene = runCatching { Scene.valueOf(p[5].trim()) }.getOrDefault(Scene.CITY),
        )
    }

    private val byIso: Map<String, Country> = countries.associateBy { it.iso }

    fun country(iso: String): Country? = byIso[iso.uppercase()]

    private val COUNTRY_NOTES = mapOf(
        "BT" to "Bhutan charges every visitor a daily Sustainable Development Fee (Indians pay a lower rate than others) and needs a permit arranged online. Check the official Bhutan tourism site before booking.",
        "NP" to "Indians need no visa for Nepal; carry a passport or voter ID. Trekking areas need a TIMS card and local permits.",
    )

    /** Country-wide entry note, if any (Bhutan fee, Nepal trekking permits). */
    fun countryNote(iso: String): String? = COUNTRY_NOTES[iso]

    private val NOTES = mapOf(
        "Machu Picchu" to "Entry tickets are timed and sell out weeks ahead. Book before the train.",
        "Galapagos (Puerto Ayora)" to "National park fee is paid in cash on arrival, plus a transit card. Book boats and flights early.",
        "Easter Island (Hanga Roa)" to "Flights come only from Santiago and are pricey. Park entry is bought on arrival.",
        "Uluru (Ayers Rock)" to "Park entry pass is needed. Flights and rooms are expensive.",
        "Kazbegi (Stepantsminda)" to "Mountain road can close in winter snow.",
    )

    val places: List<Destination> = WorldData.PLACES.lines().mapNotNull { line ->
        val p = line.split("|")
        if (p.size < 7) return@mapNotNull null
        val c = byIso[p[1].trim()] ?: return@mapNotNull null
        val lat = p[2].trim().toDoubleOrNull() ?: return@mapNotNull null
        val lon = p[3].trim().toDoubleOrNull() ?: return@mapNotNull null
        val tier = runCatching { CostTier.valueOf(p[4].trim()) }.getOrDefault(CostTier.MID)
        val flags = p.getOrElse(7) { "" }.trim()
        val iata = p[5].trim().ifEmpty { null }
        Destination(
            name = p[0].trim(),
            region = c.name,
            lat = lat,
            lon = lon,
            tier = tier,
            hills = 'h' in flags,
            rail = 'x' !in flags,
            island = 'i' in flags,
            airport = iata,
            hub = false,
            iso = c.iso,
            country = c.name,
            costFactor = c.factor,
            airportKm = p[6].trim().toIntOrNull(),
            permitNote = NOTES[p[0].trim()] ?: COUNTRY_NOTES[c.iso],
        )
    }

    /** Background scene for a destination: country default, with India mapped by region. */
    fun sceneFor(d: Destination): Scene {
        if (!d.isIndia) return byIso[d.iso]?.scene ?: Scene.CITY
        val r = d.region.lowercase()
        return when {
            d.island -> Scene.ISLAND
            d.hills || "himachal" in r || "uttarakhand" in r || "kashmir" in r || "ladakh" in r ||
                "sikkim" in r || "arunachal" in r -> Scene.MOUNTAINS
            "goa" in r || "kerala" in r || "andaman" in r || "pondicherry" in r -> Scene.COAST
            "rajasthan" in r || "gujarat" in r -> Scene.DESERT
            else -> Scene.OLDTOWN
        }
    }
}
