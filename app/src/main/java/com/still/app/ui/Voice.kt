package com.still.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The app's one way of saying something small: a faint italic line, and a heading for a group of them.
 *
 * Four pages used to carry their own copy of these two, which is how the sheet ended up with a 28dp heading
 * and the pages a 36dp one. [top] is the only thing that legitimately differs, so it is the only parameter.
 */

@Composable
internal fun SectionLabel(name: String, top: Int = 36) {
    val p = LocalPalette.current
    Text(
        name,
        color = p.ink.copy(alpha = .3f),
        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 14.sp,
        modifier = Modifier.padding(top = top.dp, bottom = 4.dp),
    )
}

@Composable
internal fun Quiet(text: String, top: Int = 8) {
    val p = LocalPalette.current
    Text(
        text,
        color = p.ink.copy(alpha = .3f),
        fontFamily = Type.serif(300, italic = true), fontStyle = FontStyle.Italic, fontSize = 15.sp,
        modifier = Modifier.padding(top = top.dp),
    )
}
