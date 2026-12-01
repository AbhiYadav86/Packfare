package com.packfare.app.domain

enum class VisaKind(val label: String, val emoji: String) {
    FREE("Visa-free", "✅"),
    ON_ARRIVAL("Visa on arrival", "🛬"),
    E_VISA("e-Visa", "💻"),
    ETA("Online travel authorisation", "💻"),
    REQUIRED("Visa needed in advance", "📄"),
}

/** Entry rule for a holder of an Indian passport. */
data class VisaRule(val iso: String, val country: String, val kind: VisaKind, val days: Int?) {
    val headline: String
        get() = if (kind == VisaKind.FREE && days != null) "Visa-free for up to $days days" else kind.label

    /** How many days before departure to start the application. */
    val leadDays: Int
        get() = when (kind) {
            VisaKind.FREE, VisaKind.ON_ARRIVAL -> 0
            VisaKind.ETA -> 5
            VisaKind.E_VISA -> 21
            VisaKind.REQUIRED -> if (iso in SLOW_EMBASSIES) 120 else 60
        }

    /** Extra line for countries whose interview slots are known to book out for months. */
    val slowNote: String?
        get() = if (kind == VisaKind.REQUIRED && iso in SLOW_EMBASSIES) {
            "Interview appointments here can be booked out for months. Book the earliest slot you can, and keep flights and stays refundable until the visa is stamped."
        } else null

    val advice: String
        get() = when (kind) {
            VisaKind.FREE -> "No visa needed for a short tourist stay. Carry a passport valid 6 months beyond your trip and an onward ticket."
            VisaKind.ON_ARRIVAL -> "Get the visa at the airport on arrival. Carry cash for the fee, passport photos, a return ticket and proof of your stay."
            VisaKind.E_VISA -> "Apply online on the official e-visa site before you fly. It usually takes a few days, so apply 2–3 weeks ahead."
            VisaKind.ETA -> "Get an electronic travel authorisation online before you fly. It's quick, but do it before booking non-refundable stays."
            VisaKind.REQUIRED -> "Apply at the embassy, consulate or its visa centre before you travel. Allow several weeks and keep your bookings flexible."
        }
}

private val SLOW_EMBASSIES = setOf("US", "CA", "GB", "AU", "NZ")

/** Visa rules from the open passport-index-data set; a planning aid, not legal advice. */
object Visa {
    val asOf: String get() = WorldData.VISA_AS_OF

    private val rules: Map<String, Pair<VisaKind, Int?>> =
        Regex("""([A-Z]{2})=([a-z0-9]+)""").findAll(WorldData.VISA_IN).associate { m ->
            val code = m.groupValues[2]
            val days = code.toIntOrNull()
            val kind = when {
                days != null -> VisaKind.FREE
                code == "f" -> VisaKind.FREE
                code == "a" -> VisaKind.ON_ARRIVAL
                code == "e" -> VisaKind.E_VISA
                code == "t" -> VisaKind.ETA
                else -> VisaKind.REQUIRED
            }
            m.groupValues[1] to (kind to days)
        }

    /** Null for India itself or a country we have no data for. */
    fun forDestination(d: Destination): VisaRule? {
        if (d.isIndia) return null
        val (kind, days) = rules[d.iso] ?: return null
        return VisaRule(d.iso, d.country, kind, days)
    }

    /** A search for the official source; the app never guesses a government URL. */
    fun officialSearchUrl(country: String): String =
        "https://www.google.com/search?q=" + java.net.URLEncoder.encode("$country visa for Indian citizens official government site", "UTF-8")
}
