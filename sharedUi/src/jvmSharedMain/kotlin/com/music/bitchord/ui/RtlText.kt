package com.music.bitchord.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/**
 * Apple's display styles carry negative letterSpacing, tuned for SF Pro Display.
 * Arabic is drawn in a fallback face where negative tracking breaks width
 * measurement and drops the last letter onto a line of its own, so drop the
 * tracking in RTL only. The LTR style is returned untouched, so the English
 * interface keeps exactly the look it had.
 *
 *     style = MaterialTheme.typography.displayLarge.forRtlScript()
 */
@Composable
@ReadOnlyComposable
fun TextStyle.forRtlScript(): TextStyle =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
        copy(letterSpacing = 0.sp)
    } else {
        this
    }
