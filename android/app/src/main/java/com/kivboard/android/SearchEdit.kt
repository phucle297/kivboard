package com.kivboard.android

import android.os.Build
import android.view.inputmethod.InputConnection

// An unavailable read can occur between restartInput and a fresh connection.
// It must never authorize deleting text. An actual mismatch ends ownership.
internal enum class SearchEdit { WRITTEN, UNAVAILABLE, CHANGED, FAILED }

internal fun InputConnection.matchesSuffix(word: String): Boolean? {
    if (Build.VERSION.SDK_INT >= 31) {
        getSurroundingText(word.length, 0, 0)?.let {
            return matchesWordBeforeCursor(it.text, it.selectionStart, it.selectionEnd, word)
        }
    }
    if (!getSelectedText(0).isNullOrEmpty()) return false
    return getTextBeforeCursor(word.length, 0)?.endsWith(word)
}

// Some editors reject replaceText even though they implement the older
// batch APIs. Re-read the actual prefix before attempting that fallback.
internal fun InputConnection.writeSearchWord(old: String, next: String): SearchEdit {
    val shared = old.commonPrefixWith(next).length
    val inserted = next.substring(shared)
    if (shared == old.length) {
        return if (inserted.isEmpty() || commitText(inserted, 1)) SearchEdit.WRITTEN else SearchEdit.FAILED
    }
    val removed = old.substring(shared)
    if (Build.VERSION.SDK_INT >= 34) {
        val context = getSurroundingText(old.length, 0, 0)
        if (context != null && context.offset >= 0) {
            if (!matchesWordBeforeCursor(context.text, context.selectionStart, context.selectionEnd, old))
                return SearchEdit.CHANGED
            val end = context.offset + context.selectionStart
            if (replaceText(end - removed.length, end, inserted, 1, null)) return SearchEdit.WRITTEN
        }
    }
    beginBatchEdit()
    return try {
        when (matchesSuffix(old)) {
            null -> SearchEdit.UNAVAILABLE
            false -> SearchEdit.CHANGED
            true -> when {
                !deleteSurroundingText(removed.length, 0) -> SearchEdit.FAILED
                inserted.isEmpty() || commitText(inserted, 1) -> SearchEdit.WRITTEN
                else -> {
                    commitText(removed, 1)
                    SearchEdit.FAILED
                }
            }
        }
    } finally {
        endBatchEdit()
    }
}
