package com.packfare.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V027Test {
    @Test fun stagesLoadAndMatchRealTreks() {
        assertTrue(TrekStages.count >= 30)
        val ebc = TrekStages.of("Everest Base Camp Trek")!!
        assertEquals(11, ebc.stages.size)
        assertTrue(ebc.stages.all { it.hours in 1..15 && it.overnight.isNotBlank() })
        assertTrue(ebc.reminder().contains("weeks"))
        assertTrue(TrekStages.of("Kilimanjaro nonsense") == null)
    }

    @Test fun everyStagedNameIsARealTrek() {
        val names = listOf("Mount Kilimanjaro Trek", "Tour du Mont Blanc", "Milford Track", "Kedarkantha Trek", "Salkantay Trek")
        for (n in names) {
            val d = Destinations.find(n)
            assertNotNull(d)
            assertEquals(PlaceKind.TREK, d!!.kind)
            assertNotNull(TrekStages.of(n))
        }
    }

    @Test fun blurbMentionsPlanAndReminder() {
        val d = Destinations.find("Milford Track")!!
        val text = PlaceBlurb.of(d)
        assertTrue(text.contains("Typical plan: 4 days"))
        assertTrue(text.contains("months"))
    }
}
