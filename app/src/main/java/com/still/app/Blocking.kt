package com.still.app

import kotlin.math.ceil
import kotlin.math.max

/** How you marked an app on the insights page. */
enum class Flag { NONE, DISTRACTING, USEFUL }

/** Why an app is being covered: you asked for a block, or a task timer is running. */
enum class Why { MANUAL, FOCUS }

/** What is covering an app right now: what the overlay says, and until when. [task] is set for [Why.FOCUS]. */
data class Cover(val why: Why, val task: String?, val until: Long)

/**
 * Pure rules for blocking, kept off Android like [Timers] and [Focus] so they run on a plain JVM.
 *
 * An app is covered when it is flagged distracting AND (a task timer is running OR a block you set is still
 * running) AND you have not just earned a way in by holding the overlay for [HOLD_MS].
 */
object Blocking {
    /** How long the finger has to stay down, in one go, to get in. */
    const val HOLD_MS = 30_000L

    /** How long the finger has to stay on the "no block" step, in one go, to end a block. */
    const val UNBLOCK_HOLD_MS = 30_000L

    /** How long the way in lasts before the overlay comes back. */
    const val GRANT_MS = 10 * 60_000L

    /**
     * How long a finger has to stay on a distracting app's row before the flag comes off. Taking a flag off is
     * the one action here that makes the app easier to open, so it costs the same as everything else that does:
     * a deliberate, uninterrupted hold, not a tap you can land by accident.
     */
    const val UNFLAG_MS = 10_000L

    /** Minutes on the block ruler. Eleven steps, so the ruler's pitch scale ([Scale]) fits it exactly. 0 = none. */
    val BLOCK_STEPS = intArrayOf(0, 15, 30, 45, 60, 90, 120, 180, 240, 360, 480)
    const val DEFAULT_BLOCK_STEP = 4 // 60 minutes

    // Never covered, whatever you flag: the ways out of a bad moment (phone, emergency, settings, installer).
    private val NEVER = setOf(
        "android",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.emergency",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )
    private val NEVER_PREFIX = listOf("com.android.systemui", "com.android.settings")

    fun neverBlock(pkg: String, own: String): Boolean =
        pkg == own || pkg in NEVER || NEVER_PREFIX.any { pkg.startsWith(it) }

    /**
     * Whether [pkg] could ever be covered: flagged distracting, and not one of the ways out. This is the first
     * thing [cover] asks, pulled out so the accessibility service can stop there: for every other app, which is
     * nearly all of them, there is nothing to read, decode or schedule.
     */
    fun coverable(pkg: String, own: String, distracting: Set<String>): Boolean =
        pkg in distracting && !neverBlock(pkg, own)

    /**
     * Whether anything could be kept off right now: some app is flagged, and a block or a task timer is running.
     * When this is false there is nothing to enforce, so the service's safety net has nothing to watch for and
     * does not run at all.
     */
    fun enforcing(distracting: Set<String>, manualUntil: Long, session: FocusSession?, now: Long): Boolean =
        distracting.isNotEmpty() && (now < manualUntil || session?.active(now) == true)

    fun flagOf(pkg: String, distracting: Set<String>, useful: Set<String>): Flag = when {
        pkg in distracting -> Flag.DISTRACTING
        pkg in useful -> Flag.USEFUL
        else -> Flag.NONE
    }

    /** The cover for [pkg] at [now], or null when the app is free to use. */
    fun cover(
        pkg: String,
        now: Long,
        own: String,
        distracting: Set<String>,
        manualUntil: Long,
        session: FocusSession?,
        grants: Map<String, Long>,
    ): Cover? {
        if (!coverable(pkg, own, distracting)) return null
        if ((grants[pkg] ?: 0L) > now) return null
        session?.takeIf { it.active(now) }?.let { return Cover(Why.FOCUS, it.text, it.endsAt) }
        if (now < manualUntil) return Cover(Why.MANUAL, null, manualUntil)
        return null
    }

    /** The next moment the answer for [pkg] could change by itself (a block ends, a timer ends, a way in runs out). */
    fun nextChange(pkg: String, now: Long, manualUntil: Long, session: FocusSession?, grants: Map<String, Long>): Long? =
        listOfNotNull(
            manualUntil.takeIf { it > now },
            session?.endsAt?.takeIf { it > now },
            grants[pkg]?.takeIf { it > now },
        ).minOrNull()

    /**
     * A block runs to its end and a shorter time cannot cut it short. Zero is the one exception: it calls the
     * block off. A block with no way out is not a decision, it is a trap, and it was covering everything for up
     * to eight hours with nothing on the page able to end it.
     */
    fun blockUntil(current: Long, now: Long, minutes: Int): Long =
        if (minutes <= 0) now else max(current, now + minutes * 60_000L)

    /** [pkg] gets [GRANT_MS] from [now]; ways in that have already run out are dropped. */
    fun granted(grants: Map<String, Long>, pkg: String, now: Long): Map<String, Long> =
        grants.filterValues { it > now } + (pkg to now + GRANT_MS)

    fun encodeGrants(g: Map<String, Long>): String = g.entries.joinToString(";") { "${it.key}=${it.value}" }

    fun decodeGrants(s: String?, now: Long): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (part in s.orEmpty().split(';')) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            val until = part.substring(i + 1).toLongOrNull() ?: continue
            if (until > now) out[part.substring(0, i)] = until
        }
        return out
    }

    // ---- the hold -----------------------------------------------------------------------------

    fun holdFraction(heldMs: Long): Float = (heldMs.toFloat() / HOLD_MS).coerceIn(0f, 1f)

    fun holdSecondsLeft(heldMs: Long): Int = ceil((HOLD_MS - heldMs).coerceAtLeast(0L) / 1000.0).toInt()

    fun unflagFraction(heldMs: Long): Float = (heldMs.toFloat() / UNFLAG_MS).coerceIn(0f, 1f)
}

/** What the overlay says. Calm, a little uncomfortable, never cruel. `%app%` becomes the app's name. */
object Mindful {
    private val LINES = listOf(
        "Take a few deep breaths to check if you need to use %app%.",
        "Can you really afford to procrastinate?",
        "Killing time feels fun, no?",
        "Is %app% what you picked up your phone for?",
        "Ten minutes in %app% is rarely ten minutes.",
        "Your list is waiting. %app% will still be there later.",
        "Is this rest, or is this hiding?",
        "One slow breath. Then decide.",
        "Is this a choice, or a habit?",
        "Would the person you want to be open %app% right now?",
        "Procrastination feels like rest. It isn't.",
        "What were you about to do, before this?",
        "Do you want %app%, or just something to feel?",
        "This hour is the only one you get.",
    )

    val count get() = LINES.size

    fun line(app: String, n: Int): String = LINES[Math.floorMod(n, LINES.size)].replace("%app%", app)
}
