package com.kivboard.android

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import kotlin.math.abs

private const val COMMIT = -1
internal const val BACKSPACE = -2
internal const val ENTER = -3
internal const val LANGUAGE = -4

class KivBoardIme : InputMethodService() {
    private var composing = ""
    private var canCompose = false
    private var canLearn = false
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private var telex = true
    private var keyboard: KeyboardView? = null
    private var emojis: EmojiBar? = null
    private val voice = Dictation(this, { keyboard?.showListening(it) }, ::notifyUser)

    private fun notifyUser(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        emojis?.close()
        voice.cancel()
        super.onDestroy()
    }

    private external fun edit(composing: String, key: Int, telex: Boolean): String?
    private external fun correct(typed: String, telex: Boolean, learned: String, replace: Boolean): String?
    private external fun decodeGlide(visits: String): String?

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("kivboard_android")
        telex = preferences.getBoolean("telex", true)
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        emojis?.close()
        voice.cancel()
        super.onStartInput(attribute, restarting)
        composing = ""
        val type = attribute?.inputType ?: InputType.TYPE_NULL
        val variation = type and InputType.TYPE_MASK_VARIATION
        canCompose = (type and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
            (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0 &&
            variation in listOf(InputType.TYPE_TEXT_VARIATION_NORMAL,
                InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE)
        canLearn = canCompose && attribute?.imeOptions?.and(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0
        keyboard?.resetTouch(canLearn)
    }

    override fun onFinishInput() {
        composing = ""
        canCompose = false
        canLearn = false
        keyboard?.resetTouch(false)
        emojis?.close()
        voice.cancel()
        super.onFinishInput()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        emojis?.close()
        voice.cancel()
        super.onFinishInputView(finishingInput)
        composing = ""
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            composing = ""
            currentInputConnection?.finishComposingText()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        telex = preferences.getBoolean("telex", true)
        keyboard?.showLanguage(telex)
        val rows = savedLetterRows()
        if (keyboard?.letterRows != rows || keyboard?.palette != currentTheme()) setInputView(createKeyboard(rows))
    }

    override fun onCreateInputView(): View = createKeyboard(savedLetterRows())

    private fun currentTheme(): KeyboardTheme {
        val night = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return resolveTheme(preferences.getString(THEME, null),
            night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
    }

    private fun savedLetterRows() = parseLetterRows(preferences.getString(LETTER_LAYOUT, null)) ?: qwertyRows

    private fun createKeyboard(rows: List<String>): View {
        emojis?.close()
        voice.cancel()
        val palette = currentTheme()
        val bar = EmojiBar(this, preferences, palette) { text ->
            canLearn && isInputViewShown && insertText(text)
        }
        emojis = bar
        val keys = KeyboardView(this, palette, rows, ::type, ::openSettings, ::glideEnabled, ::typeGlide,
            ::cursorEnabled, ::moveCursor)
        keyboard = keys
        keys.showListening(false)
        keys.showLanguage(telex)
        keys.resetTouch(canLearn)
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(bar, -1, (48 * resources.displayMetrics.density).toInt())
            addView(keys, -1, -2)
        }
    }

    private fun openSettings() {
        voice.cancel()
        emojis?.close()
        currentInputConnection?.let { commitComposition(it) }
        startActivity(Intent(this, TypingSettings::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun glideEnabled() = canLearn && emojis?.visibility != View.VISIBLE &&
        !telex && preferences.getBoolean("glide", false)

    private fun cursorEnabled() = canLearn && isInputViewShown && emojis?.visibility != View.VISIBLE

    private fun moveCursor(steps: Int) {
        if (!cursorEnabled()) return
        val connection = currentInputConnection ?: return
        voice.cancel()
        // Let the editor handle visual direction and whole-character boundaries without reading its text.
        if (!commitComposition(connection)) return
        val key = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(abs(steps)) { sendDownUpKeyEvents(key) }
    }

    private fun typeGlide(visits: String) {
        voice.cancel()
        if (!glideEnabled()) return
        val connection = currentInputConnection ?: return
        val word = decodeGlide(visits) ?: return
        val text = if (composing.isEmpty()) "$word " else "$composing $word "
        if (connection.commitText(text, 1)) composing = ""
    }

    private fun type(key: Int) {
        val connection = currentInputConnection ?: run { composing = ""; return }
        if (key == EMOJI) voice.cancel()
        if (canLearn && emojis?.handle(key) == true) return
        if (key == EMOJI) return
        if (key == VOICE) {
            if (canLearn) voice.toggle(telex) { text ->
                if (canLearn && isInputViewShown && currentInputConnection === connection) insertText(text)
            }
            return
        }
        voice.cancel()
        if (key == PASTE) {
            if (!canLearn) return
            val text = readPaste()
            if (text == null) notifyUser("No eligible clipboard text")
            else if (!insertText(text)) notifyUser("Cannot paste here")
            return
        }
        if (key == LANGUAGE) {
            if (!commitComposition(connection)) return
            telex = !telex
            preferences.edit().putBoolean("telex", telex).apply()
            keyboard?.showLanguage(telex)
            return
        }
        if (key == BACKSPACE && composing.isEmpty()) {
            sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL)
            return
        }
        if (key == ENTER || key == ' '.code) {
            if (!commitComposition(connection, applyCorrection = true)) return
            if (key == ENTER) {
                if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_ENTER)
            } else {
                connection.commitText(" ", 1)
            }
            return
        }
        if (!canCompose) {
            connection.commitText(key.toChar().toString(), 1)
            return
        }
        val next = edit(composing, key, telex) ?: return
        composing = if (connection.setComposingText(next, 1)) next else ""
        if (next.isEmpty()) connection.finishComposingText()
    }

    private fun insertText(text: String): Boolean {
        val connection = currentInputConnection ?: return false
        return commitComposition(connection) && connection.commitText(text, 1)
    }

    private fun commitComposition(connection: InputConnection, applyCorrection: Boolean = false): Boolean {
        if (composing.isEmpty()) return true
        val typed = edit(composing, COMMIT, telex) ?: return false
        val replace = applyCorrection && canLearn && preferences.getBoolean("correction", false)
        val learn = applyCorrection && canLearn && preferences.getBoolean("personalization", false)
        val storage = if (telex) "learned_vi" else "learned_en"
        val learned = if (learn) preferences.getStringSet(storage, emptySet()).orEmpty() else emptySet()
        val candidate = if (replace || learn) correct(typed, telex, learned.joinToString(" "), replace) else null
        composing = ""
        val committed = connection.commitText(candidate ?: typed, 1)
        if (committed && learn && candidate == typed && typed !in learned && learned.size < 128) {
            preferences.edit().putStringSet(storage, learned + typed).apply()
        }
        return committed
    }
}
