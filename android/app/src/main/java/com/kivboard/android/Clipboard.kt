package com.kivboard.android

import android.content.ClipboardManager
import android.content.Context

internal const val PASTE = -6

// Never coerce URIs or intents, request external content, or retain a history.
internal fun plainClip(text: CharSequence?, sensitive: Boolean): String? =
    text?.takeIf { !sensitive && it.length in 1..32768 }?.toString()

internal fun Context.readPaste(): String? {
    return try {
        val clip = getSystemService(ClipboardManager::class.java)?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        // ClipDescription.EXTRA_IS_SENSITIVE is public from API 33.
        val sensitive = clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
        plainClip(clip.getItemAt(0).text, sensitive)
    } catch (_: SecurityException) {
        null
    }
}
