package com.packfare.app.domain

import com.packfare.app.explore.WikipediaGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V024Test {
    private val pack get() = Destinations.all.filter { it.isGeneratedTown }
    private fun near(lat: Double, lon: Double, iso: String) =
        pack.filter { it.iso == iso }.minByOrNull { FareEstimator.haversineKm(lat, lon, it.lat, it.lon) }!!

    @Test fun landmassIdsExistForPackAndHandMadePlaces() {
        assertTrue(pack.all { it.landmass != 0 })
        assertTrue(Destinations.all.filter { !it.bulk }.count { it.landmass != 0 } > 1_700)
        assertTrue(pack.map { it.landmass }.toSet().size in 40..1_500)
    }

    @Test fun mainlandTownsShareALandmassAndIslandsDoNot() {
        val lyon = Destinations.find("Lyon")!!
        val lille = near(50.63, 3.06, "FR")
        val london = near(51.5, -0.12, "GB")
        val cebu = near(10.3, 123.9, "PH")
        val manila = near(14.6, 120.98, "PH")
        val tokyo = near(35.68, 139.7, "JP")
        val fukuoka = near(33.59, 130.4, "JP")
        assertEquals(lyon.landmass, lille.landmass)
        assertEquals(tokyo.landmass, fukuoka.landmass)
        assertTrue(london.landmass != lyon.landmass)
        assertTrue(cebu.landmass != manila.landmass)
        assertTrue(london.separatedByWater(lille))
        assertFalse(lyon.separatedByWater(lille))
        assertFalse(tokyo.separatedByWater(fukuoka))
    }

    @Test fun noRoadOrRailAcrossSeaButFlightsStay() {
        val cebu = near(10.3, 123.9, "PH")
        val manila = near(14.6, 120.98, "PH")
        val o = FareEstimator.options(manila, cebu)
        assertTrue(o.any { it.mode == TransportMode.FLIGHT })
        assertTrue(o.none { it.mode == TransportMode.TRAIN_AC || it.mode == TransportMode.BUS_AC_SLEEPER })
        assertTrue(LegOptions.taxi(manila, cebu, 2) == null)
        // Same island still gets a road option
        val tokyo = near(35.68, 139.7, "JP")
        val osaka = near(34.69, 135.5, "JP")
        assertTrue(FareEstimator.options(tokyo, osaka).any { it.mode != TransportMode.FLIGHT })
    }

    @Test fun handMadeToHandMadeRoutesAreUnchanged() {
        val a = Destinations.find("Paris")!!
        val b = Destinations.find("Amsterdam")!!
        assertFalse(a.separatedByWater(b))
        assertTrue(FareEstimator.options(a, b).any { it.mode != TransportMode.FLIGHT })
    }

    @Test fun offlineBlurbDescribesThePlace() {
        val p = Destinations.find("Dhaka")!!
        val s = PlaceBlurb.of(p)
        assertTrue(s, s.startsWith("Dhaka is a very large city of about"))
        assertTrue(s.contains("Bangladesh") && s.contains("Nearest airport: DAC"))
        val small = pack.first { it.pop in 15_000..30_000 }
        assertTrue(PlaceBlurb.of(small).contains("small town"))
    }

    @Test fun wikipediaMatcherPicksTheRightArticle() {
        val c = listOf("Rue de la République" to 120, "Lyon" to 300, "Lyon Metro" to 500)
        assertEquals("Lyon", WikipediaGeo.pick(c, "Lyon"))
        assertEquals("Springfield, Massachusetts", WikipediaGeo.pick(listOf("Springfield, Massachusetts" to 900), "Springfield, MA"))
        assertEquals("Kraków", WikipediaGeo.pick(listOf("Kraków" to 10), "Krakow"))
        assertEquals("Lyon", WikipediaGeo.pick(listOf("Lyon" to 3), "Lyon (FR, near X)"))
        assertNull(WikipediaGeo.pick(listOf("Some Road" to 10, "Central Park" to 40), "Lyon"))
        assertNull(WikipediaGeo.pick(emptyList(), "Lyon"))
        assertNull(WikipediaGeo.pick(listOf("Xi" to 5), "Xi"))
    }

    @Test fun packTiersAreNeutralAndRailFollowsRegion() {
        assertTrue(Destinations.all.filter { it.bulk }.all { it.tier == CostTier.MID })
        val smallDe = pack.first { it.iso == "DE" && it.pop in 20_000..40_000 }
        val smallUs = pack.first { it.iso == "US" && it.pop in 20_000..60_000 }
        val bigUs = pack.first { it.iso == "US" && it.pop > 1_000_000 }
        val kuwait = pack.first { it.iso == "KW" }
        assertTrue(smallDe.rail)
        assertFalse(smallUs.rail)
        assertTrue(bigUs.rail)
        assertFalse(kuwait.rail)
        assertTrue(pack.count { it.pop > 0 && it.rail } in 5_000..12_000)
    }
}
