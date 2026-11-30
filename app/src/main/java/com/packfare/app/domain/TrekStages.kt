package com.packfare.app.domain

/** One day on the trail: the route, rough walking hours, height change and where you sleep. */
data class TrekStage(val route: String, val hours: Int, val ascentM: Int, val overnight: String)

/** Day-by-day outline for a well-known trek, plus how far ahead to sort out permits and huts. */
data class TrekPlan(val name: String, val bookAheadDays: Int, val permit: String, val stages: List<TrekStage>) {
    /** "Book N days ahead" in friendly words. */
    fun reminder(): String {
        val ahead = when {
            bookAheadDays >= 60 -> "about ${bookAheadDays / 30} months"
            bookAheadDays >= 14 -> "about ${bookAheadDays / 7} weeks"
            else -> "$bookAheadDays days"
        }
        return "Sort out permits and beds $ahead before you start. $permit."
    }
}

/**
 * Typical itineraries for the best-known treks. Stage times and heights are typical, not exact:
 * weather, fitness and route changes move them. Treks not listed just show their length.
 */
object TrekStages {
    private val plans: Map<String, TrekPlan> by lazy { load() }

    fun of(name: String): TrekPlan? = plans[name]
    val count: Int get() = plans.size

    private val STAGE = Regex("""^(.*) \((\d+)h, ([+-]?\d+)m\) (.*)$""")

    private fun load(): Map<String, TrekPlan> {
        val text = TrekStages::class.java.getResourceAsStream("/packfare/trek_stages.txt")
            ?.bufferedReader()?.use { it.readText() } ?: return emptyMap()
        val out = HashMap<String, TrekPlan>()
        for (line in text.lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val f = line.split('|')
            if (f.size < 4) continue
            val stages = f[3].split(';').mapNotNull { s ->
                val m = STAGE.matchEntire(s.trim()) ?: return@mapNotNull null
                TrekStage(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.groupValues[4])
            }
            if (stages.isEmpty()) continue
            out[f[0]] = TrekPlan(f[0], f[1].toIntOrNull() ?: 0, f[2], stages)
        }
        return out
    }
}
