package com.kivboard.android

internal const val THEME = "keyboard_theme"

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
