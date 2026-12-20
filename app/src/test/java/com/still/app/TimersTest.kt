package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A bell for a timer that no longer exists is worse than no bell, so the alarm's check is tested. */
class TimersTest {

    private val start = 1_700_000_000_000L
    private val timed = Thought(7, "Write the intro", minutes = 25, startedAt = start)

    @Test fun aTimerEndsMinutesAfterItStarted() {
        assertEquals(start + 25 * 60_000L, Timers.endsAt(timed))
    }

    @Test fun noMinutesOrNoStartMeansNoTimer() {
        assertNull(Timers.endsAt(Thought(1, "a")))
        assertNull(Timers.endsAt(Thought(1, "a", minutes = 10, startedAt = 0)))
        assertNull(Timers.endsAt(Thought(1, "a", minutes = 0, startedAt = start)))
    }

    @Test fun liveOnlyUntilItEnds() {
        assertTrue(Timers.live(timed, start + 24 * 60_000L))
        assertFalse(Timers.live(timed, start + 25 * 60_000L))
        assertFalse(Timers.live(Thought(1, "a"), start))
    }

    @Test fun anAlarmFindsItsThought() {
        assertEquals(timed, Timers.forAlarm(listOf(Thought(1, "x"), timed), 7, start))
    }

    @Test fun aReleasedThoughtHasNoAlarm() {
        assertNull(Timers.forAlarm(listOf(Thought(1, "x")), 7, start))
    }

    @Test fun aRetimedThoughtIgnoresTheOldAlarm() {
        val retimed = timed.copy(startedAt = start + 5 * 60_000L)
        assertNull(Timers.forAlarm(listOf(retimed), 7, start))
    }

    @Test fun aTimerTurnedOffIgnoresItsAlarm() {
        assertNull(Timers.forAlarm(listOf(timed.copy(minutes = 0, startedAt = 0)), 7, start))
    }
}
