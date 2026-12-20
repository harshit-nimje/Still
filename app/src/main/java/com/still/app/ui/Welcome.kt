package com.still.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.still.app.DayLog
import com.still.app.Feel
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * The morning page. What the last day got done, what it left behind, and a choice: bring any of that back
 * today, or start clean. Brought-back tasks come marked, so you remember who asked for them.
 */
@Composable
fun Welcome(log: DayLog, onBegin: (carry: List<String>) -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val chosen = remember(log) { mutableStateListOf<Int>() }
    val today = remember { LocalDate.now().toEpochDay() }
    val label = if (today - log.day == 1L) "Yesterday" else "Last time"
    val n = log.missed.size

    // The morning page opens with its own sound, after the crossfade has mostly settled.
    LaunchedEffect(log) {
        delay(500)
        Feel.morning()
    }

    val statement = when (n) {
        0 -> "Nothing left behind. A clean page."
        1 -> "One task was left unfinished. Past you set it. Bring it back only if you can carry it."
        else -> "$n tasks were left unfinished. Past you set them. Bring back only what you can carry."
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(p.paper)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(p.accent.copy(alpha = 0.07f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.28f),
                        radius = size.width * 0.9f,
                    )
                )
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
        ) {
            Spacer(Modifier.height(88.dp))
            Reveal(200) {
                Text(
                    label, color = p.ink.copy(alpha = .32f),
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 16.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            Reveal(700) {
                if (log.done.isEmpty()) {
                    Text(
                        "A quiet day.", color = p.ink,
                        fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 44.sp,
                        letterSpacing = (-0.005).em,
                    )
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${log.done.size}", color = p.ink,
                            fontFamily = Type.serif(300), fontWeight = FontWeight(300), fontSize = 64.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            " done", color = p.ink.copy(alpha = .45f),
                            fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 24.sp,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                }
            }

            if (log.done.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Reveal(1100) {
                    Column {
                        log.done.take(4).forEach {
                            Text(
                                it, color = p.ink.copy(alpha = .38f),
                                fontFamily = Type.serif(350), fontWeight = FontWeight(350), fontSize = 17.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 3.dp),
                            )
                        }
                        if (log.done.size > 4) {
                            Text(
                                "and ${log.done.size - 4} more", color = p.ink.copy(alpha = .26f),
                                fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 15.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(56.dp))
            Reveal(1800) {
                Text(
                    statement, color = p.ink.copy(alpha = .6f),
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic,
                    fontSize = 19.sp, lineHeight = 27.sp,
                )
            }

            if (n > 0) {
                Spacer(Modifier.height(22.dp))
                log.missed.forEachIndexed { i, text ->
                    Reveal(2400L + i * 180L) {
                        MissedRow(text, i in chosen) {
                            if (i in chosen) chosen.remove(i) else chosen.add(i)
                            Feel.select(view, i in chosen)
                        }
                    }
                }
            }

            Spacer(Modifier.height(40.dp))
            Reveal(2600L + n.coerceAtMost(8) * 180L) {
                Text(
                    if (chosen.isEmpty()) "begin fresh" else "begin with ${chosen.size} carried",
                    color = p.accent,
                    fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 24.sp,
                    modifier = Modifier
                        .clickable(remember { MutableInteractionSource() }, null) {
                            Feel.begin(view)
                            onBegin(chosen.sorted().map { log.missed[it] })
                        }
                        .padding(vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun MissedRow(text: String, selected: Boolean, onToggle: () -> Unit) {
    val p = LocalPalette.current
    val color by animateColorAsState(if (selected) p.accent else p.ink.copy(alpha = .5f), tween(400), label = "missed")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onToggle)
            .padding(vertical = 10.dp),
    ) {
        Text(
            if (selected) "+" else "·",
            color = color.copy(alpha = if (selected) 1f else .6f),
            fontFamily = Type.serif(400), fontSize = 22.sp,
            modifier = Modifier.width(34.dp).alignByBaseline(),
        )
        Text(
            text, color = color,
            fontFamily = Type.serif(if (selected) 480 else 330),
            fontWeight = FontWeight(if (selected) 480 else 330),
            fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.005).em,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
    }
}
