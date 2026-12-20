package com.still.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.still.app.Feel

/** The three pages, in the order the dock draws them. */
enum class Page { TODAY, HABITS, INSIGHTS }

/**
 * The dock: three glyphs, always there, never in the way. Tap one to change page; swipe up on the dock for
 * settings. No words, no bar, no background — at rest it is the quietest thing on the page, and only the page you
 * are on is drawn in colour.
 *
 * It replaced a set of swipe gestures, which had two problems a dock cannot have: they were invisible (a page you
 * cannot find is a page that does not exist), and closing a page under a moving finger dropped the release onto the
 * page underneath, which read it as a tap on empty space and opened the keyboard.
 *
 * Today sits last, on the right edge, because that is where it lives: everything else is a step away from it.
 */
@Composable
fun Dock(page: Page, onPage: (Page) -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    Row(
        modifier
            .fillMaxWidth()
            .systemBarsPadding()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            // Swipe up on the dock for settings. Watches without consuming, so a tap still reaches a glyph.
            .pointerInput(Unit) {
                val trigger = 36.dp.toPx()
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var dy = 0f
                    var fired = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == first.id } ?: break
                        dy += c.position.y - c.previousPosition.y
                        if (!fired && -dy > trigger) {
                            fired = true
                            Feel.holdStart(view)
                            onSettings()
                        }
                        if (!c.pressed) break
                    }
                }
            },
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(Page.HABITS, page == Page.HABITS) { Feel.dial(view); onPage(Page.HABITS) }
        Glyph(Page.INSIGHTS, page == Page.INSIGHTS) { Feel.dial(view); onPage(Page.INSIGHTS) }
        Glyph(Page.TODAY, page == Page.TODAY) { Feel.dial(view); onPage(Page.TODAY) }
    }
}

@Composable
private fun Glyph(which: Page, active: Boolean, onTap: () -> Unit) {
    val p = LocalPalette.current
    val ink = if (active) p.accent else p.ink.copy(alpha = .22f)
    Box(
        Modifier
            .size(40.dp)
            .pointerInput(which) { detectTapGestures(onTap = { onTap() }) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            when (which) {
                // Today: the orb, small. An outline when you are elsewhere, filled when you are here.
                Page.TODAY -> {
                    val r = w * .34f
                    if (active) drawCircle(ink, radius = r) else
                        drawCircle(ink, radius = r, style = Stroke(width = w * .10f))
                }
                // Habits: a streak, as the days themselves: three marks in a row.
                Page.HABITS -> {
                    val r = w * .13f
                    listOf(.22f, .5f, .78f).forEachIndexed { i, x ->
                        drawCircle(if (active || i == 0) ink else ink.copy(alpha = .55f), radius = r, center = center.copy(x = w * x))
                    }
                }
                // Insights: three bars, the day's shape.
                Page.INSIGHTS -> {
                    val bw = w * .16f
                    listOf(.45f, .75f, .30f).forEachIndexed { i, tall ->
                        val barH = h * tall
                        drawLine(
                            ink,
                            start = androidx.compose.ui.geometry.Offset(w * (.22f + i * .28f), h * .78f),
                            end = androidx.compose.ui.geometry.Offset(w * (.22f + i * .28f), h * .78f - barH),
                            strokeWidth = bw,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}
