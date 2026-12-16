package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import java.io.IOException

internal const val VIETNAMESE_PACK = "vietnamese"
internal const val ENABLED_LANGUAGES = "enabled_languages"
internal const val ACTIVE_LANGUAGE = "active_language"

internal enum class KeyboardLanguage(
    val tag: String, val title: String, val layout: List<String> = qwertyRows, val accents: String = "",
) {
    EN("en", "English"),
    VI("vi", "Tiếng Việt (Telex)"),
    ES("es", "Español", accents = "áéíóúüñ¡¿"),
    FR("fr", "Français", listOf("azertyuiop", "qsdfghjkl", "mwxcvbn"), "àâæçéèêëîïôœùûüÿ"),
    DE("de", "Deutsch", listOf("qwertzuiop", "asdfghjkl", "yxcvbnm"), "äöüß");

    val hasDictionary get() = this == EN || this == VI
}

internal fun availableLanguages(enabled: Set<String>?, vietnameseReady: Boolean): List<KeyboardLanguage> =
    KeyboardLanguage.entries.filter {
        (it != KeyboardLanguage.VI || vietnameseReady) &&
            (enabled?.contains(it.tag) ?: (it == KeyboardLanguage.EN || it == KeyboardLanguage.VI))
    }.ifEmpty { listOf(KeyboardLanguage.EN) }

internal fun SharedPreferences.enabledLanguages(vietnameseReady: Boolean) =
    availableLanguages(getStringSet(ENABLED_LANGUAGES, null), vietnameseReady)

internal fun SharedPreferences.activeLanguage(enabled: List<KeyboardLanguage>): KeyboardLanguage {
    val saved = getString(ACTIVE_LANGUAGE, null) ?: if (getBoolean("telex", false)) "vi" else "en"
    return enabled.firstOrNull { it.tag == saved } ?: enabled.first()
}

internal fun Context.vietnameseCorpus(): String? = try {
    applicationContext.assets.open("vi.txt").bufferedReader().use { it.readText() }
} catch (_: IOException) {
    null
}
