package com.packfare.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V022Test {
    private fun d(name: String) = Destinations.find(name)!!

    @Test fun worldHasPlacesInManyCountries() {
        val abroad = Destinations.all.filter { !it.isIndia && !it.bulk }
        assertTrue(abroad.size in 700..1100)
        assertTrue(abroad.map { it.iso }.toSet().size >= 90)
        listOf("Bangkok", "Tokyo", "Paris", "Dubai", "Kathmandu", "Bali (Ubud)").forEach { n ->
            assertTrue("missing $n", Destinations.find(n.substringBefore(" (")) != null)
        }
        assertTrue(abroad.all { it.region == it.country && World.country(it.iso) != null })
    }

    @Test fun costsScaleWithCountry() {
        val goa = d("Delhi").baseline.foodPaise
        val paris = d("Paris").baseline.foodPaise
        val hanoi = d("Hanoi").baseline.foodPaise
        assertTrue(paris > goa * 4)
        assertTrue(hanoi < paris)
    }

    @Test fun currencyShowsLocalAndRupees() {
        val bkk = d("Bangkok")
        val s = Currencies.both(2_700_00L, bkk)
        assertTrue(s, s.startsWith("฿") && s.contains("₹2,700"))
        assertEquals("₹2,700", Currencies.both(2_700_00L, d("Delhi")))
        assertTrue(Currencies.local(1_00_000L, "XYZ") == null)
        Currencies.update(FxParser.parse("""[{"date":"2026-10-01","base":"INR","quote":"USD","rate":0.0125},{"date":"2026-10-01","base":"INR","quote":"EUR","rate":0.01}]"""))
        assertEquals(80.0, Currencies.inrPerUnit("USD")!!, 0.001)
        assertEquals(100.0, Currencies.inrPerUnit("EUR")!!, 0.001)
        Currencies.update(emptyMap())
        assertEquals(88.0, Currencies.inrPerUnit("USD")!!, 0.001)
    }

    @Test fun visaRulesForIndianPassport() {
        assertEquals(VisaKind.FREE, Visa.forDestination(d("Kathmandu"))!!.kind)
        assertEquals(VisaKind.FREE, Visa.forDestination(d("Bangkok"))!!.kind)
        assertEquals(60, Visa.forDestination(d("Bangkok"))!!.days)
        assertEquals(VisaKind.REQUIRED, Visa.forDestination(d("Paris"))!!.kind)
        assertEquals(VisaKind.E_VISA, Visa.forDestination(d("Dubai"))!!.kind)
        assertTrue(Visa.forDestination(d("Delhi")) == null)
    }

    @Test fun flightsAndGroundForGlobalLegs() {
        val del = d("Delhi")
        val bkk = d("Bangkok")
        val o = FareEstimator.options(del, bkk)
        val f = o.single { it.mode == TransportMode.FLIGHT }
        assertTrue(f.farePaise in 6_000_00L..20_000_00L)
        assertTrue(f.hours in 4.0..9.0)
        val legs = LegOptions.forLeg(d("Paris"), d("Amsterdam"), 2)
        assertTrue(legs.containsKey(Journey.TRAIN) && legs.containsKey(Journey.TAXI))
        assertEquals("Train", legs.getValue(Journey.TRAIN).first().title)
        val bangkokChiangMai = LegOptions.forLeg(bkk, d("Chiang Mai"), 1)
        assertTrue(bangkokChiangMai.containsKey(Journey.FLIGHT) && bangkokChiangMai.containsKey(Journey.BUS))
        val tokyoLondon = LegOptions.forLeg(d("Tokyo"), d("London"), 1)
        assertTrue(tokyoLondon.keys == setOf(Journey.FLIGHT))
    }

    @Test fun indiaStaysUnchanged() {
        val legs = LegOptions.forLeg(d("Delhi"), d("Jaipur"), 1)
        assertEquals("3AC train", legs.getValue(Journey.TRAIN).first().title)
        assertEquals(Scene.MOUNTAINS, World.sceneFor(d("Manali")))
    }
}

class ArrivalPlannerTest {
    private val jaipur = Destinations.find("Jaipur")!!

    @Test fun lateNightGoesStraightToBed() {
        val p = ArrivalPlanner.plan(jaipur, 23 * 60 + 30, TravelStyle.BACKPACKER, transferMin = 40, transferPaise = 50_000, outing = "Amer Fort")
        assertTrue(p.late)
        assertEquals("12:00 am".length, ArrivalPlanner.clock(0).length)
        assertTrue(p.blocks.any { it.kind == BlockKind.STAY && it.dayOffset == 0 })
        val morning = p.blocks.filter { it.dayOffset == 1 }
        assertTrue(morning.any { it.title.contains("Amer Fort") })
        assertTrue(p.blocks.none { it.dayOffset == 0 && it.kind == BlockKind.SIGHT })
        assertTrue(p.firstDayPaise > 0)
    }

    @Test fun earlyEveningArrivalGetsAShortOuting() {
        val p = ArrivalPlanner.plan(jaipur, 17 * 60 + 30, TravelStyle.BACKPACKER, transferMin = 40, transferPaise = 50_000)
        assertTrue(!p.late)
        val sight = p.blocks.single { it.kind == BlockKind.SIGHT }
        assertTrue(sight.title.startsWith("Short outing"))
        assertTrue(p.blocks.any { it.kind == BlockKind.FOOD })
    }

    @Test fun morningArrivalGetsLunchAndAProperAfternoon() {
        val p = ArrivalPlanner.plan(jaipur, 8 * 60, TravelStyle.BACKPACKER, transferMin = 30, transferPaise = 40_000)
        assertTrue(p.blocks.any { it.title == "Lunch" })
        assertTrue(p.blocks.single { it.kind == BlockKind.SIGHT }.endMin - p.blocks.single { it.kind == BlockKind.SIGHT }.startMin >= 150)
        assertEquals("5:30 pm", ArrivalPlanner.clock(17 * 60 + 30))
        assertEquals("12:15 am", ArrivalPlanner.clock(15))
    }

    @Test fun pastMidnightArrivalSleepsFirst() {
        val p = ArrivalPlanner.plan(jaipur, 90, TravelStyle.BACKPACKER, transferMin = 30, transferPaise = 40_000)
        assertTrue(p.late && p.blocks.any { it.dayOffset == 0 && it.kind == BlockKind.STAY })
    }
}

class ArrivalParseTest {
    @Test fun parsesTimes() {
        assertEquals(23 * 60 + 30, ArrivalPlanner.parse("11:30", pm = true))
        assertEquals(23 * 60 + 30, ArrivalPlanner.parse("1130", pm = true))
        assertEquals(9 * 60, ArrivalPlanner.parse("9", pm = false))
        assertEquals(0, ArrivalPlanner.parse("12", pm = false))
        assertEquals(12 * 60, ArrivalPlanner.parse("12:00", pm = true))
        assertTrue(ArrivalPlanner.parse("25:00", pm = false) == null)
        assertTrue(ArrivalPlanner.parse("abc", pm = false) == null)
    }

    @Test fun transferEstimateIsSane() {
        val (min, paise) = ArrivalPlanner.transferEstimate(Destinations.find("Bangkok")!!)
        assertTrue(min in 20..120 && paise > 0)
        val (m2, p2) = ArrivalPlanner.transferEstimate(Destinations.find("Jaipur")!!)
        assertTrue(m2 in 10..120 && p2 > 0)
    }
}

class WorldDepthTest {
    @Test fun bigCountriesAreDeep() {
        val per = Destinations.all.filter { !it.isIndia }.groupBy { it.iso }.mapValues { it.value.size }
        assertTrue(per.getValue("JP") >= 25)
        assertTrue(per.getValue("TH") >= 25)
        assertTrue(per.getValue("IT") >= 15)
        assertTrue(World.countries.filter { it.iso != "IN" }.all { (per[it.iso] ?: 0) >= 1 })
        assertTrue(Destinations.find("Punakha")!!.permitNote != null)
    }

    @Test fun everyCountryHasAVisaRuleAndRate() {
        val noRate = World.countries.filter { Currencies.inrPerUnit(it.currency) == null }
        assertTrue(noRate.toString(), noRate.isEmpty())
        val noVisa = World.countries.filter { it.iso != "IN" && Visa.forDestination(Destinations.all.first { d -> d.iso == it.iso }) == null }
        assertTrue(noVisa.map { it.name }.toString(), noVisa.isEmpty())
    }
}
