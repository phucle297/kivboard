package com.kivboard.android

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import kotlin.math.roundToInt

private const val COMMIT = -1
internal const val BACKSPACE = -2
internal const val ENTER = -3
internal const val LANGUAGE = -4
internal const val HIDE_KEYBOARD = -10

class KivBoardIme : InputMethodService() {
    private var typingBar: TypingBar? = null
    private var composing = ""
        set(value) {
            field = value
            typingBar?.let { updateWords(it) }
        }
    private var canCompose = false
    private var canLearn = false
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private val keycapListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEYCAP_SIZE || key == null) keyboard?.keycapSize = preferences.getInt(KEYCAP_SIZE, 0)
    }
    private var activeLanguage = KeyboardLanguage.EN
    private var languages = listOf(KeyboardLanguage.EN)
    private val telex get() = activeLanguage == KeyboardLanguage.VI
    private val nextLanguage get() = if (languages.size < 2) null else
        languages[(languages.indexOf(activeLanguage) + 1) % languages.size]
    private var vietnameseReady = false
    private var lastSpaceAt = 0L
    private var spaceCaret = -1
    private var keyboard: KeyboardView? = null
    private var resizeBar: ResizeBar? = null
    private var emojis: EmojiBar? = null
    private val voice = Dictation(this, { keyboard?.showListening(it) }, ::notifyUser)

    private fun notifyUser(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        preferences.unregisterOnSharedPreferenceChangeListener(keycapListener)
        emojis?.close()
        voice.cancel()
        super.onDestroy()
    }

    private external fun edit(composing: String, key: Int, telex: Boolean): String?
    private external fun correct(typed: String, telex: Boolean, learned: String, replace: Boolean): String?
    private external fun decodeGlide(visits: String): String?
    private external fun loadVietnamese(corpus: String)

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("kivboard_android")
        preferences.registerOnSharedPreferenceChangeListener(keycapListener)
        refreshLanguage()
    }

    private fun refreshLanguage() {
        if (!vietnameseReady) vietnameseCorpus()?.let {
            loadVietnamese(it)
            vietnameseReady = true
        }
        languages = preferences.enabledLanguages(vietnameseReady)
        activeLanguage = preferences.activeLanguage(languages)
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        endResize()
        emojis?.close()
        voice.cancel()
        super.onStartInput(attribute, restarting)
        composing = ""
        lastSpaceAt = 0L
        val type = attribute?.inputType ?: InputType.TYPE_NULL
        keyboard?.resetLayer()
        val variation = type and InputType.TYPE_MASK_VARIATION
        canCompose = (type and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
            variation in listOf(InputType.TYPE_TEXT_VARIATION_NORMAL,
                InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE,
                InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT, InputType.TYPE_TEXT_VARIATION_FILTER)
        canLearn = canCompose && variation != InputType.TYPE_TEXT_VARIATION_FILTER &&
            (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0 &&
            attribute?.imeOptions?.and(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0
        keyboard?.resetTouch(canLearn, canCompose)
        typingBar?.expand(false)
        typingBar?.showLanguage(activeLanguage, canCompose)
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
        lastSpaceAt = 0L
        endResize()
        keyboard?.cancelKeyHolds()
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
        if (lastSpaceAt != 0L) {
            if (newSelStart != newSelEnd || (spaceCaret != -1 && spaceCaret != newSelEnd)) lastSpaceAt = 0L
            else spaceCaret = newSelEnd
        }
        if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            composing = ""
            currentInputConnection?.finishComposingText()
        }
        updateAutoShift()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        refreshLanguage()
        showKeyboard()
    }

    private fun showKeyboard() {
        val rows = savedLetterRows()
        if (keyboard?.inputLanguage != activeLanguage || keyboard?.letterRows != rows ||
            keyboard?.palette != currentTheme() || keyboard?.split != splitLandscape() ||
            keyboard?.hasHideKey != preferences.getBoolean("hide_keyboard_key", false)) {
            setInputView(createKeyboard(rows))
        }
        keyboard?.showLanguage(nextLanguage)
        typingBar?.showLanguage(activeLanguage, canCompose)
        if (resizeBar?.visibility != View.VISIBLE && emojis?.visibility != View.VISIBLE) {
            typingBar?.visibility = typingBarVisibility()
        }
        keyboard?.heightPercent = savedHeight()
        updateAutoShift()
    }

    override fun onCreateInputView(): View = createKeyboard(savedLetterRows())

    private fun currentTheme(): KeyboardTheme {
        val night = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return resolveTheme(preferences.getString(THEME, null),
            night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
    }

    private fun savedLetterRows() = preferences.letterRows(activeLanguage)

    private fun typingBarVisibility() = if (preferences.getBoolean("show_typing_bar", true)) View.VISIBLE else View.GONE

    private fun isLandscape() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    private fun splitLandscape() = isLandscape() && preferences.getBoolean(SPLIT_LANDSCAPE, false)

    private fun heightPreference() = if (isLandscape()) "${KEYBOARD_HEIGHT}_landscape" else "${KEYBOARD_HEIGHT}_portrait"

    private fun savedHeight() = preferences.getInt(heightPreference(),
        preferences.getInt(KEYBOARD_HEIGHT, DEFAULT_KEYBOARD_HEIGHT))

    private fun createKeyboard(rows: List<String>): View {
        endResize()
        emojis?.close()
        voice.cancel()
        val palette = currentTheme()
        val hasHideKey = preferences.getBoolean("hide_keyboard_key", false)
        val top = TypingBar(this, palette, ::acceptWord, { type(EMOJI) }, ::beginResize, ::openSettings, hasHideKey) {
            preferences.edit().putBoolean("hide_keyboard_key", !hasHideKey).apply()
            showKeyboard()
        }
        typingBar = top
        top.visibility = typingBarVisibility()
        top.showLanguage(activeLanguage, canCompose)
        updateWords(top)
        val bar = EmojiBar(this, preferences, palette, { open, search ->
            top.visibility = if (open) View.GONE else typingBarVisibility()
            keyboard?.visibility = if (open && !search) View.GONE else View.VISIBLE
            updateAutoShift()
        }) { text ->
            canCompose && isInputViewShown && insertText(text)
        }
        emojis = bar
        val keys = KeyboardView(this, palette, rows, splitLandscape(), activeLanguage, hasHideKey, ::type, ::openSettings, ::glideEnabled, ::typeGlide,
            ::cursorEnabled, ::moveCursor, ::deleteRepeatedly) { canCompose && preferences.getBoolean("key_preview", false) }
        keyboard = keys
        keys.heightPercent = savedHeight()
        keys.keycapSize = preferences.getInt(KEYCAP_SIZE, 0)
        keys.showListening(false)
        keys.showLanguage(nextLanguage)
        keys.resetTouch(canLearn, canCompose)
        val resize = ResizeBar(this, palette, keys) { percent ->
            endResize()
            preferences.edit().putInt(heightPreference(), percent).apply()
            keys.heightPercent = percent
        }
        resizeBar = resize
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val barHeight = (48 * resources.displayMetrics.density).roundToInt()
            addView(top, -1, -2)
            addView(resize, -1, barHeight)
            addView(bar, -1, -2)
            addView(keys, -1, -2)
        }
    }

    private fun beginResize() {
        voice.cancel()
        lastSpaceAt = 0L
        keyboard?.resizing = true
        resizeBar?.begin()
        typingBar?.visibility = View.GONE
    }

    private fun endResize() {
        val resize = resizeBar ?: return
        if (resize.visibility != View.VISIBLE) return
        resize.end()
        keyboard?.resizing = false
        typingBar?.visibility = typingBarVisibility()
    }

    private fun updateWords(bar: TypingBar) {
        val word = composing.takeIf { canLearn }.orEmpty()
        val replacement = if (activeLanguage.hasDictionary && word.length >= 3 && bar.visibility == View.VISIBLE) {
            val typed = edit(word, COMMIT, telex) ?: word
            correct(typed, telex, learnedWords().joinToString(" "), true)?.takeUnless { it == typed }
        } else null
        bar.showWords(word, replacement?.takeUnless { it == word })
    }

    private fun updateAutoShift() {
        val active = canLearn && composing.isEmpty() && emojis?.visibility != View.VISIBLE &&
            preferences.getBoolean("auto_capitalize", true)
        val before = if (active) currentInputConnection?.getTextBeforeCursor(64, 0) else null
        keyboard?.showAutoShift(before != null && (before.isEmpty() ||
            before.trimEnd { it != '\n' && it.isWhitespace() }.let { it.isEmpty() || it.last() in ".!?\n" }))
    }

    private fun acceptWord(word: String) {
        if (!canLearn || !isInputViewShown || composing.isEmpty()) return
        val connection = currentInputConnection ?: return
        voice.cancel()
        if (connection.commitText("$word ", 1)) composing = ""
    }

    private fun openSettings() {
        voice.cancel()
        emojis?.close()
        typingBar?.expand(false)
        currentInputConnection?.let { commitComposition(it) }
        startActivity(Intent(this, TypingSettings::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun glideEnabled() = canLearn && emojis?.visibility != View.VISIBLE &&
        activeLanguage == KeyboardLanguage.EN && preferences.getBoolean("glide", false)

    private fun cursorEnabled() = canLearn && isInputViewShown && emojis?.visibility != View.VISIBLE

    private fun moveCursor(key: Int, steps: Int, fromAccessibility: Boolean): Boolean {
        if (!cursorEnabled()) return false
        val connection = currentInputConnection ?: return false
        val move = Runnable {
            if (!cursorEnabled() || currentInputConnection !== connection) return@Runnable
            val vertical = key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
            if (vertical && (currentInputEditorInfo.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0) return@Runnable
            lastSpaceAt = 0L
            voice.cancel()
            if (!commitComposition(connection)) return@Runnable
            if (vertical) {
                // Do not send vertical DPAD events: the host can handle them by scrolling outside the editor.
                val snapshot = connection.getExtractedText(ExtractedTextRequest(), 0) ?: return@Runnable
                if (snapshot.startOffset != 0 || snapshot.partialStartOffset >= 0 ||
                    snapshot.selectionStart != snapshot.selectionEnd) return@Runnable
                val text = snapshot.text?.toString() ?: return@Runnable
                val delta = if (key == KeyEvent.KEYCODE_DPAD_UP) -steps else steps
                val target = verticalCaret(text, snapshot.selectionStart, delta) ?: return@Runnable
                connection.setSelection(target, target)
            } else {
                repeat(steps) { sendDownUpKeyEvents(key) }
            }
        }
        // TalkBack invokes the action as its menu closes, before the editor regains window focus.
        if (fromAccessibility) return keyboard?.postDelayed(move, 150L) == true
        move.run()
        return true
    }

    private fun deleteRepeatedly(byWord: Boolean) {
        if (!isInputViewShown) return
        if (!byWord || !cursorEnabled() || composing.isNotEmpty()) {
            type(BACKSPACE)
            return
        }
        val connection = currentInputConnection ?: return
        lastSpaceAt = 0L
        voice.cancel()
        // Ask the editor to delete a word, without retrieving any of its text.
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0, KeyEvent.META_CTRL_ON)
        connection.sendKeyEvent(down)
        connection.sendKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP))
    }

    private fun typeGlide(visits: String, capitalize: Boolean) {
        lastSpaceAt = 0L
        voice.cancel()
        if (!glideEnabled()) return
        val connection = currentInputConnection ?: return
        val decoded = decodeGlide(visits) ?: return
        val word = if (capitalize) decoded.replaceFirstChar { it.uppercaseChar() } else decoded
        val text = if (composing.isEmpty()) "$word " else "$composing $word "
        if (connection.commitText(text, 1)) composing = ""
    }

    private fun type(key: Int) {
        if (key != ' '.code) lastSpaceAt = 0L
        val connection = currentInputConnection ?: run { composing = ""; return }
        if (key == EMOJI) voice.cancel()
        if (canCompose && emojis?.handle(key, canLearn) == true) return
        if (key == EMOJI) return
        if (key == VOICE) {
            if (canLearn && activeLanguage.hasDictionary) voice.toggle(telex) { text ->
                if (canLearn && isInputViewShown && currentInputConnection === connection) insertText(text)
            }
            return
        }
        voice.cancel()
        if (key == HIDE_KEYBOARD) {
            commitComposition(connection)
            requestHideSelf(0)
            return
        }
        if (key == LANGUAGE) {
            val next = nextLanguage
            if (next == null) {
                openSettings()
                return
            }
            if (!commitComposition(connection)) return
            activeLanguage = next
            preferences.edit().putString(ACTIVE_LANGUAGE, next.tag).apply()
            showKeyboard()
            return
        }
        if (key == BACKSPACE && composing.isEmpty()) {
            sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL)
            return
        }
        if (key == ' '.code) {
            connection.beginBatchEdit()
            try {
                if (commitComposition(connection, applyCorrection = true)) typeSpace(connection)
            } finally {
                connection.endBatchEdit()
            }
            return
        }
        if (key == ENTER) {
            if (!commitComposition(connection, applyCorrection = true)) return
            if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_ENTER)
            return
        }
        if (key >= 0 && !key.toChar().isLetter()) {
            insertText(key.toChar().toString())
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

    private fun typeSpace(connection: InputConnection) {
        val now = SystemClock.uptimeMillis()
        val shortcut = canLearn && preferences.getBoolean("double_space_period", true)
        val secondTap = shortcut && lastSpaceAt != 0L && now - lastSpaceAt <= 450L
        lastSpaceAt = 0L
        if (secondTap && connection.getSelectedText(0).isNullOrEmpty()) {
            val before = connection.getTextBeforeCursor(2, 0)
            if (before?.length == 2 && before[0].isLetterOrDigit() && before[1] == ' ' &&
                connection.deleteSurroundingText(1, 0)) {
                connection.commitText(". ", 1)
                return
            }
        }
        if (connection.commitText(" ", 1) && shortcut) {
            lastSpaceAt = now
            spaceCaret = -1
        }
    }

    private fun insertText(text: String): Boolean {
        lastSpaceAt = 0L
        val connection = currentInputConnection ?: return false
        return commitComposition(connection) && connection.commitText(text, 1)
    }

    private fun learnedWords() = if (preferences.getBoolean("personalization", false)) {
        preferences.getStringSet(if (telex) "learned_vi" else "learned_en", emptySet()).orEmpty()
    } else emptySet()

    private fun commitComposition(connection: InputConnection, applyCorrection: Boolean = false): Boolean {
        if (composing.isEmpty()) return true
        val typed = edit(composing, COMMIT, telex) ?: return false
        val useDictionary = applyCorrection && canLearn && activeLanguage.hasDictionary
        val replace = useDictionary && preferences.getBoolean("correction", false)
        val learn = useDictionary && preferences.getBoolean("personalization", false)
        val storage = if (telex) "learned_vi" else "learned_en"
        val learned = if (learn) learnedWords() else emptySet()
        val candidate = if (replace || learn) correct(typed, telex, learned.joinToString(" "), replace) else null
        composing = ""
        val committed = connection.commitText(candidate ?: typed, 1)
        if (committed && learn && candidate == typed && typed !in learned && learned.size < 128) {
            preferences.edit().putStringSet(storage, learned + typed).apply()
        }
        return committed
    }
}
