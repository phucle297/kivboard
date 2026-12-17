package com.kivboard.android

import android.text.InputType
import android.view.inputmethod.EditorInfo

internal data class EditorPolicy(val compose: Boolean, val suggest: Boolean, val search: Boolean)

internal fun editorPolicy(type: Int, options: Int): EditorPolicy {
    val variation = type and InputType.TYPE_MASK_VARIATION
    val actionSearch = options and EditorInfo.IME_MASK_ACTION == EditorInfo.IME_ACTION_SEARCH
    val restricted = variation == InputType.TYPE_TEXT_VARIATION_FILTER ||
        variation == InputType.TYPE_TEXT_VARIATION_URI
    val compose = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT && when (variation) {
        InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
        InputType.TYPE_TEXT_VARIATION_FILTER -> true
        InputType.TYPE_TEXT_VARIATION_URI -> actionSearch
        else -> false
    }
    return EditorPolicy(
        compose,
        compose && !restricted && type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0 &&
            options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0,
        compose && (restricted || actionSearch),
    )
}

// Never reconstruct keystrokes from surrounding editor text. After a deletion
// the rendered Telex word may no longer correspond to a prefix of the keys.
internal fun literalKeys(previous: String, empty: Boolean, key: Int): String {
    if (key !in 65..90 && key !in 97..122) return ""
    if (!empty && (previous.isEmpty() || previous.length >= 32)) return ""
    return (if (empty) "" else previous) + key.toChar()
}
