package com.still.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.still.app.R

/** [dense] is what the page drifts toward when there's a lot on your mind. */
@Immutable
class Palette(val paper: Color, val dense: Color, val ink: Color, val accent: Color)

private val LightPalette = Palette(
    paper = Color(0xFFF7F8FA),
    dense = Color(0xFFE9EBF0),
    ink = Color(0xFF14161B),
    accent = Color(0xFF6F80FF),
)
private val DarkPalette = Palette(
    paper = Color(0xFF07080A),
    dense = Color(0xFF15171C),
    ink = Color(0xFFE8EAEE),
    accent = Color(0xFF8E9CFF),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** Every movement in the app eases out slowly, like settling. */
val Soft = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

object Type {
    val Serif = FontFamily(
        Font(R.font.instrument_serif, FontWeight.Normal, FontStyle.Normal),
        Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
    )
}

@Composable
fun StillTheme(content: @Composable () -> Unit) {
    val p = if (isSystemInDarkTheme()) DarkPalette else LightPalette
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = p.accent,
            backgroundColor = p.accent.copy(alpha = 0.25f),
        ),
        content = content,
    )
}
