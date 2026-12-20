package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyTest {

    private val goal = Goal("Run a marathon", startDay = 20_000L, days = 10)

    @Test fun goalAndLogsSurviveTheRoundTrip() {
        assertEquals(goal, Journey.decodeGoal(Journey.encodeGoal(goal)))
        val logs = listOf(DayLog(20_001L, listOf("a", "b"), listOf("c")), DayLog(20_002L, emptyList(), listOf("d")))
        assertEquals(logs, Journey.decodeLogs(Journey.encodeLogs(logs)))
        assertEquals(listOf("x", "y"), Journey.decodeStrings(Journey.encodeStrings(listOf("x", "y"))))
    }

    @Test fun badBlobsAreNothing() {
        assertNull(Journey.decodeGoal(null))
        assertNull(Journey.decodeGoal("not json"))
        assertNull(Journey.decodeGoal("""{"text":"  ","days":5}"""))
        assertEquals(emptyList<DayLog>(), Journey.decodeLogs("not json"))
        assertEquals(emptyList<DayLog>(), Journey.decodeLogs("""[{"done":["x"]}]"""))
        assertEquals(emptyList<String>(), Journey.decodeStrings(null))
    }

    @Test fun goalLengthIsClamped() {
        assertEquals(1, Journey.decodeGoal("""{"text":"x","days":-4}""")!!.days)
        assertEquals(365, Journey.decodeGoal("""{"text":"x","days":9999}""")!!.days)
    }

    @Test fun slotsClearTheEndLines() {
        assertEquals(0.05f, Journey.slot(goal, 20_000L), 1e-6f)
        assertEquals(0.95f, Journey.slot(goal, 20_009L), 1e-6f)
        assertEquals(0f, Journey.slot(goal, 19_000L), 0f)
        assertEquals(1f, Journey.slot(goal, 30_000L), 0f)
    }

    @Test fun dayNumberStaysInsideTheGoal() {
        assertEquals(1, Journey.dayNumber(goal, 19_990L))
        assertEquals(1, Journey.dayNumber(goal, 20_000L))
        assertEquals(4, Journey.dayNumber(goal, 20_003L))
        assertEquals(10, Journey.dayNumber(goal, 20_500L))
    }

    @Test fun shareIsTheDoneFraction() {
        assertEquals(0f, Journey.share(0, 0), 0f)
        assertEquals(0.75f, Journey.share(3, 1), 1e-6f)
        assertEquals(1f, Journey.share(2, 0), 0f)
    }

    @Test fun heatGrowsWithLoadAndStopsAtOne() {
        assertEquals(0f, Journey.heat(emptyList()), 0f)
        assertTrue(Journey.heat(listOf(2)) < Journey.heat(listOf(2, 2)))
        assertTrue(Journey.heat(listOf(0, 0)) < Journey.heat(listOf(4, 4)))
        assertEquals(1f, Journey.heat(List(20) { 4 }), 0f)
    }

    @Test fun carriedFlagSurvivesTheListCodec() {
        val list = listOf(Thought(1, "left over", carried = true), Thought(2, "mine"))
        assertEquals(list, Thoughts.decode(Thoughts.encode(list)))
    }
}
