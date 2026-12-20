package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The groundwork for focus mode: which session is on, and when a nudge is fair. */
class FocusTest {

    private val t0 = 1_700_000_000_000L
    private val min = 60_000L
    private val session = FocusSession(1, "Write the intro", startedAt = t0, endsAt = t0 + 25 * min)

    // ---- which session -------------------------------------------------------------------------

    @Test fun theFrontMostLiveTimerIsTheSession() {
        val list = listOf(
            Thought(1, "no timer"),
            Thought(2, "front timer", minutes = 25, startedAt = t0),
            Thought(3, "back timer", minutes = 10, startedAt = t0),
        )
        val s = Focus.current(list, t0 + min)!!
        assertEquals(2L, s.thoughtId)
        assertEquals(t0 + 25 * min, s.endsAt)
    }

    @Test fun anEndedTimerIsNotASession() {
        val list = listOf(Thought(1, "done", minutes = 5, startedAt = t0))
        assertNull(Focus.current(list, t0 + 6 * min))
    }

    @Test fun aSetAsideThoughtIsNotTheSession() {
        val list = listOf(Thought(1, "later", later = true, minutes = 25, startedAt = t0))
        assertNull(Focus.current(list, t0 + min))
    }

    // ---- when to nudge -------------------------------------------------------------------------

    private val policy = NudgePolicy()

    @Test fun noNudgeInTheFirstMomentsOfADistraction() {
        assertFalse(policy.allow(session, t0 + 5 * min + 10_000, distractedSince = t0 + 5 * min, lastNudgeAt = 0, sent = 0))
    }

    @Test fun aNudgeAfterTheGracePeriod() {
        assertTrue(policy.allow(session, t0 + 5 * min + 25_000, distractedSince = t0 + 5 * min, lastNudgeAt = 0, sent = 0))
    }

    @Test fun nudgesAreSpacedOut() {
        val now = t0 + 10 * min
        assertFalse(policy.allow(session, now, now - min, lastNudgeAt = now - 2 * min, sent = 1))
        assertTrue(policy.allow(session, now, now - min, lastNudgeAt = now - 5 * min, sent = 1))
    }

    @Test fun threeIsTheMostInOneSession() {
        val now = t0 + 15 * min
        assertFalse(policy.allow(session, now, now - 2 * min, lastNudgeAt = now - 10 * min, sent = 3))
    }

    @Test fun silenceNearTheEndAndOutsideTheSession() {
        assertFalse(policy.allow(session, t0 + 24 * min + 30_000, t0 + 20 * min, 0, 0))   // under a minute left
        assertFalse(policy.allow(session, t0 + 26 * min, t0 + 20 * min, 0, 0))            // already over
        assertFalse(policy.allow(session, t0 - min, t0 - 2 * min, 0, 0))                  // not started
    }

    @Test fun nudgeLinesRotateAndNameTheTask() {
        val a = Focus.nudgeLine("Write the intro", 0)
        val b = Focus.nudgeLine("Write the intro", 1)
        assertTrue("Write the intro" in a && "Write the intro" in b)
        assertFalse(a == b)
        assertEquals(a, Focus.nudgeLine("Write the intro", 3))
    }
}
