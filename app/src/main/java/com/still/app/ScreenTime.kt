package com.still.app

import kotlin.math.max
import kotlin.math.min

enum class UseKind { FOREGROUND, BACKGROUND, SCREEN_OFF }

/** One thing the system said about an app, in the order it happened. */
data class UseEvent(val pkg: String, val kind: UseKind, val at: Long)

data class AppUse(val pkg: String, val label: String, val ms: Long)

/** Pure screen-time maths, so it runs on a plain JVM; the Android side only feeds it events. */
object ScreenTime {

    /**
     * Foreground time per app inside [from, to). [events] must be in time order and may start before [from]
     * (an app already open at midnight has its start there); only the part inside the window is counted.
     * One app is in front at a time, the screen turning off ends it, and whatever is still open at [to] is
     * counted up to [to].
     */
    fun fold(events: List<UseEvent>, from: Long, to: Long): Map<String, Long> {
        val totals = HashMap<String, Long>()
        var open: String? = null
        var openAt = 0L

        fun close(at: Long) {
            val p = open ?: return
            val s = max(openAt, from)
            val e = min(at, to)
            if (e > s) totals[p] = (totals[p] ?: 0L) + (e - s)
            open = null
        }

        for (ev in events) {
            if (ev.at >= to) break
            when (ev.kind) {
                UseKind.FOREGROUND -> if (open != ev.pkg) {
                    close(ev.at)
                    open = ev.pkg
                    openAt = ev.at
                }
                UseKind.BACKGROUND -> if (open == ev.pkg) close(ev.at)
                UseKind.SCREEN_OFF -> close(ev.at)
            }
        }
        close(to)
        return totals
    }

    /** Apps worth listing: [labelOf] returns null for anything that is not an app you could flag. */
    fun top(totals: Map<String, Long>, labelOf: (String) -> String?, minMs: Long = 60_000L, n: Int = 10): List<AppUse> =
        totals.mapNotNull { (pkg, ms) ->
            if (ms < minMs) null else labelOf(pkg)?.let { AppUse(pkg, it, ms) }
        }.sortedByDescending { it.ms }.take(n)

    /** The day's total over just the apps [counts] accepts. */
    fun total(totals: Map<String, Long>, counts: (String) -> Boolean): Long =
        totals.filterKeys(counts).values.sum()

    /** "2h 14m", "2h", "38m", "<1m". */
    fun span(ms: Long): String {
        if (ms <= 0L) return "0m"
        val m = ms / 60_000L
        if (m < 1) return "<1m"
        val h = m / 60
        val mm = m % 60
        return when {
            h == 0L -> "${mm}m"
            mm == 0L -> "${h}h"
            else -> "${h}h ${mm}m"
        }
    }

    fun hours(ms: Long): Long = ms / 3_600_000L
    fun minutes(ms: Long): Long = (ms / 60_000L) % 60
}
