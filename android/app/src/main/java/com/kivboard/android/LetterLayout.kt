package com.kivboard.android

import android.content.SharedPreferences

internal const val LETTER_LAYOUT = "letter_layout"
internal const val LETTER_LAYOUT_MODE = "letter_layout_mode"
internal const val BY_LANGUAGE = "By language"
internal const val CUSTOM_LAYOUT = "Custom"
internal val qwertyRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

// Keep the physical rows of each staggered layout. Punctuation stays on
// KivBoard's existing punctuation keys and symbol pages.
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

// Letters span two units. Reserve at least one full key for each modifier
// and center shorter rows in the same grid, including Dvorak's 7/10/9 rows.
internal fun letterColumns(rows: List<String>) = maxOf(10, rows[0].length, rows[1].length, rows[2].length + 2)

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
