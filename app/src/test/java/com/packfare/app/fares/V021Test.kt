package com.packfare.app.fares

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V021Test {
    @Test fun noMarkerOrPromoLeavesLinkUntouched() {
        assertEquals("https://12go.asia/x", Affiliate.build("", "123", "https://12go.asia/x"))
        assertEquals("https://12go.asia/x", Affiliate.build("m", null, "https://12go.asia/x"))
        assertEquals("https://12go.asia/x", Affiliate.build("m", " ", "https://12go.asia/x"))
    }
    @Test fun trackedLinkCarriesMarkerPromoAndEncodedTarget() {
        val u = Affiliate.build("123456", "7890", "https://12go.asia/en/travel/a/b?date=2026-12-01&people=1")
        assertTrue(u.startsWith("https://c44.travelpayouts.com/click?shmarker=123456&promo_id=7890&source_type=customlink&type=click&custom_url="))
        assertTrue(u.endsWith("https%3A%2F%2F12go.asia%2Fen%2Ftravel%2Fa%2Fb%3Fdate%3D2026-12-01%26people%3D1"))
    }
}
