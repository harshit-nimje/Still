package com.still.app

/**
 * Groundwork for focus mode (the next update). Nothing here watches your phone yet; this is the part that
 * does not depend on how distraction gets detected, so that part can land without touching anything else.
 *
 * Today a focus session is simply the thought you are holding while its timer runs. Focus mode will watch
 * for distracting apps during it, and call [Notifier.nudge] when [NudgePolicy] says a nudge is fair.
 */
data class FocusSession(val thoughtId: Long, val text: String, val startedAt: Long, val endsAt: Long) {
    fun active(now: Long) = now in startedAt until endsAt
}

object Focus {

    /** The session in effect at [now]: the front-most thought on today's page with a live timer. */
    fun current(list: List<Thought>, now: Long): FocusSession? {
        val t = list.firstOrNull { !it.later && Timers.live(it, now) } ?: return null
        return FocusSession(t.id, t.text, t.startedAt, Timers.endsAt(t)!!)
    }

    /** What nudges say. Calm, short, about the task, never about the app you are in. */
    fun nudgeLine(task: String, n: Int): String {
        val lines = listOf(
            "Still here. \"$task\" is waiting.",
            "A breath, then back to \"$task\".",
            "You set this time aside for \"$task\".",
        )
        return lines[n.coerceAtLeast(0) % lines.size]
    }
}

/**
 * When a nudge is allowed. A nudge that arrives at the wrong moment teaches people to switch the feature
 * off, so the rules lean toward silence: wait a moment after the distraction starts, leave long gaps, stop
 * after a few, and say nothing when the session is about to end anyway.
 */
class NudgePolicy(
    private val graceMs: Long = 20_000,
    private val cooldownMs: Long = 4 * 60_000,
    private val maxPerSession: Int = 3,
    private val quietTailMs: Long = 60_000,
) {
    /**
     * @param distractedSince when you landed in the distracting app (epoch ms)
     * @param lastNudgeAt when the previous nudge went out, 0 if none yet this session
     * @param sent how many nudges this session has had
     */
    fun allow(s: FocusSession, now: Long, distractedSince: Long, lastNudgeAt: Long, sent: Int): Boolean {
        if (!s.active(now)) return false
        if (sent >= maxPerSession) return false
        if (now - distractedSince < graceMs) return false
        if (lastNudgeAt > 0 && now - lastNudgeAt < cooldownMs) return false
        if (s.endsAt - now < quietTailMs) return false
        return true
    }
}

/**
 * The seam the focus update plugs into. An implementation watches for distracting apps while [start]ed and
 * reports each landing; [Noop] is what ships until then.
 */
interface DistractionMonitor {
    fun start(session: FocusSession, onDistracted: (pkg: String) -> Unit)
    fun stop()

    object Noop : DistractionMonitor {
        override fun start(session: FocusSession, onDistracted: (pkg: String) -> Unit) {}
        override fun stop() {}
    }
}
