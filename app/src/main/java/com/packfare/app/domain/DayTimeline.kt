package com.packfare.app.domain

import kotlin.math.roundToLong

enum class ItemSource { ARRIVAL, TRAVEL, MEAL, SUGGESTION, USER }

/**
 * One row on a day's timeline. Times are minutes after midnight. [flexible] means "sometime that day"
 * (an activity you added without a time).
 */
data class TimedItem(
    val startMin: Int,
    val endMin: Int,
    val kind: BlockKind,
    val title: String,
    val detail: String,
    val perPersonPaise: Long,
    val source: ItemSource,
    val flexible: Boolean = false,
    val idea: ActivityIdea? = null,
    val activityId: Long? = null,
    val done: Boolean = false,
)

/** An activity or meeting the traveller added themselves. [startMin] null = no time chosen. */
data class UserEntry(val id: Long, val title: String, val startMin: Int?, val costPaise: Long, val done: Boolean, val note: String? = null)

/**
 * Turns each [ItineraryDay] into a timed list (breakfast, sights, lunch, dinner, the journey on
 * travel days, the arrival plan on day 1) and slots in the traveller's own items. Pure maths.
 */
object DayTimeline {
    const val BREAKFAST = 9 * 60
    const val LUNCH = 13 * 60
    const val DINNER = 19 * 60 + 30

    /**
     * @param arrival the arrival-day plan when the traveller gave an arrival time (day 1 only)
     * @param carryOver arrival-plan items that spill into this morning (a late landing), shown first
     */
    fun build(
        day: ItineraryDay,
        dest: Destination?,
        style: TravelStyle,
        arrival: ArrivalPlan? = null,
        carryOver: List<ArrivalBlock> = emptyList(),
        user: List<UserEntry> = emptyList(),
        isLastDay: Boolean = false,
    ): List<TimedItem> {
        val out = mutableListOf<TimedItem>()
        val costs = dest?.baseline?.forStyle(style)
        fun food(f: Double) = costs?.foodPaise?.let { (it * f).roundToLong() } ?: 0L

        var cursor = BREAKFAST
        var skipBreakfast = false

        if (arrival != null) {
            arrival.blocks.filter { it.dayOffset == 0 }.forEach { out += it.toItem() }
        } else if (carryOver.isNotEmpty()) {
            carryOver.forEach { out += it.toItem() }
            cursor = (carryOver.maxOf { it.endMin }).coerceAtLeast(BREAKFAST)
            skipBreakfast = true
        } else {
            day.travel?.let { t ->
                val start = if (t.option.overnight || t.option.hours >= 8) 7 * 60 else 8 * 60 + 30
                val end = start + (t.option.hours * 60).toInt().coerceAtLeast(30)
                out += TimedItem(
                    start, end, BlockKind.TRAVEL,
                    "${t.option.mode.emoji} ${t.from.name} to ${t.to.name}",
                    "About ${formatHours(t.option.hours)}" + (t.option.note?.let { " · $it" } ?: ""),
                    t.option.farePaise, ItemSource.TRAVEL,
                )
                cursor = end + 45
                skipBreakfast = start < BREAKFAST
            }
        }

        val travelDayWithArrival = arrival != null
        if (!travelDayWithArrival) {
            if (!skipBreakfast && !(isLastDay && day.travel != null)) {
                out += TimedItem(BREAKFAST, BREAKFAST + 45, BlockKind.FOOD, "Breakfast near the stay", "Start slow; ask the stay what locals eat.", food(0.2), ItemSource.MEAL)
            }
            val slots = intArrayOf(maxOf(10 * 60 + 30, cursor), maxOf(15 * 60, cursor + 150))
            day.activities.take(2).forEachIndexed { i, idea ->
                val len = 120
                out += TimedItem(
                    slots[i], slots[i] + len, BlockKind.SIGHT, idea.name,
                    listOf(idea.costLabel, idea.note).filter { it.isNotBlank() }.joinToString(" · "),
                    idea.planPaise, ItemSource.SUGGESTION, idea = idea,
                )
            }
            if (!(isLastDay && day.travel != null && out.any { it.source == ItemSource.TRAVEL && it.endMin > LUNCH })) {
                if (out.none { it.startMin in (LUNCH - 30)..(LUNCH + 60) && it.source != ItemSource.MEAL }) {
                    out += TimedItem(LUNCH, LUNCH + 60, BlockKind.FOOD, "Lunch", "Eat where locals do, a few streets from the sights.", food(0.35), ItemSource.MEAL)
                }
                if (!isLastDay) {
                    out += TimedItem(DINNER, DINNER + 90, BlockKind.FOOD, "Dinner", "Try the local speciality.", food(0.35), ItemSource.MEAL)
                }
            }
        }

        user.forEach { u ->
            val t = u.startMin
            out += TimedItem(
                t ?: (17 * 60), (t ?: (17 * 60)) + 60, BlockKind.SIGHT, u.title, u.note.orEmpty(), u.costPaise,
                ItemSource.USER, flexible = t == null, activityId = u.id, done = u.done,
            )
        }
        return out.sortedWith(compareBy({ it.startMin }, { it.source.ordinal }))
    }

    private fun ArrivalBlock.toItem() = TimedItem(startMin, endMin, kind, title, detail, perPersonPaise, ItemSource.ARRIVAL)

    private fun formatHours(h: Double): String {
        val total = (h * 60).toInt()
        return if (total < 60) "$total min" else if (total % 60 == 0) "${total / 60} h" else "${total / 60} h ${total % 60} min"
    }

    /** "9:00 am" style clock for a row; minutes past midnight wrap. */
    fun clock(min: Int): String = ArrivalPlanner.clock(min)

    /** Late-landing morning items to show on day 2. */
    fun carryOver(arrival: ArrivalPlan?): List<ArrivalBlock> = arrival?.blocks?.filter { it.dayOffset > 0 }.orEmpty()
}
