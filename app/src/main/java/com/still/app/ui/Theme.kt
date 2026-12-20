package com.still.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import android.app.Activity
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.still.app.Settings
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontWeight
import com.still.app.R

/** [dense] is what the page drifts toward when there's a lot on your mind. */
@Immutable
/** [warm] and [ember] are what the page and its glow drift toward as the day fills up. */
class Palette(val paper: Color, val dense: Color, val ink: Color, val accent: Color, val warm: Color, val ember: Color)

private val LightPalette = Palette(
    paper = Color(0xFFF7F8FA),
    dense = Color(0xFFE9EBF0),
    ink = Color(0xFF14161B),
    accent = Color(0xFF6F80FF),
    warm = Color(0xFFF6D3BA),
    ember = Color(0xFFFF7A3D),
)
internal val DarkPalette = Palette(
    paper = Color(0xFF07080A),
    dense = Color(0xFF15171C),
    ink = Color(0xFFE8EAEE),
    accent = Color(0xFF8E9CFF),
    warm = Color(0xFF2E1409),
    ember = Color(0xFFFF8A4C),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** Whether the page is dark right now, after the person's choice in settings. */
val LocalDark = staticCompositionLocalOf { false }

/** Every movement in the app eases out slowly, like settling. */
val Soft = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Fraunces, variable. SOFT rounds the corners, WONK is off so nothing gets quirky.
 * Weights are cached so dragging through temperatures never builds a typeface twice.
 */
object Type {
    private val cache = HashMap<Int, FontFamily>()

    // 1.2.0 — variable-font settings are still an experimental text API in Compose 1.7; the Fraunces drop
    // needs them (SOFT/WONK/opsz), and without the opt-in this file does not compile.
    @OptIn(ExperimentalTextApi::class)
    fun serif(weight: Int, italic: Boolean = false): FontFamily =
        cache.getOrPut(weight * 2 + if (italic) 1 else 0) {
            val settings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("SOFT", 100f),
                FontVariation.Setting("WONK", 0f),
                FontVariation.Setting("opsz", 36f),
            )
            FontFamily(
                Font(
                    resId = if (italic) R.font.fraunces_italic else R.font.fraunces,
                    weight = FontWeight(weight),
                    style = if (italic) FontStyle.Italic else FontStyle.Normal,
                    variationSettings = settings,
                )
            )
        }
}

@Composable
fun StillTheme(content: @Composable () -> Unit) {
    val dark = when (Settings.theme) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val p = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalDark provides dark,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = p.accent,
            backgroundColor = p.accent.copy(alpha = 0.25f),
        ),
        content = content,
    )
}

/** Status and navigation bar icons that stay readable on whatever the page is right now. */
@Composable
fun SystemBars(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(window, view)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
    }
}
