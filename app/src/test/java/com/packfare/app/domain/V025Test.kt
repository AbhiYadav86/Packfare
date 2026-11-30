package com.packfare.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V025Test {
    private val spots get() = Destinations.all.filter { it.kind != PlaceKind.TOWN }
    private fun d(n: String) = Destinations.find(n)!!

    @Test fun packTwoAddsAboutThirtyThousand() {
        assertTrue("total ${Destinations.all.size}", Destinations.all.size in 49_000..51_500)
        assertTrue(spots.size in 380..420)
        assertTrue(spots.map { it.kind }.toSet() == setOf(PlaceKind.PARK, PlaceKind.TREK, PlaceKind.SIGHT))
        assertTrue(Destinations.all.count { it.isGeneratedTown && it.pop == 0 } > 20_000)
    }

    @Test fun famousParksAndTreksExistWithFacts() {
        val yo = d("Yosemite National Park")
        assertEquals(PlaceKind.PARK, yo.kind)
        assertEquals("US", yo.iso)
        assertTrue(yo.spot!!.gateway != null && yo.spot!!.gatewayKm!! < 300)
        assertTrue(Destinations.find("Grand Canyon") != null)
        val ebc = d("Everest Base Camp Trek")
        assertEquals(PlaceKind.TREK, ebc.kind)
        assertEquals(14, ebc.spot!!.days)
        assertEquals("H", ebc.spot!!.difficulty)
        assertTrue(ebc.fewAtms && !ebc.rail && ebc.hills)
        assertTrue(ebc.permitNote!!.contains("TIMS"))
        listOf("Annapurna Circuit Trek", "Torres del Paine W Trek", "Tour du Mont Blanc",
            "Kedarkantha Trek", "Mount Kilimanjaro Trek", "Yosemite National Park", "Banff National Park").forEach {
            assertTrue("missing $it", Destinations.find(it) != null)
        }
    }

    @Test fun everySpotHasAGatewayAndSaneCoordinates() {
        assertTrue(spots.all { it.spot != null })
        assertTrue(spots.count { it.spot!!.gateway == null } < 10)
        assertTrue(spots.all { it.spot!!.gateway == null || (it.spot!!.gatewayKm ?: 9_999) < 400 })
        assertTrue(spots.all { World.country(it.iso) != null && it.lat in -90.0..90.0 && it.lon in -180.0..180.0 })
        assertTrue(spots.all { !it.rail && it.tier == CostTier.MID })
        assertTrue(spots.filter { it.kind == PlaceKind.TREK }.all { it.spot!!.days >= 1 && it.spot!!.difficulty in listOf("E", "M", "H", "X") })
        assertTrue(spots.all { s -> s.spot!!.gateway?.let { g -> Destinations.find(g) != null } ?: true })
    }

    @Test fun spotsAppearInThemesAndSearchButNotAsPlainTowns() {
        val ebc = d("Everest Base Camp Trek")
        assertTrue(Theme.MOUNTAINS in Themes.of(ebc))
        assertTrue(Theme.NATURE in Themes.of(d("Yosemite National Park")))
        assertTrue(Theme.HERITAGE in Themes.of(d("Masada")))
        assertFalse(ebc.isGeneratedTown)
        val hits = Destinations.search("everest", 5)
        assertTrue(hits.any { it.name == "Everest Base Camp Trek" })
        assertEquals(PlaceKind.TREK, Destinations.inRegion("Nepal").first { it.kind == PlaceKind.TREK }.kind)
    }

    @Test fun blurbsForSpotsMentionGatewaySeasonAndCash() {
        val s = PlaceBlurb.of(d("Everest Base Camp Trek"))
        assertTrue(s, s.contains("about 14 days (hard)"))
        assertTrue(s.contains("Best months: Mar-May, Oct-Nov"))
        assertTrue(s.contains("Base yourself in Namche Bazaar"))
        assertTrue(s.contains("Carry cash"))
        val p = PlaceBlurb.of(d("Yosemite National Park"))
        assertTrue(p.contains("national park") && !p.contains("days"))
        val tail = Destinations.all.first { it.isGeneratedTown && it.pop == 0 }
        assertFalse(PlaceBlurb.of(tail).contains("about 0"))
    }

    @Test fun routesToATrekUseTheGatewayAirport() {
        val ebc = d("Everest Base Camp Trek")
        assertEquals("LUA", ebc.airport)
        val del = d("Delhi")
        val o = FareEstimator.options(del, ebc)
        assertTrue(o.any { it.mode == TransportMode.FLIGHT })
        val kil = d("Mount Kilimanjaro Trek")
        assertTrue(FareEstimator.options(del, kil).any { it.mode == TransportMode.FLIGHT })
    }

    @Test fun lookupAndSearchStayFastAtFiftyThousand() {
        Destinations.warmUp()
        val t = System.nanoTime()
        repeat(300) { Destinations.search("mount", 6); Destinations.find("Kedarkantha Trek"); Destinations.find("Springfield, MA") }
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("300 rounds took $ms ms", ms < 6_000)
        val t2 = System.nanoTime()
        repeat(20) { Destinations.nearest(28.6, 77.2, 5) }
        assertTrue((System.nanoTime() - t2) / 1_000_000 < 3_000)
    }

    @Test fun wikipediaMatcherHandlesTrekSuffixes() {
        assertEquals("Kedarkantha", com.packfare.app.explore.WikipediaGeo.pick(listOf("Sankri" to 2000, "Kedarkantha" to 500), "Kedarkantha Trek"))
        assertEquals("Yosemite National Park", com.packfare.app.explore.WikipediaGeo.pick(listOf("Yosemite National Park" to 3000), "Yosemite National Park"))
        assertEquals("Yosemite", com.packfare.app.explore.WikipediaGeo.pick(listOf("Yosemite" to 3000), "Yosemite National Park"))
    }
}
