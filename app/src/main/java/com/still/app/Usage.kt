package com.still.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/** What the insights page shows: today's total, the last days' totals (oldest first, today last), and the apps. */
data class Usage(val today: Long, val week: List<Long>, val apps: List<AppUse>)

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
        return Usage(week.last(), week, (listed + extras).sortedByDescending { it.ms })
    }
}
