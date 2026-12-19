package com.still.app.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.still.app.Thought
import com.still.app.ThoughtViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// ---- attention curve: how a thought looks depending on how close it is to the front ----------

private val sizes = floatArrayOf(46f, 34f, 28f, 24f, 22f)
private val alphas = floatArrayOf(1f, .55f, .36f, .26f, .2f)
private val gaps = floatArrayOf(0f, 72f, 40f, 32f, 30f)   // visible space above each rank

/** rank < 0 means "later": small, italic, faint. */
private fun sizeFor(rank: Int) = if (rank < 0) 20f else sizes[min(rank, sizes.lastIndex)]
private fun alphaFor(rank: Int) = if (rank < 0) .42f else alphas[min(rank, alphas.lastIndex)]
/** Each row carries 14dp of padding top and bottom (room for the blur), so subtract it here. */
private fun outerGapFor(rank: Int): Dp = ((if (rank < 0) 22f else gaps[min(rank, gaps.lastIndex)]) - 28f).coerceAtLeast(0f).dp

private val settle = tween<Float>(800, easing = Soft)

/** Slow, no-bounce movement when thoughts change places. */
private val placeSpec = spring<IntOffset>(dampingRatio = 1f, stiffness = 120f)

// =========================================================================================
// Screen
// =========================================================================================

@Composable
fun HomeScreen(vm: ThoughtViewModel = viewModel()) {
    val p = LocalPalette.current
    val all by vm.thoughts.collectAsStateWithLifecycle()
    val now = all.filter { !it.later }
    val later = all.filter { it.later }

    var laterOpen by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(later.isEmpty()) { if (later.isEmpty()) laterOpen = false }

    // The page thins out as your mind clears.
    val load by animateFloatAsState(min(now.size, 7) / 7f, tween(2400, easing = Soft), label = "load")

    // Releasing a thought makes the page bloom, once, slowly.
    val bloom = remember { Animatable(0f) }
    LaunchedEffect(vm.released) {
        if (vm.released > 0) {
            bloom.animateTo(1f, tween(500, easing = Soft))
            bloom.animateTo(0f, tween(1800, easing = FastOutSlowInEasing))
        }
    }
    val orbBase by animateFloatAsState(if (now.isEmpty()) 0.13f else 0.05f, tween(2600, easing = Soft), label = "orb")
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )

    val focusDraft = { runCatching { focus.requestFocus() }; Unit }
    val submit = { raw: String ->
        val s = raw.trim()
        if (s.isNotEmpty()) {
            vm.add(s)
            draft = ""
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(lerp(p.paper, p.dense, load))
                val a = orbBase + breathe * 0.035f + bloom.value * 0.14f
                val r = size.width * (0.85f + breathe * 0.08f + bloom.value * 0.22f)
                drawRect(
                    Brush.radialGradient(
                        listOf(p.accent.copy(alpha = a.coerceIn(0f, 1f)), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.30f),
                        radius = r,
                    )
                )
            }
            .systemBarsPadding()
            .imePadding()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, bottom = 40.dp),
        ) {
            // Dramatic breathing room at the top, with only the day, barely there.
            item(key = "top") {
                Box(
                    Modifier
                        .fillParentMaxHeight(0.17f)
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, null) { focusDraft() },
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Text(
                        LocalDate.now().dayOfWeek.getDisplayName(DateStyle.FULL, Locale.getDefault()),
                        color = p.ink.copy(alpha = .3f),
                        fontFamily = Type.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 17.sp,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            items(now, key = { it.id }) { t ->
                ThoughtRow(
                    thought = t,
                    rank = now.indexOf(t),
                    onFocus = { vm.focus(t.id) },
                    onRelease = { vm.release(t.id) },
                    onAside = { vm.setAside(t.id) },
                    modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = placeSpec, fadeOutSpec = null),
                )
            }

            item(key = "draft") {
                Draft(
                    rank = now.size,
                    text = draft,
                    onText = { draft = it },
                    onSubmit = submit,
                    focusRequester = focus,
                    onFocused = { scope.launch { listState.animateScrollToItem(1 + now.size) } },
                    modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = placeSpec, fadeOutSpec = null),
                )
            }

            item(key = "hint") {
                AnimatedVisibility(
                    visible = !vm.learned && now.isNotEmpty(),
                    enter = fadeIn(tween(1800, delayMillis = 1500)),
                    exit = fadeOut(tween(900)),
                ) {
                    Text(
                        "Swipe right to release. Left to set aside. Tap to bring forward.",
                        color = p.ink.copy(alpha = .3f),
                        fontFamily = Type.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(top = 36.dp),
                    )
                }
            }

            if (later.isNotEmpty()) {
                item(key = "later") {
                    LaterLabel(
                        count = later.size,
                        open = laterOpen,
                        onToggle = { laterOpen = !laterOpen },
                        modifier = Modifier.animateItem(placementSpec = placeSpec),
                    )
                }
                if (laterOpen) {
                    items(later, key = { it.id }) { t ->
                        ThoughtRow(
                            thought = t,
                            rank = -1,
                            onFocus = { vm.restore(t.id) },
                            onRelease = { vm.release(t.id) },
                            onAside = { },
                            modifier = Modifier.animateItem(placementSpec = placeSpec),
                        )
                    }
                }
            }

            // Empty space is also a tap target: touch the page and you can write.
            item(key = "tail") {
                Box(
                    Modifier
                        .fillParentMaxHeight(0.5f)
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, null) { focusDraft() }
                )
            }
        }
    }
}


// =========================================================================================
// A single thought: morphs with rank, dissolves on release, drifts away on set-aside
// =========================================================================================

@Composable
private fun ThoughtRow(
    thought: Thought,
    rank: Int,
    onFocus: () -> Unit,
    onRelease: () -> Unit,
    onAside: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val size by animateFloatAsState(sizeFor(rank), settle, label = "size")
    val alpha by animateFloatAsState(alphaFor(rank), settle, label = "alpha")
    val gap by animateDpAsState(outerGapFor(rank), tween(800, easing = Soft), label = "gap")

    // State resets if the thought changes section (now <-> later) so it never arrives invisible.
    val offsetX = remember(thought.later) { Animatable(0f) }
    val dissolve = remember(thought.later) { Animatable(0f) }
    var exitDir by remember(thought.later) { mutableIntStateOf(0) }
    var armed by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(1) }

    val color by animateColorAsState(if (armed > 0) p.accent else p.ink, tween(300), label = "armed")
    val threshold = with(density) { 96.dp.toPx() }

    val curFocus by rememberUpdatedState(onFocus)
    val curRelease by rememberUpdatedState(onRelease)
    val curAside by rememberUpdatedState(onAside)

    suspend fun leave(dir: Int) {
        exitDir = dir
        coroutineScope {
            launch { offsetX.animateTo(dir * widthPx * 0.22f, tween(750, easing = Soft)) }
            dissolve.animateTo(1f, tween(800, easing = Soft))
        }
        if (dir > 0) curRelease() else curAside()
    }

    Box(
        modifier
            .fillMaxWidth()
            .padding(top = gap)
            .onSizeChanged { widthPx = it.width }
            .graphicsLayer {
                val drag = (abs(offsetX.value) / (threshold * 3f)).coerceIn(0f, 0.6f)
                val eff = max(drag, dissolve.value)
                translationX = offsetX.value
                translationY = dissolve.value * 14.dp.toPx() * (if (exitDir > 0) -1f else 1f)
                this.alpha = 1f - eff
                if (Build.VERSION.SDK_INT >= 31 && eff > 0.002f) {
                    val r = eff * 26.dp.toPx()
                    renderEffect = BlurEffect(r, r, TileMode.Decal)
                }
            }
            .pointerInput(thought.id, rank) {
                detectTapGestures(onTap = { if (rank != 0) curFocus() })
            }
            .pointerInput(thought.id) {
                var raw = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        raw += dx * 0.7f
                        val v = raw
                        scope.launch { offsetX.snapTo(v) }
                        val a = when {
                            v > threshold -> 1
                            v < -threshold && rank >= 0 -> -1
                            else -> 0
                        }
                        if (a != armed) {
                            armed = a
                            if (a != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        val v = raw
                        raw = 0f
                        scope.launch {
                            when {
                                v > threshold -> leave(+1)
                                v < -threshold && rank >= 0 -> leave(-1)
                                else -> {
                                    armed = 0
                                    offsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 260f))
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        raw = 0f
                        scope.launch {
                            armed = 0
                            offsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 260f))
                        }
                    },
                )
            }
            .padding(vertical = 14.dp)
    ) {
        Text(
            thought.text,
            color = color.copy(alpha = alpha),
            fontFamily = Type.Serif,
            fontStyle = if (rank < 0) FontStyle.Italic else FontStyle.Normal,
            fontSize = size.sp,
            lineHeight = (size * 1.12f).sp,
            letterSpacing = (-0.01).em,
        )
    }
}

// =========================================================================================
// Where you write: no box, no button. The page just has a breathing caret.
// =========================================================================================

@Composable
private fun Draft(
    rank: Int,
    text: String,
    onText: (String) -> Unit,
    onSubmit: (String) -> Unit,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val size by animateFloatAsState(sizeFor(rank), settle, label = "dsize")
    val alpha by animateFloatAsState(alphaFor(rank), settle, label = "dalpha")
    val gap by animateDpAsState(outerGapFor(rank), tween(800, easing = Soft), label = "dgap")
    var focused by remember { mutableStateOf(false) }
    val breath by rememberInfiniteTransition(label = "caret").animateFloat(
        initialValue = 0.2f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "caret",
    )

    Box(modifier.fillMaxWidth().padding(top = gap).padding(vertical = 14.dp)) {
        BasicTextField(
            value = text,
            onValueChange = { v -> if ('\n' in v) onSubmit(v.replace("\n", "")) else onText(v) },
            maxLines = 4,
            textStyle = TextStyle(
                fontFamily = Type.Serif,
                fontSize = size.sp,
                lineHeight = (size * 1.12f).sp,
                letterSpacing = (-0.01).em,
                color = p.ink.copy(alpha = alpha),
            ),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty() && !focused) {
                        Spacer(
                            Modifier
                                .padding(top = (size * 0.14f).dp)
                                .width(2.dp)
                                .height((size * 0.78f).dp)
                                .drawBehind { drawRect(p.accent.copy(alpha = breath)) }
                        )
                    }
                    inner()
                }
            },
        )
    }
}

// =========================================================================================
// Later: a quiet label that opens like an exhale
// =========================================================================================

@Composable
private fun LaterLabel(count: Int, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val line by animateDpAsState(if (open) 140.dp else 24.dp, tween(700, easing = Soft), label = "line")
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .padding(top = 72.dp)
            .clickable(source, null, onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("later", color = p.ink.copy(alpha = .4f), fontFamily = Type.Serif, fontStyle = FontStyle.Italic, fontSize = 20.sp)
        Spacer(Modifier.width(10.dp))
        AnimatedContent(
            targetState = count,
            transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(300)) },
            label = "laterCount",
        ) { n ->
            Text("$n", color = p.accent.copy(alpha = .8f), fontFamily = Type.Serif, fontSize = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Spacer(
            Modifier
                .width(line)
                .height(1.dp)
                .background(p.ink.copy(alpha = .22f))
        )
    }
}
