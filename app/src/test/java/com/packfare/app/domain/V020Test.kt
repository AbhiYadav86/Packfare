package com.packfare.app.domain

import com.packfare.app.explore.WikivoyageParser
import com.packfare.app.weather.WeatherParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class V020Test {
    @Test fun leftAfterPlanSubtractsOnlyPendingActivitiesForEveryone() {
        val items = listOf(BookingItem("leg0", "Train", true, plannedPaise = 300_000, actualPaise = 200_000), BookingItem("stay0", "Stay", false, 500_000))
        val p = PlanBudget.compute(
            budgetPaise = 2_000_000, spentPaise = 100_000, items = items,
            activities = listOf(30_000L to false, 50_000L to true, 20_000L to false), people = 2,
        )
        assertEquals(100_000L, p.activitiesPaise) // (300 + 200) x 2 people, the done one isn't counted again
        assertEquals(2_000_000L - 200_000 - 500_000 - 100_000 - 100_000, p.leftPaise)
    }

    @Test fun weatherParses() {
        val json = """{"latitude":18.75,"daily_units":{"time":"iso8601"},"daily":{"time":["2026-11-17","2026-11-18"],
            "weather_code":[3,61],"temperature_2m_max":[29.4,27.6],"temperature_2m_min":[19.2,18.8],"precipitation_probability_max":[10,70]}}"""
        val d = WeatherParser.parse(json)
        assertEquals(2, d.size)
        assertEquals(LocalDate.of(2026, 11, 17), d[0].date)
        assertEquals(29, d[0].hiC); assertEquals(19, d[0].loC); assertEquals(70, d[1].rainPercent)
        assertEquals("☁️", d[0].emoji); assertEquals("🌧️", d[1].emoji)
        assertTrue(WeatherParser.parse("{}").isEmpty())
    }

    @Test fun guideDetailHasDescriptionWhereHoursAndEntry() {
        val wt = """* {{see | name=Karla Caves | address=Karla, near Lonavala | hours=9-5:30 | price=₹25 Indians, ₹300 foreigners
| content=Rock-cut Buddhist caves dating from the 2nd century BC, with a large chaitya hall.}}"""
        val a = WikivoyageParser.activities(wt).single()
        assertTrue(a.detail.startsWith("Rock-cut Buddhist caves"))
        assertTrue(a.detail.contains("Where: Karla") && a.detail.contains("Open: 9-5:30") && a.detail.contains("Entry: ₹25 Indians"))
    }
}
