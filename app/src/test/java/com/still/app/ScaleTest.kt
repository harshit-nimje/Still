package com.still.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SoundPool only plays 0.5x to 2.0x. The ruler must stay inside that, and only ever climb. */
class ScaleTest {

    @Test fun theRulerSpansExactlyTwoOctaves() {
        assertEquals(0.5f, Scale.rate(0), 0.001f)
        assertEquals(1.0f, Scale.rate(5), 0.001f)
        assertEquals(2.0f, Scale.rate(10), 0.001f)
    }

    @Test fun everyStepIsHigherThanTheLast() {
        for (i in 1..10) assertTrue(Scale.rate(i) > Scale.rate(i - 1))
    }

    @Test fun outOfRangeStepsAreClamped() {
        assertEquals(Scale.rate(0), Scale.rate(-3), 0f)
        assertEquals(Scale.rate(10), Scale.rate(99), 0f)
    }
}
