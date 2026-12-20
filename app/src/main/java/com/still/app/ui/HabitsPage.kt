package com.still.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.still.app.Feel
import com.still.app.Habit
import com.still.app.HabitBook
import com.still.app.HabitKind
import com.still.app.Habits
import com.still.app.Mark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

/**
 * Comes in from the left (swipe right on the empty space at the bottom of today), the mirror of insights.
 * Same rules as the rest of Still: words, no boxes.
 *
 * Two kinds of habit, chosen once and never changed:
 *  - build: swipe it right when it is done today.
 *  - quit: it grows by itself every day; swipe it left the day you slip.
 * Tap to take today's mark back, hold to delete. A habit's kind is the one thing you cannot edit: to switch, delete
 * it and start again.
 */
@Composable
fun HabitsPage(onClose: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val curClose by rememberUpdatedState(onClose)
    BackHandler { onClose() }

    // The day is re-read on every resume and every minute, so a page left open past midnight rolls over.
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
    val today = remember(tick) { LocalDate.now().toEpochDay() }

    val habits = HabitBook.list
    val build = habits.filter { it.kind == HabitKind.BUILD }
    val quit = habits.filter { it.kind == HabitKind.QUIT }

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
            // Swipe left on empty space to go back to today. It watches after the rows have had their say (Final
            // pass): a row that took the swipe, or a scroll, marks the move consumed and this stays quiet. Only a
            // consumed *move* counts, because the clickable below consumes every touch-down.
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
                        if (c.isConsumed && c.position != c.previousPosition) taken = true
                        dx += c.position.x - c.previousPosition.x
                        dy += c.position.y - c.previousPosition.y
                        if (!fired && !taken && -dx > trigger && abs(dy) < -dx * 0.5f) {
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            Spacer(Modifier.height(64.dp))

            Text(
                "habits",
                color = p.ink.copy(alpha = .32f),
                fontFamily = Type.serif(300, italic = true),
                fontStyle = FontStyle.Italic,
                fontSize = 16.sp,
            )

            if (habits.isEmpty()) {
                Quiet("Build something small. Or quit something heavy.", top = 14)
            } else {
                // How many are in the good today: builds done, quits not slipped.
                val held = habits.count { Habits.heldToday(it, today) }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        "$held", color = p.ink,
                        fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 64.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        "of ${habits.size} today", color = p.ink.copy(alpha = .45f),
                        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 22.sp,
                        modifier = Modifier.padding(start = 12.dp, bottom = 10.dp),
                    )
                }
            }

            if (build.isNotEmpty()) {
                SectionLabel("build")
                build.forEach { h ->
                    key(h.id) {
                        HabitRow(
                            h, today,
                            onDone = { HabitBook.mark(h.id, today) },
                            onSlip = { HabitBook.mark(h.id, today) },
                            onUndo = { HabitBook.unmark(h.id, today) },
                            onDelete = { HabitBook.delete(h.id) },
                        )
                    }
                }
            }
            if (quit.isNotEmpty()) {
                SectionLabel("quit")
                quit.forEach { h ->
                    key(h.id) {
                        HabitRow(
                            h, today,
                            onDone = { HabitBook.mark(h.id, today) },
                            onSlip = { HabitBook.mark(h.id, today) },
                            onUndo = { HabitBook.unmark(h.id, today) },
                            onDelete = { HabitBook.delete(h.id) },
                        )
                    }
                }
            }
            if (habits.isNotEmpty()) {
                Quiet("Swipe right when a build is done. Left when a quit slips. Tap to undo. Hold to delete.", top = 18)
            }

            SectionLabel("new")
            NewHabit(habits.size) { name, kind -> HabitBook.add(name, kind, today) }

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
// One habit: swipe it the way its kind goes, tap to undo, hold to delete
// =========================================================================================

@Composable
private fun HabitRow(
    h: Habit,
    today: Long,
    onDone: () -> Unit,
    onSlip: () -> Unit,
    onUndo: () -> Unit,
    onDelete: () -> Unit,
) {
    val p = LocalPalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 84.dp.toPx() }

    val build = h.kind == HabitKind.BUILD
    // A build is marked when it is done today, a quit when it slipped today.
    val marked = today in h.days
    val curMarked by rememberUpdatedState(marked)
    val curDone by rememberUpdatedState(onDone)
    val curSlip by rememberUpdatedState(onSlip)
    val curUndo by rememberUpdatedState(onUndo)

    val streak = remember(h, today) { Habits.streak(h, today) }
    val best = remember(h, today) { Habits.best(h, today) }
    val week = remember(h, today) { Habits.week(h, today) }

    var asking by remember { mutableStateOf(false) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    val reveal = (abs(offsetX) / threshold).coerceIn(0f, 1f)

    // A build's streak waits, dimmed, until today's is done. A slip turns it ember.
    val tone by animateColorAsState(
        when {
            !build && marked -> p.ember
            build && !marked -> p.ink.copy(alpha = .4f)
            else -> p.accent
        },
        tween(400), label = "tone",
    )
    val streakWord = when {
        !build && marked -> "slipped"
        streak == 0 -> "not yet"
        else -> Habits.span(streak)
    }
    val note = when {
        !build && marked -> "day one is tomorrow"
        else -> Habits.milestone(streak) ?: if (best > streak) "best $best" else null
    }

    suspend fun settle() {
        animate(offsetX, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f)) { x, _ -> offsetX = x }
    }

    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            // What the swipe will do, uncovered as the row slides away from it.
            if (offsetX > 0f) {
                Text(
                    "done", color = p.accent,
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.CenterStart).graphicsLayer { alpha = reveal },
                )
            } else if (offsetX < 0f) {
                Text(
                    "slipped", color = p.ember,
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = reveal },
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = offsetX }
                    .pointerInput(h.id) {
                        detectTapGestures(
                            onTap = {
                                if (asking) asking = false
                                else if (curMarked) {
                                    curUndo()
                                    Feel.select(view, false)
                                }
                            },
                            onLongPress = {
                                asking = true
                                Feel.holdStart(view)
                            },
                        )
                    }
                    .pointerInput(h.id) {
                        var raw = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { raw = 0f },
                            onHorizontalDrag = { change, dx ->
                                change.consume()
                                // Only the way this kind goes, and not at all once today is marked.
                                if (!curMarked) {
                                    raw += dx * 0.7f
                                    raw = if (build) raw.coerceAtLeast(0f) else raw.coerceAtMost(0f)
                                    offsetX = raw
                                    val a = abs(raw) > threshold
                                    if (a != armed) {
                                        armed = a
                                        if (a) Feel.armed(view)
                                    }
                                }
                            },
                            onDragEnd = {
                                val v = raw
                                raw = 0f
                                armed = false
                                if (!curMarked) {
                                    if (build && v > threshold) {
                                        curDone()
                                        Feel.released(view)
                                    } else if (!build && v < -threshold) {
                                        curSlip()
                                        Feel.aside(view)
                                    }
                                }
                                scope.launch { settle() }
                            },
                            onDragCancel = {
                                raw = 0f
                                armed = false
                                scope.launch { settle() }
                            },
                        )
                    }
                    .padding(vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(
                        h.name,
                        color = p.ink.copy(alpha = .85f),
                        fontFamily = Type.serif(330), fontWeight = FontWeight(330),
                        fontSize = 22.sp, letterSpacing = (-0.005).em,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        streakWord,
                        color = tone,
                        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ticks(week)
                    Spacer(Modifier.weight(1f))
                    if (note != null) {
                        Text(
                            note,
                            color = p.ink.copy(alpha = .32f),
                            fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 13.sp,
                        )
                    }
                }
            }
        }

        // Hold a habit and these appear. A kind cannot be edited, so this is also how you change one.
        AnimatedVisibility(
            visible = asking,
            enter = fadeIn(tween(300)) + expandVertically(spring(dampingRatio = 1f, stiffness = 260f)),
            exit = fadeOut(tween(250)) + shrinkVertically(spring(dampingRatio = 1f, stiffness = 260f)),
        ) {
            Column(Modifier.padding(bottom = 6.dp)) {
                Row {
                    Word("delete", p.ember) {
                        asking = false
                        Feel.select(view, false)
                        onDelete()
                    }
                    Spacer(Modifier.width(28.dp))
                    Word("keep", p.ink.copy(alpha = .45f)) { asking = false }
                }
                Quiet("Its streak goes with it. A habit's kind can't change; to switch, start a new one.", top = 2)
            }
        }
    }
}

/** Seven days, oldest first, today last under a short dash. Filled is good, a ring is a miss, ember is a slip. */
@Composable
private fun Ticks(week: List<Mark>) {
    val p = LocalPalette.current
    val cell = 16.dp
    Canvas(Modifier.width(cell * week.size).height(20.dp)) {
        val step = cell.toPx()
        val cy = 7.dp.toPx()
        week.forEachIndexed { i, m ->
            val c = Offset(step * (i + 0.5f), cy)
            when (m) {
                Mark.HELD -> drawCircle(p.accent, 3.5.dp.toPx(), c)
                Mark.SLIPPED -> drawCircle(p.ember, 3.5.dp.toPx(), c)
                Mark.MISSED -> drawCircle(p.ink.copy(alpha = .18f), 3.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                Mark.OPEN -> drawCircle(p.accent.copy(alpha = .75f), 3.5.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
                Mark.BEFORE -> drawCircle(p.ink.copy(alpha = .08f), 1.5.dp.toPx(), c)
            }
            if (i == week.lastIndex) {
                val y = 16.dp.toPx()
                drawLine(
                    p.ink.copy(alpha = .28f), Offset(c.x - 4.dp.toPx(), y), Offset(c.x + 4.dp.toPx(), y),
                    strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round,
                )
            }
        }
    }
}

// =========================================================================================
// A new habit: write it, then choosing its kind is what makes it. There is no second step to undo.
// =========================================================================================

@Composable
private fun NewHabit(count: Int, onAdd: (String, HabitKind) -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val fm = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    var open by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val ready = Habits.clean(name) != null

    BackHandler(enabled = open) {
        open = false
        name = ""
        fm.clearFocus()
    }
    LaunchedEffect(open) {
        if (open) {
            delay(80)
            runCatching { focus.requestFocus() }
        }
    }

    val commit = { kind: HabitKind ->
        if (ready) {
            onAdd(name, kind)
            Feel.begin(view)
            name = ""
            open = false
            fm.clearFocus()
        }
    }

    when {
        count >= Habits.MAX -> Quiet("Ten is enough. Delete one to make room.", top = 8)
        !open -> Column(
            Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null) {
                    Feel.select(view, true)
                    open = true
                }
                .padding(vertical = 13.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    "a new habit",
                    color = p.ink.copy(alpha = .85f),
                    fontFamily = Type.serif(330), fontWeight = FontWeight(330),
                    fontSize = 22.sp, letterSpacing = (-0.005).em,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "write",
                    color = p.accent,
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 20.sp,
                )
            }
        }
        else -> Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
            BasicTextField(
                value = name,
                onValueChange = { name = it.replace("\n", " ").take(Habits.MAX_NAME) },
                singleLine = true,
                textStyle = TextStyle(
                    color = p.ink.copy(alpha = .9f),
                    fontFamily = Type.serif(330), fontWeight = FontWeight(330), fontSize = 24.sp,
                ),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { fm.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                decorationBox = { inner ->
                    Box {
                        if (name.isEmpty()) {
                            Text(
                                "what habit?",
                                color = p.ink.copy(alpha = .26f),
                                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic,
                                fontSize = 24.sp,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(
                Modifier.padding(top = 8.dp).fillMaxWidth().height(1.dp).background(p.ink.copy(alpha = .12f))
            )
            Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Kind("build", "do it, every day", ready, p.accent, Modifier.weight(1f)) { commit(HabitKind.BUILD) }
                Kind("quit", "stay away from it", ready, p.ember, Modifier.weight(1f)) { commit(HabitKind.QUIT) }
            }
            Quiet("Choosing is final. A habit's kind can't be changed; to switch, delete it and start again.", top = 14)
        }
    }
}

/** One of the two words that make a habit. Dim until there is something to make. */
@Composable
private fun Kind(word: String, line: String, ready: Boolean, tone: Color, modifier: Modifier, onTap: () -> Unit) {
    val p = LocalPalette.current
    val color by animateColorAsState(if (ready) tone else p.ink.copy(alpha = .2f), tween(300), label = "kind")
    Column(
        modifier
            .clickable(remember { MutableInteractionSource() }, null, enabled = ready) { onTap() }
            .padding(vertical = 6.dp)
    ) {
        Text(
            word, color = color,
            fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 28.sp,
        )
        Text(
            line, color = p.ink.copy(alpha = .32f),
            fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 13.sp,
        )
    }
}

// =========================================================================================
// Small pieces, in the insights page's voice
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

@Composable
private fun Word(text: String, color: Color, onTap: () -> Unit) {
    Text(
        text, color = color,
        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 20.sp,
        modifier = Modifier
            .clickable(remember { MutableInteractionSource() }, null) { onTap() }
            .padding(vertical = 8.dp),
    )
}
