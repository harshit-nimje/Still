package com.still.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import com.still.app.Blocking
import com.still.app.Feel

/**
 * What covers a distracting app. One line, a slow breathing glow, and one way in: put a finger anywhere and
 * keep it there for 30 seconds, in one go. Lifting it, or sliding off the screen, starts the count again.
 * "leave" goes home. [onGranted] is called once, when the 30 seconds are up.
 */
@Composable
fun CoverScreen(line: String, note: String?, onGranted: () -> Unit, onLeave: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val curGranted by rememberUpdatedState(onGranted)
    val hold = rememberHold(
        limitMs = Blocking.HOLD_MS,
        clickEveryMs = 5_000L,
        onConfirmed = {
            Feel.begin(view)
            curGranted()
        },
        onClick = { Feel.dial(view) },
    )

    // Read as a State, not by value: the glow reads it inside the draw scope, so breathing redraws the canvas
    // without recomposing this screen. Composing it sixty times a second is what made the overlay stutter.
    val breathe = rememberInfiniteTransition(label = "breathe").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(p.paper)
            .systemBarsPadding()
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        // The hint under this area grows the moment a hold starts (the invitation becomes a
                        // countdown), which shrinks this node. Measure "off the screen" against the size it had
                        // when the finger landed, or a finger low on the page counts as having slid off and the
                        // thirty seconds restart forever.
                        val bounds = size
                        hold.begin()
                        Feel.holdStart(view)
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == first.id } ?: break
                                if (!c.pressed) break
                                // Sliding off the screen is leaving.
                                if (c.position.x < 0f || c.position.y < 0f ||
                                    c.position.x > bounds.width || c.position.y > bounds.height
                                ) break
                                c.consume()
                            }
                        } finally {
                            // The finger is gone, and with it any claim on the count -- including when this
                            // gesture is cancelled under us rather than ended.
                            hold.end()
                        }
                    }
                }
        ) {
            // A glow that breathes, and swells and warms as the hold fills.
            Canvas(Modifier.fillMaxSize()) {
                val b = breathe.value
                val f = Blocking.holdFraction(hold.elapsedMs)
                val centre = Offset(size.width / 2f, size.height * 0.40f)
                val r = size.width * (0.55f + 0.06f * b + 0.45f * f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(
                            lerp(p.accent, p.ember, f).copy(alpha = (0.10f + 0.05f * b + 0.22f * f).coerceIn(0f, 1f)),
                            Color.Transparent,
                        ),
                        center = centre,
                        radius = r,
                    ),
                    radius = r,
                    center = centre,
                )
            }

            Column(Modifier.align(Alignment.Center).padding(horizontal = 36.dp)) {
                Text(
                    line,
                    color = p.ink,
                    fontFamily = Type.serif(330),
                    fontWeight = FontWeight(330),
                    fontSize = 32.sp,
                    lineHeight = 39.sp,
                    letterSpacing = (-0.005).em,
                )
                if (note != null) {
                    Text(
                        note,
                        color = p.ink.copy(alpha = .4f),
                        fontFamily = Type.serif(300, italic = true),
                        fontStyle = FontStyle.Italic,
                        fontSize = 17.sp,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }
            }

            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp, start = 36.dp, end = 36.dp)) {
                AnimatedContent(
                    targetState = hold.holding,
                    transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(250)) },
                    label = "hint",
                ) { h ->
                    if (h) {
                        HoldCountdown(hold)
                    } else {
                        Text(
                            "Hold anywhere for 30 seconds, without letting go, to go in. You get 10 minutes.",
                            color = p.ink.copy(alpha = .38f),
                            fontFamily = Type.serif(300, italic = true),
                            fontStyle = FontStyle.Italic,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        Text(
            "leave",
            color = p.accent,
            fontFamily = Type.serif(300, italic = true),
            fontStyle = FontStyle.Italic,
            fontSize = 22.sp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable(remember { MutableInteractionSource() }, null) { onLeave() }
                .padding(horizontal = 32.dp, vertical = 14.dp),
        )

        // The count, drawn the way the timers are: a line that fills.
        Spacer(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .height(2.dp)
                .drawBehind {
                    drawRect(p.ink.copy(alpha = 0.07f))
                    drawRect(p.accent, size = Size(size.width * Blocking.holdFraction(hold.elapsedMs), size.height))
                }
        )
    }
}

/** The seconds left, in its own scope so the count does not recompose the whole pause screen. */
@Composable
private fun HoldCountdown(hold: Hold) {
    val p = LocalPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "${Blocking.holdSecondsLeft(hold.elapsedMs)}",
            color = p.ink,
            fontFamily = Type.serif(300),
            fontWeight = FontWeight(300),
            fontSize = 64.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            "keep holding",
            color = p.ink.copy(alpha = .45f),
            fontFamily = Type.serif(300, italic = true),
            fontStyle = FontStyle.Italic,
            fontSize = 16.sp,
        )
    }
}
