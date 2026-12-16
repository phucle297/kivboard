package com.kivboard.android

import java.text.BreakIterator

internal fun verticalCaret(text: String, caret: Int, delta: Int): Int? {
    if (caret !in 0..text.length || delta == 0) return null
    val lineStart = text.lastIndexOf('\n', caret - 1) + 1
    var targetStart = lineStart
    repeat(kotlin.math.abs(delta)) {
        val next = if (delta < 0) {
            if (targetStart == 0) null else text.lastIndexOf('\n', targetStart - 2) + 1
        } else {
            text.indexOf('\n', targetStart).takeIf { it >= 0 }?.plus(1)
        }
        if (next != null) targetStart = next
    }
    if (targetStart == lineStart) return null

    val characters = BreakIterator.getCharacterInstance()
    characters.setText(text.substring(lineStart, caret))
    var column = 0
    while (characters.next() != BreakIterator.DONE) column++
    val targetEnd = text.indexOf('\n', targetStart).takeIf { it >= 0 } ?: text.length
    characters.setText(text.substring(targetStart, targetEnd).removeSuffix("\r"))
    repeat(column) { if (characters.next() == BreakIterator.DONE) return targetStart + characters.last() }
    return targetStart + characters.current()
}
