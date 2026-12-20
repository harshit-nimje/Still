package com.still.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.math.pow

/**
 * How the app feels: every sound and every touch response lives here, so a gesture never has a haptic
 * without its sound (or the other way round) and the whole texture can be retuned in one file.
 *
 * - Sounds are short generated bells and bowls (tools/gen_sounds.py), played through a SoundPool on the
 *   *sonification* stream: no audio focus is taken, so your music keeps playing, and the ringer's silent
 *   mode silences the app too.
 * - Haptics go through View.performHapticFeedback, so the system's "touch feedback" setting still wins.
 * - Sound and haptics each have a switch in settings (swipe up from the bottom of the page); long-pressing the
 *   weekday is still a shortcut for sound.
 * - Dials click. Ruler steps and weight steps are real detents (a bright "tk" with a pitched body), not bell
 *   notes, so sliding feels like turning a camera dial.
 */
object Feel {

    enum class Cue(val res: Int, val gain: Float) {
        TICK(R.raw.still_tick, .50f),
        CLICK(R.raw.still_click, .60f),
        TOCK(R.raw.still_tock, .65f),
        PLUCK(R.raw.still_pluck, .60f),
        FOCUS(R.raw.still_focus, .45f),
        RELEASE(R.raw.still_release, .65f),
        ASIDE(R.raw.still_aside, .50f),
        HOLD(R.raw.still_hold, .50f),
        CONFIRM(R.raw.still_confirm, .55f),
        BELL(R.raw.still_bell, .80f),
        MORNING(R.raw.still_morning, .50f),
    }

    /** Sound on or off. Compose reads it, so the page can react when it flips. */
    var soundOn by mutableStateOf(true)
        private set

    /** True between the activity's onStart and onStop. A timer that ends now is handled by the page, not by a notification. */
    @Volatile var inForeground = false

    /** Haptics on or off, on top of the system's own touch-feedback setting. */
    var hapticsOn by mutableStateOf(true)
        private set

    /** True while the pause screen is on show: its sounds must outlive the page stopping behind it. */
    @Volatile var coverUp = false

    private var pool: SoundPool? = null
    private val ids = IntArray(Cue.values().size)
    private var prefs: android.content.SharedPreferences? = null
    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())
    private val trimNow = Runnable { if (!inForeground && !coverUp) release() }

    /**
     * Reads the two switches once, and (unless [warm] is false) loads the sounds. The accessibility service passes
     * false: it keeps the switches but only loads sounds while the pause screen is up.
     */
    fun init(context: Context, warm: Boolean = true) {
        if (app == null) {
            val a = context.applicationContext
            app = a
            prefs = a.getSharedPreferences("still", Context.MODE_PRIVATE)
            soundOn = prefs?.getBoolean("sound", true) ?: true
            hapticsOn = prefs?.getBoolean("haptics", true) ?: true
        }
        if (warm) warm()
    }

    /** Loads the sounds if they are not loaded. Cheap to call again. Cancels a pending [trimSoon]. */
    fun warm() {
        main.removeCallbacks(trimNow)
        if (pool != null) return
        val a = app ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val p = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build()
        Cue.values().forEach { ids[it.ordinal] = p.load(a, it.res, 1) }
        pool = p
    }

    /**
     * Frees the decoded sounds a few seconds from now, unless the page or the pause screen is up by then. The
     * pause makes a last sound ring out first. While only the accessibility service is alive, nothing here holds
     * memory: the next [warm] brings the sounds back.
     */
    fun trimSoon() {
        main.removeCallbacks(trimNow)
        main.postDelayed(trimNow, 4000L)
    }

    private fun release() {
        pool?.release()
        pool = null
    }

    fun setSound(on: Boolean) {
        soundOn = on
        prefs?.edit()?.putBoolean("sound", on)?.apply()
    }

    fun setHaptics(on: Boolean) {
        hapticsOn = on
        prefs?.edit()?.putBoolean("haptics", on)?.apply()
    }

    private fun play(cue: Cue, rate: Float = 1f, vol: Float = 1f) {
        if (!soundOn) return
        val v = (cue.gain * vol).coerceIn(0f, 1f)
        pool?.play(ids[cue.ordinal], v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    // ---- haptic vocabulary (newer constants where they exist, the closest old one otherwise) ------

    private fun buzz(v: View, kind: Int) { if (hapticsOn) v.performHapticFeedback(kind) }

    private val light get() =
        if (Build.VERSION.SDK_INT >= 27) HapticFeedbackConstants.TEXT_HANDLE_MOVE else HapticFeedbackConstants.CLOCK_TICK
    private val confirm get() =
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
    private val end get() =
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.VIRTUAL_KEY

    /** Heavier thoughts sound lower. Level 0..4. */
    private val WEIGHT_RATE = floatArrayOf(1.5f, 1.26f, 1.0f, 0.84f, 0.67f)

    // ---- the cues -----------------------------------------------------------------------------

    /** A thought was written. */
    fun add(v: View) { play(Cue.PLUCK); buzz(v, light) }

    /** A thought was tapped forward (or a later one brought back). */
    fun forward(v: View) { play(Cue.FOCUS); buzz(v, light) }

    /** A thought was edited in place. Haptic only: typing is already enough noise. */
    fun edited(v: View) { buzz(v, light) }

    /** A swipe crossed its threshold: let go now and it happens. */
    fun armed(v: View) { play(Cue.TICK, 1.5f, .8f); buzz(v, light) }

    /** Done. */
    fun released(v: View) { play(Cue.RELEASE); buzz(v, end) }

    /** Set aside for later. */
    fun aside(v: View) { play(Cue.ASIDE); buzz(v, light) }

    /** Hold recognised: the shaping canvas opens. */
    fun holdStart(v: View) { play(Cue.HOLD); buzz(v, HapticFeedbackConstants.LONG_PRESS) }

    /** A finger lands on a ruler (first-run duration question). Lighter than [holdStart]. */
    fun rulerStart(v: View) { play(Cue.HOLD, 1f, .7f); buzz(v, HapticFeedbackConstants.VIRTUAL_KEY) }

    /** The ruler moved to step [idx]. */
    fun rulerStep(v: View, idx: Int) { play(Cue.CLICK, Scale.rate(idx)); buzz(v, HapticFeedbackConstants.CLOCK_TICK) }

    /** The weight moved to [level] (0 thin .. 4 bold). */
    fun weightStep(v: View, level: Int) {
        play(Cue.TOCK, WEIGHT_RATE[level.coerceIn(0, WEIGHT_RATE.lastIndex)])
        buzz(v, HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** A detent with no meaning of its own: the dials in settings. */
    fun dial(v: View) { play(Cue.CLICK, 1f, .85f); buzz(v, HapticFeedbackConstants.CLOCK_TICK) }

    /** Lifted: the timer starts right here. */
    fun shaped(v: View) { play(Cue.CONFIRM); buzz(v, confirm) }

    /** Something chosen or un-chosen on the morning page. */
    fun select(v: View, on: Boolean) { play(Cue.TICK, if (on) 1.5f else .9f, .8f); buzz(v, HapticFeedbackConstants.VIRTUAL_KEY) }

    /** A quiet "yes": goal written, duration set, onboarding finished, morning page closed. */
    fun begin(v: View) { play(Cue.CONFIRM); buzz(v, confirm) }

    /** The morning page opened. */
    fun morning() { play(Cue.MORNING) }

    /** A timer ran out while the page is open: the bell, and two slow pulses. */
    suspend fun timerDone(v: View) {
        play(Cue.BELL)
        buzz(v, HapticFeedbackConstants.LONG_PRESS)
        delay(220)
        buzz(v, HapticFeedbackConstants.LONG_PRESS)
    }

    /** Heard once when sound is switched on, so the switch confirms itself. */
    fun soundOnPreview() { play(Cue.FOCUS) }
}

/**
 * The ruler's pitch. Eleven steps climb a two-octave pentatonic scale, so sliding always sounds like a tune and
 * never like a mistake. The tick file is C5; SoundPool plays 0.5x to 2.0x, which is exactly C4 to C6.
 * Pure maths, so it is tested on a plain JVM.
 */
object Scale {
    private val SEMITONES = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24)

    fun rate(idx: Int): Float {
        val semis = SEMITONES[idx.coerceIn(0, SEMITONES.lastIndex)] - 12
        return 2.0.pow(semis / 12.0).toFloat()
    }
}
