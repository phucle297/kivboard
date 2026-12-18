package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration

internal const val THEME = "keyboard_theme"

internal const val HIGHLIGHT = "keyboard_highlight"

internal enum class Highlight(val label: Int, val strong: Int, val bright: Int, val lightFill: Int, val darkFill: Int) {
    BLUE(R.string.highlight_blue, 0xFF175DC7.toInt(), 0xFF9CC5FF.toInt(), 0xFFC7DFFF.toInt(), 0xFF30547C.toInt()),
    PURPLE(R.string.highlight_purple, 0xFF7042BD.toInt(), 0xFFD0B4FF.toInt(), 0xFFE4D5FF.toInt(), 0xFF543C78.toInt()),
    PINK(R.string.highlight_pink, 0xFFAE2769.toInt(), 0xFFFFABD4.toInt(), 0xFFFFD1E7.toInt(), 0xFF743554.toInt()),
    ORANGE(R.string.highlight_orange, 0xFFAF480D.toInt(), 0xFFFFB883.toInt(), 0xFFFFD9BD.toInt(), 0xFF744323.toInt()),
    GRAY(R.string.highlight_gray, 0xFF515D70.toInt(), 0xFFC0CBDB.toInt(), 0xFFCBD2DE.toInt(), 0xFF485363.toInt()),
}

internal fun Context.keyboardTheme(preferences: SharedPreferences): KeyboardTheme {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return resolveTheme(preferences.getString(THEME, null), night == Configuration.UI_MODE_NIGHT_YES,
        preferences.getString(HIGHLIGHT, null))
}

internal data class KeyboardTheme(val dark: Boolean, val highlight: Highlight = Highlight.BLUE) {
    val surface = if (dark) 0xFF1C232A.toInt() else 0xFFE1E2E8.toInt()
    val letter = if (dark) 0xFF2B343F.toInt() else -1
    val action = if (dark) 0xFF3C4754.toInt() else 0xFFF6F6F8.toInt()
    val ink = if (dark) -1 else 0xFF121216.toInt()
    val ripple = if (dark) 0x66FFFFFF else 0x33000000
    val accent = if (dark) highlight.bright else highlight.strong
    val onAccent = if (dark) 0xFF121216.toInt() else -1
    val fill = if (dark) highlight.darkFill else highlight.lightFill
}

internal fun resolveTheme(value: String?, night: Boolean, color: String? = null) = KeyboardTheme(
    dark = value == "dark" || (value == "system" && night),
    highlight = Highlight.entries.firstOrNull { it.name == color } ?: Highlight.BLUE,
)
