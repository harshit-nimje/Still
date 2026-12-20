package com.still.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        Settings.init(application)
        Blocker.init(application)
        Feel.init(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        when {
            // The overlay is a window of ours too; only Still's own screen means "you are in Still".
            pkg == packageName -> if (event.className?.toString() != MainActivity::class.java.name) return
            // Notification shade, volume, keyboard: these draw over an app without leaving it.
            pkg in TRANSIENT || isKeyboard(pkg) -> return
        }
        current = pkg
        evaluate()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        hide()
        handler.removeCallbacks(recheck)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hide()
        handler.removeCallbacks(recheck)
        super.onDestroy()
    }

    private fun isKeyboard(pkg: String): Boolean = runCatching {
        getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == pkg }
    }.getOrDefault(false)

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
        hide()
        if (!android.provider.Settings.canDrawOverlays(this)) return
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
        if (runCatching { w.show() }.isSuccess) {
            window = w
            shownFor = pkg
        } else {
            runCatching { w.remove() }
        }
    }

    private fun hide() {
        window?.let { runCatching { it.remove() } }
        window = null
        shownFor = null
    }

    private fun label(pkg: String): String = runCatching {
        @Suppress("DEPRECATION")
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault("this app")

    private companion object {
        val TRANSIENT = setOf("com.android.systemui")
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
