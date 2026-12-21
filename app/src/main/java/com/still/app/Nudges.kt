package com.still.app

import android.content.SharedPreferences
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Random
import kotlin.math.roundToInt

/** The nudge settings as stored. Read straight from prefs by the alarm receiver, so no UI has to be alive. */
data class NudgeConfig(val on: Boolean, val perDay: Int, val from: Int, val to: Int) {
    companion object {
        const val DEFAULT_FROM = 9 * 60
        const val DEFAULT_TO = 21 * 60
        const val LATEST = 23 * 60 + 30
        const val MIN_SPAN = 60

        fun load(p: SharedPreferences) = NudgeConfig(
            on = p.getBoolean("nudges", true),
            perDay = p.getInt("nudgeN", 4).coerceIn(1, 12),
            from = p.getInt("nudgeFrom", DEFAULT_FROM).coerceIn(0, LATEST - MIN_SPAN),
            to = p.getInt("nudgeTo", DEFAULT_TO).coerceIn(MIN_SPAN, LATEST),
        )
    }
}

/**
 * Random, direct checks on the day: the conscience, not the coach. Pure, so the schedule and the wording
 * can be tested without a phone.
 */
object Nudges {
    val COUNTS = intArrayOf(2, 3, 4, 6, 8)

    /**
     * Minutes-of-day for [n] nudges inside [from]..[to]. One per equal slice, jittered inside it, so they are
     * spread out but never on a rhythm. Seeded by the date: the same day always yields the same times, which
     * makes rescheduling after a reboot or a settings change idempotent.
     */
    fun slots(date: LocalDate, from: Int, to: Int, n: Int): List<Int> {
        val count = n.coerceIn(1, 12)
        val span = (to - from).coerceAtLeast(NudgeConfig.MIN_SPAN)
        val seg = span.toFloat() / count
        val rnd = Random(date.toEpochDay() * 7919L + count)
        return List(count) { i ->
            (from + (i + 0.5f) * seg + (rnd.nextFloat() - 0.5f) * seg * 0.7f).roundToInt().coerceIn(from, from + span)
        }
    }

    /** Epoch millis of the next nudge after [now], today or tomorrow; null when nudges are off. */
    fun next(now: ZonedDateTime, cfg: NudgeConfig): Long? {
        if (!cfg.on) return null
        for (d in 0L..1L) {
            val date = now.toLocalDate().plusDays(d)
            for (m in slots(date, cfg.from, cfg.to, cfg.perDay)) {
                val t = date.atTime(m / 60, m % 60).atZone(now.zone)
                if (t.isAfter(now)) return t.toInstant().toEpochMilli()
            }
        }
        return null
    }

    private val GENERIC = listOf(
        "Procrastinating?",
        "Is this what you should be doing?",
        "One step. Now.",
        "Still avoiding it?",
        "The list won't finish itself.",
        "Put the phone down. One task.",
        "What are you waiting for?",
        "Later is a lie you tell yourself.",
    )

    private val ABOUT_TASK = listOf(
        "Still haven't started “%s”?",
        "“%s” is waiting.",
        "Do “%s”. Now.",
        "“%s”. Ten minutes. Go.",
    )

    private val EMPTY = listOf(
        "Nothing on today's list. What is one step?",
        "An empty list is a decision. Is it yours?",
    )

    private val HABIT_DUE = listOf(
        "“%s” is still open today.",
        "“%s” — not yet today.",
        "You said “%s” every day.",
        "“%s”. Before the day gets away.",
    )

    /**
     * The held lines say the name and the number in different orders, so they are built rather than formatted: one
     * format string per line would need its arguments in a different order from the other, and passing them the
     * same way round to both throws instead of printing.
     */
    private fun heldLine(name: String, days: Int, rnd: Random): String =
        if (rnd.nextBoolean()) "“$name”: $days days. Keep it." else "Day $days of “$name”."

    private fun <T> List<T>.pick(r: Random): T = this[r.nextInt(size)]

    /**
     * What to say, given what is open and what is being built or quit. First open task is the one in your hands.
     *
     * A habit gets a word on its own terms. A build you have not done today is the one thing that only works if it
     * is remembered, so it is worth saying even on a day whose list is finished. A quit that is still holding is
     * worth saying because nothing else in the day marks it.
     *
     * Returns title and body, or null when there is nothing to say.
     */
    fun pick(
        open: List<String>,
        done: Int,
        habits: List<Habit>,
        today: Long,
        rnd: Random,
    ): Pair<String, String>? {
        val due = habits.filter { it.kind == HabitKind.BUILD && today >= it.created && today !in it.days }
        if (due.isNotEmpty()) {
            val finished = open.isEmpty() && done > 0
            if (finished || rnd.nextInt(100) < 40) {
                return HABIT_DUE.pick(rnd).format(due[rnd.nextInt(due.size)].name) to ""
            }
        }
        if (open.isEmpty()) {
            val holding = habits.filter { it.kind == HabitKind.QUIT && today >= it.created && today !in it.days }
            if (holding.isNotEmpty()) {
                val h = holding[rnd.nextInt(holding.size)]
                return heldLine(h.name, Habits.streak(h, today), rnd) to ""
            }
            return if (done > 0) null else EMPTY.pick(rnd) to ""
        }
        val first = open.first()
        return if (rnd.nextInt(100) < 45) ABOUT_TASK.pick(rnd).format(first) to ""
        else GENERIC.pick(rnd) to "Next: $first"
    }
}
