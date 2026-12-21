package com.still.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/*
 * The dial: ticks that slide under the centre with a soft falloff, and a big readout that swaps with the slide.
 *
 * The same drawing is a task's timer, a block's length and the goal's days. [steps] is a parameter because it is
 * the only thing that differs; the words are not, so each caller draws its own [readout].
 *
 * Step zero is drawn as a ring, because zero is the "none" step everywhere it appears. Keep the arrays at eleven:
 * `Scale` climbs two octaves of a pentatonic scale in eleven semitones, and `Feel.rulerStep` clamps rather than
 * fails, so a twelve-step ruler would quietly stop sounding like a tune instead of breaking.
 */

@Composable
internal fun Ruler(
    steps: IntArray,
    index: Int,
    modifier: Modifier = Modifier,
    height: Dp = 118.dp,
    topPad: Dp = 14.dp,
    extra: (DrawScope.() -> Unit)? = null,
    readout: @Composable (Int) -> Unit,
) {
    val p = LocalPalette.current
    val ruler by animateFloatAsState(index.toFloat(), spring(dampingRatio = 1f, stiffness = 380f), label = "ruler")

    Box(modifier.fillMaxWidth().height(height).padding(top = topPad)) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val step = 30.dp.toPx()
            val baseY = 40.dp.toPx()
            for (i in steps.indices) {
                val d = abs(i - ruler)
                val fade = (1f - d / 5f).coerceIn(0f, 1f)
                if (fade <= 0f) continue
                val x = cx + (i - ruler) * step
                val near = 1f - min(d, 1f)
                val tick = lerp(p.ink.copy(alpha = 0.45f * fade), p.accent, near)
                if (steps[i] == 0) {
                    drawCircle(tick, 3.5.dp.toPx(), Offset(x, baseY - 5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                } else {
                    drawLine(
                        tick,
                        Offset(x, baseY),
                        Offset(x, baseY - (11f + 17f * near).dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            // Whatever else this dial means, drawn in the same pass so it sits under the finger with the ticks.
            extra?.invoke(this)
        }
        AnimatedContent(
            targetState = index,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically { if (up) it else -it } + fadeIn(tween(200))) togetherWith
                    (slideOutVertically { if (up) -it else it } + fadeOut(tween(150)))
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            label = "readout",
        ) { i -> readout(i) }
    }
}
