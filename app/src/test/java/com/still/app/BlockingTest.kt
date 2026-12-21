package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When an app is covered, how a way in is earned, and how long it lasts. */
class BlockingTest {

    private val t0 = 1_700_000_000_000L
    private val min = 60_000L
    private val own = "com.still.app"
    private val bad = setOf("com.insta", "com.video")
    private val session = FocusSession(1, "Write the intro", startedAt = t0, endsAt = t0 + 25 * min)

    private fun cover(
        pkg: String = "com.insta",
        now: Long = t0 + min,
        manualUntil: Long = 0L,
        session: FocusSession? = null,
        grants: Map<String, Long> = emptyMap(),
        distracting: Set<String> = bad,
    ) = Blocking.cover(pkg, now, own, distracting, manualUntil, session, grants)

    // ---- when ---------------------------------------------------------------------------------

    @Test fun nothingIsCoveredWithNoBlockAndNoTimer() = assertNull(cover())

    @Test fun aRunningTimerCoversADistractingApp() {
        val c = cover(session = session)!!
        assertEquals(Why.FOCUS, c.why)
        assertEquals("Write the intro", c.task)
        assertEquals(t0 + 25 * min, c.until)
    }

    @Test fun aTimerThatEndedCoversNothing() = assertNull(cover(now = t0 + 26 * min, session = session))

    @Test fun aBlockCoversUntilItEnds() {
        val c = cover(manualUntil = t0 + 30 * min)!!
        assertEquals(Why.MANUAL, c.why)
        assertNull(cover(now = t0 + 31 * min, manualUntil = t0 + 30 * min))
    }

    @Test fun theTimerWinsWhenBothAreOn() =
        assertEquals(Why.FOCUS, cover(manualUntil = t0 + 30 * min, session = session)!!.why)

    @Test fun anAppYouDidNotFlagIsLeftAlone() = assertNull(cover(pkg = "com.notes", session = session))

    @Test fun usefulOrUnflaggedAppsAreNeverCovered() =
        assertNull(cover(pkg = "com.docs", distracting = emptySet(), manualUntil = t0 + 30 * min))

    @Test fun theWaysOutAreNeverCovered() {
        val all = setOf(own, "com.android.settings", "com.android.systemui", "com.google.android.dialer", "android")
        for (p in all) assertNull(p, cover(pkg = p, distracting = all, session = session))
    }

    // The accessibility service stops at coverable(): for everything else it reads and schedules nothing.
    @Test fun onlyAFlaggedAppThatIsNotAWayOutIsCoverable() {
        assertTrue(Blocking.coverable("com.insta", own, bad))
        assertFalse(Blocking.coverable("com.notes", own, bad))
        assertFalse(Blocking.coverable("com.insta", own, emptySet()))
        val ways = setOf(own, "com.android.settings", "com.android.systemui", "com.android.phone")
        for (p in ways) assertFalse(p, Blocking.coverable(p, own, ways))
    }

    @Test fun coverableIsExactlyWhenACoverCanExist() {
        val everything = listOf("com.insta", "com.video", "com.notes", own, "com.android.settings", "android")
        val flagged = bad + own + "com.android.settings" + "android"
        for (p in everything) {
            val any = cover(pkg = p, session = session, distracting = flagged) != null
            assertEquals(p, any, Blocking.coverable(p, own, flagged))
        }
    }

    // The safety net runs only while this is true.
    @Test fun nothingIsEnforcedWithoutAFlaggedAppAndABlockOrATimer() {
        val now = t0 + min
        assertFalse(Blocking.enforcing(emptySet(), t0 + 30 * min, session, now))
        assertFalse(Blocking.enforcing(bad, 0L, null, now))
        assertTrue(Blocking.enforcing(bad, t0 + 30 * min, null, now))
        assertTrue(Blocking.enforcing(bad, 0L, session, now))
    }

    @Test fun enforcementEndsWithTheBlockAndTheTimer() {
        assertFalse(Blocking.enforcing(bad, t0 + 30 * min, null, t0 + 31 * min))
        assertFalse(Blocking.enforcing(bad, 0L, session, t0 + 26 * min))
        assertTrue(Blocking.enforcing(bad, t0 + 30 * min, session, t0 + 26 * min))
    }

    // ---- the way in ---------------------------------------------------------------------------

    @Test fun aWayInLastsTenMinutesThenTheCoverReturns() {
        val g = Blocking.granted(emptyMap(), "com.insta", t0)
        assertNull(cover(now = t0 + 9 * min, session = session, grants = g))
        assertNotNull(cover(now = t0 + 10 * min + 1, session = session, grants = g))
    }

    @Test fun aWayInIsForOneAppOnly() {
        val g = Blocking.granted(emptyMap(), "com.insta", t0)
        assertNotNull(cover(pkg = "com.video", now = t0 + min, session = session, grants = g))
    }

    @Test fun grantingDropsOnesThatAlreadyRanOut() {
        val old = mapOf("com.video" to t0 - min)
        val g = Blocking.granted(old, "com.insta", t0)
        assertEquals(setOf("com.insta"), g.keys)
    }

    @Test fun nextChangeIsTheNearestEnd() {
        val g = mapOf("com.insta" to t0 + 5 * min)
        assertEquals(t0 + 5 * min, Blocking.nextChange("com.insta", t0, t0 + 30 * min, session, g))
        assertEquals(t0 + 25 * min, Blocking.nextChange("com.insta", t0, t0 + 30 * min, session, emptyMap()))
        assertNull(Blocking.nextChange("com.insta", t0, 0L, null, emptyMap()))
    }

    // ---- blocks and storage -------------------------------------------------------------------

    @Test fun aBlockOnlyGrows() {
        val first = Blocking.blockUntil(0L, t0, 60)
        assertEquals(t0 + 60 * min, first)
        assertEquals(first, Blocking.blockUntil(first, t0 + min, 15))
        assertEquals(t0 + 121 * min, Blocking.blockUntil(first, t0 + min, 120))
        // Zero is not "a shorter block", it is the way out: a block with no end is a trap.
        assertEquals(t0, Blocking.blockUntil(first, t0, 0))
    }

    @Test fun grantsSurviveTheRoundTripAndDropTheExpired() {
        val g = mapOf("com.insta" to t0 + 5 * min, "com.video" to t0 - 1)
        assertEquals(mapOf("com.insta" to t0 + 5 * min), Blocking.decodeGrants(Blocking.encodeGrants(g), t0))
        assertTrue(Blocking.decodeGrants(null, t0).isEmpty())
        assertTrue(Blocking.decodeGrants("garbage;=5;a=b", t0).isEmpty())
    }

    @Test fun theRulerHasElevenStepsStartingWithNone() {
        assertEquals(11, Blocking.BLOCK_STEPS.size)
        assertEquals(0, Blocking.BLOCK_STEPS[0])
        assertEquals(60, Blocking.BLOCK_STEPS[Blocking.DEFAULT_BLOCK_STEP])
    }

    // ---- the hold -----------------------------------------------------------------------------

    @Test fun holdingFillsOverThirtySeconds() {
        assertEquals(0f, Blocking.holdFraction(0), 0f)
        assertEquals(0.5f, Blocking.holdFraction(15_000), 0.001f)
        assertEquals(1f, Blocking.holdFraction(45_000), 0f)
        assertEquals(30, Blocking.holdSecondsLeft(0))
        assertEquals(1, Blocking.holdSecondsLeft(29_001))
        assertEquals(0, Blocking.holdSecondsLeft(30_000))
    }

    @Test fun everyLineFillsInTheAppName() {
        for (i in 0 until Mindful.count) {
            val s = Mindful.line("Instagram", i)
            assertFalse(s, "%app%" in s)
        }
        assertEquals(Mindful.line("X", 0), Mindful.line("X", Mindful.count))
        assertEquals(Mindful.line("X", Mindful.count - 1), Mindful.line("X", -1))
        assertTrue("Instagram" in Mindful.line("Instagram", 0))
    }
}
