package com.packfare.app.domain

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class BlockKind(val emoji: String) { TRAVEL("🚕"), STAY("🛏️"), FOOD("🍽️"), SIGHT("📍"), REST("😴") }

/** One slice of the arrival day. Minutes are minutes after midnight; [dayOffset] 1 = the morning after. */
data class ArrivalBlock(
    val dayOffset: Int,
    val startMin: Int,
    val endMin: Int,
    val kind: BlockKind,
    val title: String,
    val detail: String,
    val perPersonPaise: Long,
)

data class ArrivalPlan(
    val arrivalMin: Int,
    val blocks: List<ArrivalBlock>,
    val late: Boolean,
    val headline: String,
) {
    /** What the arrival day itself costs per person (stay for the night included). */
    val firstDayPaise: Long get() = blocks.filter { it.dayOffset == 0 }.sumOf { it.perPersonPaise }

    /** Costs that land on the morning after (a slow start). */
    val nextMorningPaise: Long get() = blocks.filter { it.dayOffset > 0 }.sumOf { it.perPersonPaise }
}

/**
 * Turns "I land at 11:30 pm" or "my train gets in at 5:30 pm" into a realistic first day: how long it
 * takes to reach town, what's sensible once there, and what it costs. Pure maths, no network.
 */
object ArrivalPlanner {

    const val DEFAULT_SUNSET_MIN = 18 * 60 + 30
    private const val CHECK_IN_MIN = 14 * 60

    fun clock(minutes: Int): String {
        val m = ((minutes % 1440) + 1440) % 1440
        val h24 = m / 60
        val h = if (h24 % 12 == 0) 12 else h24 % 12
        return "%d:%02d %s".format(h, m % 60, if (h24 < 12) "am" else "pm")
    }

    /** "11:30", "1130" or "9" plus am/pm -> minutes after midnight; null if it isn't a time. */
    fun parse(text: String, pm: Boolean): Int? {
        val t = text.trim().replace(".", ":")
        val (h, m) = when {
            ":" in t -> t.substringBefore(":").toIntOrNull() to t.substringAfter(":").toIntOrNull()
            t.length in 3..4 -> t.dropLast(2).toIntOrNull() to t.takeLast(2).toIntOrNull()
            else -> t.toIntOrNull() to 0
        }
        if (h == null || m == null || h !in 1..12 || m !in 0..59) return null
        return ((h % 12) + if (pm) 12 else 0) * 60 + m
    }

    /** (minutes, paise per person) from the arrival airport to the town, falling back to a typical cab ride. */
    fun transferEstimate(dest: Destination): Pair<Int, Long> {
        val airport = FlightPlanner.candidatesFor(dest).firstOrNull()
        if (airport != null && !dest.lat.isNaN()) {
            val (paise, hours, km) = if (dest.isIndia) FareEstimator.transfer(dest, airport) else {
                val km = dest.airportKm ?: 15
                Triple((km * 20_00.0 * Math.pow(dest.costFactor, 0.8)).roundToLong().coerceAtLeast(30_000L), km / 40.0, km)
            }
            if (km > 0) return (hours * 60).toInt() to paise
        }
        return 30 to (30_000 * dest.costFactor).roundToLong()
    }

    /**
     * @param arrivalMin when the flight lands (or the train pulls in), minutes after midnight
     * @param transferMin minutes from the airport/station to the hotel
     * @param transferPaise what that ride costs for the whole party's share per person
     * @param international adds time for immigration and baggage
     * @param outing name of a nearby sight to suggest (null = a generic one)
     */
    fun plan(
        dest: Destination,
        arrivalMin: Int,
        style: TravelStyle,
        transferMin: Int,
        transferPaise: Long,
        international: Boolean = !dest.isIndia,
        outing: String? = null,
        sunsetMin: Int = DEFAULT_SUNSET_MIN,
        flight: Boolean = true,
    ): ArrivalPlan {
        val day = dest.baseline.forStyle(style)
        val exit = arrivalMin + if (!flight) 15 else if (international) 75 else 45
        val ride = max(transferMin, 20)
        val atTown = exit + ride
        val night = atTown >= 21 * 60 || arrivalMin < 5 * 60
        val late = atTown >= 22 * 60 + 30 || arrivalMin < 5 * 60
        val sight = outing ?: "a sight close to your stay"
        val blocks = mutableListOf<ArrivalBlock>()

        fun frac(p: Long, f: Double) = (p * f).roundToLong()
        val cabPaise = if (night) frac(transferPaise, 1.25) else transferPaise

        blocks += ArrivalBlock(
            0, arrivalMin, atTown, BlockKind.TRAVEL,
            if (flight) "Land, clear the airport, ride to your stay" else "Arrive, ride to your stay",
            (if (flight) "About ${exit - arrivalMin} min to get out" + if (international) " (immigration and bags)" else "" else "A short walk out of the station") +
                ", then ~$ride min to town." + if (night) " Night rides cost about a quarter more; book a pre-paid cab or your stay's pickup." else "",
            cabPaise,
        )

        if (late) {
            val offset = if (arrivalMin < 5 * 60) 0 else 1
            blocks += ArrivalBlock(
                0, atTown, atTown + 30, BlockKind.STAY, "Check in and sleep",
                "Tell the stay you're arriving late. Tonight's stay is paid either way.", day.stayPaise,
            )
            if (atTown < 23 * 60 + 30) {
                blocks += ArrivalBlock(0, atTown + 30, atTown + 60, BlockKind.FOOD, "Late snack", "Something simple nearby or from the stay.", frac(day.foodPaise, 0.15))
            }
            val wake = max(9 * 60, if (arrivalMin < 5 * 60) 9 * 60 else 9 * 60)
            blocks += ArrivalBlock(offset, wake, wake + 45, BlockKind.FOOD, "Slow breakfast", "No alarm: you travelled through the night.", frac(day.foodPaise, 0.2))
            blocks += ArrivalBlock(
                offset, wake + 75, wake + 195, BlockKind.SIGHT, "2 hours: $sight",
                "A short, easy outing before the real first day.", frac(day.activitiesPaise, 0.4) + frac(day.localTransportPaise, 0.2),
            )
            return ArrivalPlan(arrivalMin, blocks, true, "Landing ${clock(arrivalMin)}: in your room by ${clock(atTown)}; a gentle 2-hour outing in the morning.")
        }

        var cursor = atTown
        if (atTown < CHECK_IN_MIN) {
            blocks += ArrivalBlock(0, cursor, cursor + 30, BlockKind.STAY, "Drop bags, early check-in if you can", "Rooms are usually ready from 2 pm; most stays keep bags free.", day.stayPaise)
            cursor += 30
            if (cursor < 14 * 60 + 30) {
                blocks += ArrivalBlock(0, cursor, cursor + 60, BlockKind.FOOD, "Lunch", "Eat where locals do, a few streets from the stay.", frac(day.foodPaise, 0.35))
                cursor += 60
            }
        } else {
            blocks += ArrivalBlock(0, cursor, cursor + 30, BlockKind.STAY, "Check in", "Freshen up before heading out.", day.stayPaise)
            cursor += 45
        }

        val outingEnd = min(cursor + 180, if (cursor + 90 <= sunsetMin) sunsetMin else min(cursor + 90, 22 * 60))
        val outingLen = outingEnd - cursor
        if (outingLen >= 45) {
            val hours = outingLen / 60.0
            val title = if (outingLen >= 150) "Explore: $sight" else "Short outing: $sight"
            blocks += ArrivalBlock(
                0, cursor, outingEnd, BlockKind.SIGHT, title,
                if (cursor + 90 <= sunsetMin) "Daylight is on your side; be back by dusk." else "An evening walk while the town comes alive.",
                frac(day.activitiesPaise, min(1.0, hours / 5.0)) + frac(day.localTransportPaise, 0.3),
            )
            cursor = outingEnd
        }
        if (cursor < 21 * 60 + 30) {
            val dinnerAt = max(cursor + 15, 19 * 60)
            blocks += ArrivalBlock(0, dinnerAt, dinnerAt + 60, BlockKind.FOOD, "Dinner", "Try the local speciality.", frac(day.foodPaise, 0.4))
            cursor = dinnerAt + 60
        }
        if (blocks.none { it.kind == BlockKind.FOOD && it.title == "Lunch" }) {
            blocks += ArrivalBlock(0, cursor, cursor + 30, BlockKind.REST, "Early night", "Tomorrow is a full day.", 0L)
        }
        val head = if (outingLen >= 45) "Arriving ${clock(arrivalMin)}: at your stay by ${clock(atTown)}, then ${if (outingLen >= 150) "a proper afternoon out" else "a short outing"}."
        else "Arriving ${clock(arrivalMin)}: at your stay by ${clock(atTown)}; settle in and rest."
        return ArrivalPlan(arrivalMin, blocks.sortedWith(compareBy({ it.dayOffset }, { it.startMin })), false, head)
    }
}
