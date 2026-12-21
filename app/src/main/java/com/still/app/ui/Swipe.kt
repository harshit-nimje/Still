package com.still.app.ui

import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.still.app.Feel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * The swipe. Right and left mean whatever the row says they mean; this only owns the finger: how far the row has
 * slid, when that is far enough to arm, and how it springs back when you change your mind.
 *
 * There were three of these, and two of them had already grown their own bug fix: a coroutine per drag event whose
 * snapTo() mutex made a fast flick arrive out of order, and a swipe that could lift a flag the long hold was
 * there to protect. The third was going to get the fourth.
 */

@Stable
internal class Swipe(val threshold: Float, internal val view: View) {
    /** How far the row is dragged, in px. Positive is right. */
    var offsetX by mutableFloatStateOf(0f)
        internal set

    /** +1 armed right, -1 armed left, 0 neither. */
    var armed by mutableIntStateOf(0)
        internal set

    /** How much of the action behind the row to uncover, 0..1. */
    val reveal: Float get() = (abs(offsetX) / threshold).coerceIn(0f, 1f)

    suspend fun settle() {
        animate(offsetX, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f)) { x, _ -> offsetX = x }
    }
}

@Composable
internal fun rememberSwipe(threshold: Dp = 84.dp, key: Any? = Unit): Swipe {
    val view = LocalView.current
    val px = with(LocalDensity.current) { threshold.toPx() }
    return remember(px, view, key) { Swipe(px, view) }
}

/**
 * Drag the row. [allowRight] and [allowLeft] say which ways it goes at all; a direction that is off is clamped, so
 * the row never slides towards an action it cannot take.
 *
 * Past the threshold it calls [onCommit] with +1 or -1, and then springs back -- unless [settleOnCommit] is false,
 * which is for a row that leaves the page and animates itself out.
 */
internal fun Modifier.swipeGestures(
    swipe: Swipe,
    key: Any?,
    scope: CoroutineScope,
    allowRight: Boolean = true,
    allowLeft: Boolean = true,
    settleOnCommit: Boolean = true,
    onCommit: (Int) -> Unit,
): Modifier = pointerInput(key, allowRight, allowLeft) {
    var raw = 0f
    detectHorizontalDragGestures(
        onDragStart = { raw = 0f },
        onHorizontalDrag = { change, dx ->
            change.consume()
            raw += dx * 0.7f
            if (!allowRight) raw = raw.coerceAtMost(0f)
            if (!allowLeft) raw = raw.coerceAtLeast(0f)
            swipe.offsetX = raw
            val a = when {
                raw > swipe.threshold && allowRight -> 1
                raw < -swipe.threshold && allowLeft -> -1
                else -> 0
            }
            if (a != swipe.armed) {
                swipe.armed = a
                if (a != 0) Feel.armed(swipe.view)
            }
        },
        onDragEnd = {
            val v = raw
            raw = 0f
            val dir = when {
                v > swipe.threshold && allowRight -> 1
                v < -swipe.threshold && allowLeft -> -1
                else -> 0
            }
            if (dir == 0) {
                swipe.armed = 0
                scope.launch { swipe.settle() }
            } else {
                onCommit(dir)
                if (settleOnCommit) {
                    swipe.armed = 0
                    scope.launch { swipe.settle() }
                }
            }
        },
        onDragCancel = {
            raw = 0f
            swipe.armed = 0
            scope.launch { swipe.settle() }
        },
    )
}
