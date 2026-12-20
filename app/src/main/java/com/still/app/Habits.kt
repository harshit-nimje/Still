package com.still.app

import org.json.JSONArray
import org.json.JSONObject

/** What a habit is for. Chosen once, when it is made, and never changed: to switch, delete it and start again. */
enum class HabitKind { BUILD, QUIT }

/**
 * One habit. [days] is the only thing that ever grows, and what it holds depends on the kind:
 *  - BUILD: the days you did it. A day with no entry is a miss.
 *  - QUIT: the days you slipped. Every other day since [created] counts as held, so the streak builds by itself
 *    as the days pass and only a slip stops it.
 *
 * Days are epoch days (`LocalDate.toEpochDay()`), never timestamps, so a streak cannot be bent by the clock's
 * time of day or a change of time zone.
 */
data class Habit(
    val id: Long,
    val name: String,
    val kind: HabitKind,
    val created: Long,
    val days: Set<Long> = emptySet(),
)

/** How one day looks in the little row of ticks under a habit. */
enum class Mark { HELD, MISSED, SLIPPED, OPEN, BEFORE }

/**
 * The rules and the codec for habits, kept off the UI and off Android so they run on a plain JVM
 * (see HabitsTest). A streak that is quietly off by one is the kind of bug nobody reports and everybody feels.
 */
object Habits {
    const val MAX = 10
    const val MAX_NAME = 40

    /** Trimmed, single-spaced and capped; null when nothing is left. */
    fun clean(raw: String): String? =
        raw.replace(Regex("\\s+"), " ").trim().take(MAX_NAME).trim().ifEmpty { null }

    // ---- streaks ---------------------------------------------------------------------------------

    /**
     * Days in a row, up to today.
     *  - BUILD: today counts once it is done. Until then the streak is still alive on yesterday's count, because
     *    the day is not over; miss a whole day and it falls to zero.
     *  - QUIT: every day since the last slip (or since it was made), today included. A slip today means 0 now and
     *    day one again tomorrow.
     */
    fun streak(h: Habit, today: Long): Int {
        val past = h.days.filter { it <= today }
        return when (h.kind) {
            HabitKind.BUILD -> {
                var d = if (today in past) today else today - 1
                var n = 0
                while (d in past) { n++; d-- }
                n
            }
            HabitKind.QUIT -> {
                val since = maxOf(h.created, (past.maxOrNull() ?: (h.created - 1)) + 1)
                (today - since + 1).coerceAtLeast(0L).toInt()
            }
        }
    }

    /** The longest run there has been, today's included. Never below [streak]. */
    fun best(h: Habit, today: Long): Int {
        var run = 0
        var top = 0
        var d = h.created
        while (d <= today) {
            val good = if (h.kind == HabitKind.BUILD) d in h.days else d !in h.days
            run = if (good) run + 1 else 0
            if (run > top) top = run
            d++
        }
        return maxOf(top, streak(h, today))
    }

    /** Whether today is in the good: a build done, or a quit not slipped. */
    fun heldToday(h: Habit, today: Long): Boolean =
        if (h.kind == HabitKind.BUILD) today in h.days else today !in h.days

    /** The last [n] days, oldest first, today last. */
    fun week(h: Habit, today: Long, n: Int = 7): List<Mark> =
        (n - 1 downTo 0).map { back ->
            val d = today - back
            when {
                d < h.created -> Mark.BEFORE
                h.kind == HabitKind.BUILD -> when {
                    d in h.days -> Mark.HELD
                    d == today -> Mark.OPEN
                    else -> Mark.MISSED
                }
                d in h.days -> Mark.SLIPPED
                else -> Mark.HELD
            }
        }

    // ---- changing a habit ------------------------------------------------------------------------

    /** Done (BUILD) or slipped (QUIT) on [day]. Doing it twice changes nothing. */
    fun mark(h: Habit, day: Long): Habit = h.copy(days = h.days + day)

    /** Take that back. */
    fun unmark(h: Habit, day: Long): Habit = h.copy(days = h.days - day)

    // ---- words -----------------------------------------------------------------------------------

    fun span(n: Int): String = if (n == 1) "1 day" else "$n days"

    /** A quiet word for the days worth noticing; null on all the others. */
    fun milestone(n: Int): String? = when (n) {
        3 -> "three days"
        7 -> "a week"
        14 -> "two weeks"
        21 -> "three weeks"
        30 -> "a month"
        60 -> "two months"
        90 -> "three months"
        100 -> "a hundred days"
        180 -> "half a year"
        365 -> "a year"
        else -> null
    }

    // ---- on disk ---------------------------------------------------------------------------------

    fun encode(list: List<Habit>): String {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("kind", if (it.kind == HabitKind.BUILD) "build" else "quit")
                    .put("created", it.created)
                    .put("days", JSONArray(it.days.sorted()))
            )
        }
        return arr.toString()
    }

    /**
     * Never throws. A row that cannot be read is skipped, and so is one whose kind is missing or unknown:
     * the kind cannot be changed, so guessing it would quietly turn a habit into its opposite.
     */
    fun decode(json: String?): List<Habit> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: continue
                    val name = clean(o.optString("name", "")) ?: continue
                    val kind = when (o.optString("kind", "")) {
                        "build" -> HabitKind.BUILD
                        "quit" -> HabitKind.QUIT
                        else -> continue
                    }
                    val created = o.optLong("created", 0L)
                    if (created <= 0L) continue
                    val days = buildSet {
                        val a = o.optJSONArray("days")
                        if (a != null) for (j in 0 until a.length()) {
                            val d = a.optLong(j, 0L)
                            if (d > 0L) add(d)
                        }
                    }
                    add(Habit(o.optLong("id", 0L), name, kind, created, days))
                }
            }.take(MAX)
        }.getOrDefault(emptyList())
    }
}
