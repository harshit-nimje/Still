package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Random

class NudgesTest {

    private val utc = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 12, 20)
    private val cfg = NudgeConfig(on = true, perDay = 4, from = 9 * 60, to = 21 * 60)

    @Test fun slotsStayInsideTheWindowAndInOrder() {
        for (n in 1..12) {
            val s = Nudges.slots(day, 9 * 60, 21 * 60, n)
            assertEquals(n, s.size)
            assertTrue(s.all { it in 9 * 60..21 * 60 })
            assertEquals(s.sorted(), s)
        }
    }

    @Test fun slotsAreSpreadNotClumped() {
        val s = Nudges.slots(day, 9 * 60, 21 * 60, 4)          // 180-minute slices
        assertTrue(s.zipWithNext().all { (a, b) -> b - a >= 180 * 0.3 })
    }

    @Test fun sameDayGivesSameTimesAndDaysDiffer() {
        assertEquals(Nudges.slots(day, 540, 1260, 4), Nudges.slots(day, 540, 1260, 4))
        assertTrue(Nudges.slots(day, 540, 1260, 4) != Nudges.slots(day.plusDays(1), 540, 1260, 4))
    }

    @Test fun nextIsAlwaysInTheFuture() {
        val now = ZonedDateTime.of(2026, 12, 20, 10, 15, 0, 0, utc)
        val at = Nudges.next(now, cfg)
        assertNotNull(at)
        assertTrue(at!! > now.toInstant().toEpochMilli())
    }

    @Test fun afterTheLastSlotTomorrowIsNext() {
        val now = ZonedDateTime.of(2026, 12, 20, 23, 0, 0, 0, utc)
        val at = Nudges.next(now, cfg)!!
        assertTrue(at >= ZonedDateTime.of(2026, 12, 21, 9, 0, 0, 0, utc).toInstant().toEpochMilli())
    }

    @Test fun offMeansNoAlarm() {
        assertNull(Nudges.next(ZonedDateTime.now(utc), cfg.copy(on = false)))
    }

    @Test fun aDayWithEverythingDoneIsNotNagged() {
        assertNull(Nudges.pick(emptyList(), done = 3, habits = emptyList(), today = 0L, rnd = Random(1)))
    }

    @Test fun anEmptyDayIsAskedAboutAndAnOpenOneNamesTheTask() {
        val empty = Nudges.pick(emptyList(), done = 0, habits = emptyList(), today = 0L, rnd = Random(1))
        assertNotNull(empty)
        repeat(50) {
            val (title, body) = Nudges.pick(
                listOf("Write report", "Call mum"), done = 0, habits = emptyList(), today = 0L, rnd = Random(it.toLong()),
            )!!
            assertTrue(title.isNotBlank())
            assertTrue("Write report" in title || "Write report" in body)
            assertTrue("Call mum" !in title && "Call mum" !in body)
        }
    }

    // ---- habits are their own calendar ---------------------------------------------------------

    @Test fun aHabitNotDoneIsRememberedEvenOnAFinishedDay() {
        val walk = Habit(1, "Walk", HabitKind.BUILD, created = 100, days = emptySet())
        repeat(50) {
            val (title, body) = Nudges.pick(emptyList(), done = 4, habits = listOf(walk), today = 110, rnd = Random(it.toLong()))!!
            assertTrue("Walk" in title || "Walk" in body)
        }
    }

    @Test fun aHabitDoneTodayIsNotNudged() {
        val walk = Habit(1, "Walk", HabitKind.BUILD, created = 100, days = setOf(110))
        assertNull(Nudges.pick(emptyList(), done = 4, habits = listOf(walk), today = 110, rnd = Random(3)))
    }

    @Test fun aHabitNotYetStartedIsNotNudged() {
        val walk = Habit(1, "Walk", HabitKind.BUILD, created = 200, days = emptySet())
        assertNull(Nudges.pick(emptyList(), done = 4, habits = listOf(walk), today = 110, rnd = Random(3)))
    }

    @Test fun aQuitStreakStillHoldingGetsAWordWhenTheListIsEmpty() {
        val quit = Habit(2, "Smoking", HabitKind.QUIT, created = 100, days = emptySet())
        val (title, body) = Nudges.pick(emptyList(), done = 0, habits = listOf(quit), today = 110, rnd = Random(3))!!
        assertTrue("Smoking" in title || "Smoking" in body)
    }
}
