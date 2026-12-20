package com.still.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.still.app.Feel
import com.still.app.Notifier
import com.still.app.NudgeConfig
import com.still.app.Nudges
import com.still.app.Settings
import com.still.app.ThoughtViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val THEMES = arrayOf("system", "light", "dark")
private const val TIME_STEP = 30

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun needsNotificationPermission(ctx: Context) =
    Build.VERSION.SDK_INT >= 33 &&
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/**
 * Slides up over today. Same few rules as everywhere else: words, no boxes. Tap a value to change it, or
 * slide a finger across it and feel the dial.
 */
@Composable
fun SettingsSheet(vm: ThoughtViewModel, onClose: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val askIfNeeded = { if (needsNotificationPermission(ctx)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    // The "change goal" row asks twice; it forgets after a few seconds.
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) {
        if (sure) {
            delay(3500)
            sure = false
        }
    }

    BackHandler { onClose() }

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
            // Swallow touches so the page underneath never hears them.
            .pointerInput(Unit) { detectHorizontalDragGestures { _, _ -> } }
            .clickable(remember { MutableInteractionSource() }, null) { }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            // A handle: drag it down, or tap it, to go back to today.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pointerInput(Unit) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dy = 0f },
                            onVerticalDrag = { _, d ->
                                dy += d
                                if (dy > 60.dp.toPx()) {
                                    dy = Float.NEGATIVE_INFINITY
                                    onClose()
                                }
                            },
                        )
                    }
                    .clickable(remember { MutableInteractionSource() }, null) { onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Spacer(
                    Modifier.width(36.dp).height(3.dp)
                        .drawBehind { drawRect(p.ink.copy(alpha = .18f), size = Size(size.width, size.height)) }
                )
            }

            Spacer(Modifier.height(24.dp))

            Section("look")
            Item("theme", THEMES[Settings.theme], onStep = { Settings.updateTheme(Settings.theme + it) }) {
                Settings.updateTheme(Settings.theme + 1)
            }

            Section("feel")
            Item("sound", onOff(Feel.soundOn)) {
                Feel.setSound(!Feel.soundOn)
                if (Feel.soundOn) Feel.select(view, true)
            }
            Item("haptics", onOff(Feel.hapticsOn)) {
                Feel.setHaptics(!Feel.hapticsOn)
                if (Feel.hapticsOn) Feel.select(view, true)
            }

            Section("nudges")
            Item("nudges", onOff(Settings.nudges), note = "short, direct checks on your day") {
                val on = !Settings.nudges
                Settings.updateNudges(on)
                Feel.select(view, on)
                if (on) askIfNeeded()
            }
            val live = Settings.nudges
            Item(
                "per day", "${Settings.nudgeCount}", dim = !live,
                onStep = { d ->
                    val i = Nudges.COUNTS.indexOfFirst { it >= Settings.nudgeCount }.coerceAtLeast(0)
                    Settings.updateNudgeCount(Nudges.COUNTS[(i + d).coerceIn(0, Nudges.COUNTS.lastIndex)])
                },
            ) {
                val i = Nudges.COUNTS.indexOfFirst { it >= Settings.nudgeCount }.coerceAtLeast(0)
                Settings.updateNudgeCount(Nudges.COUNTS[(i + 1) % Nudges.COUNTS.size])
                Feel.dial(view)
            }
            Item(
                "from", clock(Settings.nudgeFrom), dim = !live,
                onStep = { Settings.updateNudgeFrom(Settings.nudgeFrom + it * TIME_STEP) },
            ) {
                Settings.updateNudgeFrom(Settings.nudgeFrom + TIME_STEP)
                Feel.dial(view)
            }
            Item(
                "until", clock(Settings.nudgeTo), dim = !live,
                onStep = { Settings.updateNudgeTo(Settings.nudgeTo + it * TIME_STEP) },
            ) {
                Settings.updateNudgeTo(Settings.nudgeTo + TIME_STEP)
                Feel.dial(view)
            }
            Item("try one", "now", dim = !live) {
                Feel.select(view, true)
                askIfNeeded()
                Notifier.checkin(ctx, force = true)
            }

            Section("goal")
            Item(
                "change goal",
                if (sure) "tap again" else vm.goal?.let { "${it.days} days" } ?: "",
                note = vm.goal?.text,
            ) {
                if (sure) {
                    Feel.begin(view)
                    vm.resetGoal()
                    onClose()
                } else {
                    sure = true
                    Feel.select(view, true)
                }
            }

            Spacer(Modifier.height(36.dp))
            Text(
                "close",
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

private fun onOff(b: Boolean) = if (b) "on" else "off"

@Composable
private fun Section(name: String) {
    val p = LocalPalette.current
    Text(
        name,
        color = p.ink.copy(alpha = .3f),
        fontFamily = Type.serif(300, italic = true),
        fontStyle = FontStyle.Italic,
        fontSize = 14.sp,
        modifier = Modifier.padding(top = 28.dp, bottom = 4.dp),
    )
}

/**
 * One line: label left, value right. Tap acts. If [onStep] is given, sliding a finger across the row turns
 * it like a dial: right is more, and each detent clicks.
 */
@Composable
private fun Item(
    label: String,
    value: String,
    dim: Boolean = false,
    note: String? = null,
    onStep: ((Int) -> Unit)? = null,
    onTap: () -> Unit,
) {
    val p = LocalPalette.current
    val view = LocalView.current
    val curStep by rememberUpdatedState(onStep)
    val a = if (dim) 0.28f else 1f

    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = a }
            .clickable(remember { MutableInteractionSource() }, null, enabled = !dim) { onTap() }
            .then(
                if (onStep == null || dim) Modifier else Modifier.pointerInput(Unit) {
                    var acc = 0f
                    val stepPx = 26.dp.toPx()
                    detectHorizontalDragGestures(onDragStart = { acc = 0f }) { change, dx ->
                        change.consume()
                        acc += dx
                        val n = (acc / stepPx).toInt()
                        if (n != 0) {
                            acc -= n * stepPx
                            repeat(kotlin.math.abs(n)) { curStep?.invoke(if (n > 0) 1 else -1) }
                            Feel.dial(view)
                        }
                    }
                }
            )
            .padding(vertical = 13.dp),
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
                color = p.accent,
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic,
                fontSize = 20.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        if (note != null) {
            Text(
                note,
                color = p.ink.copy(alpha = .32f),
                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic,
                fontSize = 14.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
