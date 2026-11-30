package com.packfare.app.fares

import java.net.URLEncoder

/**
 * Travelpayouts tracking. Set once at start-up from local.properties (see README); until then every
 * link is returned unchanged, so the app works with no account at all.
 *
 * A tracked link is the plain link wrapped in Travelpayouts' redirect:
 *   https://c44.travelpayouts.com/click?shmarker=MARKER&promo_id=ID&source_type=customlink&type=click&custom_url=<plain link>
 * Travelpayouts records the click, then sends the visitor to the plain link.
 */
object Affiliate {
    enum class Program { TWELVE_GO, AGODA, BOOKING }

    @Volatile private var marker: String = ""
    @Volatile private var promos: Map<Program, String> = emptyMap()

    fun configure(marker: String, twelveGo: String, agoda: String, booking: String) {
        this.marker = marker.trim()
        promos = mapOf(Program.TWELVE_GO to twelveGo.trim(), Program.AGODA to agoda.trim(), Program.BOOKING to booking.trim())
            .filterValues { it.isNotEmpty() }
    }

    /** True when links for [program] will be tracked (marker and that program's promo id are both set). */
    fun active(program: Program): Boolean = marker.isNotEmpty() && promos[program] != null

    /** The tracked version of [plainUrl], or [plainUrl] itself when this program isn't set up. */
    fun wrap(program: Program, plainUrl: String): String = build(marker, promos[program], plainUrl)

    internal fun build(marker: String, promoId: String?, plainUrl: String): String {
        if (marker.isBlank() || promoId.isNullOrBlank()) return plainUrl
        fun e(s: String) = URLEncoder.encode(s, "UTF-8")
        return "https://c44.travelpayouts.com/click?shmarker=${e(marker)}&promo_id=${e(promoId)}" +
            "&source_type=customlink&type=click&custom_url=${e(plainUrl)}"
    }
}
