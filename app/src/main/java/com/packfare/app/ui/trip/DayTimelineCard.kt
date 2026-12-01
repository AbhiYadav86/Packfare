package com.packfare.app.ui.trip

import androidx.compose.foundation.background
import com.packfare.app.ui.components.PackfareCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.packfare.app.data.ActivityEntity
import com.packfare.app.domain.ArrivalPlanner
import com.packfare.app.domain.BlockKind
import com.packfare.app.domain.Currencies
import com.packfare.app.domain.DayTimeline
import com.packfare.app.domain.Destination
import com.packfare.app.domain.Destinations
import com.packfare.app.domain.ItemSource
import com.packfare.app.domain.ItineraryDay
import com.packfare.app.domain.Money
import com.packfare.app.domain.TimedItem
import com.packfare.app.domain.TravelStyle
import com.packfare.app.domain.UserEntry
import java.time.format.DateTimeFormatter

private val headerFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

/**
 * The day-by-day plan as a timeline: every day has times (breakfast, sights, lunch, dinner, the journey,
 * the arrival plan on day 1), your own activities and meetings slot in at the time you give them,
 * and each day has its own "add" button.
 */
@Composable
internal fun DayTimelineCard(
    plan: List<ItineraryDay>,
    activities: List<ActivityEntity>,
    style: TravelStyle,
    stop: Destination?,
    arrivalMinute: Int?,
    flight: Boolean,
    onAddSuggestion: (title: String, dayEpoch: Long?, costPaise: Long, note: String?, startMin: Int?) -> Unit,
    onSetDone: (ActivityEntity, Boolean) -> Unit,
    onDelete: (ActivityEntity) -> Unit,
    onAddActivity: (dayEpoch: Long?) -> Unit,
    onLogBill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var detail by remember { mutableStateOf<ActivityDetail?>(null) }
    detail?.let { d -> ActivityDetailDialog(d, onDismiss = { detail = null }) }

    PackfareCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🗓️ Your plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = { onAddActivity(null) }) { Text("+ Activity") }
            }
            if (plan.isEmpty()) {
                Text(
                    "Add a place and dates to your trip (pencil icon) to get a day-by-day plan with times. " +
                        "You can still add your own activities and meetings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val arrivalPlan = if (stop != null && arrivalMinute != null) {
                val (transferMin, transferPaise) = ArrivalPlanner.transferEstimate(stop)
                ArrivalPlanner.plan(
                    dest = stop, arrivalMin = arrivalMinute, style = style,
                    transferMin = transferMin, transferPaise = transferPaise,
                    outing = plan.firstOrNull()?.activities?.firstOrNull()?.name, flight = flight,
                )
            } else null

            val shownIds = mutableSetOf<Long>()
            plan.forEachIndexed { index, d ->
                val dayEpoch = d.date?.toEpochDay()
                val mine = activities.filter { a -> dayEpoch != null && a.dayEpoch == dayEpoch }
                shownIds += mine.map { it.id }
                val dest = Destinations.find(d.place)
                // Ideas already added to the plan show as your own items, so hide the suggestion.
                val fresh = d.copy(activities = d.activities.filter { idea -> mine.none { it.title == idea.name } })
                val items = DayTimeline.build(
                    day = fresh, dest = dest, style = style,
                    arrival = if (index == 0) arrivalPlan else null,
                    carryOver = if (index == 1) DayTimeline.carryOver(arrivalPlan) else emptyList(),
                    user = mine.map { UserEntry(it.id, it.title, it.startMin, it.costPaise, it.done, it.note) },
                    isLastDay = index == plan.lastIndex,
                )
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Day ${d.day}" + (d.date?.let { " · ${it.format(headerFormat)}" } ?: "") + " · ${d.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (index == 0 && arrivalPlan != null && arrivalPlan.late) {
                    Text(
                        "Landing after midnight? Your night counts from the day before: book the hotel from the night before and tell them you arrive late.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items.forEachIndexed { i, item ->
                    TimelineRow(
                        item = item, dest = dest, isLast = i == items.lastIndex,
                        entity = item.activityId?.let { id -> mine.firstOrNull { it.id == id } },
                        onSetDone = onSetDone, onDelete = onDelete, onLogBill = onLogBill,
                        onAdd = {
                            item.idea?.let { idea ->
                                onAddSuggestion(idea.name, dayEpoch, idea.planPaise, idea.note.takeIf { it.isNotBlank() }, item.startMin)
                            }
                        },
                        onOpen = {
                            val idea = item.idea
                            if (idea != null) {
                                detail = ActivityDetail(
                                    idea.name, d.place, idea.costLabel, idea.detail.ifBlank { idea.note },
                                    actionLabel = "+ Add to Day ${d.day}",
                                    onAction = { onAddSuggestion(idea.name, dayEpoch, idea.planPaise, idea.note.takeIf { it.isNotBlank() }, item.startMin) },
                                )
                            }
                        },
                    )
                }
                OutlinedButton(onClick = { onAddActivity(dayEpoch) }, modifier = Modifier.fillMaxWidth()) {
                    Text("+ Add an activity or meeting")
                }
            }

            val others = activities.filter { it.id !in shownIds }
            if (others.isNotEmpty()) {
                HorizontalDivider()
                Text("Other activities", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                others.forEach { a ->
                    TimelineRow(
                        item = TimedItem(a.startMin ?: 0, (a.startMin ?: 0) + 60, BlockKind.SIGHT, a.title, a.note.orEmpty(), a.costPaise, ItemSource.USER, flexible = a.startMin == null, activityId = a.id, done = a.done),
                        dest = null, isLast = false, entity = a,
                        onSetDone = onSetDone, onDelete = onDelete, onLogBill = onLogBill, onAdd = {}, onOpen = {},
                    )
                }
            }
            Text(
                "Times and prices are estimates per person; check opening hours and traffic. " +
                    "Place details: Wikivoyage and Wikipedia contributors, CC BY-SA.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TimelineRow(
    item: TimedItem,
    dest: Destination?,
    isLast: Boolean,
    entity: ActivityEntity?,
    onSetDone: (ActivityEntity, Boolean) -> Unit,
    onDelete: (ActivityEntity) -> Unit,
    onLogBill: () -> Unit,
    onAdd: () -> Unit,
    onOpen: () -> Unit,
) {
    val dotColor = when (item.kind) {
        BlockKind.TRAVEL -> Color(0xFF2F6DA8)
        BlockKind.STAY -> Color(0xFF9A5B3C)
        BlockKind.REST -> Color(0xFF9A5B3C)
        BlockKind.FOOD -> Color(0xFF2E7D5B)
        BlockKind.SIGHT -> Color(0xFF2E7D5B)
    }
    val tint = when (item.source) {
        ItemSource.USER -> MaterialTheme.colorScheme.secondaryContainer
        ItemSource.SUGGESTION -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Text(
            if (item.flexible) "Any time" else DayTimeline.clock(item.startMin),
            modifier = Modifier.width(66.dp).padding(top = 14.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 16.dp).size(10.dp).clip(CircleShape).background(dotColor))
            if (!isLast) Box(Modifier.width(2.dp).weight(1f).background(MaterialTheme.colorScheme.outlineVariant))
        }
        PackfareCard(
            Modifier.weight(1f).padding(start = 6.dp, bottom = 8.dp).let { if (item.idea != null) it.clickable(onClick = onOpen) else it },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = tint),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (entity != null) {
                    Checkbox(checked = entity.done, onCheckedChange = { onSetDone(entity, it) })
                }
                Column(Modifier.weight(1f)) {
                    Text(item.kind.emoji + " " + item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (item.detail.isNotBlank()) {
                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                    }
                    if (item.perPersonPaise > 0) {
                        val cost = if (dest != null) Currencies.both(item.perPersonPaise, dest) else Money.format(item.perPersonPaise)
                        Text("≈ $cost", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    if (entity != null && entity.done && entity.costPaise > 0) {
                        TextButton(onClick = onLogBill) { Text("🧾 Log bill") }
                    }
                }
                if (item.idea != null) TextButton(onClick = onAdd) { Text("+ Add") }
                if (entity != null) TextButton(onClick = { onDelete(entity) }) { Text("Remove") }
            }
        }
    }
}
