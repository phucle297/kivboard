package com.kivboard.android

internal const val LETTER_LAYOUT = "letter_layout"
internal val qwertyRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

internal fun parseLetterRows(encoded: String?): List<String>? {
    val rows = encoded?.split('\n') ?: return null
    return rows.takeIf {
        it.map(String::length) == qwertyRows.map(String::length) &&
            it.joinToString("").toSet() == ('a'..'z').toSet()
    }
}
