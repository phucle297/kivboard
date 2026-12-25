package com.kivboard.android

import android.text.InputType
import android.view.inputmethod.EditorInfo

internal data class EditorPolicy(val compose: Boolean, val suggest: Boolean, val search: Boolean)

internal data class NumberPad(val signed: Boolean, val decimal: Boolean, val phone: Boolean = false)

internal fun numberPadFor(type: Int): NumberPad? {
    if (type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_PHONE) return NumberPad(false, false, phone = true)
    if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_NUMBER) return null
    return NumberPad(
        signed = type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0,
        decimal = type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0,
    )
}

// These stay beside the digits because the field needs them often.
internal fun numberPadQuickKeys(pad: NumberPad) = when {
    pad.phone -> "+*#"
    else -> (if (pad.signed) "-" else "") + (if (pad.decimal) "." else "")
}

internal val NUMBER_PAD_SYMBOLS = listOf("+-*/", "()=%", "#,.:")

internal fun canPaste(type: Int) = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT

internal fun canRecordClipboard(type: Int, options: Int): Boolean {
    if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT ||
        options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
    return when (type and InputType.TYPE_MASK_VARIATION) {
        InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> false
        else -> true
    }
}

private val emailHint = Regex("""\be[ -]?mail\b""", RegexOption.IGNORE_CASE)

internal fun isEmailField(type: Int, hint: CharSequence?): Boolean {
    if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
    return when (type and InputType.TYPE_MASK_VARIATION) {
        InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> true
        InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT ->
            hint != null && emailHint.containsMatchIn(hint)
        else -> false
    }
}

internal fun sentenceStart(before: CharSequence?): Boolean {
    val text = before?.trimEnd { it != '\n' && it.isWhitespace() } ?: return false
    if (text.isEmpty()) return true
    if (text.last() == '\n') return true
    // Without a space, the mark may sit inside an address or a number, such as abc.com or 3.5.
    return text.length < before.length && text.last() in ".!?"
}

internal fun editorPolicy(type: Int, options: Int): EditorPolicy {
    val variation = type and InputType.TYPE_MASK_VARIATION
    val actionSearch = options and EditorInfo.IME_MASK_ACTION == EditorInfo.IME_ACTION_SEARCH
    // Some live query fields disable suggestions and use Done instead of Search.
    val restricted = variation == InputType.TYPE_TEXT_VARIATION_FILTER ||
        variation == InputType.TYPE_TEXT_VARIATION_URI ||
        type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
    // Names and addresses need Vietnamese input, but not dictionary changes or learning.
    val proper = variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME ||
        variation == InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS
    val compose = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT && when (variation) {
        InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
        InputType.TYPE_TEXT_VARIATION_FILTER, InputType.TYPE_TEXT_VARIATION_URI,
        InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT, InputType.TYPE_TEXT_VARIATION_PERSON_NAME,
        InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS -> true
        else -> false
    }
    return EditorPolicy(
        compose,
        compose && !restricted && !proper && options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0,
        compose && (restricted || actionSearch),
    )
}

// A search widget can retire its connection between a selection update and
// restartInput, even twice during one replacement. A missing read can wait for
// the next connection, but never authorizes a replacement.
internal fun keepSearchWord(start: Int, end: Int, suffixMatches: Boolean?) =
    start == end && suffixMatches != false

internal fun matchesWordBeforeCursor(text: CharSequence, start: Int, end: Int, word: String) =
    start == end && start in word.length..text.length &&
        text.regionMatches(start - word.length, word, 0, word.length)

// Backspace after a space can reopen an unchanged Vietnamese syllable, too.
internal data class SpaceUndo(
    val old: String, val new: String, val keys: String, val ending: String = " ", var caret: Int = -1,
) {
    private var erasedNextWord = false

    fun afterEdit(next: String, key: Int): SpaceUndo? {
        if (old != new) return null
        erasedNextWord = next.isEmpty() && key == BACKSPACE
        return this
    }

    fun resumesOn(key: Int) = erasedNextWord && key.toChar().lowercaseChar() in "sfrxj"
}

internal fun spaceUndo(old: String, new: String, keys: String, vietnamese: Boolean): SpaceUndo? =
    if (vietnamese || old != new) SpaceUndo(old, new, keys) else null

// Punctuation that ends a word also applies autocorrect and text shortcuts.
internal fun endsWord(key: Int) = key.toChar() in ".,!?;:)"

// Only a changed word can be restored after punctuation. Otherwise Backspace
// deletes the mark, as usual.
internal fun endingUndo(old: String, new: String, keys: String, ending: String, vietnamese: Boolean): SpaceUndo? =
    if (ending == " ") spaceUndo(old, new, keys, vietnamese)
    else if (old != new) SpaceUndo(old, new, keys, ending) else null

// A visible letter can have several spellings (e.g. ư from w or uw).
// After a deletion, keep a transformed prefix only if it still renders exactly.
internal fun telexPrefix(previous: String, remaining: String, render: (String) -> String?): String {
    if (remaining.isEmpty()) return ""
    val prefix = previous.dropLast(1)
    return if (prefix.length >= remaining.length && render(prefix) == remaining) prefix else ""
}

internal fun literalKeys(previous: String, composing: String, key: Int): String {
    if (key == BACKSPACE) return if (previous == composing) previous.dropLast(1) else ""
    if (key !in 65..90 && key !in 97..122) return ""
    if (composing.isNotEmpty() && (previous.isEmpty() || previous.length >= 32)) return ""
    return previous + key.toChar()
}
