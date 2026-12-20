package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The list is the app. If save and load ever disagree, a thought disappears or comes back changed and
 * nothing on screen says why — so the codec is the one thing worth a test before anything else.
 */
class ThoughtsTest {

    private val list = listOf(
        Thought(1, "Call the printer about the thesis"),
        Thought(2, "Set aside, thin, on a timer", later = true, level = 0, minutes = 25, startedAt = 1_700_000_000_000L),
        Thought(3, "Bold and untimed", level = 4),
    )

    @Test fun aListSurvivesTheRoundTrip() {
        assertEquals(list, Thoughts.decode(Thoughts.encode(list)))
    }

    @Test fun nothingIsAnEmptyList() {
        assertEquals(emptyList<Thought>(), Thoughts.decode(null))
        assertEquals(emptyList<Thought>(), Thoughts.decode(""))
        assertEquals(emptyList<Thought>(), Thoughts.decode("   "))
        assertEquals(emptyList<Thought>(), Thoughts.decode("not json at all"))
        assertEquals(emptyList<Thought>(), Thoughts.decode("[]"))
    }

    @Test fun oneBadRowDoesNotTakeTheListWithIt() {
        val json = """[{"id":1,"text":"kept"},{"id":2},{"id":3,"text":""},{"id":4,"text":"also kept"}]"""
        assertEquals(listOf("kept", "also kept"), Thoughts.decode(json).map { it.text })
    }

    @Test fun fieldsAreClampedOnTheWayIn() {
        // a hand-edited or older blob must not put a font weight of 99 or a negative timer on screen
        val json = """[{"id":1,"text":"x","level":99,"minutes":-5,"startedAt":-1}]"""
        val t = Thoughts.decode(json).single()
        assertEquals(4, t.level)
        assertEquals(0, t.minutes)
        assertEquals(0L, t.startedAt)
    }

    @Test fun theClockReadsLikeAClock() {
        assertEquals("0:00", clock(0))
        assertEquals("0:01", clock(1))          // rounded up: the last second is still a second
        assertEquals("0:01", clock(999))
        assertEquals("0:01", clock(1_000))   // a whole second, not a second and a bit
        assertEquals("1:00", clock(60_000))
        assertEquals("25:00", clock(25 * 60_000L))
        assertEquals("1:00:00", clock(3_600_000))
        assertEquals("1:02:03", clock(3_723_000))
    }

    @Test fun theTimerNeverReadsAsNegative() {
        assertTrue(clock(-5_000).startsWith("0:"))
    }
}
