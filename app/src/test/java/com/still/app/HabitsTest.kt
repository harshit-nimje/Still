package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitsTest {

    private val today = 20_000L

    private fun build(created: Long, vararg done: Long) =
        Habit(1, "Read", HabitKind.BUILD, created, done.toSet())

    private fun quit(created: Long, vararg slips: Long) =
        Habit(2, "Doomscroll", HabitKind.QUIT, created, slips.toSet())

    // ---- build streaks -----------------------------------------------------------------------

    @Test fun buildStreakCountsDaysInARowIncludingToday() {
        assertEquals(3, Habits.streak(build(19_990, today - 2, today - 1, today), today))
    }

    @Test fun buildStreakStaysAliveOnYesterdayUntilTodayIsOver() {
        assertEquals(2, Habits.streak(build(19_990, today - 2, today - 1), today))
    }

    @Test fun buildStreakFallsToZeroAfterAWholeMissedDay() {
        assertEquals(0, Habits.streak(build(19_990, today - 3, today - 2), today))
    }

    @Test fun buildStreakStopsAtAGap() {
        assertEquals(1, Habits.streak(build(19_990, today - 3, today - 1), today))
    }

    @Test fun aDayInTheFutureNeverCounts() {
        assertEquals(1, Habits.streak(build(19_990, today, today + 1, today + 2), today))
    }

    // ---- quit streaks ------------------------------------------------------------------------

    @Test fun quitStreakBuildsByItselfFromTheDayItWasMade() {
        assertEquals(1, Habits.streak(quit(today), today))
        assertEquals(5, Habits.streak(quit(today - 4), today))
    }

    @Test fun quitStreakRestartsTheDayAfterASlip() {
        // The slip was three days ago, so the days held are the two between it and today, plus today: three.
        // [streak] counts every day since the last slip with today included, the same rule the two tests above
        // pin down, and the day of the slip itself is the day that does not count.
        assertEquals(3, Habits.streak(quit(today - 9, today - 3), today))
    }

    @Test fun aSlipTodayIsZeroNowAndDayOneTomorrow() {
        val h = quit(today - 9, today)
        assertEquals(0, Habits.streak(h, today))
        assertEquals(1, Habits.streak(h, today + 1))
    }

    // ---- best, held today, week --------------------------------------------------------------

    @Test fun bestIsTheLongestRunAndNeverBelowTheStreak() {
        val b = build(today - 9, today - 9, today - 8, today - 7, today - 6, today - 2, today - 1)
        assertEquals(4, Habits.best(b, today))
        assertEquals(2, Habits.streak(b, today))
        // Four good days, a slip, then five more: the best is the run still going.
        val q = quit(today - 9, today - 5)
        assertEquals(5, Habits.streak(q, today))
        assertEquals(5, Habits.best(q, today))
        // The same slip, but the early run was the longer one.
        val r = quit(today - 9, today - 1)
        assertEquals(8, Habits.best(r, today))
        assertEquals(1, Habits.streak(r, today))
    }

    @Test fun heldTodayMeansDoneForABuildAndNotSlippedForAQuit() {
        assertFalse(Habits.heldToday(build(today), today))
        assertTrue(Habits.heldToday(build(today, today), today))
        assertTrue(Habits.heldToday(quit(today), today))
        assertFalse(Habits.heldToday(quit(today, today), today))
    }

    @Test fun weekReadsOldestFirstWithTodayLast() {
        val b = build(today - 4, today - 3, today - 1)
        assertEquals(
            listOf(Mark.BEFORE, Mark.BEFORE, Mark.MISSED, Mark.HELD, Mark.MISSED, Mark.HELD, Mark.OPEN),
            Habits.week(b, today),
        )
        assertEquals(
            listOf(Mark.BEFORE, Mark.BEFORE, Mark.HELD, Mark.HELD, Mark.SLIPPED, Mark.HELD, Mark.HELD),
            Habits.week(quit(today - 4, today - 2), today),
        )
    }

    @Test fun aBuildDoneTodayShowsHeldNotOpen() {
        assertEquals(Mark.HELD, Habits.week(build(today, today), today).last())
        assertEquals(Mark.OPEN, Habits.week(build(today), today).last())
    }

    // ---- changing a habit --------------------------------------------------------------------

    @Test fun markingTwiceChangesNothingAndUnmarkTakesItBack() {
        val h = build(today)
        val once = Habits.mark(h, today)
        assertEquals(once, Habits.mark(once, today))
        assertEquals(h, Habits.unmark(once, today))
    }

    // ---- words -------------------------------------------------------------------------------

    @Test fun wordsAreQuiet() {
        assertEquals("1 day", Habits.span(1))
        assertEquals("12 days", Habits.span(12))
        assertEquals("a week", Habits.milestone(7))
        assertNull(Habits.milestone(8))
    }

    @Test fun namesAreTrimmedSingleSpacedAndCapped() {
        assertEquals("Read a page", Habits.clean("  Read \n  a   page "))
        assertNull(Habits.clean("   \n "))
        assertEquals(Habits.MAX_NAME, Habits.clean("x".repeat(100))!!.length)
    }

    // ---- the codec ---------------------------------------------------------------------------

    @Test fun habitsSurviveTheRoundTrip() {
        val list = listOf(
            Habit(1, "Read", HabitKind.BUILD, 19_990, setOf(19_991, 19_992)),
            Habit(2, "Doomscroll", HabitKind.QUIT, 19_995, setOf(19_998)),
        )
        assertEquals(list, Habits.decode(Habits.encode(list)))
    }

    @Test fun badBlobsAreNothing() {
        assertEquals(emptyList<Habit>(), Habits.decode(null))
        assertEquals(emptyList<Habit>(), Habits.decode(""))
        assertEquals(emptyList<Habit>(), Habits.decode("not json"))
    }

    @Test fun aRowWithoutAKnownKindIsSkippedNeverGuessed() {
        val json = """[
            {"id":1,"name":"No kind","created":19990},
            {"id":2,"name":"Odd kind","kind":"maybe","created":19990},
            {"id":3,"name":"Fine","kind":"quit","created":19990,"days":[19991,-4,0]},
            {"id":4,"name":"   ","kind":"build","created":19990},
            {"id":5,"name":"No date","kind":"build"}
        ]"""
        val got = Habits.decode(json)
        assertEquals(1, got.size)
        assertEquals(Habit(3, "Fine", HabitKind.QUIT, 19_990, setOf(19_991)), got[0])
    }

    @Test fun onlyTenAreKept() {
        val list = (1L..15L).map { Habit(it, "h$it", HabitKind.BUILD, 19_990) }
        assertEquals(Habits.MAX, Habits.decode(Habits.encode(list)).size)
    }
}
