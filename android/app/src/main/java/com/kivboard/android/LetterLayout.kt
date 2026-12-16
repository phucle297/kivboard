package com.kivboard.android

import android.content.SharedPreferences

internal const val LETTER_LAYOUT = "letter_layout"
internal const val LETTER_LAYOUT_MODE = "letter_layout_mode"
internal val qwertyRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
internal val letterPresets by lazy {
    mapOf("QWERTY" to qwertyRows, "AZERTY" to KeyboardLanguage.FR.layout, "QWERTZ" to KeyboardLanguage.DE.layout)
}

internal fun SharedPreferences.letterRows(language: KeyboardLanguage): List<String> = when (val mode = getString(LETTER_LAYOUT_MODE, null)) {
    "Custom" -> parseLetterRows(getString(LETTER_LAYOUT, null)) ?: language.layout
    null -> if (language.hasDictionary) parseLetterRows(getString(LETTER_LAYOUT, null)) ?: language.layout else language.layout
    else -> letterPresets[mode] ?: language.layout
}

internal fun parseLetterRows(encoded: String?): List<String>? {
    val rows = encoded?.split('\n') ?: return null
    return rows.takeIf {
        it.map(String::length) == qwertyRows.map(String::length) &&
            it.joinToString("").toSet() == ('a'..'z').toSet()
    }
}
