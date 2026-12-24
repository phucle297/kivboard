package com.kivboard.android

import android.content.Context
import android.view.inputmethod.InputConnection
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

internal const val MAX_TRANSLATE_TEXT = 4000

/** The text to translate: the selection, or the whole field when nothing is selected. */
internal data class SourceText(val before: String, val selected: String, val after: String) {
    val whole get() = selected.isEmpty()
    val text get() = if (whole) before + after else selected
}

/** Null if the editor hides its text or holds more than the panel takes. Nothing is cut silently. */
internal fun InputConnection.readSourceText(): SourceText? {
    val selected = getSelectedText(0)?.toString().orEmpty()
    if (selected.isNotEmpty()) return SourceText("", selected, "").takeIf { selected.length <= MAX_TRANSLATE_TEXT }
    val before = getTextBeforeCursor(MAX_TRANSLATE_TEXT + 1, 0)?.toString() ?: return null
    val after = getTextAfterCursor(MAX_TRANSLATE_TEXT + 1, 0)?.toString() ?: return null
    return SourceText(before, "", after).takeIf { it.text.length <= MAX_TRANSLATE_TEXT }
}

/** Replaces exactly the text that was read. Does nothing if the editor has changed since. */
internal fun InputConnection.replaceSourceText(source: SourceText, result: String): Boolean {
    if (readSourceText() != source) return false
    if (!source.whole) return commitText(result, 1)
    beginBatchEdit()
    return try {
        deleteSurroundingText(source.before.length, source.after.length) && commitText(result, 1)
    } finally {
        endBatchEdit()
    }
}

/** ML Kit translation. The model downloads once, then text is translated on this device. */
internal class OnDeviceTranslator(context: Context) {
    private var active: Triple<String, String, Translator>? = null

    init {
        // The automatic start-up provider is removed from the manifest, so
        // ML Kit does not run or report usage before Translate is first used.
        if (!started) {
            MlKit.initialize(context.applicationContext)
            started = true
        }
    }

    private fun client(source: String, target: String): Translator {
        active?.let { (from, to, translator) -> if (from == source && to == target) return translator }
        close()
        return Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build())
            .also { active = Triple(source, target, it) }
    }

    fun missing(source: String, target: String, done: (List<String>?) -> Unit) {
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { models ->
                val ready = models.map { it.language } + TranslateLanguage.ENGLISH
                done(listOf(source, target).filter { it !in ready })
            }.addOnFailureListener { done(null) }
    }

    fun download(source: String, target: String, done: (Boolean) -> Unit) {
        client(source, target).downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener { done(true) }.addOnFailureListener { done(false) }
    }

    fun translate(source: String, target: String, text: String, done: (String?) -> Unit) {
        client(source, target).translate(text).addOnSuccessListener { done(it) }.addOnFailureListener { done(null) }
    }

    fun close() {
        active?.third?.close()
        active = null
    }

    companion object {
        private var started = false
        val languages: List<String> by lazy { TranslateLanguage.getAllLanguages() }
    }
}

private val vietnameseLetters = Regex("[ăâđêôơưạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ]", RegexOption.IGNORE_CASE)

/** Letters that only Vietnamese uses decide first, otherwise the active keyboard does. */
internal fun sourceLanguage(text: String, keyboard: String, supported: List<String>) = when {
    vietnameseLetters.containsMatchIn(text) -> "vi"
    keyboard == "fil" -> "tl"
    keyboard in supported -> keyboard
    else -> "en"
}

internal fun targetLanguage(source: String, saved: String?) =
    if (saved != null && saved != source) saved else if (source == "en") "vi" else "en"
