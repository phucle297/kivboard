package com.kivboard.android

internal const val THEME = "keyboard_theme"

internal enum class KeyboardTheme(
    val surface: Int, val letter: Int, val action: Int, val enter: Int, val ink: Int, val ripple: Int,
) {
    DARK(0xFF1C232A.toInt(), 0xFF2B343F.toInt(), 0xFF3C4754.toInt(),
        0xFF355C4C.toInt(), -1, 0x66FFFFFF),
    LIGHT(0xFFE1E7EE.toInt(), -1, 0xFFCDD8E5.toInt(),
        0xFFA4E6CE.toInt(), 0xFF17212B.toInt(), 0x33000000),
}

internal fun resolveTheme(value: String?, night: Boolean) = when (value) {
    "light" -> KeyboardTheme.LIGHT
    "system" -> if (night) KeyboardTheme.DARK else KeyboardTheme.LIGHT
    else -> KeyboardTheme.DARK
}
