package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration

internal const val THEME = "keyboard_theme"

internal fun Context.keyboardTheme(preferences: SharedPreferences): KeyboardTheme {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return resolveTheme(preferences.getString(THEME, null), night == Configuration.UI_MODE_NIGHT_YES)
}

internal enum class KeyboardTheme(
    val surface: Int, val letter: Int, val action: Int, val enter: Int, val ink: Int, val ripple: Int,
) {
    DARK(0xFF1C232A.toInt(), 0xFF2B343F.toInt(), 0xFF3C4754.toInt(),
        0xFF355C4C.toInt(), -1, 0x66FFFFFF),
    LIGHT(0xFFE1E2E8.toInt(), -1, 0xFFF6F6F8.toInt(),
        -1, 0xFF121216.toInt(), 0x33000000),
}

internal fun resolveTheme(value: String?, night: Boolean) = when (value) {
    "dark" -> KeyboardTheme.DARK
    "system" -> if (night) KeyboardTheme.DARK else KeyboardTheme.LIGHT
    else -> KeyboardTheme.LIGHT
}
