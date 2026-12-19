@file:OptIn(ExperimentalTextApi::class)

package com.tally.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.tally.app.R

@Immutable
class Palette(val paper: Color, val ink: Color, val signal: Color, val mute: Color)

private val LightPalette = Palette(
    paper = Color(0xFFEFEFEF),
    ink = Color(0xFF000000),
    signal = Color(0xFF2B3BFF),
    mute = Color(0xFF8A8A8A),
)
private val DarkPalette = Palette(
    paper = Color(0xFF000000),
    ink = Color(0xFFEFEFEF),
    signal = Color(0xFF6B78FF),
    mute = Color(0xFF7A7A7A),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

object Type {
    /** Extra-condensed black: the masthead and the Add block. */
    val Condensed = FontFamily(
        Font(
            R.font.archivo, FontWeight.Black,
            variationSettings = FontVariation.Settings(FontVariation.weight(900), FontVariation.width(62f)),
        )
    )

    /** Regular-width bold: small functional text. */
    val Grotesk = FontFamily(
        Font(
            R.font.archivo, FontWeight.Bold,
            variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.width(100f)),
        )
    )

    /** Instrument Serif: every word the user actually reads. */
    val Serif = FontFamily(
        Font(R.font.instrument_serif, FontWeight.Normal, FontStyle.Normal),
        Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
    )
}

@Composable
fun TallyTheme(content: @Composable () -> Unit) {
    val p = if (isSystemInDarkTheme()) DarkPalette else LightPalette
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = p.signal,
            backgroundColor = p.signal.copy(alpha = 0.3f),
        ),
        content = content,
    )
}
