package com.packfare.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V028Test {
    private fun idea(n: String) = ActivityIdea(n, 0L, 0L)

    @Test fun fullDayHasTimesInOrder() {
        val goa = Destinations.find("Goa")!!
        val day = ItineraryDay(3, null, "Goa", "Explore Goa", null, listOf(idea("Old Goa churches"), idea("Beach walk")))
        val items = DayTimeline.build(day, goa, TravelStyle.BACKPACKER)
        assertTrue(items.size >= 5)
        assertEquals(items.sortedBy { it.startMin }, items)
        assertTrue(items.any { it.title == "Lunch" } && items.any { it.title == "Dinner" })
        assertTrue(items.filter { it.source == ItemSource.SUGGESTION }.all { it.startMin in 9 * 60..18 * 60 })
    }

    @Test fun userEntryGetsItsTimeAndFlexibleOnesGoLate() {
        val goa = Destinations.find("Goa")!!
        val day = ItineraryDay(2, null, "Goa", "Explore Goa", null, emptyList())
        val items = DayTimeline.build(day, goa, TravelStyle.BACKPACKER, user = listOf(
            UserEntry(1, "Meet Sam", 11 * 60, 0, false),
            UserEntry(2, "Souvenirs", null, 20000, false),
        ))
        val meet = items.first { it.activityId == 1L }
        assertEquals(11 * 60, meet.startMin)
        assertFalse(meet.flexible)
        assertTrue(items.first { it.activityId == 2L }.flexible)
    }

    @Test fun lateArrivalCarriesMorningIntoDayTwo() {
        val goa = Destinations.find("Goa")!!
        val plan = ArrivalPlanner.plan(goa, 23 * 60 + 30, TravelStyle.BACKPACKER, 55, 85000)
        assertTrue(plan.late)
        val carry = DayTimeline.carryOver(plan)
        assertTrue(carry.isNotEmpty())
        val d2 = DayTimeline.build(ItineraryDay(2, null, "Goa", "Explore Goa", null, listOf(idea("Fort"))), goa, TravelStyle.BACKPACKER, carryOver = carry)
        assertTrue(d2.first().source == ItemSource.ARRIVAL)
        assertEquals(1, d2.count { it.title.startsWith("Slow breakfast") })
        assertTrue(d2.none { it.title == "Breakfast near the stay" })
    }

    @Test fun everyDayOfAThreeDayTripHasTimes() {
        val goa = Destinations.find("Goa")!!
        for (n in 1..3) {
            val items = DayTimeline.build(ItineraryDay(n, null, "Goa", "Explore Goa", null, listOf(idea("A"), idea("B"))), goa, TravelStyle.BACKPACKER)
            assertTrue(items.isNotEmpty())
        }
    }
}

class V028VisaTest {
    @Test fun usNeedsEarlyStartAndSlowNote() {
        val rule = Visa.forDestination(Destinations.find("Los Angeles")!!)!!
        assertEquals(VisaKind.REQUIRED, rule.kind)
        assertEquals(120, rule.leadDays)
        assertNotNull(rule.slowNote)
    }

    @Test fun visaFreeNeedsNoLeadTime() {
        val rule = Visa.forDestination(Destinations.find("Bangkok")!!)!!
        assertEquals(0, rule.leadDays)
    }
}

class V028SearchTest {
    @Test fun cityAndStateQueriesFindTheTown() {
        assertEquals("Bend", Destinations.find("Bend, Oregon")?.name)
        assertEquals("Atlantic City", Destinations.find("Atlantic City, New Jersey")?.name)
        assertEquals("Bend", Destinations.search("Bend, Oregon", 5).firstOrNull()?.name)
        assertEquals("United States", Destinations.search("Atlantic City, New Jersey", 5).first().country)
    }

    @Test fun bendUsesTheNearbyRegionalAirport() {
        assertEquals("RDM", Destinations.find("Bend")!!.airport)
    }
}
