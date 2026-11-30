package com.packfare.app.fx

import android.content.Context
import com.packfare.app.domain.Currencies
import com.packfare.app.domain.FxParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Daily reference exchange rates from Frankfurter (free, no key; European Central Bank data). Fetched when
 * online and kept on the phone for a day. Currencies the ECB doesn't publish keep Packfare's built-in
 * approximate rates, which the UI marks as approximate.
 */
object FxClient {
    private const val UA = "Packfare/0.22 (Android travel budget app)"
    private const val FRESH_MS = 20L * 3600 * 1000

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "fx_inr.json")
        val age = if (file.exists()) System.currentTimeMillis() - file.lastModified() else Long.MAX_VALUE
        if (file.exists()) apply(file.readText())
        if (age < FRESH_MS) return@withContext
        val body = runCatching { download() }.getOrNull() ?: return@withContext
        if (apply(body)) file.writeText(body)
    }

    private fun apply(json: String): Boolean {
        val rates = FxParser.parse(json)
        if (rates.size < 5) return false
        Currencies.update(rates)
        return true
    }

    private fun download(): String? {
        val c = URL("https://api.frankfurter.dev/v2/rates?base=INR").openConnection() as HttpURLConnection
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
