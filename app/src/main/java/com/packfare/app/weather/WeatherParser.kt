package com.packfare.app.weather

import java.time.LocalDate

/** One day of forecast. Temperatures in °C. */
data class WeatherDay(val date: LocalDate, val code: Int, val hiC: Int, val loC: Int, val rainPercent: Int) {
    val emoji: String get() = WeatherParser.emoji(code)
}

/** Reads Open-Meteo's daily forecast JSON (pure Kotlin, unit tested). */
object WeatherParser {
    fun emoji(code: Int): String = when (code) {
        0 -> "☀️"
        1, 2 -> "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..57 -> "🌦️"
        in 61..67 -> "🌧️"
        in 71..77 -> "❄️"
        in 80..82 -> "🌦️"
        85, 86 -> "❄️"
        in 95..99 -> "⛈️"
        else -> "🌡️"
    }

    private fun series(daily: String, name: String): List<String> {
        val m = Regex(""""$name"\s*:\s*\[(.*?)]""").find(daily) ?: return emptyList()
        return m.groupValues[1].split(',').map { it.trim().trim('"') }.filter { it.isNotEmpty() }
    }

    fun parse(json: String): List<WeatherDay> {
        val start = json.indexOf("\"daily\":{")
        if (start < 0) return emptyList()
        val daily = json.substring(start)
        val times = series(daily, "time")
        val codes = series(daily, "weather_code")
        val hi = series(daily, "temperature_2m_max")
        val lo = series(daily, "temperature_2m_min")
        val rain = series(daily, "precipitation_probability_max")
        return times.indices.mapNotNull { i ->
            val date = runCatching { LocalDate.parse(times[i]) }.getOrNull() ?: return@mapNotNull null
            WeatherDay(
                date = date,
                code = codes.getOrNull(i)?.toDoubleOrNull()?.toInt() ?: return@mapNotNull null,
                hiC = Math.round(hi.getOrNull(i)?.toDoubleOrNull() ?: return@mapNotNull null).toInt(),
                loC = Math.round(lo.getOrNull(i)?.toDoubleOrNull() ?: return@mapNotNull null).toInt(),
                rainPercent = rain.getOrNull(i)?.toDoubleOrNull()?.toInt() ?: 0,
            )
        }
    }
}
