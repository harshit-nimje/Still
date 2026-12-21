package com.still.app.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/*
 * A hold that has to be finished: thirty seconds to get past the pause screen, ten to take a flag off. This is
 * the app's friction, so it is one implementation and [limitMs] is the only thing that differs.
 *
 * The count runs on frames, not on pointer events. A finger held perfectly still sends nothing to move, and a
 * count that only advanced on a twitch never finished. It can only complete while the finger is down, so letting
 * go early still cannot get you in.
 */

@Stable
internal class Hold(val limitMs: Long) {
    /** How long the finger has been down, in ms. The fraction helpers in [com.still.app.Blocking] read this. */
    var elapsedMs by mutableLongStateOf(0L)
        internal set

    /** When the finger landed; 0 when it is not down. Also the key the count restarts on. */
    var startedAt by mutableLongStateOf(0L)
        internal set

    /** The finger itself. */
    var down by mutableStateOf(false)
        internal set

    /** Whether a hold is in progress, for whatever the caller shows instead of the invitation. */
    val holding: Boolean get() = startedAt != 0L

    fun begin() {
        elapsedMs = 0L
        startedAt = SystemClock.elapsedRealtime()
        down = true
    }

    fun end() {
        down = false
        startedAt = 0L
        elapsedMs = 0L
    }
}

/**
 * Runs [state]'s count, and calls [onConfirmed] once when it completes.
 *
 * [clickEveryMs] makes the count audible: a soft detent every so often, so a held finger can tell it is still
 * counting. Leave it at 0 for a hold that should stay silent.
 */
@Composable
internal fun rememberHold(
    limitMs: Long,
    clickEveryMs: Long = 0L,
    onConfirmed: () -> Unit,
    onClick: () -> Unit = {},
): Hold {
    val state = remember(limitMs) { Hold(limitMs) }
    val curConfirm by rememberUpdatedState(onConfirmed)
    val curClick by rememberUpdatedState(onClick)

    LaunchedEffect(state, state.startedAt) {
        if (state.startedAt == 0L) return@LaunchedEffect
        var ticks = 0
        while (true) {
            if (!state.down) break
            val held = SystemClock.elapsedRealtime() - state.startedAt
            if (held >= limitMs) {
                state.down = false
                state.startedAt = 0L
                state.elapsedMs = 0L
                curConfirm()
                return@LaunchedEffect
            }
            state.elapsedMs = held
            if (clickEveryMs > 0L) {
                val t = (held / clickEveryMs).toInt()
                if (t > ticks) {
                    ticks = t
                    curClick()
                }
            }
            withFrameNanos { }
        }
        state.elapsedMs = 0L
    }
    return state
}
