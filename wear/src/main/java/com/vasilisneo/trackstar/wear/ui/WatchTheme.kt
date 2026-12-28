package com.vasilisneo.trackstar.wear.ui

// Mirrors the phone app's AppTheme palette (accent + background gradient). The phone sends the
// user's chosen theme so the watch matches whatever they picked. iOS: WatchTheme.swift.

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class WatchTheme(val raw: String, val accent: Color) {
    Midnight("midnight", Color(0xFF2E80FF)),
    Blue("blue", Color(0xFF2E80FF)),
    Green("green", Color(0xFF2EB852)),
    Orange("orange", Color(0xFFFF8C1A)),
    Red("red", Color(0xFFF24747)),
    Pink("pink", Color(0xFFF24D99)),
    Bronze("bronze", Color(0xFFD98436)),
    Silver("silver", Color(0xFFD1D6EB)),
    Gold("gold", Color(0xFFFFBE2E));

    /** Subtle top-tinted gradient fading to near-black — brighter on the watch than the phone so it
     *  reads on the small screen (the phone's midnight uses 0.12). */
    val background: Brush get() = Brush.verticalGradient(
        listOf(accent.copy(alpha = if (this == Midnight) 0.22f else 0.4f).compositeOver(Base), Base)
    )

    companion object {
        val Base = Color(0xFF0D0D17)
        fun of(raw: String) = entries.firstOrNull { it.raw == raw } ?: Midnight
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}
