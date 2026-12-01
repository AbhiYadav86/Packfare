@file:OptIn(ExperimentalLayoutApi::class)

package com.packfare.app.ui.trip

import androidx.compose.foundation.layout.Arrangement
import com.packfare.app.ui.components.PackfareCard
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.packfare.app.data.TripEntity
import com.packfare.app.domain.ArrivalPlan
import com.packfare.app.domain.ArrivalPlanner
import com.packfare.app.domain.Currencies
import com.packfare.app.domain.Destination
import com.packfare.app.domain.Destinations
import com.packfare.app.domain.Money
import com.packfare.app.domain.TravelStyle
import com.packfare.app.domain.Visa
import com.packfare.app.domain.VisaKind

private val ARRIVAL_PRESETS = listOf(
    "Early morning" to 6 * 60,
    "Morning" to 9 * 60,
    "Afternoon" to 13 * 60 + 30,
    "Evening" to 17 * 60 + 30,
    "Night" to 21 * 60,
    "Very late" to 23 * 60 + 30,
)

/** The first place on a trip that you actually travel to (the stop after the starting city, if there is one). */
internal fun firstStop(trip: TripEntity?, legs: List<LegRow>): Destination? {
    val name = legs.firstOrNull()?.leg?.toName
        ?: trip?.destination?.split("→")?.map { it.trim() }?.let { it.getOrNull(1) ?: it.firstOrNull() }
    return name?.let { Destinations.find(it) }
}

/** Every foreign country on the trip, in order, for the visa cards. */
internal fun foreignStops(trip: TripEntity?, legs: List<LegRow>): List<Destination> {
    val names = buildList {
        legs.forEach { add(it.leg.fromName); add(it.leg.toName) }
        trip?.destination?.split("→")?.forEach { add(it.trim()) }
    }
    return names.mapNotNull { Destinations.find(it) }.filter { !it.isIndia }.distinctBy { it.iso }
}

/**
 * "When do you arrive?" and what the first day looks like at that hour: a late flight goes straight to bed,
 * an evening arrival gets a short outing and dinner, a morning one gets a proper day.
 */
@Composable
fun ArrivalDayCard(
    stop: Destination?,
    style: TravelStyle,
    arrivalMinute: Int?,
    flight: Boolean,
    firstSight: String?,
    onSetArrival: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    /** false = only the time picker and a one-line summary; the timed plan is drawn in the day-by-day timeline. */
    showPlan: Boolean = true,
) {
    if (stop == null) return
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var pm by remember { mutableStateOf(true) }
    PackfareCard(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🛬 Your arrival day in ${stop.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (arrivalMinute == null || editing) {
                Text(
                    "When do you reach ${stop.name}? Packfare shapes the first day and its budget around it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ARRIVAL_PRESETS.forEach { (label, min) ->
                        FilterChip(
                            selected = arrivalMinute == min,
                            onClick = { onSetArrival(min); editing = false },
                            label = { Text(label + " · " + ArrivalPlanner.clock(min)) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(5) },
                        label = { Text("Exact time, e.g. 11:30") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(selected = !pm, onClick = { pm = false }, label = { Text("am") })
                    FilterChip(selected = pm, onClick = { pm = true }, label = { Text("pm") })
                }
                val parsed = ArrivalPlanner.parse(text, pm)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { parsed?.let { onSetArrival(it); editing = false } }, enabled = parsed != null) { Text("Use this time") }
                    if (arrivalMinute != null) TextButton(onClick = { editing = false }) { Text("Cancel") }
                }
            } else {
                val (transferMin, transferPaise) = ArrivalPlanner.transferEstimate(stop)
                val plan = ArrivalPlanner.plan(
                    dest = stop, arrivalMin = arrivalMinute, style = style,
                    transferMin = transferMin, transferPaise = transferPaise,
                    outing = firstSight, flight = flight,
                )
                if (showPlan) ArrivalPlanBody(stop, plan)
                else Text(plan.headline + " The timed plan is on Day 1 below.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editing = true }) { Text("Change time") }
                    TextButton(onClick = { onSetArrival(null) }) { Text("Clear") }
                }
            }
        }
    }
}

@Composable
private fun ArrivalPlanBody(stop: Destination, plan: ArrivalPlan) {
    Text(plan.headline, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    plan.blocks.forEach { b ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.width(78.dp)) {
                Text(
                    (if (b.dayOffset > 0) "Next day\n" else "") + ArrivalPlanner.clock(b.startMin),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(b.kind.emoji + " " + b.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(b.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (b.perPersonPaise > 0) {
                Text("≈ " + Currencies.both(b.perPersonPaise, stop), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Text(
        "Arrival-day budget ≈ ${Currencies.both(plan.firstDayPaise, stop)} per person" +
            if (plan.nextMorningPaise > 0) ", plus ≈ ${Currencies.both(plan.nextMorningPaise, stop)} the next morning" else "",
        style = MaterialTheme.typography.titleSmall,
    )
    Text(
        "Rough planning numbers: check flight times against real traffic and immigration queues.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Entry rules for an Indian passport, one card per foreign country on the trip. */
@Composable
fun VisaCard(stop: Destination, modifier: Modifier = Modifier, startDate: java.time.LocalDate? = null) {
    val rule = Visa.forDestination(stop) ?: return
    val uri = LocalUriHandler.current
    val tone = when (rule.kind) {
        VisaKind.FREE, VisaKind.ON_ARRIVAL -> MaterialTheme.colorScheme.primaryContainer
        VisaKind.E_VISA, VisaKind.ETA -> MaterialTheme.colorScheme.secondaryContainer
        VisaKind.REQUIRED -> MaterialTheme.colorScheme.tertiaryContainer
    }
    PackfareCard(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = tone)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🛂 Visa for ${rule.country}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(rule.kind.emoji + " " + rule.headline, style = MaterialTheme.typography.titleSmall)
            Text(rule.advice, style = MaterialTheme.typography.bodySmall)
            rule.slowNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium) }
            if (rule.leadDays > 0) {
                val by = startDate?.minusDays(rule.leadDays.toLong())
                val today = java.time.LocalDate.now()
                Text(
                    if (by != null) "⏰ Start by ${by.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))} (about ${rule.leadDays / 7} weeks before you fly)" +
                        if (by.isBefore(today)) ". That date has passed: apply today and check the fastest option." else ""
                    else "⏰ Start about ${rule.leadDays / 7} weeks before you fly.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                "For Indian passport holders, as of ${Visa.asOf}. Rules change: always confirm on the official government site before you book.",
                style = MaterialTheme.typography.labelSmall,
            )
            OutlinedButton(onClick = { uri.openUri(Visa.officialSearchUrl(rule.country)) }) { Text("Find the official site") }
        }
    }
}
