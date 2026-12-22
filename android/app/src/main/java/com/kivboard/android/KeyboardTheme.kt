package com.kivboard.android

import kotlin.math.pow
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
    YELLOW(R.string.highlight_yellow, 0xFFFFCE25.toInt(), 0xFFFFDC59.toInt(), 0xFFFFE78A.toInt(), 0xFF635219.toInt()),
    GREEN(R.string.highlight_green, 0xFF15803D.toInt(), 0xFF86EFAC.toInt(), 0xFFBBF7D0.toInt(), 0xFF22543D.toInt()),
    GRAY(R.string.highlight_gray, 0xFF515D70.toInt(), 0xFFC0CBDB.toInt(), 0xFFCBD2DE.toInt(), 0xFF485363.toInt()),
}

internal fun Context.keyboardTheme(preferences: SharedPreferences): KeyboardTheme {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return resolveTheme(preferences.getString(THEME, null), night == Configuration.UI_MODE_NIGHT_YES,
        preferences.getString(HIGHLIGHT, null))
}

internal const val CUSTOM_COLORS = "custom_highlights"

internal fun parseHex(value: String?): Int? {
    val hex = value?.trim()?.removePrefix("#") ?: return null
    if (hex.length != 6 || hex.any { it.digitToIntOrNull(16) == null }) return null
    return hex.toInt(16) or -0x1000000
}

internal fun colorHex(rgb: Int) = "#%06X".format(java.util.Locale.ROOT, rgb and 0xffffff)

internal fun savedColors(value: String?) = value.orEmpty().split(',').mapNotNull(::parseHex).distinct().take(5)

internal fun contrastInk(color: Int): Int {
    fun linear(shift: Int): Double {
        val c = ((color ushr shift) and 255) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val luminance = 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    return if (luminance > 0.179) -0x1000000 else -1
}

private fun mix(color: Int, base: Int, percent: Int): Int {
    fun channel(shift: Int): Int {
        val a = (color ushr shift) and 255
        val b = (base ushr shift) and 255
        return ((a * percent + b * (100 - percent)) / 100) shl shift
    }
    return -0x1000000 or channel(16) or channel(8) or channel(0)
}

internal data class KeyboardTheme(val dark: Boolean, val highlight: Highlight = Highlight.BLUE, val custom: Int? = null) {
    val surface = if (dark) 0xFF1C232A.toInt() else 0xFFE1E2E8.toInt()
    val letter = if (dark) 0xFF2B343F.toInt() else -1
    val action = if (dark) 0xFF3C4754.toInt() else 0xFFF6F6F8.toInt()
    val ink = if (dark) -1 else 0xFF121216.toInt()
    val ripple = if (dark) 0x66FFFFFF else 0x33000000
    val accent = custom ?: if (dark) highlight.bright else highlight.strong
    val onAccent = contrastInk(accent)
    val fill = custom?.let { mix(it, letter, 32) } ?: if (dark) highlight.darkFill else highlight.lightFill
    val accentText = if (contrastInk(accent) == contrastInk(surface)) mix(accent, ink, 65) else accent

    // Keep the key area independent of the toolbar and settings surfaces.
    val modifier = if (dark) action else letter
    val doneFill = if (dark) fill else 0xFFBEC2C5.toInt()
    val doneInk = if (dark) ink else 0xFF51565C.toInt()
    fun keyBackgroundColors() = if (dark) intArrayOf(surface, surface) else
        intArrayOf(0xFFD5D8DD.toInt(), 0xFFDFE2E7.toInt(), 0xFFE0E3E8.toInt())
}

internal fun resolveTheme(value: String?, night: Boolean, color: String? = null) = KeyboardTheme(
    dark = value == "dark" || (value == "system" && night),
    highlight = Highlight.entries.firstOrNull { it.name == color } ?: Highlight.BLUE,
    custom = parseHex(color),
)
