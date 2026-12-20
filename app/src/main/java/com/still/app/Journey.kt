package com.still.app

import org.json.JSONArray
import org.json.JSONObject

/** The one big thing. Covers [days] days starting at [startDay] (epoch day), inclusive. */
data class Goal(val text: String, val startDay: Long, val days: Int)

/** What a finished day left behind: what got done, and what did not. */
data class DayLog(val day: Long, val done: List<String>, val missed: List<String>)

/**
 * Pure logic for the goal line, the day rollover and the heat of the page. Kept off the ViewModel so it runs
 * on a plain JVM, same reasoning as [Thoughts].
 */
object Journey {

    /** Choices for "how long": a couple of days to a few months, denser at the short end. */
    val DAYS = intArrayOf(2, 3, 5, 7, 10, 14, 21, 30, 45, 60, 90)

    /** Share of a day's tasks that got done, 0..1. A day with nothing on it is 0. */
    fun share(done: Int, open: Int): Float =
        if (done + open <= 0) 0f else done.toFloat() / (done + open)

    /** 0..1 position of a day's slot on the goal line. Slots are centred, so the first and last day clear the end lines. */
    fun slot(g: Goal, day: Long): Float = (((day - g.startDay) + 0.5f) / g.days).coerceIn(0f, 1f)

    /** 1-based day number within the goal, clamped to 1..days. */
    fun dayNumber(g: Goal, today: Long): Int = ((today - g.startDay).toInt() + 1).coerceIn(1, g.days)

    /** How hot the page runs. Every task adds load; heavier ones add more. Eight average tasks is the ceiling. */
    fun heat(levels: List<Int>): Float {
        val load = levels.sumOf { 0.7 + 0.15 * it.coerceIn(0, 4) }
        return (load / 8.0).coerceIn(0.0, 1.0).toFloat()
    }

    // ---- codecs: never throw, a bad blob is "nothing" -----------------------------------------

    fun encodeGoal(g: Goal): String =
        JSONObject().put("text", g.text).put("start", g.startDay).put("days", g.days).toString()

    fun decodeGoal(json: String?): Goal? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(json)
            val text = o.optString("text", "").trim()
            if (text.isEmpty()) return@runCatching null
            Goal(text, o.optLong("start", 0L).coerceAtLeast(0L), o.optInt("days", 14).coerceIn(1, 365))
        }.getOrNull()
    }

    fun encodeStrings(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeStrings(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList { for (i in 0 until arr.length()) arr.optString(i, "").takeIf { it.isNotBlank() }?.let { add(it) } }
        }.getOrDefault(emptyList())
    }

    fun encodeLogs(list: List<DayLog>): String {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("day", it.day)
                    .put("done", JSONArray(encodeStrings(it.done)))
                    .put("missed", JSONArray(encodeStrings(it.missed)))
            )
        }
        return arr.toString()
    }

    fun decodeLogs(json: String?): List<DayLog> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: continue
                    val day = o.optLong("day", 0L)
                    if (day <= 0L) continue
                    add(
                        DayLog(
                            day,
                            decodeStrings(o.optJSONArray("done")?.toString()),
                            decodeStrings(o.optJSONArray("missed")?.toString()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
