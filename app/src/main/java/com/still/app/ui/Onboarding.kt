package com.still.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.still.app.Feel
import com.still.app.Journey
import com.still.app.ThoughtViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private val DAYS = Journey.DAYS
private const val DEFAULT_DAYS_STEP = 5 // 14 days

// =========================================================================================
// First run. Always black: nothing around, one question at a time.
//   0  What is your goal?       type it
//   1  How long until achieved? slide a finger through the emptiness
//   2  The app, in a few lines
// =========================================================================================

@Composable
fun Onboarding(vm: ThoughtViewModel) {
    var step by rememberSaveable { mutableStateOf(if (vm.goal != null) 2 else 0) }
    var goalText by rememberSaveable { mutableStateOf("") }
    var dayIdx by rememberSaveable { mutableStateOf(DEFAULT_DAYS_STEP) }

    CompositionLocalProvider(LocalPalette provides DarkPalette) {
        val p = LocalPalette.current
        Box(Modifier.fillMaxSize().background(p.paper)) {
            Crossfade(step, animationSpec = tween(900, easing = Soft), label = "step") { s ->
                when (s) {
                    0 -> AskGoal(goalText, { goalText = it }) { step = 1 }
                    1 -> AskDuration(dayIdx, { dayIdx = it }) {
                        vm.setGoal(goalText, DAYS[dayIdx])
                        // Changing a goal later skips the tour: you have seen it. Root moves on by itself.
                        if (!vm.explained) step = 2
                    }
                    else -> Explain { vm.finishExplain() }
                }
            }
        }
    }
}

/** Fades its content in after [delayMs]. Shared with the morning screen. */
@Composable
internal fun Reveal(delayMs: Long, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs)
        a.animateTo(1f, tween(1200, easing = Soft))
    }
    Box(modifier.graphicsLayer { alpha = a.value }) { content() }
}

// ---- 0: the goal ------------------------------------------------------------------------------

@Composable
private fun AskGoal(text: String, onText: (String) -> Unit, onNext: () -> Unit) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    val view = LocalView.current
    val appear = remember { Animatable(0f) }
    val ready = text.isNotBlank()
    val cont by animateFloatAsState(if (ready) 1f else 0f, tween(1400, delayMillis = 800, easing = Soft), label = "cont")
    val go = {
        if (ready) {
            Feel.begin(view)
            fm.clearFocus()
            onNext()
        }
    }

    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, tween(1400, easing = Soft)) }
        delay(900)
        runCatching { focus.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 28.dp)
            .graphicsLayer { alpha = appear.value }
    ) {
        Spacer(Modifier.fillMaxHeight(0.22f))
        Text(
            "What is your goal?",
            color = p.ink.copy(alpha = .55f),
            fontFamily = Type.serif(300, italic = true),
            fontStyle = FontStyle.Italic,
            fontSize = 30.sp,
        )
        Spacer(Modifier.height(36.dp))
        BasicTextField(
            value = text,
            onValueChange = { v ->
                if ('\n' in v) {
                    onText(v.replace("\n", ""))
                    go()
                } else onText(v)
            },
            maxLines = 3,
            textStyle = TextStyle(
                fontFamily = Type.serif(420),
                fontWeight = FontWeight(420),
                fontSize = 28.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.005).em,
                color = p.ink,
            ),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { go() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Caret(28f)
                    inner()
                }
            },
        )
        Spacer(Modifier.height(36.dp))
        Text(
            "continue",
            color = p.accent,
            fontFamily = Type.serif(300, italic = true),
            fontStyle = FontStyle.Italic,
            fontSize = 20.sp,
            modifier = Modifier
                .graphicsLayer { alpha = cont }
                .clickable(remember { MutableInteractionSource() }, null) { go() }
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun Caret(size: Float) {
    val p = LocalPalette.current
    val breath by rememberInfiniteTransition(label = "caret").animateFloat(
        initialValue = 0.2f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "caret",
    )
    Spacer(
        Modifier
            .padding(top = (size * 0.14f).dp)
            .width(2.dp)
            .height((size * 0.78f).dp)
            .drawBehind { drawRect(p.accent.copy(alpha = breath)) }
    )
}

// ---- 1: the duration --------------------------------------------------------------------------

/**
 * Nothing on screen but the question. Slide a finger sideways anywhere and the same ruler the timer uses
 * rises out of the dark; lift, and a quiet "set" confirms it. Slide again to change your mind.
 */
@Composable
private fun AskDuration(idx: Int, onIdx: (Int) -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val appear = remember { Animatable(0f) }
    var touched by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var idle by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(1400, easing = Soft))
        delay(3000)
        idle = true
    }

    val curIdx by rememberUpdatedState(idx)
    val curOnIdx by rememberUpdatedState(onIdx)
    val canvas by animateFloatAsState(if (touched) 1f else 0f, tween(600, easing = Soft), label = "canvas")
    val set by animateFloatAsState(if (touched && !held) 1f else 0f, tween(900, delayMillis = 300, easing = Soft), label = "set")
    val nudge by animateFloatAsState(if (idle && !touched) 1f else 0f, tween(1600, easing = Soft), label = "nudge")

    Box(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .pointerInput(Unit) {
                var ax = 0f
                var start = 0
                val stepPx = 30.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = {
                        ax = 0f
                        start = curIdx
                        touched = true
                        held = true
                        Feel.rulerStart(view)
                    },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        ax += dx
                        val i = (start + (ax / stepPx).roundToInt()).coerceIn(0, DAYS.lastIndex)
                        if (i != curIdx) {
                            curOnIdx(i)
                            Feel.rulerStep(view, i)
                        }
                    },
                    onDragEnd = { held = false },
                    onDragCancel = { held = false },
                )
            }
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Spacer(Modifier.fillMaxHeight(0.22f))
            Text(
                "How long until achieved?",
                color = p.ink.copy(alpha = .55f),
                fontFamily = Type.serif(300, italic = true),
                fontStyle = FontStyle.Italic,
                fontSize = 30.sp,
                modifier = Modifier.graphicsLayer { alpha = appear.value * (1f - 0.55f * canvas) },
            )
        }

        Text(
            "slide",
            color = p.ink.copy(alpha = .3f),
            fontFamily = Type.serif(300, italic = true),
            fontStyle = FontStyle.Italic,
            fontSize = 16.sp,
            modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = nudge },
        )

        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DaysCanvas(idx, Modifier.graphicsLayer { alpha = canvas })
            Spacer(Modifier.height(28.dp))
            Text(
                "set",
                color = p.accent,
                fontFamily = Type.serif(300, italic = true),
                fontStyle = FontStyle.Italic,
                fontSize = 22.sp,
                modifier = Modifier
                    .graphicsLayer { alpha = set }
                    .clickable(remember { MutableInteractionSource() }, null) { if (touched && !held) { Feel.begin(view); onDone() } }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            )
        }
    }
}

/** Same ruler as the timer's: ticks slide under the centre, the readout is big and light. */
@Composable
private fun DaysCanvas(idx: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val ruler by animateFloatAsState(idx.toFloat(), spring(dampingRatio = 1f, stiffness = 380f), label = "ruler")

    Box(modifier.fillMaxWidth().height(118.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val step = 30.dp.toPx()
            val baseY = 40.dp.toPx()
            for (i in DAYS.indices) {
                val d = abs(i - ruler)
                val fade = (1f - d / 5f).coerceIn(0f, 1f)
                if (fade <= 0f) continue
                val x = cx + (i - ruler) * step
                val near = 1f - min(d, 1f)
                val tick = lerp(p.ink.copy(alpha = 0.45f * fade), p.accent, near)
                drawLine(
                    tick,
                    Offset(x, baseY),
                    Offset(x, baseY - (11f + 17f * near).dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        AnimatedContent(
            targetState = idx,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically { if (up) it else -it } + fadeIn(tween(200))) togetherWith
                    (slideOutVertically { if (up) -it else it } + fadeOut(tween(150)))
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            label = "readout",
        ) { i ->
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${DAYS[i]}", color = p.ink,
                    fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 44.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    " days", color = p.ink.copy(alpha = .45f),
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 7.dp),
                )
            }
        }
    }
}

// ---- 2: the app, in a few lines ---------------------------------------------------------------

@Composable
private fun Explain(onBegin: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val lines = listOf(
        "Add tasks. Don't overwork yourself.",
        "Hold a task, slide sideways: set a timer.",
        "Slide up or down: how much it matters today.",
        "Swipe right when done, left for later.",
        "Every day starts clean.",
    )
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp)
    ) {
        Spacer(Modifier.height(96.dp))
        Reveal(300) {
            Text(
                "This app focuses on today.",
                color = p.ink.copy(alpha = .92f),
                fontFamily = Type.serif(400), fontWeight = FontWeight(400),
                fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.005).em,
            )
        }
        Spacer(Modifier.height(24.dp))
        Reveal(1400) {
            Text(
                "Knowing how to take a single step forward is powerful enough to complete a marathon one day.",
                color = p.ink.copy(alpha = .55f),
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic,
                fontSize = 20.sp, lineHeight = 28.sp,
            )
        }
        Spacer(Modifier.height(48.dp))
        lines.forEachIndexed { i, l ->
            Reveal(2600L + i * 550L) {
                Text(
                    l, color = p.ink.copy(alpha = .42f),
                    fontFamily = Type.serif(350), fontWeight = FontWeight(350),
                    fontSize = 16.sp, lineHeight = 22.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        Spacer(Modifier.height(28.dp))
        Reveal(2600L + lines.size * 550L + 400L) {
            Text(
                "begin",
                color = p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic,
                fontSize = 24.sp,
                modifier = Modifier
                    .clickable(remember { MutableInteractionSource() }, null) { Feel.begin(view); onBegin() }
                    .padding(vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(40.dp))
    }
}
