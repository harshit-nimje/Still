package com.still.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.still.app.Access
import com.still.app.AppUse
import com.still.app.Blocker
import com.still.app.Blocking
import com.still.app.Feel
import com.still.app.Flag
import com.still.app.Screen
import com.still.app.ScreenTime
import com.still.app.Usage
import com.still.app.clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Comes in from the right (swipe left on the empty space at the bottom of today). Same rules as the rest of
 * Still: words, no boxes. Swipe an app right if it helps you, left if it steals your time; hold "block now"
 * and slide sideways to set how long, exactly like setting a task's timer.
 */
@Composable
fun InsightsPage(onClose: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val ctx = LocalContext.current
    val curClose by rememberUpdatedState(onClose)
    BackHandler { onClose() }

    // Re-read the switches (and the usage) whenever the page comes back from a system screen, and every minute.
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            tick++
        }
    }
    val usageOk = remember(tick) { Screen.hasAccess(ctx) }
    val overlayOk = remember(tick) { Access.overlay(ctx) }
    val a11yOk = remember(tick) { Access.accessibility(ctx) }
    val adminOk = remember(tick) { Access.admin(ctx) }
    val ready = overlayOk && a11yOk

    val usage by produceState<Usage?>(null, tick, usageOk) {
        value = if (usageOk) {
            withContext(Dispatchers.IO) {
                runCatching { Screen.load(ctx, Blocker.distracting + Blocker.useful) }.getOrNull()
            }
        } else null
    }

    // A one-second heartbeat only while a block is running.
    val nowMs by produceState(System.currentTimeMillis(), Blocker.until) {
        while (true) {
            value = System.currentTimeMillis()
            if (value >= Blocker.until) break
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }

    // A short word under the block line when a block could not start.
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) {
        if (note != null) {
            delay(3200)
            note = null
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(p.paper.copy(alpha = 0.98f))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(p.accent.copy(alpha = 0.06f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.1f),
                        radius = size.width,
                    )
                )
            }
            // Swipe right on empty space to go back to today. It watches after the rows have had their say
            // (Final pass): a row that took the swipe, or a scroll, marks it consumed and this stays quiet.
            .pointerInput(Unit) {
                val trigger = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var dx = 0f
                    var dy = 0f
                    var taken = false
                    var fired = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Final)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.isConsumed) taken = true
                        dx += c.position.x - c.previousPosition.x
                        dy += c.position.y - c.previousPosition.y
                        if (!fired && !taken && dx > trigger && abs(dy) < dx * 0.5f) {
                            fired = true
                            Feel.holdStart(view)
                            curClose()
                        }
                        if (!c.pressed) break
                    }
                }
            }
            // Swallow touches so today underneath never hears them.
            .clickable(remember { MutableInteractionSource() }, null) { }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            Spacer(Modifier.height(64.dp))

            // ---- today ----------------------------------------------------------------------
            Text(
                "screen time",
                color = p.ink.copy(alpha = .32f),
                fontFamily = Type.serif(300, italic = true),
                fontStyle = FontStyle.Italic,
                fontSize = 16.sp,
            )
            Readout(if (usageOk) usage?.today else null)
            if (usageOk) {
                usage?.let { Week(it.week) }
            } else {
                Line(
                    "allow screen time", "allow",
                    note = "Still reads which app was in front, and for how long. It stays on your phone.",
                    onTap = { Access.openUsage(ctx) },
                )
            }

            // ---- top apps -------------------------------------------------------------------
            if (usageOk) {
                SectionLabel("top apps")
                val apps = usage?.apps
                when {
                    apps == null -> Quiet("…")
                    apps.isEmpty() -> Quiet("Nothing to show yet today.")
                    else -> {
                        val most = max(1L, apps.maxOf { it.ms })
                        apps.forEach { AppRow(it, most) }
                        Quiet("Swipe right if it helps you, left if it steals your time. Hold a flagged one for ten seconds to take it off.", top = 18)
                    }
                }
            }

            // ---- block ----------------------------------------------------------------------
            SectionLabel("block")
            Line(
                "distracting apps", "${Blocker.distracting.size}",
                note = "covered whenever a task timer runs, and while you block",
            )
            BlockRow(
                ready = ready,
                hasApps = Blocker.distracting.isNotEmpty(),
                nowMs = nowMs,
                onNote = { note = it },
            )
            AnimatedVisibility(visible = note != null, enter = fadeIn(tween(300)), exit = fadeOut(tween(400))) {
                Quiet(note.orEmpty(), top = 2)
            }

            // ---- access ---------------------------------------------------------------------
            SectionLabel("access")
            Line(
                "display over apps", if (overlayOk) "on" else "allow",
                valueColor = if (overlayOk) p.ink.copy(alpha = .4f) else null,
                note = if (overlayOk) null else "so the pause screen can sit on top of an app",
                onTap = { Access.openOverlay(ctx) },
            )
            Line(
                "accessibility", if (a11yOk) "on" else "allow",
                valueColor = if (a11yOk) p.ink.copy(alpha = .4f) else null,
                note = if (a11yOk) null else
                    "so Still knows which app opened. If it is greyed out: App info, the ⋮ menu, Allow restricted settings",
                onTap = { Access.openAccessibility(ctx) },
            )
            Line(
                "device admin", if (adminOk) "on" else "allow",
                valueColor = if (adminOk) p.ink.copy(alpha = .4f) else null,
                note = "so Still can't be uninstalled in one tap while it is blocking",
                onTap = { Access.openAdmin(ctx) },
            )

            Spacer(Modifier.height(36.dp))
            Text(
                "today",
                color = p.accent,
                fontFamily = Type.serif(300, italic = true),
                fontStyle = FontStyle.Italic,
                fontSize = 22.sp,
                modifier = Modifier
                    .clickable(remember { MutableInteractionSource() }, null) { onClose() }
                    .padding(vertical = 10.dp),
            )
            Spacer(Modifier.height(48.dp))
        }
    }
}

// =========================================================================================
// Today's number and the last week
// =========================================================================================

@Composable
private fun Readout(ms: Long?) {
    val p = LocalPalette.current
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
        if (ms == null) {
            Text(
                "–", color = p.ink.copy(alpha = .3f),
                fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 64.sp,
            )
        } else {
            val h = ScreenTime.hours(ms)
            if (h > 0) {
                Big("$h")
                Small("h")
                Spacer(Modifier.width(10.dp))
            }
            Big("${ScreenTime.minutes(ms)}")
            Small("m")
        }
    }
}

@Composable
private fun Big(text: String) {
    val p = LocalPalette.current
    Text(
        text, color = p.ink,
        fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 64.sp,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun Small(text: String) {
    val p = LocalPalette.current
    Text(
        text, color = p.ink.copy(alpha = .45f),
        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 22.sp,
        modifier = Modifier.padding(start = 3.dp, bottom = 10.dp),
    )
}

/** One tick per day, oldest first, today last and in accent. Taller is more screen time. */
@Composable
private fun Week(week: List<Long>) {
    val p = LocalPalette.current
    if (week.isEmpty()) return
    val most = max(1L, week.max())
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val w = size.width
            val base = size.height
            drawLine(p.ink.copy(alpha = .14f), Offset(0f, base), Offset(w, base), strokeWidth = 1.dp.toPx())
            week.forEachIndexed { i, ms ->
                val x = (i + 0.5f) / week.size * w
                val h = 3.dp.toPx() + (base - 8.dp.toPx()) * (ms.toFloat() / most)
                val today = i == week.lastIndex
                drawLine(
                    if (today) p.accent else p.ink.copy(alpha = .3f),
                    Offset(x, base), Offset(x, base - h),
                    strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val today = LocalDate.now()
            week.indices.forEach { i ->
                val d = today.minusDays((week.lastIndex - i).toLong())
                Text(
                    d.dayOfWeek.getDisplayName(DateStyle.NARROW, Locale.getDefault()),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = p.ink.copy(alpha = if (i == week.lastIndex) .5f else .26f),
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 12.sp,
                )
            }
        }
    }
}

// =========================================================================================
// An app: swipe right = useful, swipe left = distracting, tap = clear
// =========================================================================================

@Composable
private fun AppRow(use: AppUse, most: Long) {
    val p = LocalPalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 84.dp.toPx() }
    val flag = Blocker.flagOf(use.pkg)
    val curFlag by rememberUpdatedState(flag)

    var offsetX by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableIntStateOf(0) }
    // How far a held finger is through the ten seconds that take a distracting flag off. Zero means no hold.
    var unflagFrac by remember { mutableFloatStateOf(0f) }
    var holdAt by remember { mutableLongStateOf(0L) }
    var holdDown by remember { mutableStateOf(false) }
    val reveal = (abs(offsetX) / threshold).coerceIn(0f, 1f)
    val tone by animateColorAsState(
        when (flag) {
            Flag.DISTRACTING -> p.ember
            Flag.USEFUL -> p.accent
            Flag.NONE -> p.ink.copy(alpha = .2f)
        },
        tween(400), label = "tone",
    )

    // Frames, not pointer events: a finger held still sends nothing to move, and a bar that only advanced on a
    // twitch stuttered and could never finish. The flag comes off here, and only while [holdDown] is true.
    LaunchedEffect(holdAt) {
        if (holdAt == 0L) {
            unflagFrac = 0f
            return@LaunchedEffect
        }
        while (true) {
            val held = SystemClock.elapsedRealtime() - holdAt
            if (!holdDown) break
            unflagFrac = Blocking.unflagFraction(held)
            if (held >= Blocking.UNFLAG_MS) {
                holdDown = false
                holdAt = 0L
                unflagFrac = 0f
                Blocker.flag(use.pkg, Flag.NONE)
                Feel.select(view, false)
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
        unflagFrac = 0f
    }

    suspend fun settle() {
        animate(offsetX, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f)) { x, _ -> offsetX = x }
    }

    Box(Modifier.fillMaxWidth()) {
        // What the swipe will do, uncovered as the row slides away from it.
        if (offsetX > 0f) {
            Text(
                "useful", color = p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterStart).graphicsLayer { alpha = reveal },
            )
        } else if (offsetX < 0f) {
            Text(
                "distracting", color = p.ember,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = reveal },
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX }
                .pointerInput(use.pkg) {
                    detectTapGestures(onTap = {
                        // "useful" is a label you can drop with a tap. "distracting" is the one that was doing
                        // something, so it comes off by hold only, below.
                        if (curFlag == Flag.USEFUL) {
                            Blocker.flag(use.pkg, Flag.NONE)
                            Feel.select(view, false)
                        }
                    })
                }
                .pointerInput(use.pkg, flag) {
                    if (flag != Flag.DISTRACTING) return@pointerInput
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        holdAt = SystemClock.elapsedRealtime()
                        holdDown = true
                        Feel.holdStart(view)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == first.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                        }
                        holdDown = false
                        holdAt = 0L
                        unflagFrac = 0f
                    }
                }
                .pointerInput(use.pkg) {
                    var raw = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { raw = 0f },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            raw += dx * 0.7f
                            offsetX = raw
                            val a = when {
                                raw > threshold -> 1
                                raw < -threshold -> -1
                                else -> 0
                            }
                            if (a != armed) {
                                armed = a
                                if (a != 0) Feel.armed(view)
                            }
                        },
                        onDragEnd = {
                            val v = raw
                            raw = 0f
                            armed = 0
                            when {
                                // Swiping right would have made a distracting app useful, and a useful label comes
                                // off with a tap: that was a free way around the ten-second hold. A flag that is
                                // doing something only comes off the way it went on, by hand and by time.
                                v > threshold && curFlag == Flag.DISTRACTING -> Feel.aside(view)
                                v > threshold -> { Blocker.flag(use.pkg, Flag.USEFUL); Feel.select(view, true) }
                                v < -threshold -> { Blocker.flag(use.pkg, Flag.DISTRACTING); Feel.select(view, true) }
                            }
                            scope.launch { settle() }
                        },
                        onDragCancel = {
                            raw = 0f
                            armed = 0
                            scope.launch { settle() }
                        },
                    )
                }
                .padding(vertical = 12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    use.label,
                    color = p.ink.copy(alpha = .85f),
                    fontFamily = Type.serif(330), fontWeight = FontWeight(330),
                    fontSize = 22.sp, letterSpacing = (-0.005).em,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    ScreenTime.span(use.ms),
                    color = if (flag == Flag.DISTRACTING) p.ember else p.accent,
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            if (flag != Flag.NONE) {
                Text(
                    if (flag == Flag.DISTRACTING) "distracting" else "useful",
                    color = tone,
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(
                Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .drawBehind {
                        drawRect(p.ink.copy(alpha = 0.07f))
                        // While a finger is held on a flagged row, this line is the hold: it fills as the flag is
                        // about to come off, so the friction is something you can see.
                        val f = if (unflagFrac > 0f) unflagFrac else (use.ms.toFloat() / most).coerceIn(0f, 1f)
                        drawRect(tone, size = Size(size.width * f, size.height))
                    }
            )
        }
    }
}

// =========================================================================================
// Block now: hold, then slide sideways for how long. The same gesture as a task's timer.
// =========================================================================================

@Composable
private fun BlockRow(ready: Boolean, hasApps: Boolean, nowMs: Long, onNote: (String) -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val curReady by rememberUpdatedState(ready)
    val curHasApps by rememberUpdatedState(hasApps)
    val curNote by rememberUpdatedState(onNote)

    var shaping by remember { mutableStateOf(false) }
    var stepIdx by remember { mutableIntStateOf(Blocking.DEFAULT_BLOCK_STEP) }
    val remaining = (Blocker.until - nowMs).coerceAtLeast(0L)
    val active = remaining > 0L

    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var ax = 0f
                val stepPx = 30.dp.toPx()
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        ax = 0f
                        stepIdx = Blocking.DEFAULT_BLOCK_STEP
                        shaping = true
                        Feel.holdStart(view)
                    },
                    onDrag = { change, delta ->
                        change.consume()
                        ax += delta.x
                        val s = (Blocking.DEFAULT_BLOCK_STEP + (ax / stepPx).roundToInt())
                            .coerceIn(0, Blocking.BLOCK_STEPS.lastIndex)
                        if (s != stepIdx) {
                            stepIdx = s
                            Feel.rulerStep(view, s)
                        }
                    },
                    onDragEnd = {
                        shaping = false
                        val minutes = Blocking.BLOCK_STEPS[stepIdx]
                        when {
                            minutes == 0 -> Unit
                            !curReady -> curNote("Allow display over apps and accessibility first.")
                            !curHasApps -> curNote("Swipe an app left to flag it as distracting first.")
                            else -> {
                                Feel.shaped(view)
                                Blocker.block(minutes)
                            }
                        }
                    },
                    onDragCancel = { shaping = false },
                )
            }
            .padding(vertical = 13.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                "block now",
                color = p.ink.copy(alpha = .85f),
                fontFamily = Type.serif(330), fontWeight = FontWeight(330),
                fontSize = 22.sp, letterSpacing = (-0.005).em,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (active) clock(remaining) else "hold, then slide",
                color = p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 20.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        AnimatedVisibility(
            visible = shaping,
            enter = fadeIn(tween(350)) + expandVertically(spring(dampingRatio = 1f, stiffness = 200f)),
            exit = fadeOut(tween(300)) + shrinkVertically(spring(dampingRatio = 1f, stiffness = 260f)),
        ) {
            BlockRuler(stepIdx)
        }
    }
}

/** The task ruler's sibling: ticks slide under the finger and the big number says how long. */
@Composable
private fun BlockRuler(stepIdx: Int) {
    val p = LocalPalette.current
    val ruler by androidx.compose.animation.core.animateFloatAsState(
        stepIdx.toFloat(), spring(dampingRatio = 1f, stiffness = 380f), label = "ruler",
    )
    Box(Modifier.fillMaxWidth().height(104.dp).padding(top = 14.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val step = 30.dp.toPx()
            val baseY = 40.dp.toPx()
            for (i in Blocking.BLOCK_STEPS.indices) {
                val d = abs(i - ruler)
                val fade = (1f - d / 5f).coerceIn(0f, 1f)
                if (fade <= 0f) continue
                val x = cx + (i - ruler) * step
                val near = 1f - min(d, 1f)
                val tick = lerp(p.ink.copy(alpha = 0.45f * fade), p.accent, near)
                if (i == 0) {
                    drawCircle(tick, 3.5.dp.toPx(), Offset(x, baseY - 5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                } else {
                    drawLine(
                        tick, Offset(x, baseY), Offset(x, baseY - (11f + 17f * near).dp.toPx()),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
            }
        }
        AnimatedContent(
            targetState = stepIdx,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically { if (up) it else -it } + fadeIn(tween(200))) togetherWith
                    (slideOutVertically { if (up) -it else it } + fadeOut(tween(150)))
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            label = "readout",
        ) { i ->
            val minutes = Blocking.BLOCK_STEPS[i]
            if (minutes == 0) {
                Text(
                    "no block", color = p.ink.copy(alpha = .5f),
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 26.sp,
                )
            } else {
                Text(
                    ScreenTime.span(minutes * 60_000L), color = p.ink,
                    fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 44.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

// =========================================================================================
// Small pieces, in the settings sheet's voice
// =========================================================================================

@Composable
private fun SectionLabel(name: String) {
    val p = LocalPalette.current
    Text(
        name,
        color = p.ink.copy(alpha = .3f),
        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 14.sp,
        modifier = Modifier.padding(top = 36.dp, bottom = 4.dp),
    )
}

@Composable
private fun Quiet(text: String, top: Int = 8) {
    val p = LocalPalette.current
    Text(
        text,
        color = p.ink.copy(alpha = .3f),
        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 15.sp,
        modifier = Modifier.padding(top = top.dp),
    )
}

/** One line: label left, value right, an optional quiet note under it. Tap acts, when there is something to do. */
@Composable
private fun Line(
    label: String,
    value: String,
    note: String? = null,
    valueColor: Color? = null,
    onTap: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onTap != null) Modifier.clickable(source, null) { onTap() } else Modifier)
            .padding(vertical = 13.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                label,
                color = p.ink.copy(alpha = .85f),
                fontFamily = Type.serif(330), fontWeight = FontWeight(330),
                fontSize = 22.sp, letterSpacing = (-0.005).em,
                modifier = Modifier.weight(1f),
            )
            Text(
                value,
                color = valueColor ?: p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 20.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        if (note != null) {
            Text(
                note,
                color = p.ink.copy(alpha = .32f),
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 14.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
