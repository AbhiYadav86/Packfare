package com.packfare.app.weather

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 16-day forecast from Open-Meteo (free, no key). Fetched when online and kept on the phone for a day,
 * so a trip opened offline still shows the last forecast; with nothing saved and no connection, null.
 */
object WeatherClient {
    private const val UA = "Packfare/0.20 (Android travel budget app)"
    private const val FRESH_MS = 3L * 3600 * 1000
    private const val STALE_MS = 24L * 3600 * 1000

    suspend fun forecast(context: Context, lat: Double, lon: Double): List<WeatherDay>? = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "weather_${"%.2f".format(lat)}_${"%.2f".format(lon)}.json")
        val age = if (file.exists()) System.currentTimeMillis() - file.lastModified() else Long.MAX_VALUE
        if (age < FRESH_MS) return@withContext WeatherParser.parse(file.readText()).ifEmpty { null }
        val body = runCatching { download(lat, lon) }.getOrNull()
        if (body != null) {
            val days = WeatherParser.parse(body)
            if (days.isNotEmpty()) {
                file.writeText(body)
                return@withContext days
            }
        }
        if (age < STALE_MS) WeatherParser.parse(file.readText()).ifEmpty { null } else null
    }

    private fun download(lat: Double, lon: Double): String? {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=16"
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.setRequestProperty("User-Agent", UA)
            c.connectTimeout = 8_000
            c.readTimeout = 12_000
            if (c.responseCode == 200) c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8) else null
        } finally {
            c.disconnect()
        }
    }
}
