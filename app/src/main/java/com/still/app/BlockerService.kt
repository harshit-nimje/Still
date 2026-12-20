package com.still.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.still.app.ui.CoverScreen
import com.still.app.ui.StillTheme
import java.util.Random

/**
 * Watches which app comes to the front (and only that: it never reads what is on screen) and, when [Blocker]
 * says that app is covered, puts [CoverScreen] over it. The deciding is in [Blocking]; this is the eyes and the hands.
 */
class BlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val recheck = Runnable { evaluate() }
    private var current: String? = null
    private var window: CoverWindow? = null
    private var shownFor: String? = null
    private val random = Random()

    // Whether a package is a keyboard, remembered. Asking Android for the list of keyboards copies every one of
    // them across a process boundary, and an app that opens a dozen windows would ask a dozen times. A package
    // seen for the first time is always asked about (so a keyboard you have just switched on is caught at once);
    // the answers are forgotten every half hour in case an app you already knew became one.
    private val keyboards = HashMap<String, Boolean>()
    private var keyboardsAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        Settings.init(application)
        Blocker.init(application)
        // The two switches only. The sounds are loaded when the pause screen comes up and freed after it.
        Feel.init(this, warm = false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        when {
            // The overlay is a window of ours too; only Still's own screen means "you are in Still".
            pkg == packageName -> if (event.className?.toString() != MainActivity::class.java.name) return
            // Notification shade, volume, keyboard: these draw over an app without leaving it. An app already
            // in front was let through before, so it is not asked about again.
            pkg in TRANSIENT -> return
            pkg != current && isKeyboard(pkg) -> return
        }
        current = pkg
        evaluate()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    /** Nothing of this service is left running or held: no cover, no timer, no remembered answers, no sounds. */
    private fun teardown() {
        hide()
        handler.removeCallbacksAndMessages(null)
        keyboards.clear()
        current = null
    }

    private fun isKeyboard(pkg: String): Boolean {
        val t = SystemClock.elapsedRealtime()
        if (t - keyboardsAt > KEYBOARD_MEMORY_MS) {
            keyboards.clear()
            keyboardsAt = t
        }
        keyboards[pkg]?.let { return it }
        // A failed lookup is not remembered: the next event asks again.
        val yes = runCatching {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == pkg }
        }.getOrNull() ?: return false
        keyboards[pkg] = yes
        return yes
    }

    private fun evaluate() {
        handler.removeCallbacks(recheck)
        val pkg = current ?: return hide()
        val now = System.currentTimeMillis()
        val cover = Blocker.cover(pkg, now)
        if (cover == null) hide() else show(pkg, cover)
        // Wake up when something is due to change (a block or timer ends, a way in runs out), and at least every
        // few minutes in case the clock moved.
        Blocker.nextChange(pkg, now)?.let { handler.postDelayed(recheck, (it - now + 100).coerceIn(300L, 5 * 60_000L)) }
    }

    private fun show(pkg: String, cover: Cover) {
        if (shownFor == pkg && window != null) return
        val canDraw = android.provider.Settings.canDrawOverlays(this)
        hide(freeSounds = !canDraw) // another cover follows at once: keep the sounds for it
        if (!canDraw) return
        val name = label(pkg)
        val note = when (cover.why) {
            Why.FOCUS -> cover.task?.let { "You set this time aside for \"$it\"." }
            Why.MANUAL -> null
        }
        val w = CoverWindow(
            ctx = this,
            line = Mindful.line(name, random.nextInt(Mindful.count)),
            note = note,
            // Posted: the overlay is torn down from inside its own composition otherwise.
            onGranted = { handler.post { Blocker.grant(pkg); evaluate() } },
            // Leaving has to leave the app, not just the overlay. Back out of whatever is on top, then go home;
            // hiding the cover alone drops you into the app you were being kept out of.
            onLeave = {
                handler.post {
                    hide()
                    current = null
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 140)
                    handler.postDelayed(recheck, 800)
                }
            },
        )
        // Sounds are loaded only for as long as the pause screen is up (its hold clicks and the "yes" at the end).
        Feel.coverUp = true
        Feel.warm()
        if (runCatching { w.show() }.isSuccess) {
            window = w
            shownFor = pkg
        } else {
            runCatching { w.remove() }
            Feel.coverUp = false
            Feel.trimSoon()
        }
    }

    /**
     * Takes the cover down. Does nothing, and costs nothing, when there is none. [freeSounds] is false only when
     * another cover is about to go up.
     */
    private fun hide(freeSounds: Boolean = true) {
        val had = window != null
        window?.let { runCatching { it.remove() } }
        window = null
        shownFor = null
        if (had && freeSounds) {
            Feel.coverUp = false
            Feel.trimSoon()
        }
    }

    private fun label(pkg: String): String = runCatching {
        @Suppress("DEPRECATION")
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault("this app")

    private companion object {
        val TRANSIENT = setOf("com.android.systemui")
        const val KEYBOARD_MEMORY_MS = 30 * 60_000L
    }
}

/**
 * The overlay: one full-screen window with [CoverScreen] in it. A window of a service has no activity to give
 * Compose a lifecycle, so [Host] plays that part.
 */
internal class CoverWindow(
    private val ctx: Context,
    private val line: String,
    private val note: String?,
    private val onGranted: () -> Unit,
    private val onLeave: () -> Unit,
) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val host = Host()
    private var frame: FrameLayout? = null

    fun show() {
        val f = object : FrameLayout(ctx) {
            // Back means leave, not "go back into the app underneath".
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) onLeave()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        f.isFocusableInTouchMode = true
        f.setViewTreeLifecycleOwner(host)
        f.setViewTreeSavedStateRegistryOwner(host)
        f.setViewTreeViewModelStoreOwner(host)
        val compose = ComposeView(ctx)
        compose.setContent { StillTheme { CoverScreen(line, note, onGranted, onLeave) } }
        f.addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        )
        host.resume()
        wm.addView(f, lp)
        frame = f
        f.requestFocus()
    }

    fun remove() {
        frame?.let { runCatching { wm.removeViewImmediate(it) } }
        frame = null
        host.destroy()
    }

    private class Host : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        init {
            controller.performAttach()
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
        }

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store

        fun resume() { registry.currentState = Lifecycle.State.RESUMED }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
            store.clear()
        }
    }
}
