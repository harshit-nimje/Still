package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turning the system's event stream into minutes per app. */
class ScreenTimeTest {

    private val t0 = 1_700_000_000_000L
    private val min = 60_000L

    private fun fg(p: String, at: Long) = UseEvent(p, UseKind.FOREGROUND, t0 + at * min)
    private fun bg(p: String, at: Long) = UseEvent(p, UseKind.BACKGROUND, t0 + at * min)
    private fun off(at: Long) = UseEvent("", UseKind.SCREEN_OFF, t0 + at * min)

    @Test fun anAppCountsFromOpenToLeave() {
        val r = ScreenTime.fold(listOf(fg("a", 0), bg("a", 10)), t0, t0 + 60 * min)
        assertEquals(10 * min, r["a"])
    }

    @Test fun switchingAppsEndsTheFirst() {
        val r = ScreenTime.fold(listOf(fg("a", 0), fg("b", 4), bg("b", 9)), t0, t0 + 60 * min)
        assertEquals(4 * min, r["a"])
        assertEquals(5 * min, r["b"])
    }

    @Test fun theScreenTurningOffEndsWhatIsOpen() {
        val r = ScreenTime.fold(listOf(fg("a", 0), off(7), fg("a", 30), bg("a", 31)), t0, t0 + 60 * min)
        assertEquals(8 * min, r["a"])
    }

    @Test fun anotherActivityOfTheSameAppDoesNotRestartIt() {
        val r = ScreenTime.fold(listOf(fg("a", 0), fg("a", 3), bg("a", 6)), t0, t0 + 60 * min)
        assertEquals(6 * min, r["a"])
    }

    @Test fun whatIsStillOpenCountsUpToTheEndOfTheWindow() {
        val r = ScreenTime.fold(listOf(fg("a", 50)), t0, t0 + 60 * min)
        assertEquals(10 * min, r["a"])
    }

    @Test fun onlyThePartInsideTheWindowCounts() {
        // Opened 5 minutes before the window, left 3 minutes into it.
        val r = ScreenTime.fold(listOf(fg("a", -5), bg("a", 3)), t0, t0 + 60 * min)
        assertEquals(3 * min, r["a"])
        // Opened inside, still open after the window ends.
        val r2 = ScreenTime.fold(listOf(fg("a", 58), bg("a", 90)), t0, t0 + 60 * min)
        assertEquals(2 * min, r2["a"])
    }

    @Test fun aStrayLeaveForAnAppThatIsNotOpenChangesNothing() {
        val r = ScreenTime.fold(listOf(fg("a", 0), bg("b", 2), bg("a", 5)), t0, t0 + 60 * min)
        assertEquals(5 * min, r["a"])
        assertTrue("b" !in r)
    }

    @Test fun topIsSortedFiltersTinyUseAndSkipsWhatIsNotAnApp() {
        val totals = mapOf("a" to 30 * min, "b" to 90 * min, "tiny" to 20_000L, "sys" to 200 * min)
        val top = ScreenTime.top(totals, { if (it == "sys") null else it.uppercase() })
        assertEquals(listOf("B", "A"), top.map { it.label })
        assertEquals(120 * min, ScreenTime.total(totals) { it != "sys" && it != "tiny" })
    }

    @Test fun spansReadLikeAPerson() {
        assertEquals("0m", ScreenTime.span(0))
        assertEquals("<1m", ScreenTime.span(30_000))
        assertEquals("38m", ScreenTime.span(38 * min))
        assertEquals("2h", ScreenTime.span(120 * min))
        assertEquals("2h 14m", ScreenTime.span(134 * min))
        assertEquals(2L, ScreenTime.hours(134 * min))
        assertEquals(14L, ScreenTime.minutes(134 * min))
    }
}
