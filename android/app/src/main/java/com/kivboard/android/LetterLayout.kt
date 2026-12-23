package com.kivboard.android

import android.content.SharedPreferences

internal const val LETTER_LAYOUT = "letter_layout"
internal const val LETTER_LAYOUT_MODE = "letter_layout_mode"
internal const val BY_LANGUAGE = "By language"
internal const val CUSTOM_LAYOUT = "Custom"
internal val qwertyRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

// Store only the 26 letters for preferences, touch profiles and symbol slots.
internal val letterPresets by lazy {
    mapOf(
        "QWERTY" to qwertyRows,
        "Dvorak" to listOf("pyfgcrl", "aoeuidhtns", "qjkxbmwvz"),
        "Colemak" to listOf("qwfpgjluy", "arstdhneio", "zxcvbkm"),
        "Colemak-DH" to listOf("qwfpbjluy", "arstgmneio", "xcdvzkh"),
        "Canary" to listOf("wlypkzxou", "crstbfneia", "jvdgqmh"),
        "Workman" to listOf("qdrwbjfup", "ashtgyneoi", "zxmcvkl"),
        "AZERTY" to KeyboardLanguage.FR.layout,
        "QWERTZ" to KeyboardLanguage.DE.layout,
    )
}

internal fun SharedPreferences.layoutMode(): String {
    val mode = getString(LETTER_LAYOUT_MODE, null)
    return when {
        mode != null && mode in letterPresets -> mode
        (mode == CUSTOM_LAYOUT || mode == null) && parseLetterRows(getString(LETTER_LAYOUT, null)) != null -> CUSTOM_LAYOUT
        else -> BY_LANGUAGE
    }
}

internal fun SharedPreferences.letterRows(language: KeyboardLanguage): List<String> = when (val mode = getString(LETTER_LAYOUT_MODE, null)) {
    CUSTOM_LAYOUT -> parseLetterRows(getString(LETTER_LAYOUT, null)) ?: language.layout
    null -> if (language.hasDictionary) parseLetterRows(getString(LETTER_LAYOUT, null)) ?: language.layout else language.layout
    else -> letterPresets[mode] ?: language.layout
}

// Shared by the IME and the picker. All rows use QWERTY's ten-column pitch.
internal class MobileLayout(letters: List<String>) {
    val dvorak = letters == letterPresets.getValue("Dvorak")
    val rows = when {
        dvorak -> listOf("',." + letters[0], letters[1], letters[2].drop(1).dropLast(1))
        letters[0].length == 9 -> listOf(letters[0] + ";", letters[1], letters[2])
        else -> letters
    }
    val besideSpace = if (dvorak) "qz" else ""
}

internal fun shiftedMark(ch: Char): Char? = when (ch) {
    '\'' -> '"'
    ',' -> '<'
    '.' -> '>'
    ';' -> ':'
    else -> null
}

// Reuse the same 26 buttons on 123 and #+=, with ten slots across the top.
internal fun symbolSlotRows(rows: List<String>): List<String> {
    val letters = rows.joinToString("")
    return listOf(letters.take(10), letters.substring(10, 19), letters.drop(19))
}

internal fun parseLetterRows(encoded: String?): List<String>? {
    val rows = encoded?.split('\n') ?: return null
    return rows.takeIf {
        it.map(String::length) == qwertyRows.map(String::length) &&
            it.joinToString("").toSet() == ('a'..'z').toSet()
    }
}
