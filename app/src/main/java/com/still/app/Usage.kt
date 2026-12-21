package com.still.app

import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** What the insights page shows: today's total, the last days' totals (oldest first, today last), and the apps. */
data class Usage(val day: Long, val today: Long, val week: List<Long>, val apps: List<AppUse>)

/**
 * The last read, kept warm and kept on disk. Reading a week of events is not expensive, but it is not instant
 * either: a page that is left and come back to used to blank and then fill, which reads as a fault rather than as
 * data. Worse, the read lived only in memory, so a process that Android reclaimed started from nothing and the
 * numbers had to be fetched again from scratch.
 *
 * Now the page opens on the numbers it had -- even after the process has been killed -- and quietly replaces them.
 */
object Warm {
    /** How long a read is good for. Screen time is a summary, not a live counter; a few minutes is a rounding. */
    const val STALE_MS = 5 * 60_000L

    private const val KEY = "usage"

    @Volatile
    var usage: Usage? = null
        private set

    /** When [usage] was read. Snapshot state, so invalidating it re-runs the page's read. */
    var at by mutableLongStateOf(0L)
        private set

    private var prefs: SharedPreferences? = null

    /** Load the last read from disk, so a cold start opens on numbers instead of on nothing. */
    fun init(app: Application) {
        val p = app.getSharedPreferences("still", Context.MODE_PRIVATE)
        prefs = p
        if (usage == null) usage = decode(p.getString(KEY, null))
    }

    fun keep(u: Usage, now: Long = System.currentTimeMillis()) {
        usage = u
        at = now
        prefs?.edit()?.putString(KEY, encode(u))?.apply()
    }

    /**
     * The read is out of date but still worth showing. A flag change alters which apps are listed, so the page has
     * to read again -- but it keeps the numbers it has on screen while it does, instead of blinking to nothing.
     */
    fun invalidate() {
        at = 0L
    }

    /** Nothing to show: usage access is gone, or what we had was never ours to keep. */
    fun clear() {
        usage = null
        at = 0L
        prefs?.edit()?.remove(KEY)?.apply()
    }

    /**
     * The last read, if it belongs to today. At midnight yesterday's numbers stop being today's, and this is the
     * one page where that would be a lie rather than a rounding.
     */
    fun today(): Usage? = usage?.takeIf { it.day == LocalDate.now().toEpochDay() }

    /** Still worth showing without a fresh read? */
    fun recent(now: Long = System.currentTimeMillis(), within: Long = STALE_MS): Boolean =
        today() != null && now - at < within

    // ---- on disk: never throws, a bad blob is "nothing" -----------------------------------------

    private fun encode(u: Usage): String {
        val apps = JSONArray()
        u.apps.forEach { a -> apps.put(JSONObject().put("p", a.pkg).put("l", a.label).put("ms", a.ms)) }
        return JSONObject()
            .put("day", u.day).put("today", u.today)
            .put("week", JSONArray(u.week))
            .put("apps", apps)
            .toString()
    }

    private fun decode(json: String?): Usage? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(json)
            val week = o.optJSONArray("week") ?: return@runCatching null
            val apps = o.optJSONArray("apps") ?: JSONArray()
            Usage(
                day = o.optLong("day", 0L),
                today = o.optLong("today", 0L),
                week = buildList { for (i in 0 until week.length()) add(week.optLong(i, 0L)) },
                apps = buildList {
                    for (i in 0 until apps.length()) {
                        val a = apps.optJSONObject(i) ?: continue
                        val pkg = a.optString("p", "")
                        if (pkg.isBlank()) continue
                        add(AppUse(pkg, a.optString("l", pkg), a.optLong("ms", 0L)))
                    }
                },
            )
        }.getOrNull()
    }
}

/** Reads screen time from the system. The maths is in [ScreenTime]; this only gathers events and names. */
object Screen {

    /** "Usage access" has been granted to Still. */
    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            ctx.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else mode == AppOpsManager.MODE_ALLOWED
    }

    /** Names for packages, and which ones are apps you could flag. Needs the <queries> in the manifest. */
    @Suppress("DEPRECATION")
    private class Labels(ctx: Context) {
        private val pm = ctx.packageManager
        private val own = ctx.packageName
        private val launchable: Set<String>
        private val homes: Set<String>
        private val memo = HashMap<String, String?>()

        init {
            launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName }.toSet()
            homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }.toSet()
        }

        /** Null for Still itself, launchers, and anything with no icon in the launcher. */
        fun of(pkg: String): String? = memo.getOrPut(pkg) {
            if (pkg == own || pkg in homes || pkg !in launchable) null
            else runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrNull()
        }
    }

    /**
     * The app in front right now, asked of the system instead of waited for. The accessibility callback only
     * fires when a window changes, and a window change can be missed, swallowed or never announced — this cannot:
     * it reads the same event stream the insights page reads, so it answers "what is actually in front" rather
     * than "what was I told about".
     *
     * A resume puts an app in front, and a pause, a stop or the screen going off takes it out again. That last
     * part is the whole point: a package that resumed and then paused is *not* in front, and treating it as
     * though it were is what kept the cover coming back over an app that had already been closed. Null when
     * usage access is off, when nothing resumed, or when whatever resumed has since gone.
     */
    fun foreground(ctx: Context, now: Long = System.currentTimeMillis()): String? {
        if (!hasAccess(ctx)) return null
        val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return null
        val e = UsageEvents.Event()
        var front: String? = null
        // Long enough to see the pause that followed the resume, which is the event that matters.
        val stream = runCatching { usm.queryEvents(now - 60_000L, now) }.getOrNull() ?: return null
        while (stream.hasNextEvent()) {
            stream.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    val pkg = e.packageName
                    if (!pkg.isNullOrBlank()) front = pkg
                }
                // ACTIVITY_PAUSED is the same value as the old MOVE_TO_BACKGROUND, so this covers 26 up.
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> if (e.packageName == null || e.packageName == front) front = null
            }
        }
        return front
    }

    /** Blocking, off the main thread: this walks a week of system events. [flagged] apps are listed even at 0m. */
    fun load(ctx: Context, flagged: Set<String>, days: Int = 7, now: Long = System.currentTimeMillis()): Usage {
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        // Day i runs from starts[i] to starts[i + 1]; the last one runs to now.
        val starts = (days - 1 downTo 0).map { today.minusDays(it.toLong()).atStartOfDay(zone).toInstant().toEpochMilli() } + now

        // Start a few hours early so an app that was already open at midnight still has its opening event.
        val events = ArrayList<UseEvent>()
        val stream = usm.queryEvents(starts.first() - 6 * 3_600_000L, now)
        val e = UsageEvents.Event()
        while (stream.hasNextEvent()) {
            stream.getNextEvent(e)
            val kind = when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UseKind.FOREGROUND
                UsageEvents.Event.ACTIVITY_PAUSED -> UseKind.BACKGROUND
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UseKind.SCREEN_OFF
                else -> continue
            }
            events.add(UseEvent(e.packageName ?: "", kind, e.timeStamp))
        }

        val labels = Labels(ctx)
        val own = ctx.packageName
        val counts = { pkg: String -> labels.of(pkg) != null }
        val perDay = (0 until days).map { ScreenTime.fold(events, starts[it], starts[it + 1]) }
        val week = perDay.map { ScreenTime.total(it, counts) }
        val totals = perDay.last()

        val listed = ScreenTime.top(totals, { p -> if (Blocking.neverBlock(p, own)) null else labels.of(p) })
        val extras = flagged
            .filter { p -> listed.none { it.pkg == p } && !Blocking.neverBlock(p, own) }
            .mapNotNull { p -> labels.of(p)?.let { AppUse(p, it, totals[p] ?: 0L) } }
        return Usage(today.toEpochDay(), week.last(), week, (listed + extras).sortedByDescending { it.ms })
    }
}
