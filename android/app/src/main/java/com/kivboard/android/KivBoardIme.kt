package com.kivboard.android

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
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

// Only complete tokens in the current sentence enter the attention window.
internal fun predictionContext(before: CharSequence?): String {
    if (before?.lastOrNull() != ' ') return ""
    val tail = before.takeLast(64).toString().takeLastWhile {
        it == ' ' || it.isLetter() || it.category == CharCategory.NON_SPACING_MARK
    }
    return tail.split(' ').filter { it.isNotEmpty() }.takeLast(6).joinToString(" ")
}

class KivBoardIme : InputMethodService() {
    private var typingBar: TypingBar? = null
    private var contextWords = ""
    private var cachedPredictions = ""
    private var confirmedPair: String? = null
    private var previousConfirmed: String? = null
        set(value) {
            field = value
            if (value == null) confirmedPair = null
        }
    private val profiles = mutableMapOf<String, Habits>()
    private val handler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private val flushHistory = Runnable { saveHistory() }
    private var literal = ""
    private var expansions = emptyMap<String, String>()
    private var undo: SpaceUndo? = null
    private val vni get() = telex && preferences.getBoolean(VNI, false)
    private val inputMode get() = if (vni) 2 else if (telex) 1 else 0
    private val bilingual get() = telex && !vni && (canLearn && !emailField || searchField) &&
        KeyboardLanguage.EN in languages && preferences.getBoolean(BILINGUAL, true)
    // The first Telex w is ư, so a visible leading w already belongs to
    // a literal word. Derive this from the word even after a search restart.
    private fun literalW(word: String) = inputMode == 1 && word.startsWith("w", ignoreCase = true)
    private fun numberRow() = vni || preferences.getBoolean(NUMBER_ROW, false)
    private fun hand() = if (isLandscape() || numberPad != null) 0 else preferences.getInt(HAND, 0)
    private var currentHand = 0
    private var currentAction = 0
    private lateinit var worker: android.os.HandlerThread
    private lateinit var suggestions: android.os.Handler
    private var revision = 0L
    private var destroyed = false
    private var englishStarted = false
    private var vietnameseStarted = false
    // A live search field can accept keys temporarily but refuse context reads.
    // Keep what was actually appended separate from the intended Telex word.
    private var deferredSuffix: String? = null
    private val visibleWord get() = deferredSuffix ?: composing
    private var composing = ""
        set(value) {
            field = value
            if (value.isEmpty()) {
                deferredSuffix = null
                literal = ""
                contextWords = ""
                cachedPredictions = ""
            }
            typingBar?.let { updateWords(it) }
        }
    private var searchField = false
    private var emailField = false
    private val directTelex get() = searchField && telex
    private var canCompose = false
    private var canLearn = false
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private val keycapListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == "reset_touch") keyboard?.profile = TouchProfile(null)
        if (key == null || key == "history_reset" || key == "personalization") {
            profiles.clear()
            previousConfirmed = null
            cachedPredictions = ""
            handler.removeCallbacks(flushHistory)
            typingBar?.let { updateWords(it) }
        }
        if (key == SHORTCUTS || key == null) expansions = shortcuts(preferences.getString(SHORTCUTS, "").orEmpty()).orEmpty()
        if (key == KEYCAP_SIZE || key == null) keyboard?.keycapSize = preferences.savedKeycapSize()
        if ((key == THEME || key == HIGHLIGHT || key == TOOLS || key == HAND || key == VNI || key == NUMBER_ROW || key == null) && isInputViewShown) {
            showKeyboard()
        }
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
    private var clipboard: ClipboardPanel? = null
    private lateinit var clips: ClipboardHistory
    private var allowClipboard = false
    private var recordClipboard = false
    private val voice = Dictation(this, {
        keyboard?.showListening(it)
        typingBar?.showListening(it)
    }, ::notifyUser)

    private fun notifyUser(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        saveTouchProfile()
        clips.stop()
        destroyed = true
        revision++
        worker.quit()
        saveHistory()
        preferences.unregisterOnSharedPreferenceChangeListener(keycapListener)
        emojis?.close()
        voice.cancel()
        super.onDestroy()
    }

    private external fun complete(typed: String, telex: Boolean, predict: Boolean, predictions: String): String?
    private external fun expandDictionary(corpus: String?, counts: String?, weights: ByteArray?)
    private external fun englishLiteral(input: String): Boolean
    private external fun edit(composing: String, key: Int, mode: Int): String?
    private external fun correct(typed: String, telex: Boolean, learned: String, replace: Boolean): String?
    private external fun decodeGlide(visits: String): String?
    private external fun loadVietnamese(corpus: String)

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("kivboard_android")
        expansions = shortcuts(preferences.getString(SHORTCUTS, "").orEmpty()).orEmpty()
        clips = ClipboardHistory(this, { isInputViewShown && !recordClipboard }) { clipboard?.refresh() }
        worker = android.os.HandlerThread("KivBoard-suggestions").apply { start() }
        suggestions = android.os.Handler(worker.looper)
        preferences.migrateLayouts()
        preferences.registerOnSharedPreferenceChangeListener(keycapListener)
        refreshLanguage()
    }

    private fun refreshLanguage() {
        if (!vietnameseReady && "vi" in preferences.languageTags()) {
            vietnameseReady = try {
                assets.open("vi.txt").use { true }
            } catch (_: java.io.IOException) { false }
        }
        languages = preferences.enabledLanguages(vietnameseReady)
        activeLanguage = preferences.activeLanguage(languages)
    }

    // Native models are process singletons. Only start a loader on first use.
    private fun loadActiveDictionary() {
        val language = activeLanguage
        when (language) {
            KeyboardLanguage.EN -> if (englishStarted) return else englishStarted = true
            KeyboardLanguage.VI -> if (vietnameseStarted) return else vietnameseStarted = true
            else -> return
        }
        val app = applicationContext
        kotlin.concurrent.thread(name = "KivBoard-" + language.tag) {
            if (language == KeyboardLanguage.EN) {
                expandDictionary(null, null, null)
            } else {
                val seed = app.vietnameseCorpus() ?: return@thread
                loadVietnamese(seed)
                try {
                    val data = app.assets.open("vi.counts").bufferedReader().use { it.readText() }
                    val weights = try {
                        app.assets.open("vi.kvt").use { it.readBytes() }
                    } catch (_: java.io.IOException) { null }
                    expandDictionary(seed, data, weights)
                } catch (_: java.io.IOException) {
                    // Older language packs only have the seed corpus.
                }
            }
            handler.post {
                if (!destroyed && language == activeLanguage && isInputViewShown)
                    typingBar?.let { updateWords(it) }
            }
        }
    }

    private var numberPad: NumberPad? = null

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        saveTouchProfile()
        previousConfirmed = null
        undo = null
        // Closing panels may refresh suggestions. Retire the old editor's
        // permissions before any callbacks can see the new connection.
        canLearn = false
        closeClipboard()
        endResize()
        emojis?.close()
        voice.cancel()
        val pending = composing.takeIf { restarting && directTelex && it.isNotEmpty() }
        val pendingKeys = literal
        val pendingSuffix = deferredSuffix
        super.onStartInput(attribute, restarting)
        composing = ""
        lastSpaceAt = 0L
        val type = attribute?.inputType ?: InputType.TYPE_NULL
        numberPad = numberPadFor(type)
        keyboard?.resetLayer(keepCapsLock = restarting)
        val policy = editorPolicy(type, attribute?.imeOptions ?: 0)
        emailField = isEmailField(type, attribute?.hintText)
        canCompose = policy.compose
        canLearn = policy.suggest
        searchField = policy.search
        if (directTelex && pending != null && attribute != null && keepSearchWord(
                attribute.initialSelStart, attribute.initialSelEnd, currentInputConnection?.matchesSuffix(pendingSuffix ?: pending),
            )) {
            literal = pendingKeys
            composing = pending
            deferredSuffix = pendingSuffix
            currentInputConnection?.let { retryDeferredWord(it) }
        }
        keyboard?.resetTouch(canLearn, canCompose)
        allowClipboard = canPaste(type)
        recordClipboard = canRecordClipboard(type, attribute?.imeOptions ?: 0)
        typingBar?.expand(true)
        configureTools()
    }

    override fun onFinishInput() {
        saveTouchProfile()
        previousConfirmed = null
        undo = null
        closeClipboard()
        saveHistory()
        searchField = false
        composing = ""
        canCompose = false
        canLearn = false
        keyboard?.resetTouch(false)
        emojis?.close()
        voice.cancel()
        super.onFinishInput()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        saveTouchProfile()
        previousConfirmed = null
        saveHistory()
        lastSpaceAt = 0L
        closeClipboard()
        endResize()
        keyboard?.cancelKeyHolds()
        emojis?.close()
        voice.cancel()
        undo = null
        super.onFinishInputView(finishingInput)
        if (finishingInput || !directTelex) composing = ""
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        undo?.let {
            val spaceEnd = newSelEnd - composing.length
            if (newSelStart != newSelEnd || (it.caret >= 0 && it.caret != spaceEnd)) undo = null
            else it.caret = spaceEnd
        }
        if (lastSpaceAt != 0L) {
            if (newSelStart != newSelEnd || (spaceCaret != -1 && spaceCaret != newSelEnd)) lastSpaceAt = 0L
            else spaceCaret = newSelEnd
        }
        if (directTelex && composing.isNotEmpty()) {
            if (!keepSearchWord(newSelStart, newSelEnd, currentInputConnection?.matchesSuffix(visibleWord)))
                composing = ""
            else if (deferredSuffix != null) currentInputConnection?.let { retryDeferredWord(it) }
        } else if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            composing = ""
            currentInputConnection?.finishComposingText()
        }
        updateAutoShift(newSelStart == newSelEnd && newSelStart >= 0)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        refreshLanguage()
        showKeyboard()
    }

    private fun showKeyboard() {
        loadActiveDictionary()
        val rows = savedLetterRows()
        val current = keyboard
        if (current == null || current.profileKey != currentProfileKey() ||
            currentHand != hand() || currentAction != editorAction() ||
            typingBar?.order != toolbarOrder(preferences.getString(TOOLS, null)) ||
            current.numberPad != numberPad ||
            current.inputLanguage.accents != activeLanguage.accents || current.letterRows != rows ||
            keyboard?.palette != currentTheme() || keyboard?.split != splitLandscape() ||
            keyboard?.hasNumberRow != numberRow() ||
            keyboard?.hasHideKey != preferences.getBoolean("hide_keyboard_key", false)) {
            setInputView(createKeyboard(rows))
        } else if (current.inputLanguage != activeLanguage) {
            current.switchLanguage(activeLanguage, canLearn, canCompose)
            contextWords = ""
            cachedPredictions = ""
            typingBar?.let { updateWords(it) }
        }
        keyboard?.showLanguage(nextLanguage, bilingual)
        configureTools()
        if (resizeBar?.visibility != View.VISIBLE && emojis?.visibility != View.VISIBLE) {
            typingBar?.visibility = typingBarVisibility()
        }
        keyboard?.heightPercent = savedHeight()
        keyboard?.keycapSize = preferences.savedKeycapSize()
        updateAutoShift()
    }

    override fun onCreateInputView(): View = createKeyboard(savedLetterRows())

    private fun editorAction(): Int {
        val options = currentInputEditorInfo?.imeOptions ?: return 0
        return if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) 0 else options and EditorInfo.IME_MASK_ACTION
    }

    private fun currentTheme() = keyboardTheme(preferences)

    private fun savedLetterRows() = preferences.letterRows(activeLanguage)

    private fun configureTools() {
        typingBar?.showLanguage(activeLanguage, canCompose, canLearn, vni)
        typingBar?.allowClipboard(allowClipboard && clips.unlocked)
    }

    private fun typingBarVisibility() =
        if (numberPad == null && clipboard?.visibility != View.VISIBLE &&
            preferences.getBoolean("show_typing_bar", true)) View.VISIBLE else View.GONE

    private fun isLandscape() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    private fun splitLandscape() = isLandscape() && preferences.getBoolean(SPLIT_LANDSCAPE, false)

    private fun heightPreference() = if (isLandscape()) "${KEYBOARD_HEIGHT}_landscape" else "${KEYBOARD_HEIGHT}_portrait"

    private fun savedHeight(): Int {
        val key = heightPreference()
        if (preferences.contains("${key}_v2")) return preferences.getInt("${key}_v2", DEFAULT_KEYBOARD_HEIGHT)
        val old = preferences.getInt(key, preferences.getInt(KEYBOARD_HEIGHT, 0))
        return if (old == 0) DEFAULT_KEYBOARD_HEIGHT else rescaleLegacyHeight(old)
    }

    private fun currentProfileKey() = touchProfileKey(isLandscape(), splitLandscape(), hand(), savedLetterRows())

    private fun saveTouchProfile() {
        val keys = keyboard ?: return
        if (!keys.profile.dirty) return
        val saved = keys.profile.checkpoint() ?: return
        preferences.edit().putString(keys.profileKey, saved).apply()
    }

    private fun createKeyboard(rows: List<String>): View {
        saveTouchProfile()
        closeClipboard()
        endResize()
        emojis?.close()
        voice.cancel()
        currentHand = hand()
        currentAction = editorAction()
        val palette = currentTheme()
        val hasHideKey = preferences.getBoolean("hide_keyboard_key", false)
        val top = TypingBar(this, palette, ::acceptWord, { type(EMOJI) }, ::openClipboard,
            { type(VOICE) }, ::beginResize, ::openSettings, toolbarOrder(preferences.getString(TOOLS, null)), hasHideKey) {
            preferences.edit().putBoolean("hide_keyboard_key", !hasHideKey).apply()
            showKeyboard()
        }
        typingBar = top
        top.visibility = typingBarVisibility()
        configureTools()
        updateWords(top)
        val bar = EmojiBar(this, preferences, palette, ::type, { open, search ->
            keyboard?.emojiSearch(open && search)
            if (!search) keyboard?.showLanguage(nextLanguage, bilingual)
            top.visibility = if (open) View.GONE else typingBarVisibility()
            keyboard?.visibility = if (open && !search) View.GONE else View.VISIBLE
            updateAutoShift()
        }) { text ->
            canCompose && isInputViewShown && insertText(text)
        }
        emojis = bar
        val profileKey = currentProfileKey()
        val keys = KeyboardView(this, palette, rows, splitLandscape(), currentHand != 0, activeLanguage, hasHideKey,
            numberRow(), numberPad, currentAction, profileKey, TouchProfile(preferences.getString(profileKey, null)),
            ::type, ::openSettings, ::glideEnabled, ::typeGlide,
            ::cursorEnabled, ::moveCursor, ::deleteRepeatedly,
            { canLearn && preferences.getBoolean(SWIPE_DELETE, false) },
            { preferences.getBoolean("vibrate", true) }) { canCompose && preferences.getBoolean("key_preview", false) }
        keyboard = keys
        keys.heightPercent = savedHeight()
        keys.keycapSize = preferences.savedKeycapSize()
        keys.showListening(false)
        keys.showLanguage(nextLanguage, bilingual)
        keys.resetTouch(canLearn, canCompose)
        val resize = ResizeBar(this, palette, keys) { percent ->
            endResize()
            preferences.edit().putInt("${heightPreference()}_v2", percent).apply()
            keys.heightPercent = percent
        }
        val panel = ClipboardPanel(this, palette, clips, ::closeClipboard) { text ->
            if (allowClipboard && clips.unlocked && isInputViewShown && insertText(text)) closeClipboard()
        }
        clipboard = panel
        resizeBar = resize
        return android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val barHeight = (48 * resources.displayMetrics.density).roundToInt()
            addView(top, -1, -2)
            addView(resize, -1, barHeight)
            addView(bar, -1, -2)
            setBackgroundColor(palette.surface)
            addView(keys, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
                val edge = (resources.displayMetrics.widthPixels * 0.17f).roundToInt()
                if (currentHand == 1) rightMargin = edge
                if (currentHand == 2) leftMargin = edge
            })
            addView(panel, -1, -2)
        }
    }

    private fun openClipboard() {
        if (!allowClipboard || !clips.unlocked || !isInputViewShown) return
        val keys = keyboard ?: return
        val top = typingBar ?: return
        voice.cancel()
        keys.cancelKeyHolds()
        clipboard?.show(keys.height + top.height)
        keys.visibility = View.GONE
        top.visibility = View.GONE
    }

    private fun closeClipboard() {
        if (clipboard?.visibility != View.VISIBLE) return
        clipboard?.hide()
        keyboard?.visibility = View.VISIBLE
        typingBar?.visibility = typingBarVisibility()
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
        val request = ++revision
        suggestions.removeCallbacksAndMessages(null)
        val word = composing.takeIf { canLearn }.orEmpty()
        val input = word.ifEmpty { contextWords }
        // Retire tappable stale choices immediately. Only the latest task
        // may publish, even if another editor happens to contain the same text.
        bar.showWords(word, emptyList())
        if (!canLearn || !activeLanguage.hasDictionary || input.isEmpty() || literalW(word) ||
            bar.visibility != View.VISIBLE || destroyed) return
        val vi = telex
        val mode = inputMode
        val cached = cachedPredictions
        val learned = if (word.length >= 3) learnedWords() else emptySet()
        val original = literal.takeIf { bilingual && it.length >= 3 && it != word }
        suggestions.post {
            val replacement = if (word.length >= 3) {
                val typed = edit(word, COMMIT, mode) ?: word
                correct(typed, vi, learned.joinToString(" "), true)?.takeUnless { it == typed }
            } else null
            val options = complete(input, vi, word.isEmpty(), cached)
                .orEmpty().split(' ').filter { it.isNotEmpty() && it != word }
            handler.post publish@{
                if (request != revision || bar !== typingBar || !canLearn || vi != telex ||
                    destroyed || bar.visibility != View.VISIBLE) return@publish
                val ranked = if (word.isEmpty()) {
                    val ordered = habits()?.rank(input, options) ?: options
                    cachedPredictions = ordered.joinToString(" ")
                    ordered
                } else {
                    val candidates = (listOfNotNull(replacement) + options).distinct()
                    if (original == null) candidates.take(2)
                    else (candidates.filterNot { it == original }.take(1) + original)
                }
                bar.showWords(word, ranked)
            }
        }
    }

    private fun updateAutoShift(collapsed: Boolean = true) {
        val active = canLearn && composing.isEmpty() && emojis?.visibility != View.VISIBLE
        val capitalize = active && !searchField && !emailField && preferences.getBoolean("auto_capitalize", true)
        val predict = active && collapsed && activeLanguage.hasDictionary &&
            typingBar?.visibility == View.VISIBLE && preferences.getBoolean("next_word", true)
        val before = if (capitalize || predict) currentInputConnection?.getTextBeforeCursor(64, 0) else null
        val nextContext = when {
            predict -> predictionContext(before)
            canLearn && composing.isNotEmpty() && collapsed -> contextWords
            else -> ""
        }
        if (nextContext != contextWords) {
            cachedPredictions = ""
            if (nextContext.substringAfterLast(' ').lowercase() != previousConfirmed) previousConfirmed = null
            contextWords = nextContext
            typingBar?.let { updateWords(it) }
        }
        keyboard?.showAutoShift(capitalize && sentenceStart(before))
    }

    private fun acceptWord(word: String) {
        if (!canLearn || !isInputViewShown || word.isEmpty()) return
        val connection = currentInputConnection ?: return
        if (composing.isEmpty() && (contextWords.isEmpty() ||
                !connection.getSelectedText(0).isNullOrEmpty() ||
                predictionContext(connection.getTextBeforeCursor(64, 0)) != contextWords)) return
        voice.cancel()
        undo = null
        if (writeWord(connection, "$word ")) {
            remember(word)
            composing = ""
        }
    }

    private fun openSettings() {
        voice.cancel()
        emojis?.close()
        typingBar?.expand(true)
        currentInputConnection?.let { commitComposition(it) }
        startActivity(Intent(this, TypingSettings::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun glideEnabled() = canLearn && emojis?.visibility != View.VISIBLE &&
        activeLanguage == KeyboardLanguage.EN && preferences.getBoolean("glide", false)

    private fun cursorEnabled() = canCompose && isInputViewShown && emojis?.visibility != View.VISIBLE

    private fun moveCursor(key: Int, steps: Int, fromAccessibility: Boolean): Boolean {
        if (!cursorEnabled()) return false
        undo = null
        val connection = currentInputConnection ?: return false
        val move = Runnable {
            if (!cursorEnabled() || currentInputConnection !== connection) return@Runnable
            val vertical = key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
            if (vertical && (!canLearn ||
                (currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0)) return@Runnable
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
        if (!byWord || !canLearn || !cursorEnabled() || composing.isNotEmpty()) {
            type(BACKSPACE)
            return
        }
        val connection = currentInputConnection ?: return
        lastSpaceAt = 0L
        voice.cancel()
        undo = null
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
        undo = null
        val decoded = decodeGlide(visits) ?: return
        val word = when {
            keyboard?.capsLocked == true -> decoded.uppercase()
            capitalize -> decoded.replaceFirstChar { it.uppercaseChar() }
            else -> decoded
        }
        val text = if (composing.isEmpty()) "$word " else "$composing $word "
        if (writeWord(connection, text)) composing = ""
    }

    private fun type(key: Int) {
        if (key == BACKSPACE) keyboard?.profile?.interrupt(true, SystemClock.uptimeMillis())
        else if (key !in 'a'.code..'z'.code && key !in 'A'.code..'Z'.code) keyboard?.profile?.interrupt()
        var last = undo
        undo = null
        if (key != ' '.code) lastSpaceAt = 0L
        val connection = currentInputConnection ?: run { composing = ""; return }
        if (key == EMOJI) voice.cancel()
        if (canCompose && emojis?.handle(key, canLearn, canLearn && activeLanguage.hasDictionary) == true) return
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
            previousConfirmed = null
            activeLanguage = next
            preferences.edit().putString(ACTIVE_LANGUAGE, next.tag).apply()
            showKeyboard()
            return
        }
        if (directTelex && composing.isNotEmpty()) {
            if (connection.matchesSuffix(visibleWord) == false) composing = ""
            if (key == BACKSPACE && deferredSuffix != null) composing = ""
        }
        if (key == BACKSPACE && composing.isEmpty()) {
            if (last != null && reopenWord(connection, last)) return
            sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL)
            return
        }
        if (key == ' '.code) {
            connection.beginBatchEdit()
            try {
                if (commitComposition(connection, applyCorrection = true, space = true)) typeSpace(connection)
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
        val vniDigit = vni && canCompose && composing.isNotEmpty() && key in '0'.code..'9'.code
        if (key >= 0 && !key.toChar().isLetter() && !vniDigit) {
            insertText(key.toChar().toString())
            return
        }
        if (!canCompose || !activeLanguage.hasDictionary && expansions.isEmpty()) {
            connection.commitText(key.toChar().toString(), 1)
            return
        }
        if (composing.isEmpty() && telex && !vni && last?.resumesOn(key) == true &&
            edit(last.new, key, inputMode)?.length == last.new.length && reopenWord(connection, last)) {
            last = null
        }
        val old = composing
        val keys = if (telex && (canLearn || bilingual) || canLearn && expansions.isNotEmpty())
            literalKeys(literal, old, key) else ""
        val next = if (bilingual && !literalW(old) && key != BACKSPACE && keys.isNotEmpty()) edit(keys, key, 3)
            else edit(old, key, inputMode)
        if (next == null) return
        if (vniDigit && next.endsWith(key.toChar())) {
            insertText(key.toChar().toString())
            return
        }
        val written = if (directTelex) {
            val before = visibleWord
            when (connection.writeSearchWord(before, next)) {
                SearchEdit.WRITTEN -> { deferredSuffix = null; true }
                SearchEdit.UNAVAILABLE -> {
                    // Append a literal key rather than guessing what to erase.
                    // Reconcile on the next verified selection, restart or key.
                    if (key == BACKSPACE) {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                        false
                    } else if (connection.commitText(key.toChar().toString(), 1) && before.length < 64) {
                        deferredSuffix = before + key.toChar()
                        true
                    } else false
                }
                SearchEdit.CHANGED, SearchEdit.FAILED -> false
            }
        } else connection.setComposingText(next, 1)
        literal = keys
        composing = if (written) next else ""
        if (!directTelex && next.isEmpty()) connection.finishComposingText()
        if (written && telex) undo = last?.afterEdit(next, key)
    }

    private fun retryDeferredWord(connection: InputConnection) {
        val before = deferredSuffix ?: return
        when (connection.writeSearchWord(before, composing)) {
            SearchEdit.WRITTEN -> deferredSuffix = null
            SearchEdit.CHANGED -> composing = ""
            else -> Unit
        }
    }

    private fun reopenWord(connection: InputConnection, last: SpaceUndo): Boolean {
        if (!canCompose || connection.matchesSuffix(last.new + " ") != true) return false
        connection.beginBatchEdit()
        try {
            if (last.old == last.new && (directTelex || last.caret > last.old.length)) {
                if (!connection.deleteSurroundingText(1, 0)) return false
                val end = last.caret - 1
                if (directTelex || connection.setComposingRegion(end - last.old.length, end)) {
                    literal = last.keys
                    composing = last.old
                }
            } else {
                if (!connection.deleteSurroundingText(last.new.length + 1, 0)) return false
                if (telex && connection.setComposingText(last.old, 1)) {
                    // Do not immediately expand an undone shortcut again on the next space.
                    literal = if (last.old == last.new) last.keys else ""
                    composing = last.old
                } else if (!connection.commitText(last.old, 1)) connection.commitText(last.new + " ", 1)
            }
            previousConfirmed = null
            return true
        } finally {
            connection.endBatchEdit()
        }
    }

    // Live search widgets may discard composing spans on each query update.
    // Only replace the changed suffix of text this IME just inserted.
    private fun writeWord(connection: InputConnection, text: String): Boolean {
        if (!directTelex || composing.isEmpty()) return connection.commitText(text, 1)
        return connection.writeSearchWord(visibleWord, text) == SearchEdit.WRITTEN
    }

    private fun typeSpace(connection: InputConnection) {
        val now = SystemClock.uptimeMillis()
        val shortcut = canLearn && !searchField && preferences.getBoolean("double_space_period", true)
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
        val inserted = connection.commitText(" ", 1)
        if (!inserted) undo = null
        if (inserted && shortcut) {
            lastSpaceAt = now
            spaceCaret = -1
        }
    }

    private fun insertText(text: String): Boolean {
        undo = null
        lastSpaceAt = 0L
        val connection = currentInputConnection ?: return false
        return commitComposition(connection) && connection.commitText(text, 1)
    }

    private fun habits(): Habits? {
        if (!canLearn || searchField || !activeLanguage.hasDictionary ||
            !preferences.getBoolean("personalization", false)) return null
        val key = if (telex) "habits_vi" else "habits_en"
        return profiles.getOrPut(key) { Habits(preferences.getString(key, null).orEmpty()) }
    }

    private fun remember(word: String) {
        val profile = habits() ?: return
        val pair = confirmedPair
        val previous = previousConfirmed
        previousConfirmed = null
        if (word.length !in 1..24) return
        val lower = word.lowercase()
        if (correct(lower, telex, "", false) != lower) return
        previousConfirmed = lower
        // Only learn adjacent words confirmed in this editor and language.
        if (previous == null || previous != contextWords.substringAfterLast(' ').lowercase()) return
        val tail = contextWords.lowercase().split(' ').takeLast(2).joinToString(" ")
        profile.record(contextWords, lower, pair?.takeIf { it == tail })
        confirmedPair = "$previous $lower"
        handler.removeCallbacks(flushHistory)
        handler.postDelayed(flushHistory, 5000)
    }

    private fun saveHistory() {
        handler.removeCallbacks(flushHistory)
        if (!preferences.getBoolean("personalization", false)) return
        for ((key, profile) in profiles) if (profile.dirty) {
            preferences.edit().putString(key, profile.snapshot()).apply()
            profile.markSaved()
        }
    }

    private fun learnedWords() = if (!searchField && preferences.getBoolean("personalization", false)) {
        preferences.getStringSet(if (telex) "learned_vi" else "learned_en", emptySet()).orEmpty()
    } else emptySet()

    private fun commitComposition(
        connection: InputConnection, applyCorrection: Boolean = false, space: Boolean = false,
    ): Boolean {
        if (composing.isEmpty()) return true
        if (deferredSuffix != null) {
            retryDeferredWord(connection)
            if (deferredSuffix != null || composing.isEmpty()) {
                // A permanently write-only editor keeps the literal spelling.
                composing = ""
                return true
            }
        }
        val typed = edit(composing, COMMIT, inputMode) ?: return false
        val ordinary = canLearn && !searchField && !emailField
        val shortcut = if (space && ordinary) expansions[literal.lowercase()] else null
        if (shortcut != null) {
            if (!writeWord(connection, shortcut)) return false
            if (space) undo = spaceUndo(literal, shortcut, literal, telex)
            previousConfirmed = null
            composing = ""
            return true
        }
        val english = literalW(typed) || (bilingual && literal == typed && englishLiteral(typed))
        val useDictionary = applyCorrection && ordinary && activeLanguage.hasDictionary && !english
        val replace = useDictionary && preferences.getBoolean("correction", false)
        val learn = useDictionary && !searchField && preferences.getBoolean("personalization", false)
        val storage = if (telex) "learned_vi" else "learned_en"
        val learned = if (learn) learnedWords() else emptySet()
        val candidate = if (replace || learn) correct(typed, telex, learned.joinToString(" "), replace) else null
        val committed = writeWord(connection, candidate ?: typed)
        if (committed) {
            if (space && (ordinary || telex)) undo = spaceUndo(typed, candidate ?: typed, literal, telex)
            if (learn && (candidate == null || candidate == typed)) remember(typed)
            composing = ""
        }
        if (committed && learn && candidate == typed && typed !in learned && learned.size < 128) {
            preferences.edit().putStringSet(storage, learned + typed).apply()
        }
        return committed
    }
}
