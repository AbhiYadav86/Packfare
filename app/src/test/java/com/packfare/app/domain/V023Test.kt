package com.packfare.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V023Test {
    private val pack get() = Destinations.all.filter { it.isGeneratedTown && it.pop > 0 && it.geonameId > 0 }

    @Test fun packIsLargeAndTotalNearTwentyThousand() {
        assertTrue("pack ${pack.size}", pack.size in 19_000..21_500)
        assertTrue("total ${Destinations.count}", Destinations.count in 138_000..142_000)
        assertTrue("core ${Destinations.all.size}", Destinations.all.size in 22_000..23_000)
        assertTrue(pack.map { it.iso }.toSet().size >= 100)
    }

    @Test fun everyNameIsUniqueAndFindsItself() {
        val names = Destinations.all.map { it.name.lowercase() }
        val dup = names.groupBy { it }.filter { it.value.size > 1 }.keys
        assertTrue("duplicate names: ${dup.take(5)}", dup.isEmpty())
        val handBases = Destinations.all.filter { !it.isGeneratedTown }.map { it.name.substringBefore(" (").lowercase() }.toSet()
        val bad = Destinations.all.filter { it.bulk }.filter {
            Destinations.find(it.name)?.name != it.name && !(it.isGeneratedTown && it.name.substringBefore(" (").lowercase() in handBases)
        }
        assertTrue("find() mismatch: ${bad.take(5).map { it.name }}", bad.isEmpty())
    }

    @Test fun geonameIdsAreUniqueAndDataIsSane() {
        assertEquals(pack.size, pack.map { it.geonameId }.toSet().size)
        assertTrue(pack.all { it.geonameId > 0 && it.pop > 0 })
        assertTrue(pack.all { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 })
        assertTrue(Destinations.all.filter { it.bulk }.all { World.country(it.iso) != null && it.region == it.country })
        assertTrue(Destinations.all.filter { it.bulk }.all { (it.airportKm ?: 0) in 0..300 })
        assertTrue(Destinations.all.filter { it.bulk }.let { l -> l.count { it.airport == null } < l.size / 50 })
    }

    @Test fun packDoesNotRepeatHandMadePlaces() {
        val hand = Destinations.all.filter { !it.bulk }
        var close = 0
        for (p in pack.filter { it.pop > 500_000 }) {
            if (hand.any { it.iso == p.iso && FareEstimator.haversineKm(it.lat, it.lon, p.lat, p.lon) < 8 }) close++
        }
        assertEquals(0, close)
    }

    @Test fun searchIsFastAndRanksHandMadeFirst() {
        Destinations.warmUp()
        val t = System.nanoTime()
        repeat(200) { Destinations.search("san", 6); Destinations.find("Springfield, MA") }
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("200 searches took $ms ms", ms < 4_000)
        assertEquals("Paris", Destinations.search("paris", 3).first().name)
        val sp = Destinations.search("springfield", 5)
        assertTrue(sp.size >= 2 && sp.all { it.name.startsWith("Springfield") })
    }

    @Test fun nearestStillPrefersHandMadeAtTies() {
        val (d, km) = Destinations.nearest(48.8566, 2.3522, 1).first()
        assertTrue(km < 15)
        assertEquals("Paris", d.name)
    }

    @Test fun farePlanningWorksForPackPlaces() {
        val a = pack.first { it.iso == "BR" && it.airport != null && it.pop > 300_000 }
        val b = pack.first { it.iso == "JP" && it.airport != null && it.pop > 300_000 }
        val o = FareEstimator.options(a, b)
        assertTrue(o.any { it.mode == TransportMode.FLIGHT && it.farePaise > 0 })
        val c = Destinations.find("Delhi")!!
        assertTrue(FareEstimator.options(c, a).any { it.mode == TransportMode.FLIGHT })
        assertTrue(a.baseline.foodPaise > 0)
        assertTrue(Visa.forDestination(a) != null)
    }

    @Test fun newCountriesHaveCurrencyAndVisa() {
        for (iso in listOf("BE", "SK", "CY", "SA", "KW", "BH", "IL", "KZ", "KG", "AZ", "BD", "PK")) {
            val c = World.country(iso)!!
            assertTrue("$iso rate", Currencies.inrPerUnit(c.currency) != null)
            val d = pack.firstOrNull { it.iso == iso }
            assertTrue("$iso has places", d != null)
            assertTrue("$iso visa", Visa.forDestination(d!!) != null)
        }
    }

    @Test fun themePicksAndRegionListsStaySmall() {
        val region = "Brazil"
        val list = Destinations.inRegion(region)
        assertTrue(list.size > 500)
        val firstBulk = list.first { it.isGeneratedTown }
        assertTrue(list.filter { it.isGeneratedTown && it.score > 0 }.take(300).zipWithNext().all { (x, y) -> x.score >= y.score })
        assertTrue(firstBulk.pop > 100_000)
    }
}
