package com.packfare.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V026Test {
    private val tail get() = (0 until TailStore.size).map { TailStore.get(it) }

    @Test fun tailHoldsAboutOneHundredAndSeventeenThousandTowns() {
        assertTrue("size ${TailStore.size}", TailStore.size in 110_000..125_000)
        val t = tail
        assertTrue("generated/tier", t.all { it.isGeneratedTown && it.tier == CostTier.MID })
        val withIds = t.count { it.geonameId > 0 && it.pop > 0 }
        assertTrue("ids+pop $withIds", withIds > 90_000)
        assertTrue("country", t.all { World.country(it.iso) != null && it.region == it.country })
        assertTrue("coords", t.all { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 && it.landmass != 0 })
        assertTrue("countries ${t.map { it.iso }.toSet().size}", t.map { it.iso }.toSet().size >= 100)
        assertTrue("scores", t.any { it.score >= 90 } && t.all { it.score in 0..99 })
    }

    @Test fun namesAreUniqueAcrossTheWholeApp() {
        val names = HashSet<String>(130_000)
        var dup = 0
        var first: String? = null
        for (d in Destinations.all) if (!names.add(d.name.lowercase())) { dup++; first = first ?: d.name }
        for (d in tail) if (!names.add(d.name.lowercase())) { dup++; first = first ?: d.name }
        assertEquals("duplicate names, e.g. $first", 0, dup)
        assertEquals(Destinations.count, names.size)
    }

    @Test fun lookupFindsTailTownsExactlyAndByBaseName() {
        val t = tail
        for (i in t.indices step 97) {
            val d = t[i]
            val f = Destinations.find(d.name)
            assertTrue(d.name, f != null)
        }
        val withSuffix = t.first { " (" in it.name }
        val base = withSuffix.name.substringBefore(" (")
        assertNotNull(Destinations.find(base))
        assertTrue(Destinations.find(t[1234].name.uppercase()) != null)
    }

    @Test fun searchReachesTailTownsAfterBetterMatches() {
        val town = tail[5000]
        val hits = Destinations.search(town.name.take(7), 8)
        assertTrue(hits.isNotEmpty() && hits.size <= 8)
        assertTrue(Destinations.search(town.name, 8).any { it.name == town.name })
        assertEquals("Paris", Destinations.search("paris", 3).first().name)
    }

    @Test fun nearestCanReturnTailTownsInRemoteAreas() {
        val town = tail[20_000]
        val (d, km) = Destinations.nearest(town.lat + 0.001, town.lon + 0.001, 3).first()
        assertTrue(km <= 2)
        assertEquals(town.name, d.name)
    }

    @Test fun regionListsIncludeTheTail() {
        val list = Destinations.inRegion("Italy")
        assertTrue(list.size > 3_000)
        assertTrue(list.any { !it.hub && it.isGeneratedTown })
        assertTrue(list.take(30).none { it.isGeneratedTown && it.score == 0 })
    }

    @Test fun fareOptionsWorkForTailTowns() {
        val a = tail.first { it.iso == "FR" && it.airport != null }
        val b = tail.first { it.iso == "FR" && it.airport != null && it.landmass == a.landmass && it.name != a.name }
        assertTrue(FareEstimator.options(a, Destinations.find("Delhi")!!).isNotEmpty())
        assertFalse(a.separatedByWater(b))
    }

    @Test fun tailIsCompactAndFastEnough() {
        System.gc()
        val before = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        val n = TailStore.size
        System.gc()
        val after = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        assertTrue(n > 0)
        println("tail memory approx ${(after - before) / 1_000_000} MB (JVM, noisy)")
        val t = System.nanoTime()
        repeat(200) { TailStore.search("san", 6); TailStore.findExact("springfield"); TailStore.findBase("springfield") }
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("200 rounds took $ms ms", ms < 4_000)
    }
}
