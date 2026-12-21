package com.still.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What you flagged and what is being blocked. Same SharedPreferences file as everything else, so the
 * accessibility service reads it with no screen open. The rules are in [Blocking]; this holds the state.
 */
object Blocker {
    /** Packages you marked as distracting / useful. Compose reads them, so the page reacts. */
    var distracting by mutableStateOf<Set<String>>(emptySet())
        private set
    var useful by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Epoch ms a block you started lasts until; 0 or in the past when there is none. */
    var until by mutableLongStateOf(0L)
        private set

    private var grants: Map<String, Long> = emptyMap()
    private var prefs: SharedPreferences? = null
    private var own = ""

    fun init(app: Application) {
        own = app.packageName
        val p = app.getSharedPreferences("still", Context.MODE_PRIVATE)
        prefs = p
        distracting = p.getStringSet("bkBad", null)?.toSet() ?: emptySet()
        useful = p.getStringSet("bkGood", null)?.toSet() ?: emptySet()
        until = p.getLong("bkUntil", 0L)
        grants = Blocking.decodeGrants(p.getString("bkGrants", null), System.currentTimeMillis())
    }

    fun flag(pkg: String, to: Flag) {
        distracting = if (to == Flag.DISTRACTING) distracting + pkg else distracting - pkg
        useful = if (to == Flag.USEFUL) useful + pkg else useful - pkg
        prefs?.edit()?.putStringSet("bkBad", distracting)?.putStringSet("bkGood", useful)?.apply()
        // The insights list is built from these, and a flagged app is listed even at zero minutes, so a flag that
        // changed is a list that changed: the warm copy is out of date. It stays on screen while the page reads
        // again, rather than blanking.
        Warm.invalidate()
    }

    fun flagOf(pkg: String): Flag = Blocking.flagOf(pkg, distracting, useful)

    /** Block flagged apps for [minutes] from now. Never shortens a block that is already running. */
    fun block(minutes: Int, now: Long = System.currentTimeMillis()) {
        until = Blocking.blockUntil(until, now, minutes)
        prefs?.edit()?.putLong("bkUntil", until)?.apply()
    }

    /** Call the block off now, whatever is left of it. */
    fun endBlock() {
        until = 0L
        prefs?.edit()?.putLong("bkUntil", 0L)?.apply()
    }

    /** You held the overlay long enough: [pkg] is free for ten minutes. */
    fun grant(pkg: String, now: Long = System.currentTimeMillis()) {
        grants = Blocking.granted(grants, pkg, now)
        prefs?.edit()?.putString("bkGrants", Blocking.encodeGrants(grants))?.apply()
    }

    // The saved list is parsed only when its text has changed. SharedPreferences hands back the same string until
    // someone writes, so a repeat check is one comparison, not a JSON parse.
    private var rawSeen: String? = null
    private var listSeen: List<Thought> = emptyList()

    private fun thoughts(): List<Thought> {
        val raw = prefs?.getString("thoughts", null)
        if (raw != rawSeen) {
            rawSeen = raw
            listSeen = Thoughts.decode(raw)
        }
        return listSeen
    }

    /** The task timer running right now, read from the saved list so it works with the page closed. */
    private fun session(now: Long): FocusSession? = Focus.current(thoughts(), now)

    /** Null at once for any app that could never be covered, without touching the saved list at all. */
    fun cover(pkg: String, now: Long = System.currentTimeMillis()): Cover? {
        if (!Blocking.coverable(pkg, own, distracting)) return null
        return Blocking.cover(pkg, now, own, distracting, until, session(now), grants)
    }

    /** Whether a flagged app could be covered right now. The saved list is read only when no block is running. */
    fun enforcing(now: Long = System.currentTimeMillis()): Boolean =
        Blocking.enforcing(distracting, until, if (now < until) null else session(now), now)

    /**
     * Only an app that can be covered has anything due: for any other, no end of a block or timer changes what
     * is shown, so nothing is scheduled and the service sleeps until the next app opens.
     */
    fun nextChange(pkg: String, now: Long = System.currentTimeMillis()): Long? {
        if (!Blocking.coverable(pkg, own, distracting)) return null
        return Blocking.nextChange(pkg, now, until, session(now), grants)
    }
}

/** The system switches Still needs, how to see whether each one is on, and where to go to turn it on. */
object Access {
    fun overlay(ctx: Context): Boolean = android.provider.Settings.canDrawOverlays(ctx)

    fun accessibility(ctx: Context): Boolean {
        val am = ctx.getSystemService(AccessibilityManager::class.java) ?: return false
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
            it.resolveInfo.serviceInfo.packageName == ctx.packageName &&
                it.resolveInfo.serviceInfo.name == BlockerService::class.java.name
        }
    }

    private fun adminName(ctx: Context) = ComponentName(ctx, StillAdmin::class.java)

    fun admin(ctx: Context): Boolean =
        ctx.getSystemService(DevicePolicyManager::class.java)?.isAdminActive(adminName(ctx)) ?: false

    /** Blocking works when Still can see which app opens and can draw over it. Device admin is extra protection. */
    fun ready(ctx: Context): Boolean = overlay(ctx) && accessibility(ctx)

    private fun go(ctx: Context, intent: Intent) {
        runCatching { ctx.startActivity(intent) }
    }

    fun openUsage(ctx: Context) = go(ctx, Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openOverlay(ctx: Context) = go(
        ctx,
        Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")),
    )

    fun openAccessibility(ctx: Context) = go(ctx, Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openAdmin(ctx: Context) = go(
        ctx,
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminName(ctx))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "So Still can't be uninstalled in one tap while it is keeping you off distracting apps. " +
                    "Still uses no other admin power.",
            ),
    )
}

/**
 * Device admin, for one thing only: while it is on, Still cannot be uninstalled until you switch it off in
 * settings first. That is one deliberate step between a bad moment and deleting the blocker.
 */
class StillAdmin : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence? =
        "Without this, Still can be uninstalled in one tap, even in the middle of a block."
}
