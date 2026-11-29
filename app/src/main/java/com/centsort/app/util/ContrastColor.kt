package com.centsort.app.util

import androidx.compose.ui.graphics.Color

/**
 * Returns black or white icon tint with best contrast against [background].
 * Uses WCAG-style luminance threshold.
 */
fun contrastIconColor(background: Color): Color {
    val luminance = 0.2126f * background.red +
        0.7152f * background.green +
        0.0722f * background.blue
    return if (luminance > 0.4f) Color.Black else Color.White
}
