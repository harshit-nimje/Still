package com.still.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import com.still.app.Warm
import com.still.app.ScreenTime
import com.still.app.clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.max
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
    val ready = remember(tick) { Access.ready(ctx) }

    // Starts on the last read rather than on nothing, so coming back to the page lands on the numbers instead of
    // blinking through an empty one. The last read is on disk too, so a process Android reclaimed still opens on
    // numbers. It re-reads when the read goes stale or a flag change invalidates it -- and never blanks first:
    // whatever is on screen stays there until the new read lands.
    val usage by produceState(Warm.today(), usageOk, Warm.at) {
        if (!usageOk) {
            Warm.clear()
            value = null
            return@produceState
        }
        value = Warm.today() ?: value
        if (Warm.recent()) return@produceState
        val fresh = withContext(Dispatchers.IO) {
            runCatching { Screen.load(ctx, Blocker.distracting + Blocker.useful) }.getOrNull()
        }
        if (fresh != null) {
            Warm.keep(fresh)
            value = fresh
        }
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

            // ---- block ----------------------------------------------------------------------
            // Above the app list, because blocking is the thing you come here to do and the list is what you read
            // while you decide.
            SectionLabel("block")
            BlockRow(
                ready = ready,
                hasApps = Blocker.distracting.isNotEmpty(),
                nowMs = nowMs,
                onNote = { note = it },
            )
            AnimatedVisibility(visible = note != null, enter = fadeIn(tween(300)), exit = fadeOut(tween(400))) {
                Quiet(note.orEmpty(), top = 2)
            }
            Quiet(
                if (Blocker.distracting.isEmpty()) "Swipe an app left, below, to flag it as distracting."
                else "Tap to block an hour. Hold and slide to choose. To end it: slide to no block, and keep holding.",
                top = 8,
            )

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

            // Room for the dock, which is the only way back to today now.
            Spacer(Modifier.height(96.dp))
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
    val swipe = rememberSwipe(84.dp)
    val flag = Blocker.flagOf(use.pkg)
    val curFlag by rememberUpdatedState(flag)

    // Ten seconds of a finger held still, to take a distracting flag off. The count is in Hold.kt.
    val hold = rememberHold(
        limitMs = Blocking.UNFLAG_MS,
        onConfirmed = {
            Blocker.flag(use.pkg, Flag.NONE)
            Feel.select(view, false)
        },
    )
    val reveal = swipe.reveal
    val tone by animateColorAsState(
        when (flag) {
            Flag.DISTRACTING -> p.ember
            Flag.USEFUL -> p.accent
            Flag.NONE -> p.ink.copy(alpha = .2f)
        },
        tween(400), label = "tone",
    )

    Box(Modifier.fillMaxWidth()) {
        // What the swipe will do, uncovered as the row slides away from it.
        if (swipe.offsetX > 0f) {
            Text(
                "useful", color = p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterStart).graphicsLayer { alpha = reveal },
            )
        } else if (swipe.offsetX < 0f) {
            Text(
                "distracting", color = p.ember,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = reveal },
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = swipe.offsetX }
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
                        hold.begin()
                        Feel.holdStart(view)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == first.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                        }
                        hold.end()
                    }
                }
                .swipeGestures(swipe = swipe, key = use.pkg, scope = scope) { dir ->
                    when {
                        // Swiping right would have made a distracting app useful, and a useful label comes
                        // off with a tap: that was a free way around the ten-second hold. A flag that is
                        // doing something only comes off the way it went on, by hand and by time.
                        dir > 0 && curFlag == Flag.DISTRACTING -> Feel.aside(view)
                        dir > 0 -> { Blocker.flag(use.pkg, Flag.USEFUL); Feel.select(view, true) }
                        else -> { Blocker.flag(use.pkg, Flag.DISTRACTING); Feel.select(view, true) }
                    }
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
                        // about to come off. Read in the draw scope, so a held finger redraws the line instead of
                        // recomposing the row sixty times a second.
                        val held = Blocking.unflagFraction(hold.elapsedMs)
                        val f = if (held > 0f) held else (use.ms.toFloat() / most).coerceIn(0f, 1f)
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
    val curActive by rememberUpdatedState(active)

    // Ending a block is the one thing on this page that makes the phone easier to pick up, so it costs a hold:
    // thirty seconds on the "no block" step, without lifting. Starting one costs a tap.
    val hold = rememberHold(
        limitMs = Blocking.UNBLOCK_HOLD_MS,
        clickEveryMs = 5_000L,
        onConfirmed = {
            Blocker.endBlock()
            Feel.released(view)
        },
        onClick = { Feel.dial(view) },
    )

    val begin = { minutes: Int ->
        when {
            minutes <= 0 -> Unit
            !curReady -> curNote("Allow display over apps and accessibility first.")
            !curHasApps -> curNote("Swipe an app left to flag it as distracting first.")
            else -> {
                Feel.begin(view)
                Blocker.block(minutes)
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            // Tap is the easy way in: an hour, one finger, no gesture to learn.
            .clickable(remember { MutableInteractionSource() }, null) {
                if (!curActive) begin(Blocking.BLOCK_STEPS[Blocking.DEFAULT_BLOCK_STEP])
            }
            // Not keyed on `active`: a block that ends under a held finger would tear the gesture down and leave
            // the ruler open. The callbacks read the current value instead.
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
                        // The zero step is the way out, and it is held rather than slid into.
                        if (curActive && stepIdx == 0) {
                            if (!hold.holding) hold.begin()
                        } else if (hold.holding) {
                            hold.end()
                        }
                    },
                    onDragEnd = {
                        shaping = false
                        hold.end()
                        begin(Blocking.BLOCK_STEPS[stepIdx])
                    },
                    onDragCancel = {
                        shaping = false
                        hold.end()
                    },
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
                when {
                    hold.holding -> "${Blocking.holdSecondsLeft(hold.elapsedMs)}"
                    active -> clock(remaining)
                    else -> "tap"
                },
                color = if (hold.holding) p.ember else p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 20.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        AnimatedVisibility(
            visible = shaping,
            enter = fadeIn(tween(350)) + expandVertically(spring(dampingRatio = 1f, stiffness = 200f)),
            exit = fadeOut(tween(300)) + shrinkVertically(spring(dampingRatio = 1f, stiffness = 260f)),
        ) {
            BlockRuler(stepIdx, ending = active && stepIdx == 0)
        }
    }
}

/** The task ruler's sibling: ticks slide under the finger and the big number says how long. */
/** The task ruler's sibling: ticks slide under the finger and the big number says how long. */
@Composable
private fun BlockRuler(stepIdx: Int, ending: Boolean = false) {
    val p = LocalPalette.current
    Ruler(Blocking.BLOCK_STEPS, stepIdx, height = 104.dp) { i ->
        val minutes = Blocking.BLOCK_STEPS[i]
        if (minutes == 0) {
            Text(
                if (ending) "hold to end" else "no block",
                color = if (ending) p.ember.copy(alpha = .85f) else p.ink.copy(alpha = .5f),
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

// =========================================================================================
// Small pieces that only this page uses
// =========================================================================================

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
