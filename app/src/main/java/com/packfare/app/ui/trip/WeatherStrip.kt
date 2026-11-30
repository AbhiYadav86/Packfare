package com.packfare.app.ui.trip

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.packfare.app.domain.Destination
import com.packfare.app.weather.WeatherClient
import com.packfare.app.weather.WeatherDay
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * A week of forecast for the trip's current place, on the Today header (white text on the green card).
 * Draws nothing until a forecast arrives, so offline with nothing saved there is simply no strip.
 */
@Composable
fun WeatherStrip(place: Destination?, tripStart: LocalDate?, modifier: Modifier = Modifier) {
    if (place == null || place.lat.isNaN()) return
    val context = LocalContext.current
    var days by remember(place.name) { mutableStateOf<List<WeatherDay>?>(null) }
    LaunchedEffect(place.name) { days = WeatherClient.forecast(context, place.lat, place.lon) }
    val all = days ?: return
    val today = LocalDate.now()
    // Before the trip, show the days of the trip itself when they're inside the 16-day window.
    val from = tripStart?.takeIf { it.isAfter(today) && all.any { d -> d.date == it } } ?: today
    val shown = all.filter { !it.date.isBefore(from) }.take(7)
    if (shown.isEmpty()) return

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Weather in ${place.name.substringBefore(" (")}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            shown.forEach { d ->
                Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (d.date == today) "Today" else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                        color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall,
                    )
                    Text(d.emoji, style = MaterialTheme.typography.titleLarge)
                    Text("${d.hiC}°", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("${d.loC}°", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                    if (d.rainPercent >= 30) Text("💧${d.rainPercent}%", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 1.dp))
                }
            }
        }
    }
}
