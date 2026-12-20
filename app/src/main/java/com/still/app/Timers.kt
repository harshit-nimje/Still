package com.still.app

/**
 * Pure timer rules, kept off Android so they run on a plain JVM like [Thoughts] and [Journey].
 * A timer is just `minutes` and `startedAt` on a [Thought]; nothing else records that it exists.
 */
object Timers {

    /** Epoch ms when the thought's timer ends, or null when it has none. */
    fun endsAt(t: Thought): Long? =
        if (t.minutes > 0 && t.startedAt > 0) t.startedAt + t.minutes * 60_000L else null

    /** Still counting down at [now]. */
    fun live(t: Thought, now: Long): Boolean = endsAt(t)?.let { now < it } ?: false

    /**
     * The thought an alarm was set for, if that alarm still means anything: the thought must still exist and
     * still carry the very timer the alarm was set from. Released, re-timed or wiped-at-midnight thoughts
     * return null, so a stale alarm can never announce a timer that is gone.
     */
    fun forAlarm(list: List<Thought>, id: Long, startedAt: Long): Thought? =
        list.firstOrNull { it.id == id && it.startedAt == startedAt && it.minutes > 0 }
}
