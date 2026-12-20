package com.still.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.still.app.DayLog
import com.still.app.Feel
import com.still.app.Goal
import com.still.app.Journey
import com.still.app.Thought
import com.still.app.clock
import com.still.app.ThoughtViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ---- attention curve: how a thought looks depending on how close it is to the front ----------

private val sizes = floatArrayOf(38f, 28f, 24f, 21f, 19f)
private val alphas = floatArrayOf(1f, .55f, .36f, .26f, .2f)
private val gaps = floatArrayOf(0f, 72f, 40f, 32f, 30f)   // visible space above each rank

/** rank < 0 means "later": small, italic, faint. */
private fun sizeFor(rank: Int) = if (rank < 0) 18f else sizes[min(rank, sizes.lastIndex)]
private fun alphaFor(rank: Int) = if (rank < 0) .42f else alphas[min(rank, alphas.lastIndex)]

/** Each row carries 14dp of padding top and bottom (room for the blur), so subtract it here. */
private fun outerGapFor(rank: Int): Dp =
    ((if (rank < 0) 22f else gaps[min(rank, gaps.lastIndex)]) - 28f).coerceAtLeast(0f).dp

/** Rough height of a one-line row, used to decide how many thoughts fit without scrolling. */
private fun rowCost(rank: Int) = sizeFor(rank) * 1.12f + 28f + outerGapFor(rank).value + 18f

// ---- shaping: minutes on the horizontal axis, temperature (weight) on the vertical --------------

private val STEPS = intArrayOf(0, 5, 10, 15, 20, 25, 30, 45, 60, 90, 120) // 0 = no timer
private const val DEFAULT_STEP = 5                                       // 25 minutes
private val LEVEL_WEIGHTS = intArrayOf(250, 330, 420, 560, 720)

private val settle = tween<Float>(800, easing = Soft)

// ---- hints: shuffled slowly at the bottom of the page, one small doable thing at a time -------

private val HINTS = listOf(
    "Swipe right when it's done.",
    "Swipe left to set it aside for later.",
    "Hold a task, then slide sideways: start a timer.",
    "Hold a task, then slide up or down: how much it matters today.",
    "Tap a task to bring it forward.",
    "Tap the first task again to edit it.",
    "Tap empty space to write.",
    "Swipe up from the bottom for settings.",
    "Swipe left on the empty space below: your screen time.",
    "Swipe right on the empty space below: your habits.",
    "Don't overwork yourself. Fewer, finished.",
    "One step is enough.",
)
private val FIRST_HINTS = listOf("Write one step for today. Tap anywhere.", "One step is enough.")

/** Slow, no-bounce movement when thoughts change places. */
private val placeSpec = spring<IntOffset>(dampingRatio = 1f, stiffness = 120f)


// =========================================================================================
// Screen
// =========================================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    vm: ThoughtViewModel = viewModel(),
    onSettings: () -> Unit = {},
    onInsights: () -> Unit = {},
    onHabits: () -> Unit = {},
) {
    val p = LocalPalette.current
    val all by vm.thoughts.collectAsStateWithLifecycle()
    val now = all.filter { !it.later }
    val later = all.filter { it.later }

    val view = LocalView.current
    val ctx = LocalContext.current
    // Notifications are asked for once, at the moment a timer first starts: that is when they mean something.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // A short word where the weekday is, after the sound switch is flipped.
    var feelNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(feelNote) {
        if (feelNote != null) {
            delay(1600)
            feelNote = null
        }
    }

    var laterOpen by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var shapingId by remember { mutableStateOf<Long?>(null) }
    val focus = remember { FocusRequester() }
    val imeVisible = WindowInsets.isImeVisible
    val curSettings by rememberUpdatedState(onSettings)
    val curInsights by rememberUpdatedState(onInsights)
    val curHabits by rememberUpdatedState(onHabits)
    // Settings open only from calm: not while shaping a task, not while the keyboard is up.
    val canOpenSettings by rememberUpdatedState(shapingId == null && !imeVisible)

    LaunchedEffect(later.isEmpty()) { if (later.isEmpty()) laterOpen = false }

    // One-second heartbeat, only while a timer is actually running.
    //
    // 1.2.0 — the key was `anyRunning`, which stays true after a timer expires because `startedAt` is never
    // cleared: the ticker ran forever on an idle page, and a second timer never restarted it because the key
    // never changed. The key is the set of live timers, and the loop stops when the last one is done.
    val timers = all.filter { it.minutes > 0 && it.startedAt > 0 }
    val timerKey = timers.joinToString("|") { "${it.id}:${it.startedAt}:${it.minutes}" }
    val nowMs by produceState(System.currentTimeMillis(), timerKey) {
        while (true) {
            value = System.currentTimeMillis()
            val live = timers.filter { value < it.startedAt + it.minutes * 60_000L }
            if (live.isEmpty()) break
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }

    // While you shape one thought, the rest of the page steps back.
    val others by animateFloatAsState(if (shapingId != null) 0.14f else 1f, tween(450, easing = Soft), label = "others")

    // The page warms as the day fills. Every task adds heat, bolder ones add more; finishing cools it.
    val heat by animateFloatAsState(Journey.heat(now.map { it.level }), tween(2400, easing = Soft), label = "heat")

    // Hints rotate on their own, in a shuffled order.
    val hints = remember(now.isEmpty()) { if (now.isEmpty()) FIRST_HINTS.shuffled() else HINTS.shuffled() }
    var hintAt by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(9000)
            hintAt++
        }
    }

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
            Feel.add(view)
            draft = ""
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(lerp(p.paper, p.warm, heat * 0.9f))
                val a = orbBase + heat * 0.07f + breathe * 0.035f + bloom.value * 0.14f
                val r = size.width * (0.85f + breathe * 0.08f + bloom.value * 0.22f)
                drawRect(
                    Brush.radialGradient(
                        listOf(lerp(p.accent, p.ember, heat).copy(alpha = a.coerceIn(0f, 1f)), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.30f),
                        radius = r,
                    )
                )
            }
            .systemBarsPadding()
            .imePadding()
            // Swipe up on the empty space at the bottom to open settings. It watches without consuming, so nothing
            // else on the page loses a gesture to it, and the list never scrolls, so nothing competes.
            .pointerInput(Unit) {
                val trigger = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.y < size.height * 0.55f) return@awaitEachGesture
                    var dx = 0f
                    var dy = 0f
                    var fired = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        dx += c.position.x - c.previousPosition.x
                        dy += c.position.y - c.previousPosition.y
                        if (!fired && -dy > trigger && abs(dx) < -dy * 0.5f && canOpenSettings) {
                            fired = true
                            Feel.holdStart(view)
                            curSettings()
                        }
                        if (!c.pressed) break
                    }
                }
            }
            // Swipe left on the empty space at the bottom to open insights. Same watching-without-consuming as
            // above, but on the Final pass: a task row that takes the swipe (set aside) has marked it consumed
            // by then, so this only fires on space nothing else wanted.
            .pointerInput(Unit) {
                val trigger = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.y < size.height * 0.55f) return@awaitEachGesture
                    var dx = 0f
                    var dy = 0f
                    var taken = false
                    var fired = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Final)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        // Only a move that someone consumed means a row took this swipe. The down is
                        // already consumed by the clickable on this same page, so counting it made `taken`
                        // true before the finger moved and the gesture could never fire.
                        if (c.isConsumed && c.position != c.previousPosition) taken = true
                        dx += c.position.x - c.previousPosition.x
                        dy += c.position.y - c.previousPosition.y
                        if (!fired && !taken && -dx > trigger && abs(dy) < -dx * 0.5f && canOpenSettings) {
                            fired = true
                            Feel.holdStart(view)
                            curInsights()
                        }
                        if (!c.pressed) break
                    }
                }
            }
            // Swipe right on the empty space at the bottom to open habits: the mirror of insights, with the same
            // Final-pass rule. A row that takes the swipe (release) has consumed the move, so this stays quiet.
            .pointerInput(Unit) {
                val trigger = 72.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.y < size.height * 0.55f) return@awaitEachGesture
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
                        if (!fired && !taken && dx > trigger && abs(dy) < dx * 0.5f && canOpenSettings) {
                            fired = true
                            Feel.holdStart(view)
                            curHabits()
                        }
                        if (!c.pressed) break
                    }
                }
            }
            // Empty space is a tap target: touch the page and you can write.
            .clickable(remember { MutableInteractionSource() }, null) { focusDraft() }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight.value
            val topFrac by animateFloatAsState(if (imeVisible) 0.03f else 0.17f, tween(700, easing = Soft), label = "top")

            // No scrolling: the page only ever holds what fits, like attention does.
            val laterShown = if (laterOpen) later.take(4) else emptyList()
            val laterReserve = if (later.isNotEmpty() && !imeVisible) 72f + 44f + laterShown.size * 52f else 0f
            val avail = h - h * topFrac - 40f - laterReserve - rowCost(min(now.size, 5)) - 30f
            var used = 0f
            var visible = 0
            while (visible < now.size && visible < 6) {
                val c = rowCost(visible)
                if (visible >= 1 && used + c > avail * 0.92f) break
                used += c
                visible++
            }
            val shown = now.take(visible)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = false,
                contentPadding = PaddingValues(start = 28.dp, end = 28.dp, bottom = 40.dp),
            ) {
                // Dramatic breathing room at the top, with only the day, barely there.
                item(key = "top") {
                    Box(
                        Modifier
                            .fillParentMaxHeight(topFrac)
                            .fillMaxWidth()
                            .graphicsLayer { alpha = others },
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            val g = vm.goal
                            if (g != null) {
                                AnimatedVisibility(
                                    visible = !imeVisible,
                                    enter = fadeIn(tween(700)),
                                    exit = fadeOut(tween(300)),
                                ) {
                                    GoalLine(g, vm.logs, vm.done.size, all.size)
                                }
                            }
                            Text(
                                feelNote ?: LocalDate.now().dayOfWeek.getDisplayName(DateStyle.FULL, Locale.getDefault()),
                                color = p.ink.copy(alpha = .32f),
                                fontFamily = Type.serif(300, italic = true),
                                fontStyle = FontStyle.Italic,
                                fontSize = 16.sp,
                                modifier = Modifier
                                    .padding(bottom = 6.dp)
                                    // Long-press the weekday: sound off / on. A plain tap still opens the page for writing.
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = { focusDraft() },
                                            onLongPress = {
                                                Feel.setSound(!Feel.soundOn)
                                                if (Feel.soundOn) Feel.soundOnPreview()
                                                feelNote = if (Feel.soundOn) "sound on" else "sound off"
                                            },
                                        )
                                    },
                            )
                        }
                    }
                }

                items(shown, key = { it.id }) { t ->
                    ThoughtRow(
                        thought = t,
                        rank = now.indexOf(t),
                        nowMs = nowMs,
                        dim = if (shapingId != null && shapingId != t.id) others else 1f,
                        instant = vm.freshId == t.id,
                        onFocus = { vm.focus(t.id) },
                        onRelease = { vm.release(t.id) },
                        onAside = { vm.setAside(t.id) },
                        onShaping = { on -> shapingId = if (on) t.id else null },
                        onShape = { level, minutes ->
                            vm.shape(t.id, level, minutes)
                            if (minutes > 0 && Build.VERSION.SDK_INT >= 33 && !vm.notifAsked &&
                                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                vm.markNotifAsked()
                                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onEdit = { vm.edit(t.id, it) },
                        modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = placeSpec),
                    )
                }

                if (now.size > visible) {
                    item(key = "more") {
                        Text(
                            "${now.size - visible} more on your mind",
                            color = p.ink.copy(alpha = .26f),
                            fontFamily = Type.serif(300, italic = true),
                            fontStyle = FontStyle.Italic,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .animateItem(fadeInSpec = null, placementSpec = placeSpec)
                                .padding(start = 34.dp, top = 14.dp)
                                .graphicsLayer { alpha = others },
                        )
                    }
                }

                item(key = "draft") {
                    Draft(
                        rank = visible,
                        text = draft,
                        onText = { draft = it },
                        onSubmit = submit,
                        focusRequester = focus,
                        modifier = Modifier
                            .animateItem(fadeInSpec = null, placementSpec = placeSpec)
                            .graphicsLayer { alpha = others },
                    )
                }

                item(key = "hint") {
                    AnimatedVisibility(
                        visible = !imeVisible && shapingId == null,
                        enter = fadeIn(tween(1800, delayMillis = 1500)),
                        exit = fadeOut(tween(900)),
                    ) {
                        AnimatedContent(
                            targetState = hints[hintAt % hints.size],
                            transitionSpec = { fadeIn(tween(1200, delayMillis = 300)) togetherWith fadeOut(tween(900)) },
                            label = "hint",
                        ) { h ->
                            Text(
                                h,
                                color = p.ink.copy(alpha = .3f),
                                fontFamily = Type.serif(300, italic = true),
                                fontStyle = FontStyle.Italic,
                                fontSize = 15.sp,
                                modifier = Modifier.padding(start = 34.dp, top = 36.dp, end = 12.dp),
                            )
                        }
                    }
                }

                if (later.isNotEmpty() && !imeVisible) {
                    item(key = "later") {
                        LaterLabel(
                            count = later.size,
                            open = laterOpen,
                            onToggle = { laterOpen = !laterOpen },
                            modifier = Modifier
                                .animateItem(placementSpec = placeSpec)
                                .graphicsLayer { alpha = others },
                        )
                    }
                    items(laterShown, key = { it.id }) { t ->
                        ThoughtRow(
                            thought = t,
                            rank = -1,
                            nowMs = nowMs,
                            dim = if (shapingId != null) others else 1f,
                            instant = false,
                            onFocus = { vm.restore(t.id) },
                            onRelease = { vm.release(t.id) },
                            onAside = { },
                            onShaping = { },
                            onShape = { _, _ -> },
                            onEdit = { },
                            modifier = Modifier.animateItem(placementSpec = placeSpec),
                        )
                    }
                }
            }

            // Habits and insights each have a door of their own, one in each bottom corner. The swipe is a
            // shortcut, not the way in: a page you cannot find is a page that does not exist. As quiet as the
            // hint, so they read as part of the page.
            if (!imeVisible && shapingId == null) {
                Text(
                    "habits",
                    color = p.ink.copy(alpha = .26f),
                    fontFamily = Type.serif(300, italic = true),
                    fontStyle = FontStyle.Italic,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 24.dp, bottom = 18.dp)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            Feel.select(view, true)
                            curHabits()
                        },
                )
                Text(
                    "insights",
                    color = p.ink.copy(alpha = .26f),
                    fontFamily = Type.serif(300, italic = true),
                    fontStyle = FontStyle.Italic,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 18.dp)
                        .clickable(remember { MutableInteractionSource() }, null) {
                            Feel.select(view, true)
                            curInsights()
                        },
                )
            }
        }
    }
}

// =========================================================================================
// A single thought
// morphs with rank, dissolves on release, drifts away on set-aside,
// edits in place, and can be held and dragged to set weight and time.
// =========================================================================================

@Composable
private fun ThoughtRow(
    thought: Thought,
    rank: Int,
    nowMs: Long,
    dim: Float,
    instant: Boolean,
    onFocus: () -> Unit,
    onRelease: () -> Unit,
    onAside: () -> Unit,
    onShaping: (Boolean) -> Unit,
    onShape: (level: Int, minutes: Int) -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val isLater = rank < 0

    val textSize by animateFloatAsState(sizeFor(rank), settle, label = "size")
    val alpha by animateFloatAsState(alphaFor(rank), settle, label = "alpha")
    val gap by animateDpAsState(outerGapFor(rank), tween(800, easing = Soft), label = "gap")

    // Swipe state. Resets if the thought changes section so it never arrives invisible.
    //
    // 1.2.0 — a plain float, not an Animatable. Every drag event launched a coroutine that called snapTo(),
    // and snapTo() takes a mutex: the events queued, the row lagged behind the finger, and a fast flick
    // arrived out of order. A drag is an assignment now; only the release animates.
    var offsetX by remember(thought.later) { mutableFloatStateOf(0f) }
    val dissolve = remember(thought.later) { Animatable(0f) }
    var exitDir by remember(thought.later) { mutableIntStateOf(0) }
    var armed by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(1) }
    val threshold = with(density) { 96.dp.toPx() }
    val color by animateColorAsState(if (armed > 0) p.accent else p.ink, tween(300), label = "armed")

    // Shaping state: held, then dragged in two dimensions.
    var shaping by remember { mutableStateOf(false) }
    var stepIdx by remember { mutableIntStateOf(DEFAULT_STEP) }
    var level by remember { mutableIntStateOf(thought.level) }
    LaunchedEffect(thought.level) { level = thought.level }
    val weightAnim by animateFloatAsState(LEVEL_WEIGHTS[level].toFloat(), tween(500, easing = Soft), label = "weight")
    val weight = if (isLater) 340 else (weightAnim / 20f).roundToInt() * 20

    // Editing state: tap the first thought again.
    var editing by remember { mutableStateOf(false) }

    // Fade in on arrival (unless you just wrote it, then it simply stays where it is).
    val appear = remember { Animatable(if (instant) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            delay(max(rank, 0) * 90L)
            appear.animateTo(1f, tween(900, easing = Soft))
        }
    }

    // Timer.
    val running = thought.minutes > 0 && thought.startedAt > 0
    val totalMs = thought.minutes * 60_000L
    val remaining = if (running) (thought.startedAt + totalMs - nowMs).coerceAtLeast(0L) else 0L
    val finished = running && remaining == 0L
    val frac by animateFloatAsState(
        if (running) remaining.toFloat() / totalMs else 0f,
        tween(1000, easing = LinearEasing), label = "frac",
    )
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val startedFinished = remember { finished }
    LaunchedEffect(finished) {
        if (finished && !startedFinished) Feel.timerDone(view)
    }

    val curThought by rememberUpdatedState(thought)
    val curFocus by rememberUpdatedState(onFocus)
    val curRelease by rememberUpdatedState(onRelease)
    val curAside by rememberUpdatedState(onAside)
    val curShaping by rememberUpdatedState(onShaping)
    val curShape by rememberUpdatedState(onShape)
    val curEdit by rememberUpdatedState(onEdit)

    suspend fun leave(dir: Int) {
        exitDir = dir
        if (dir > 0) Feel.released(view) else Feel.aside(view)
        coroutineScope {
            launch { animate(offsetX, dir * widthPx * 0.22f, animationSpec = tween(750, easing = Soft)) { v, _ -> offsetX = v } }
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
                val drag = (abs(offsetX) / (threshold * 3f)).coerceIn(0f, 0.6f)
                val eff = max(drag, dissolve.value)
                translationX = offsetX
                translationY = dissolve.value * 14.dp.toPx() * (if (exitDir > 0) -1f else 1f)
                this.alpha = (1f - eff) * appear.value * dim
                if (Build.VERSION.SDK_INT >= 31 && eff > 0.002f) {
                    val r = eff * 26.dp.toPx()
                    renderEffect = BlurEffect(r, r, TileMode.Decal)
                }
            }
            // Tap: bring forward. Tap the first one again: edit.
            .pointerInput(thought.id, rank, editing) {
                if (editing) return@pointerInput
                detectTapGestures(onTap = { if (rank == 0) editing = true else { Feel.forward(view); curFocus() } })
            }
            // Swipe: right releases, left sets aside.
            .pointerInput(thought.id, editing) {
                if (editing) return@pointerInput
                var raw = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        raw += dx * 0.7f
                        val v = raw
                        offsetX = v
                        val a = when {
                            v > threshold -> 1
                            v < -threshold && rank >= 0 -> -1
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
                        scope.launch {
                            when {
                                v > threshold -> leave(+1)
                                v < -threshold && rank >= 0 -> leave(-1)
                                else -> {
                                    armed = 0
                                    animate(offsetX, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f)) { x, _ -> offsetX = x }
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        raw = 0f
                        scope.launch {
                            armed = 0
                            animate(offsetX, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f)) { x, _ -> offsetX = x }
                        }
                    },
                )
            }
            // Hold, then drag in the same motion: sideways = minutes, up/down = weight. Release starts the timer.
            .pointerInput(thought.id, editing) {
                if (editing || rank < 0) return@pointerInput
                var ax = 0f
                var ay = 0f
                var startStep = DEFAULT_STEP
                var startLevel = 2
                val stepPx = 30.dp.toPx()
                val levelPx = 42.dp.toPx()
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        ax = 0f
                        ay = 0f
                        val t = curThought
                        startStep = if (t.minutes > 0) {
                            STEPS.indexOfFirst { it >= t.minutes }.coerceAtLeast(1)
                        } else DEFAULT_STEP
                        startLevel = t.level
                        stepIdx = startStep
                        level = startLevel
                        shaping = true
                        curShaping(true)
                        Feel.holdStart(view)
                    },
                    onDrag = { change, delta ->
                        change.consume()
                        ax += delta.x
                        ay += delta.y
                        val s = (startStep + (ax / stepPx).roundToInt()).coerceIn(0, STEPS.lastIndex)
                        val l = (startLevel - (ay / levelPx).roundToInt()).coerceIn(0, LEVEL_WEIGHTS.lastIndex)
                        if (s != stepIdx) {
                            stepIdx = s
                            Feel.rulerStep(view, s)
                        }
                        if (l != level) {
                            level = l
                            Feel.weightStep(view, l)
                        }
                    },
                    onDragEnd = {
                        shaping = false
                        curShaping(false)
                        Feel.shaped(view)
                        curShape(level, STEPS[stepIdx])
                    },
                    onDragCancel = {
                        shaping = false
                        curShaping(false)
                        level = curThought.level
                    },
                )
            }
            .padding(vertical = 14.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                // The gutter: a quiet ordinal so floating thoughts still read as a list.
                Text(
                    if (isLater) "–" else "%02d".format(rank + 1),
                    color = p.ink.copy(alpha = if (isLater) .3f else 0.12f + alpha * 0.28f),
                    fontFamily = Type.serif(400),
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.width(34.dp).alignByBaseline(),
                )
                val fontSize = textSize.sp
                val lineHeight = (textSize * 1.18f).sp
                if (editing) {
                    var tf by remember { mutableStateOf(TextFieldValue(thought.text, TextRange(thought.text.length))) }
                    val fr = remember { FocusRequester() }
                    var gotFocus by remember { mutableStateOf(false) }
                    val commit = {
                        val t = tf.text.trim()
                        if (t.isNotEmpty() && t != thought.text) {
                            curEdit(t)
                            Feel.edited(view)
                        }
                        editing = false
                    }
                    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                    BackHandler { commit() }
                    BasicTextField(
                        value = tf,
                        onValueChange = { v ->
                            if ('\n' in v.text) {
                                tf = v.copy(text = v.text.replace("\n", ""))
                                commit()
                            } else {
                                tf = v
                            }
                        },
                        textStyle = TextStyle(
                            fontFamily = Type.serif(weight),
                            fontWeight = FontWeight(weight),
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            letterSpacing = (-0.005).em,
                            color = p.ink,
                        ),
                        cursorBrush = SolidColor(p.accent),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { commit() }),
                        modifier = Modifier
                            .weight(1f)
                            .alignByBaseline()
                            .focusRequester(fr)
                            .onFocusChanged { if (it.isFocused) gotFocus = true else if (gotFocus) commit() },
                    )
                } else {
                    Text(
                        thought.text,
                        color = color.copy(alpha = alpha),
                        fontFamily = Type.serif(weight, italic = isLater),
                        fontWeight = FontWeight(weight),
                        fontStyle = if (isLater) FontStyle.Italic else FontStyle.Normal,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        letterSpacing = (-0.005).em,
                        modifier = Modifier.weight(1f).alignByBaseline(),
                    )
                }
            }

            // Work your past self put on you: marked, so it is never mistaken for today's own.
            if (thought.carried) {
                Text(
                    "from past you",
                    color = p.accent.copy(alpha = .75f),
                    fontFamily = Type.serif(300, italic = true),
                    fontStyle = FontStyle.Italic,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 34.dp, top = 4.dp),
                )
            }

            // The canvas that appears while you hold.
            AnimatedVisibility(
                visible = shaping,
                enter = fadeIn(tween(350)) + expandVertically(spring(dampingRatio = 1f, stiffness = 200f)),
                exit = fadeOut(tween(300)) + shrinkVertically(spring(dampingRatio = 1f, stiffness = 260f)),
            ) {
                ShapeCanvas(stepIdx = stepIdx, level = level)
            }

            // Time remaining, quietly, above the line that is also the timer.
            AnimatedVisibility(
                visible = running && !shaping,
                enter = fadeIn(tween(500)),
                exit = fadeOut(tween(300)),
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                    Text(
                        clock(remaining),
                        color = p.accent.copy(alpha = if (finished) pulse else 0.9f),
                        fontFamily = Type.serif(400),
                        fontSize = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }

            // The divider. When a timer runs, an accent line drains along it.
            if (!isLater) {
                Spacer(
                    Modifier
                        .padding(top = 10.dp)
                        .fillMaxWidth()
                        .height(2.dp)
                        .drawBehind {
                            val hair = 1.dp.toPx()
                            drawRect(
                                p.ink.copy(alpha = 0.07f + 0.16f * alpha),
                                topLeft = Offset(0f, size.height - hair),
                                size = Size(size.width, hair),
                            )
                            if (running) {
                                val w = if (finished) size.width else size.width * frac
                                drawRect(
                                    p.accent.copy(alpha = if (finished) pulse else 1f),
                                    topLeft = Offset(0f, size.height - 2.dp.toPx()),
                                    size = Size(w, 2.dp.toPx()),
                                )
                            }
                        }
                )
            }
        }
    }
}

// =========================================================================================
// The canvas shown while holding: a ruler of minutes that slides under your finger,
// a big readout, and five dots on the right for weight.
// =========================================================================================

@Composable
private fun ShapeCanvas(stepIdx: Int, level: Int) {
    val p = LocalPalette.current
    val ruler by animateFloatAsState(stepIdx.toFloat(), spring(dampingRatio = 1f, stiffness = 380f), label = "ruler")
    val dots by animateFloatAsState(level.toFloat(), spring(dampingRatio = 1f, stiffness = 380f), label = "dots")

    Box(Modifier.fillMaxWidth().height(118.dp).padding(top = 14.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val step = 30.dp.toPx()
            val baseY = 40.dp.toPx()
            for (i in STEPS.indices) {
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
                        tick,
                        Offset(x, baseY),
                        Offset(x, baseY - (11f + 17f * near).dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            // Weight dots: top is bolder.
            for (l in LEVEL_WEIGHTS.indices) {
                val near = 1f - min(abs(l - dots), 1f)
                drawCircle(
                    lerp(p.ink.copy(alpha = 0.22f), p.accent, near),
                    (2.2f + 2.6f * near).dp.toPx(),
                    Offset(size.width - 6.dp.toPx(), 6.dp.toPx() + (LEVEL_WEIGHTS.lastIndex - l) * 16.dp.toPx()),
                )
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
            Row(verticalAlignment = Alignment.Bottom) {
                if (i == 0) {
                    Text(
                        "no timer", color = p.ink.copy(alpha = .5f),
                        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 26.sp,
                    )
                } else {
                    Text(
                        "${STEPS[i]}", color = p.ink,
                        fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 44.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        " min", color = p.ink.copy(alpha = .45f),
                        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 18.sp,
                        modifier = Modifier.padding(bottom = 7.dp),
                    )
                }
            }
        }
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
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "%02d".format(rank + 1),
                    color = p.ink.copy(alpha = 0.08f + alpha * 0.2f),
                    fontFamily = Type.serif(400),
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.width(34.dp).alignByBaseline(),
                )
                BasicTextField(
                    value = text,
                    onValueChange = { v -> if ('\n' in v) onSubmit(v.replace("\n", "")) else onText(v) },
                    maxLines = 4,
                    textStyle = TextStyle(
                        fontFamily = Type.serif(420),
                        fontWeight = FontWeight(420),
                        fontSize = size.sp,
                        lineHeight = (size * 1.18f).sp,
                        letterSpacing = (-0.005).em,
                        color = p.ink.copy(alpha = alpha),
                    ),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
                    modifier = Modifier
                        .weight(1f)
                        .alignByBaseline()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused },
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
            Spacer(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(p.ink.copy(alpha = 0.05f + 0.08f * alpha))
            )
        }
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
            .padding(top = 72.dp, start = 34.dp)
            .clickable(source, null, onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "later", color = p.ink.copy(alpha = .4f),
            fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 19.sp,
        )
        Spacer(Modifier.width(10.dp))
        AnimatedContent(
            targetState = count,
            transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(300)) },
            label = "laterCount",
        ) { n ->
            Text("$n", color = p.accent.copy(alpha = .8f), fontFamily = Type.serif(400), fontSize = 15.sp)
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


// =========================================================================================
// The goal line: start and end of the big goal, one mark per day. A mark grows with the share of that
// day's tasks that got done; today's mark moves as you work.
// =========================================================================================

@Composable
private fun GoalLine(goal: Goal, logs: List<DayLog>, done: Int, open: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val today = LocalDate.now().toEpochDay()
    val live by animateFloatAsState(Journey.share(done, open), tween(900, easing = Soft), label = "live")

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                goal.text,
                color = p.ink.copy(alpha = .34f),
                fontFamily = Type.serif(300, italic = true),
                fontStyle = FontStyle.Italic,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                "${Journey.dayNumber(goal, today)}/${goal.days}",
                color = p.ink.copy(alpha = .3f),
                fontFamily = Type.serif(400),
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Canvas(
            Modifier
                .padding(top = 10.dp, bottom = 14.dp)
                .fillMaxWidth()
                .height(24.dp)
        ) {
            val w = size.width
            val y = size.height / 2f
            drawLine(p.ink.copy(alpha = .14f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            val edge = 7.dp.toPx()
            drawLine(p.ink.copy(alpha = .35f), Offset(0f, y - edge), Offset(0f, y + edge), strokeWidth = 1.5.dp.toPx())
            drawLine(p.ink.copy(alpha = .35f), Offset(w, y - edge), Offset(w, y + edge), strokeWidth = 1.5.dp.toPx())

            for (log in logs) {
                if (log.day < goal.startDay || log.day >= goal.startDay + goal.days || log.day == today) continue
                val x = Journey.slot(goal, log.day) * w
                val r = Journey.share(log.done.size, log.missed.size)
                if (r <= 0f) {
                    drawCircle(p.ink.copy(alpha = .25f), 1.5.dp.toPx(), Offset(x, y))
                } else {
                    val h = (3f + 14f * r).dp.toPx()
                    drawLine(
                        p.accent.copy(alpha = 0.3f + 0.5f * r),
                        Offset(x, y - h / 2f), Offset(x, y + h / 2f),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
            }

            val tx = Journey.slot(goal, today) * w
            val th = (5f + 13f * live).dp.toPx()
            drawLine(
                p.accent,
                Offset(tx, y - th / 2f), Offset(tx, y + th / 2f),
                strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
            )
        }
    }
}
