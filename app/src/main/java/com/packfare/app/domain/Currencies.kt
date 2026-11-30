package com.packfare.app.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Currency conversion for a global trip. The app's money stays in rupees (paise); destinations show the
 * local amount next to it. Rates are rupees per one unit of a currency: bundled approximate values, replaced
 * by live ones (Frankfurter, ECB reference rates) when the phone is online.
 */
object Currencies {

    /** Approximate rupees per 1 unit. Only a fallback; always shown with "≈". */
    private val FALLBACK: Map<String, Double> = mapOf(
        "INR" to 1.0, "MNT" to 0.025, "DZD" to 0.66, "MKD" to 1.65, "PYG" to 0.0114, "NGN" to 0.058, "XOF" to 0.155, "TJS" to 8.1, "MDL" to 5.1, "PGK" to 21.5, "AOA" to 0.097, "MWK" to 0.05, "MZN" to 1.38, "CVE" to 0.92, "WST" to 31.0, "SZL" to 5.0, "TTD" to 13.0, "GYD" to 0.42, "SRD" to 2.4, "LSL" to 5.0, "BBD" to 44.0, "XCD" to 32.6, "BND" to 68.0, "GMD" to 1.25, "SAR" to 23.5, "KWD" to 287.0, "BHD" to 233.0, "ILS" to 26.0, "KZT" to 0.17, "KGS" to 1.0, "AZN" to 51.7, "BDT" to 0.72, "PKR" to 0.31, "USD" to 88.0, "EUR" to 102.0, "GBP" to 117.0, "AED" to 24.0, "SGD" to 68.0, "THB" to 2.7,
        "VND" to 0.0034, "KHR" to 0.022, "LAK" to 0.004, "MYR" to 21.0, "IDR" to 0.0053, "PHP" to 1.52,
        "JPY" to 0.58, "KRW" to 0.062, "CNY" to 12.4, "HKD" to 11.3, "TWD" to 2.85, "NPR" to 0.625, "BTN" to 1.0,
        "LKR" to 0.29, "MVR" to 5.7, "OMR" to 229.0, "JOD" to 124.0, "QAR" to 24.0, "TRY" to 2.1, "EGP" to 1.8,
        "MAD" to 9.6, "GEL" to 32.5, "AMD" to 0.23, "UZS" to 0.0072, "CHF" to 110.0, "CZK" to 4.2, "HUF" to 0.26,
        "PLN" to 24.0, "ISK" to 0.72, "NOK" to 8.8, "SEK" to 9.3, "DKK" to 13.7, "CAD" to 63.0, "MXN" to 4.8,
        "PEN" to 26.0, "COP" to 0.023, "ARS" to 0.062, "BRL" to 16.2, "CLP" to 0.093, "ZAR" to 5.0, "KES" to 0.68,
        "TZS" to 0.036, "MUR" to 1.95, "AUD" to 58.0, "NZD" to 51.0, "FJD" to 39.0,
        "BAM" to 52.0, "RSD" to 0.87, "ALL" to 1.05, "BGN" to 52.0, "RON" to 20.5, "BOB" to 12.7, "UYU" to 2.2,
        "CRC" to 0.17, "CUP" to 3.7, "DOP" to 1.4, "JMD" to 0.56, "BSD" to 88.0, "GTQ" to 11.4, "NIO" to 2.4,
        "HNL" to 3.4, "BZD" to 44.0, "ETB" to 0.65, "RWF" to 0.061, "UGX" to 0.024, "ZMW" to 3.4, "NAD" to 5.0,
        "BWP" to 6.4, "TND" to 29.0, "SCR" to 6.2, "MGA" to 0.019, "GHS" to 7.3, "XOF" to 0.155, "XPF" to 0.85,
    )

    private val SYMBOLS = mapOf(
        "USD" to "$", "EUR" to "€", "GBP" to "£", "JPY" to "¥", "THB" to "฿", "KRW" to "₩", "VND" to "₫",
        "PHP" to "₱", "CNY" to "¥", "INR" to "₹", "TRY" to "₺",
    )

    @Volatile
    private var live: Map<String, Double> = emptyMap()

    /** Replace/extend the rates with live ones (rupees per unit). Unknown codes are ignored. */
    fun update(rates: Map<String, Double>) {
        live = rates.filterValues { it > 0.0 && it.isFinite() }
    }

    val isLive: Boolean get() = live.isNotEmpty()

    fun inrPerUnit(code: String): Double? = live[code] ?: FALLBACK[code]

    /** "฿1,200" / "¥12,000" / "CHF 85" from paise of rupees; null when the currency is unknown. */
    fun local(paise: Long, code: String): String? {
        val rate = inrPerUnit(code) ?: return null
        val units = paise / 100.0 / rate
        val amount = niceRound(units)
        val sym = SYMBOLS[code]
        val digits = grouped(amount)
        return if (sym != null) sym + digits else "$code $digits"
    }

    /** "฿1,200 (≈ ₹3,240)" abroad, plain rupees in India or for unknown currencies. */
    fun both(paise: Long, d: Destination): String {
        if (d.isIndia) return Money.format(paise)
        val code = World.country(d.iso)?.currency ?: return Money.format(paise)
        val l = local(paise, code) ?: return Money.format(paise)
        return "$l (≈ ${Money.format(paise)})"
    }

    /** "₹1,000 ≈ ฿370 · 1 THB ≈ ₹2.70" for a foreign place; null in India or for unknown currencies. */
    fun rateNote(d: Destination): String? {
        if (d.isIndia) return null
        val code = World.country(d.iso)?.currency ?: return null
        val rate = inrPerUnit(code) ?: return null
        val thousand = local(1_000_00L, code) ?: return null
        val perUnit = if (rate >= 10) "%.0f".format(Locale.US, rate) else if (rate >= 1) "%.2f".format(Locale.US, rate) else "%.4f".format(Locale.US, rate)
        return "₹1,000 ≈ $thousand · 1 $code ≈ ₹$perUnit" + if (isLive) "" else " (approximate rate)"
    }

    /** Local amount to rupee paise, e.g. 1200 THB -> paise. Null for unknown currencies. */
    fun toPaise(units: Double, code: String): Long? = inrPerUnit(code)?.let { (units * it * 100).roundToLong() }

    /** Rounds to a sensible step: 1 under 100, 5 under 1,000, 10 under 10,000, 100 above, 1,000 above 200,000. */
    internal fun niceRound(x: Double): Long {
        val a = abs(x)
        val step = when {
            a < 100 -> 1.0
            a < 1_000 -> 5.0
            a < 10_000 -> 10.0
            a < 200_000 -> 100.0
            else -> 1_000.0
        }
        return ((x / step).roundToLong() * step).roundToLong()
    }

    private fun grouped(n: Long): String = String.format(Locale.US, "%,d", n)
}

/** Reads Frankfurter's v2 `rates?base=INR` answer: a JSON array of {date, base, quote, rate}. */
object FxParser {
    fun parse(json: String): Map<String, Double> {
        val out = linkedMapOf<String, Double>()
        for (m in Regex("""\{[^{}]*}""").findAll(json)) {
            val o = m.value
            val quote = Regex(""""quote"\s*:\s*"([A-Z]{3})"""").find(o)?.groupValues?.get(1) ?: continue
            val rate = Regex(""""rate"\s*:\s*([0-9.eE+-]+)""").find(o)?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
            if (rate > 0) out[quote] = 1.0 / rate // the API gives units per rupee; we want rupees per unit
        }
        return out
    }
}
