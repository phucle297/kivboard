package com.kivboard.android

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val KEYBOARD_HEIGHT = "keyboard_height_percent"
internal const val SPLIT_LANDSCAPE = "split_landscape"
internal const val NUMBER_ROW = "number_row"
internal const val DIGITS = "1234567890"
internal fun editorActionIcon(action: Int): Int? = when (action) {
    EditorInfo.IME_ACTION_SEARCH -> R.drawable.key_search
    EditorInfo.IME_ACTION_DONE -> R.drawable.key_done
    EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEND,
    EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_PREVIOUS -> null
    else -> R.drawable.key_enter
}

internal fun primarySymbols(numberRow: Boolean, includeComma: Boolean = false): String {
    val page = if (numberRow) "!@#$%^&*()" + "-/:;[]{}\"" + "?'_+=<>"
        else DIGITS + "-/:;()&@\"" + "?!'#+=*"
    // The equals sign is also on the second symbols page.
    return if (includeComma) page.replace('=', ',') else page
}

// Each symbols page reuses 26 physical slots, even on larger alphabets.
// Keep combining marks as individual keys so Android can shape the result.
internal fun KeyboardLanguage.extraPages(): List<String> =
    accents.split('|').filter { it.isNotEmpty() }.flatMap { page ->
        listOf(page, page.map(::capital).joinToString("")).distinct()
    }

internal const val MIN_KEYBOARD_HEIGHT = 80
internal const val MAX_KEYBOARD_HEIGHT = 125
internal const val DEFAULT_KEYBOARD_HEIGHT = 100
private const val HEIGHT_SCALE = 0.90f

internal fun rescaleLegacyHeight(percent: Int) =
    (percent / HEIGHT_SCALE).roundToInt().coerceIn(MIN_KEYBOARD_HEIGHT, MAX_KEYBOARD_HEIGHT)

internal const val KEYCAP_SIZE = "keycap_size"
// Preserve saved levels 1–4. The retired level 0 maps to the first stop.
internal const val MIN_KEYCAP_SIZE = 1
internal const val DEFAULT_KEYCAP_SIZE = 4
internal const val MAX_KEYCAP_SIZE = 5

internal fun android.content.SharedPreferences.savedKeycapSize() =
    getInt(KEYCAP_SIZE, DEFAULT_KEYCAP_SIZE).coerceIn(MIN_KEYCAP_SIZE, MAX_KEYCAP_SIZE)

internal fun keycapInsetX(size: Int) = if (size == MAX_KEYCAP_SIZE) 1 else 4 - size / 2

internal fun keycapInsetY(size: Int, landscape: Boolean) =
    if (landscape) (6 - size) / 2f else (6 - size).toFloat()

internal fun keyboardRowHeight(screenHeightDp: Int, percent: Int, landscape: Boolean = false): Int {
    val normal = if (landscape) (screenHeightDp / 12).coerceIn(28, 42) else (screenHeightDp / 8).coerceIn(35, 54)
    val maximum = (screenHeightDp / if (landscape) 10 else 7).coerceAtLeast(normal)
    return (normal * HEIGHT_SCALE * percent.coerceIn(MIN_KEYBOARD_HEIGHT, MAX_KEYBOARD_HEIGHT) / 100f)
        .roundToInt().coerceIn(28, maximum)
}

// Portrait Safari keyboard on iPhone 15 Plus, measured at 738 × 1600 and
// normalized to 1290 px wide. The 10 letter columns span 1269 px.
internal class PortraitKeys(width: Int, model: String) {
    // Android density is a UI preference. On PKU110 use panel PPI and
    // account for a lower rendering resolution on the same physical panel.
    private val scale = if (model.equals("PKU110", ignoreCase = true)) {
        width / 1440f * (510f / 460f)
    } else width / 1290f

    val sidePadding = ((width - 1269 * scale) / 2).roundToInt()
    val letterWidth = (108 * scale).roundToInt()
    val shiftWidth = (146 * scale).roundToInt()
    val cornerRadius = 23 * scale
    // Period is as wide as emoji, so Space sits centred between them.
    // Its extra width comes from Space, keeping Return in place.
    val spaceRowWeights = listOf(91, 91, 327, 91, 126)
    // Split the emoji and period cells equally between Q and Z. Their faces
    // use letterWidth, leaving 123 and Enter at the QWERTY widths.
    val dvorakSpaceWeights = listOf(91, 76, 357, 76, 126)
    val gapX = (19 * scale).roundToInt()
    val gapY = rowHeight(100) - (135 * scale).roundToInt()

    // Centres on the reference are 73 px from the screen edges. The
    // optional dismiss key occupies part of the otherwise empty middle.
    fun utilityWeights(hide: Boolean) = if (hide) listOf(134, 134, 324, 134) else listOf(134, 458, 134)

    // Drawable viewports include transparent margins. Size them independently
    // of Android's dp density, leaving the full button available for taps.
    private fun icon(width: Int, height: Int, dy: Int = 0) =
        IconSize((width * scale).roundToInt(), (height * scale).roundToInt(), (dy * scale).roundToInt())

    data class IconSize(val width: Int, val height: Int, val offsetY: Int)
    val shiftIcon = icon(70, 65, 1)
    val deleteIcon = icon(68, 76, 1)
    val emojiIcon = icon(65, 66, -2)
    val enterIcon = icon(65, 65)
    val globeIcon = icon(93, 92, 25)
    val voiceIcon = icon(92, 95, 23)

    fun rowHeight(percent: Int) =
        (168 * scale * percent.coerceIn(MIN_KEYBOARD_HEIGHT, MAX_KEYBOARD_HEIGHT) / 100).roundToInt()
}

// An odd gap needs one extra pixel on just one side of the face. The
// button still fills its entire cell, including the space between faces.
private class Keycap(cap: Drawable) : DrawableWrapper(cap) {
    var gapX = 0
        private set
    var gapY = 0
        private set
    var offsetX = 0
        private set

    fun setGaps(x: Int, y: Int, offset: Int) {
        if (gapX == x && gapY == y && offsetX == offset) return
        gapX = x
        gapY = y
        offsetX = offset
        onBoundsChange(bounds)
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        val x = gapX.coerceAtMost(bounds.width())
        val y = gapY.coerceAtMost(bounds.height())
        val left = (x / 2 + offsetX).coerceIn(0, x)
        drawable?.setBounds(bounds.left + left, bounds.top + y / 2,
            bounds.right - (x - left), bounds.bottom - (y - y / 2))
    }
}

// Constructed only by the IME with required callbacks, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
internal class KeyboardView(
    context: Context,
    val palette: KeyboardTheme,
    val letterRows: List<String>,
    val split: Boolean,
    oneHanded: Boolean,
    inputLanguage: KeyboardLanguage,
    val hasHideKey: Boolean,
    val hasNumberRow: Boolean,
    val numberPad: NumberPad?,
    private val action: Int,
    val profileKey: String,
    var profile: TouchProfile,
    onKey: (Int) -> Unit,
    openSettings: () -> Unit,
    private val glideEnabled: () -> Boolean,
    private val onGlide: (String, Boolean) -> Unit,
    private val cursorEnabled: () -> Boolean,
    private val moveCursor: (key: Int, steps: Int, fromAccessibility: Boolean) -> Boolean,
    private val deleteRepeatedly: (byWord: Boolean) -> Unit,
    private val likelyLetters: () -> FloatArray?,
    private val swipeDelete: () -> Boolean,
    private val vibrateEnabled: () -> Boolean,
    private val keyPreviewEnabled: () -> Boolean,
) : ViewGroup(context) {
    var inputLanguage = inputLanguage
        private set

    fun switchLanguage(language: KeyboardLanguage, adapt: Boolean, allowEmoji: Boolean) {
        // The caller reuses a layout only when its letters and accent pages match.
        inputLanguage = language
        resetLayer()
        resetTouch(adapt, allowEmoji)
    }

    private data class Key(val label: String, val code: Int, val weight: Int = 2, val description: String? = null)

    private val shiftCode = -8
    private val symbolsCode = -9
    private val portrait = resources.configuration.let {
        if (!oneHanded && !split && numberPad == null && it.orientation == Configuration.ORIENTATION_PORTRAIT &&
            it.smallestScreenWidthDp < 600 && it.screenHeightDp >= it.screenWidthDp * 1.5f
        ) PortraitKeys(resources.displayMetrics.widthPixels, Build.MODEL) else null
    }
    private val extraPages = inputLanguage.extraPages()
    private val usesExtraShift = !inputLanguage.hasCase && extraPages.isNotEmpty()
    private val symbolKeys = listOf(
        primarySymbols(hasNumberRow, includeComma = portrait != null),
        "[]{}#%^*+=" + "_\\|~<>€£¥" + "•©®™§°…",
    ) + extraPages.map { (it + primarySymbols(hasNumberRow)).take(26) }
    private val symbolPageLabels = listOf("123", "#+=") + extraPages.mapIndexed { index, page ->
        if (page.first().isLetter()) page.take(2) else "${index + 1}/${extraPages.size}"
    }
    private val symbolPageDescriptions = listOf(context.getString(R.string.key_numbers), context.getString(R.string.key_more_symbols)) +
        extraPages.indices.map { "${inputLanguage.title} ${it + 1}" }
    private val nextSymbolPage get() = (symbolPage + 1) % symbolKeys.size
    private var symbolPage = 0
    private var preview: PopupWindow? = null
    private var variantsMenu: android.widget.PopupMenu? = null
    private var trackpad = false
    private var cursorTick: Runnable? = null
    private var deleteTick: Runnable? = null
    private val shiftState = ShiftState(ViewConfiguration.getDoubleTapTimeout().toLong())
    private val shifted get() = shiftState.shifted
    val capsLocked get() = shiftState.locked
    private var symbols = false
        set(value) {
            if (field != value && symbolGrid !== baseGrid) requestLayout()
            field = value
        }
    private val numberRows = if (hasNumberRow) listOf(DIGITS.map { Key(it.toString(), it.code) }) else emptyList()
    private val actionLabel = when (action) {
        EditorInfo.IME_ACTION_SEARCH -> R.string.action_search
        EditorInfo.IME_ACTION_GO -> R.string.action_go
        EditorInfo.IME_ACTION_SEND -> R.string.action_send
        EditorInfo.IME_ACTION_NEXT -> R.string.action_next
        EditorInfo.IME_ACTION_PREVIOUS -> R.string.action_prev
        EditorInfo.IME_ACTION_DONE -> R.string.action_done
        else -> null
    }?.let { context.getString(it) }
    private val actionIcon = editorActionIcon(action)

    private fun enterKey(weight: Int = 2) = Key(
        if (actionIcon != null) "" else actionLabel.orEmpty(),
        ENTER, weight, actionLabel ?: context.getString(R.string.key_enter),
    )

    private fun numericRows(pad: NumberPad, symbolPage: Boolean): List<List<Key?>> {
        fun key(char: Char, weight: Int = 2) = Key(char.toString(), char.code, weight)
        val top = if (symbolPage) NUMBER_PAD_SYMBOLS else DIGITS.take(9).chunked(3)
        // Both pages share one button. updateKeys changes its label.
        val toggle = Key("#+=", symbolsCode, description = context.getString(R.string.key_more_symbols))
        // The space left of Hide and Enter, so neither moves between fields or pages.
        val left = when {
            pad.phone -> if (symbolPage) listOf(null, null) else listOf(key('+'), key('*', 1), key('#', 1))
            hasHideKey -> listOf(null)
            else -> emptyList()
        }
        return top.map { row -> row.map { key(it) } } + listOf(
            listOf(toggle, key(if (symbolPage) '!' else '0'),
                Key("", BACKSPACE, description = context.getString(R.string.key_backspace))),
            left + listOfNotNull(
                Key("", HIDE_KEYBOARD, description = context.getString(R.string.key_hide)).takeIf { hasHideKey }, enterKey()),
        )
    }

    private fun textRows(layout: List<String>, besideSpace: String = "") = numberRows + layout.mapIndexed { row, letters ->
        val keys = letters.map { Key(it.toString(), it.code) }
        val side = if (row == 2) (10 - letters.length).coerceAtLeast(2) else 10 - letters.length
        when {
            row == 2 -> listOf(Key("", shiftCode, side, context.getString(R.string.key_shift))) + keys + Key("", BACKSPACE, side, context.getString(R.string.key_backspace))
            side > 0 -> listOf(null) + keys + null
            else -> keys
        }
    } + listOf(
        buildList {
            add(Key("123", symbolsCode, 3, context.getString(R.string.key_numbers_symbols)))
            if (portrait == null || besideSpace.isEmpty()) add(Key("", EMOJI, description = context.getString(R.string.tool_emoji)))
            if (besideSpace.isNotEmpty()) add(Key(besideSpace.first().toString(), besideSpace.first().code))
            else if (portrait == null) add(Key(",", ','.code))
            add(Key("VI", ' '.code, 8, context.getString(R.string.key_space)))
            val right = besideSpace.lastOrNull() ?: '.'
            add(Key(right.toString(), right.code))
            add(enterKey(3))
        },
        listOfNotNull(Key("", LANGUAGE, 4), Key("", HIDE_KEYBOARD, 4, context.getString(R.string.key_hide)).takeIf { hasHideKey }) +
            listOf(null, Key("", VOICE, 4)),
    )
    private lateinit var emoji: Button
    private lateinit var microphone: Button
    private lateinit var language: Button
    private lateinit var shift: Button
    private lateinit var mode: Button
    private var period: Button? = null
    private lateinit var space: Button
    private val mobile = MobileLayout(letterRows)
    private val rows = if (numberPad != null) numericRows(numberPad, symbolPage = false) else textRows(mobile.rows, mobile.besideSpace)
    private val symbolRows = when {
        numberPad != null -> numericRows(numberPad, symbolPage = true)
        mobile.rows == letterRows && inputLanguage.latin -> rows
        else -> textRows(symbolSlotRows(letterRows))
    }
    // Put the 26 letters in symbol-slot order. Extra punctuation is only on ABC.
    private val keys = if (symbolRows === rows) rows.flatten().filterNotNull() else
        (symbolRows + rows).flatten().filterNotNull().distinctBy { it.code }
    private val marks = keys.indices.filter { numberPad == null && keys[it].label.length == 1 &&
        keys[it].label[0] in mobile.rows[0] && shiftedMark(keys[it].label[0]) != null }
    val rowCount get() = rows.size
    private val spaceRow = numberRows.size + letterRows.size
    private data class Grid(val weights: IntArray, val keyCells: IntArray)

    // A missing cell hides the button on that layer without changing its listener.
    private fun gridFor(layout: List<List<Key?>>): Grid {
        val cells = IntArray(keys.size) { -1 }
        val slots = keys.withIndex().associate { it.value.code to it.index }
        var cell = 0
        val weights = buildList {
            layout.forEachIndexed { index, row ->
                if (index != 0) add(0)
                val splitAt = if (split && numberPad == null && index < spaceRow) (row.size + 1) / 2 else -1
                val widths = when {
                    portrait != null && index == spaceRow -> if (mobile.dvorak && layout === rows)
                        portrait.dvorakSpaceWeights else portrait.spaceRowWeights
                    portrait != null && index == rows.lastIndex -> portrait.utilityWeights(hasHideKey)
                    split && numberPad == null && index == spaceRow -> listOf(3, 2, 2, 10, 2, 5)
                    else -> null
                }
                row.forEachIndexed { column, key ->
                    if (column == splitAt) {
                        add(4)
                        cell++
                    }
                    if (key != null) cells[slots.getValue(key.code)] = cell
                    add(widths?.get(column) ?: key?.weight ?: when {
                        numberPad != null -> 2
                        index == rows.lastIndex -> if (hasHideKey) 8 else 12
                        else -> 1
                    })
                    cell++
                }
            }
        }
        return Grid(weights.toIntArray(), cells)
    }
    private val baseGrid = gridFor(rows)
    private val symbolGrid by lazy { if (symbolRows === rows) baseGrid else gridFor(symbolRows) }
    private val grid get() = if (symbols) symbolGrid else baseGrid
    private val letters = keys.indices.filter { index ->
        val code = keys[index].code
        numberPad == null && code > 0 && letterRows.any { code.toChar() in it }
    }
    private fun letterOf(index: Int) = keys[letters[index]].code.toChar()
    private var bounds: IntArray? = null
    private val letterBounds = IntArray(letters.size * 4)
    var heightPercent = DEFAULT_KEYBOARD_HEIGHT
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }
    var keycapSize = DEFAULT_KEYCAP_SIZE
        set(value) {
            val size = value.coerceIn(MIN_KEYCAP_SIZE, MAX_KEYCAP_SIZE)
            if (field == size) return
            field = size
            requestLayout()
        }
    private val sidePadding = portrait?.sidePadding ?: dp(4)
    var resizing = false
        set(value) {
            field = value
            if (value) cancelKeyHolds()
            importantForAccessibility = if (value) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                else IMPORTANT_FOR_ACCESSIBILITY_AUTO
            invalidate()
        }
    private val resizeOutline = Paint().apply {
        color = palette.accent
        style = Paint.Style.STROKE
        strokeWidth = dp(2).toFloat()
    }
    private val labelPaint = Paint()
    private val labelMetrics = Paint.FontMetrics()
    private var adapt = false
    private val visits = StringBuilder()
    private external fun fit(weights: IntArray, width: Int, height: Int): IntArray?
    private external fun adaptTap(bounds: IntArray, index: Int, x: Float, y: Float, state: FloatArray,
        prior: FloatArray?, learn: Boolean): Int

    private fun adjustedTap(index: Int, x: Float, y: Float): Int {
        // The model covers A to Z. The bounds follow this layout's own order.
        val prior = likelyLetters()?.takeIf { letters.all { keys[it].code in 'a'.code..'z'.code } }?.let { likely ->
            FloatArray(letters.size) { likely[letterOf(it) - 'a'] }
        }
        return adaptTap(letterBounds, index, x, y, profile.state, prior, false)
    }

    // The key under the newest finger. It types when that finger lifts or when
    // another one lands, so overlapping taps keep the order they started in.
    private var held: KeyButton? = null

    private abstract inner class KeyButton(context: Context) : Button(context) {
        abstract val rollsOver: Boolean
        private var typed = false

        // The key a tap near the edge types instead of this one. It shows the
        // press, while this button keeps its own pressed flag to click.
        private var showsOn: KeyButton? = null
        private var shownFor = 0
        open val pressTarget: KeyButton get() = this

        override fun setPressed(pressed: Boolean) {
            val target = if (pressed) pressTarget.takeIf { it !== this } else null
            val old = showsOn
            if (old !== target) {
                showsOn = target
                if (old != null) old.shownFor--
                if (target != null) target.shownFor++
                old?.refreshDrawableState()
                target?.refreshDrawableState()
                refreshDrawableState()
            }
            super.setPressed(pressed)
        }

        // Also runs from the superclass constructor, before the fields are set.
        override fun onCreateDrawableState(extraSpace: Int): IntArray {
            val lit = shownFor > 0 || isPressed && showsOn == null
            if (lit == isPressed) return super.onCreateDrawableState(extraSpace)
            val pressed = android.R.attr.state_pressed
            if (lit) return mergeDrawableStates(super.onCreateDrawableState(extraSpace + 1), intArrayOf(pressed))
            // Zeros end the list, so close the gap and pad the end.
            val state = super.onCreateDrawableState(extraSpace)
            return state.filter { it != pressed }.toIntArray().copyOf(state.size)
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    typed = false
                    held = if (isEnabled && rollsOver) this else null
                }
                MotionEvent.ACTION_MOVE -> {
                    // Button drops the tap once the finger leaves this area.
                    val slop = ViewConfiguration.get(context).scaledTouchSlop
                    if (event.x < -slop || event.x >= width + slop ||
                        event.y < -slop || event.y >= height + slop) release()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release()
            }
            // The finger may still rest on a key that already typed.
            if (typed) return true
            touched(event)
            return super.dispatchTouchEvent(event)
        }

        abstract fun touched(event: MotionEvent)

        override fun performLongClick() = super.performLongClick().also { if (it) release() }

        fun release() { if (held === this) held = null }

        fun typeNow() {
            release()
            typed = true
            // Stop the pending long press before typing.
            val now = SystemClock.uptimeMillis()
            val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            dismissPreview()
            performClick()
        }
    }

    init {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, palette.keyBackgroundColors())
        setPadding(sidePadding, dp(4), sidePadding, dp(4))
        if (Build.VERSION.SDK_INT >= 30) {
            setOnApplyWindowInsetsListener { _, insets ->
                applyKeyboardInsets(rootWindowInsets ?: insets)
                insets
            }
        }
        val variants = inputLanguage.variants()
        for ((index, key) in keys.withIndex()) {
            val letterIndex = letters.indexOf(index)
            val mark = index in marks
            val utility = key.code == LANGUAGE || key.code == VOICE || key.code == HIDE_KEYBOARD
            val done = key.code == ENTER && action == EditorInfo.IME_ACTION_DONE
            var touchX = Float.NaN
            var touchY = Float.NaN
            var selected = letterIndex
            addView(object : KeyButton(context) {
                // Keys that change what the other keys mean still act on release.
                override val rollsOver get() = when (key.code) {
                    symbolsCode, LANGUAGE, EMOJI, VOICE, HIDE_KEYBOARD -> false
                    shiftCode -> !symbols && !usesExtraShift
                    else -> true
                }

                override val pressTarget get() =
                    if (symbols || selected == letterIndex) this else getChildAt(letters[selected]) as KeyButton

                override fun touched(event: MotionEvent) {
                    if (letterIndex >= 0) {
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                // Freeze the preview and output at initial contact. Only a
                                // completed click may train the model, never a cancelled glide.
                                selected = letterIndex
                                touchX = Float.NaN
                                if (adapt && !symbols && bounds != null && width > 0 && height > 0) {
                                    touchX = left - this@KeyboardView.paddingLeft + event.x
                                    touchY = top - this@KeyboardView.paddingTop + event.y
                                    // The outer 12% can be remapped but never trains the profile.
                                    if (abs(event.x / width - 0.5f) >= 0.38f || abs(event.y / height - 0.5f) >= 0.38f) {
                                        selected = adjustedTap(letterIndex, touchX, touchY)
                                        touchX = Float.NaN
                                    }
                                }
                                if (variants.isNotEmpty()) isLongClickable = letterOf(selected) in variants
                                if (keyPreviewEnabled()) showPreview(getChildAt(letters[selected]) as Button)
                            }
                            MotionEvent.ACTION_UP -> dismissPreview()
                            MotionEvent.ACTION_CANCEL -> {
                                touchX = Float.NaN
                                selected = letterIndex
                                dismissPreview()
                            }
                        }
                    }
                    if (event.actionMasked == MotionEvent.ACTION_DOWN && isEnabled && vibrateEnabled()) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                }

                private fun icon(id: Int) = context.getDrawable(id)?.mutate()?.apply {
                    setTint(if (done) palette.doneInk else palette.ink)
                }
                private val keyIcon = when (key.code) {
                    LANGUAGE -> icon(R.drawable.key_globe)
                    VOICE -> icon(R.drawable.key_mic)
                    HIDE_KEYBOARD -> icon(R.drawable.key_hide_keyboard)
                    EMOJI -> icon(R.drawable.key_emoji)
                    BACKSPACE -> icon(R.drawable.key_backspace)
                    ENTER -> actionIcon?.let { icon(it) }
                    shiftCode -> icon(R.drawable.key_shift)
                    else -> null
                }
                private val activeShift = if (key.code == shiftCode) icon(R.drawable.key_shift_on) else null
                private val lockedShift = if (key.code == shiftCode) icon(R.drawable.key_caps_lock) else null
                private val iconSize = when (key.code) {
                    shiftCode -> portrait?.shiftIcon
                    BACKSPACE -> portrait?.deleteIcon
                    EMOJI -> portrait?.emojiIcon
                    ENTER -> portrait?.enterIcon
                    LANGUAGE, HIDE_KEYBOARD -> portrait?.globeIcon
                    VOICE -> portrait?.voiceIcon
                    else -> null
                }

                override fun onDraw(canvas: Canvas) {
                    if (trackpad) return
                    super.onDraw(canvas)
                    if (text.isNotEmpty()) return
                    val drawable = when {
                        key.code != shiftCode -> keyIcon
                        capsLocked -> lockedShift
                        shifted -> activeShift
                        else -> keyIcon
                    }
                    drawable?.let { icon ->
                        val face = background as Keycap
                        val cap = minOf(width - face.gapX, height - face.gapY).coerceAtLeast(0)
                        val limit = if (utility) minOf(width, height) else (cap * 0.76f).roundToInt()
                        val w = minOf(limit, iconSize?.width ?: icon.intrinsicWidth)
                        val h = minOf(limit, iconSize?.height ?: icon.intrinsicHeight)
                        val x = (width - w) / 2 + face.offsetX
                        val y = ((height - h) / 2 + (iconSize?.offsetY ?: 0)).coerceIn(0, height - h)
                        icon.setBounds(x, y, x + w, y + h)
                        icon.draw(canvas)
                    }
                }
            }.apply {
                if (baseGrid.keyCells[index] < 0) visibility = GONE
                text = key.label
                contentDescription = key.description
                isAllCaps = false
                typeface = Typeface.DEFAULT
                stateListAnimator = null
                setTextColor(palette.ink)
                minWidth = 0
                minimumWidth = 0
                setPadding(0, 0, 0, 0)
                if (portrait != null) {
                    includeFontPadding = false
                    letterSpacing = 0f
                    if (key.code == symbolsCode) textScaleX = 0.96f
                    if (key.code == ' '.code) {
                        gravity = Gravity.BOTTOM or Gravity.END
                        textScaleX = 0.72f
                        setTextColor((palette.ink and 0x00ffffff) or 0x43000000)
                    }
                }
                val cap = GradientDrawable().apply {
                    cornerRadius = portrait?.cornerRadius ?: dp(8).toFloat()
                    setColor(when (key.code) {
                        LANGUAGE, VOICE, HIDE_KEYBOARD -> palette.surface
                        shiftCode, BACKSPACE -> palette.modifier
                        ENTER -> if (done) palette.doneFill else palette.fill
                        in 'a'.code..'z'.code, in '0'.code..'9'.code, '*'.code, '#'.code, '+'.code, ' '.code, EMOJI, ','.code, '.'.code, '\''.code, ';'.code -> palette.letter
                        else -> if (letterIndex >= 0 || numberPad != null && key.code > 0) palette.letter else palette.action
                    })
                }
                backgroundTintList = null
                // The utility row shows the gradient through its ripple mask.
                val ripple = ColorStateList.valueOf(palette.ripple)
                background = Keycap(if (utility) RippleDrawable(ripple, null, cap) else RippleDrawable(ripple, cap, null))
                if (key.code == ' '.code) enableCursorDrag(this)
                if (key.code == BACKSPACE) enableDeleteRepeat(this)
                if (letterIndex >= 0 && variants.isNotEmpty()) {
                    setOnLongClickListener {
                        // Offer the accents of the letter this tap would type.
                        val choices = variants[letterOf(selected)]
                        if (symbols || choices == null) return@setOnLongClickListener false
                        dismissPreview()
                        profile.interrupt()
                        shiftState.interruptDoubleTap()
                        val values = if (shifted) choices.map(inputLanguage::capital) else choices
                        fun choose(value: Char) {
                            consumeShift()
                            onKey(value.code)
                        }
                        if (values.size == 1) choose(values.first())
                        else {
                            variantsMenu?.dismiss()
                            variantsMenu = android.widget.PopupMenu(context, getChildAt(letters[selected])).apply {
                                values.forEach { menu.add(it.toString()) }
                                setOnMenuItemClickListener { item -> choose(item.title!!.single()); true }
                                setOnDismissListener { variantsMenu = null }
                                show()
                            }
                        }
                        true
                    }
                    isLongClickable = key.code.toChar() in variants
                }
                if (portrait != null && key.code == '.'.code && !mark) {
                    setOnLongClickListener {
                        profile.interrupt()
                        shiftState.interruptDoubleTap()
                        onKey(','.code)
                        true
                    }
                }
                setOnClickListener {
                    if (key.code != BACKSPACE) profile.interrupt()
                    if (key.code != shiftCode) shiftState.interruptDoubleTap()
                    if (key.code == symbolsCode) {
                        symbols = !symbols
                        symbolPage = 0
                        shiftState.clearManual()
                        updateKeys()
                        return@setOnClickListener
                    }
                    if (key.code == shiftCode) {
                        when {
                            symbols -> symbolPage = nextSymbolPage
                            usesExtraShift -> {
                                symbols = true
                                symbolPage = 2
                            }
                            else -> shiftState.tap(SystemClock.uptimeMillis())
                        }
                        updateKeys()
                        return@setOnClickListener
                    }
                    val resolved = if (adapt) selected else letterIndex
                    if (!symbols && adapt && bounds != null && touchX.isFinite()) {
                        profile.beforeTap(SystemClock.uptimeMillis())
                        adaptTap(letterBounds, letterIndex, touchX, touchY, profile.state, null, true)
                    }
                    touchX = Float.NaN
                    selected = letterIndex
                    val code = when {
                        mark && !symbols -> text.single().code
                        letterIndex < 0 -> key.code
                        symbols -> symbolKeys[symbolPage][letterIndex].code
                        else -> {
                            val letter = letterOf(resolved)
                            if (shifted) inputLanguage.capital(letter).code else letter.code
                        }
                    }
                    if (!symbols && (letterIndex >= 0 || mark)) consumeShift()
                    onKey(code)
                }
                if (key.code == EMOJI) emoji = this
                if (key.code == VOICE) microphone = this
                if (key.code == symbolsCode) mode = this
                if (key.code == shiftCode) shift = this
                if (key.code == ' '.code) space = this
                if (key.code == '.'.code) period = this
                if (key.code == LANGUAGE) {
                    language = this
                    setOnLongClickListener {
                        openSettings()
                        true
                    }
                }
            })
        }
        if (numberPad == null && !inputLanguage.hasCase) updateKeys()
    }

    private fun updateKeys() {
        if (symbolRows !== rows) {
            val slots = grid.keyCells
            for (i in keys.indices) getChildAt(i).visibility = if (slots[i] < 0) GONE else VISIBLE
        }
        if (numberPad != null) {
            mode.text = if (symbols) "123" else "#+="
            mode.contentDescription = context.getString(if (symbols) R.string.key_numbers else R.string.key_more_symbols)
            return
        }
        for (i in marks) {
            val ch = keys[i].code.toChar()
            val manualShift = !symbols && (shiftState.singleShift || capsLocked)
            (getChildAt(i) as Button).text = (if (manualShift) shiftedMark(ch) ?: ch else ch).toString()
        }
        letters.forEachIndexed { index, key ->
            val letter = keys[key].code.toChar()
            (getChildAt(key) as Button).text = when {
                symbols -> symbolKeys[symbolPage].getOrNull(index) ?: letter
                shifted -> inputLanguage.capital(letter)
                else -> letter
            }.toString()
        }
        mode.text = if (symbols) "ABC" else "123"
        mode.contentDescription = context.getString(if (symbols) R.string.key_letters else R.string.key_numbers_symbols)
        shift.text = when {
            symbols -> symbolPageLabels[nextSymbolPage]
            usesExtraShift -> symbolPageLabels[2]
            else -> ""
        }
        shift.invalidate()
        shift.contentDescription = when {
            symbols -> symbolPageDescriptions[nextSymbolPage]
            usesExtraShift -> symbolPageDescriptions[2]
            capsLocked -> context.getString(R.string.caps_lock_on)
            shifted -> context.getString(R.string.key_shift_on)
            else -> context.getString(R.string.key_shift)
        }
        requestLayout()
    }

    fun showAutoShift(active: Boolean) {
        val previous = shifted
        shiftState.setAutomatic(active && inputLanguage.hasCase)
        if (previous != shifted) updateKeys()
    }

    private fun consumeShift() {
        val previous = shifted
        shiftState.consume()
        if (previous != shifted) updateKeys()
    }

    fun resetLayer(keepCapsLock: Boolean = false) {
        val refresh = symbols || shifted
        symbols = false
        if (keepCapsLock) shiftState.consume() else shiftState.reset()
        if (refresh) updateKeys()
    }

    @SuppressLint("ClickableViewAccessibility") // Button still owns taps and ACTION_CLICK.
    private fun enableCursorDrag(space: Button) {
        val left = AccessibilityNodeInfo.AccessibilityAction(R.id.move_cursor_left, context.getString(R.string.move_cursor_left))
        val right = AccessibilityNodeInfo.AccessibilityAction(R.id.move_cursor_right, context.getString(R.string.move_cursor_right))
        space.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                if (cursorEnabled()) {
                    info.addAction(left)
                    info.addAction(right)
                }
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                if (action == left.id || action == right.id) {
                    val key = if (action == left.id) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
                    return moveCursor(key, 1, true)
                }
                return super.performAccessibilityAction(host, action, args)
            }
        }
        val stepX = dp(6)
        val stepY = dp(24)
        val edge = dp(24)
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var anchorX = 0f
        var anchorY = 0f
        var edgeKey = 0
        var consumed = false
        space.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stopCursorHold()
                    consumed = false
                    anchorX = event.x
                    anchorY = event.y
                    edgeKey = 0
                    if (cursorEnabled()) {
                        cursorTick = object : Runnable {
                            override fun run() {
                                if (!cursorEnabled()) {
                                    stopCursorHold()
                                    return
                                }
                                if (!trackpad) {
                                    consumed = true
                                    held = null
                                    view.isPressed = false
                                    dismissPreview()
                                    showTrackpad(true)
                                }
                                if (edgeKey != 0) moveCursor(edgeKey, 3, false)
                                if (cursorTick === this) postDelayed(this, 70)
                            }
                        }.also {
                            val deadline = event.downTime + ViewConfiguration.getLongPressTimeout()
                            postDelayed(it, (deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L))
                        }
                    }
                }
                // Fast releases can deliver the last displacement only on UP.
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                    if (trackpad && cursorEnabled()) {
                        val dx = event.x - anchorX
                        val dy = event.y - anchorY
                        val x = event.x + view.left
                        if (x in edge.toFloat()..(width - edge).toFloat()) edgeKey = 0
                        // Follow the dominant axis and discard drift on the other one.
                        if (abs(dy) >= stepY && abs(dy) > abs(dx)) {
                            val steps = (dy / stepY).toInt().coerceIn(-32, 32)
                            anchorY += steps * stepY
                            anchorX = event.x
                            edgeKey = 0
                            moveCursor(if (steps < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN,
                                abs(steps), false)
                        } else {
                            val steps = (dx / stepX).toInt().coerceIn(-32, 32)
                            if (steps != 0) {
                                anchorX += steps * stepX
                                anchorY = event.y
                                edgeKey = when {
                                    x < edge && steps < 0 -> KeyEvent.KEYCODE_DPAD_LEFT
                                    x > width - edge && steps > 0 -> KeyEvent.KEYCODE_DPAD_RIGHT
                                    else -> 0
                                }
                                moveCursor(if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT,
                                    abs(steps), false)
                            }
                        }
                    } else if (!trackpad && cursorTick != null) {
                        // Rolling a thumb inside Space must not cancel a pending hold.
                        // Begin tracking at the activation point, without an initial jump.
                        if (event.x < -slop || event.x >= view.width + slop ||
                            event.y < -slop || event.y >= view.height + slop) {
                            stopCursorHold()
                        } else {
                            anchorX = event.x
                            anchorY = event.y
                        }
                    }
                    if (event.actionMasked == MotionEvent.ACTION_UP) stopCursorHold()
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> stopCursorHold()
            }
            consumed
        }
    }

    @SuppressLint("ClickableViewAccessibility") // Button still handles single taps and accessibility clicks.
    private fun enableDeleteRepeat(backspace: Button) {
        var consumed = false
        var startX = 0f
        var startY = 0f
        backspace.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stopDeleteHold()
                    consumed = false
                    startX = event.x
                    startY = event.y
                    val start = SystemClock.uptimeMillis()
                    deleteTick = object : Runnable {
                        override fun run() {
                            consumed = true
                            held = null
                            view.isPressed = false
                            val elapsed = SystemClock.uptimeMillis() - start
                            deleteRepeatedly(elapsed >= 1600)
                            if (deleteTick === this) postDelayed(this, if (elapsed < 900) 120 else 65)
                        }
                    }.also { postDelayed(it, ViewConfiguration.getLongPressTimeout().toLong()) }
                }
                MotionEvent.ACTION_MOVE -> if (event.x < 0 || event.x >= view.width || event.y < 0 || event.y >= view.height) {
                    stopDeleteHold()
                }
                MotionEvent.ACTION_UP -> {
                    stopDeleteHold()
                    if (!consumed && startX - event.x >= dp(48) && abs(startY - event.y) < dp(24) && swipeDelete()) {
                        consumed = true
                        view.isPressed = false
                        deleteRepeatedly(true)
                    }
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> stopDeleteHold()
            }
            consumed
        }
    }

    private fun showTrackpad(active: Boolean) {
        if (trackpad == active) return
        trackpad = active
        for (index in 0 until childCount) getChildAt(index).invalidate()
    }

    private fun stopCursorHold() {
        cursorTick?.let(::removeCallbacks)
        cursorTick = null
        showTrackpad(false)
    }

    private fun stopDeleteHold() {
        deleteTick?.let(::removeCallbacks)
        deleteTick = null
    }

    fun cancelKeyHolds() {
        variantsMenu?.dismiss()
        variantsMenu = null
        stopCursorHold()
        stopDeleteHold()
    }

    fun resetTouch(adapt: Boolean, allowEmoji: Boolean = adapt) {
        cancelKeyHolds()
        dismissPreview()
        if (numberPad != null) return
        emoji.isEnabled = allowEmoji
        emoji.alpha = if (allowEmoji) 1f else 0.4f
        microphone.isEnabled = adapt && inputLanguage.hasDictionary
        microphone.alpha = if (microphone.isEnabled) 1f else 0.4f
        this.adapt = adapt
        profile.interrupt()
        visits.clear()
    }

    private fun showPreview(key: Button) {
        dismissPreview()
        val width = maxOf(key.width, dp(44))
        val height = dp(52)
        val label = TextView(context).apply {
            text = key.text
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(palette.ink)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(palette.letter)
            }
        }
        preview = PopupWindow(label, width, height, false).apply {
            isTouchable = false
            animationStyle = 0
            elevation = dp(5).toFloat()
            showAsDropDown(key, (key.width - width) / 2, -key.height - height + dp(4))
        }
    }

    private fun dismissPreview() {
        preview?.dismiss()
        preview = null
    }

    private fun applyKeyboardInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT < 30) return
        val safe = insets.getInsetsIgnoringVisibility(
            WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
        setPadding(sidePadding + safe.left, dp(4), sidePadding + safe.right, dp(4) + safe.bottom)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // setInputView can replace the keyboard after the IME window has
        // already dispatched its insets, e.g. after a layout change on One UI.
        if (Build.VERSION.SDK_INT >= 30) {
            rootWindowInsets?.let(::applyKeyboardInsets)
            requestApplyInsets()
        }
    }

    override fun onDetachedFromWindow() {
        cancelKeyHolds()
        dismissPreview()
        super.onDetachedFromWindow()
    }

    fun showListening(active: Boolean) {
        if (numberPad != null) return
        microphone.text = if (active) "×" else ""
        microphone.contentDescription = context.getString(if (active) R.string.dictation_cancel else R.string.tool_voice)
    }

    fun emojiSearch(active: Boolean) {
        if (numberPad != null) return
        language.text = if (active) context.getString(R.string.abc) else ""
        language.isLongClickable = !active
        if (active) language.contentDescription = context.getString(R.string.emoji_letters)
    }

    fun showLanguage(next: KeyboardLanguage?) {
        if (numberPad != null) return
        space.text = inputLanguage.tag.uppercase()
        language.contentDescription = if (next != null) context.getString(R.string.key_switch, next.title)
            else context.getString(R.string.key_language_settings)
    }

    // Where a touch should land when it falls just outside a key.
    private val routed = PointF()

    // Route the staggered row's gutters and outer padding through normal Button
    // dispatch. Preserve the central split, system insets and the drawn keycaps.
    private fun reroute(x: Float, y: Float, landing: Boolean): Boolean {
        // Route the initial contact to Space so long-press cursor control
        // and cancellation still use normal button dispatch.
        val dot = period
        if (landing && adapt && !symbols && dot != null &&
            dot.left == space.right && dot.top == space.top && y >= dot.top && y < dot.bottom &&
            x >= dot.left && x < dot.left + profile.spaceExtension(dot.width)) {
            routed.set(space.right - 1f, y)
            return true
        }
        // Most events are already inside the row. Avoid scanning every key
        // on each move while gliding or using the space bar as a trackpad.
        if (y >= paddingTop && x >= paddingLeft + width / 10f &&
            x < width - paddingRight - width / 10f) return false
        val pad = sidePadding
        if (x < paddingLeft - pad || x >= width - paddingRight + pad || y < 0) return false
        val targetY = y.coerceAtLeast(paddingTop.toFloat())
        // Dvorak moves Q/Z and punctuation across rows, so child order isn't visual order.
        var left = width
        var right = 0
        for (i in 0 until childCount) {
            val key = getChildAt(i)
            if (key.visibility != VISIBLE || targetY < key.top || targetY >= key.bottom) continue
            left = minOf(left, key.left)
            right = maxOf(right, key.right)
        }
        if (right <= left) return false
        val targetX = x.coerceIn(left.toFloat(), right - 1f)
        routed.set(targetX, targetY)
        return x != targetX || y != targetY
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (resizing) return super.dispatchTouchEvent(event)
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_POINTER_DOWN) held?.typeNow()
        if (numberPad != null) return super.dispatchTouchEvent(event)
        val adjusted = if (event.pointerCount == 1) {
            if (!reroute(event.x, event.y, action == MotionEvent.ACTION_DOWN)) return super.dispatchTouchEvent(event)
            MotionEvent.obtain(event).apply { setLocation(routed.x, routed.y) }
        } else {
            rerouteEach(event) ?: return super.dispatchTouchEvent(event)
        }
        return try {
            super.dispatchTouchEvent(adjusted)
        } finally {
            adjusted.recycle()
        }
    }

    // Two thumbs often overlap. setLocation would move both, so rebuild the event.
    private fun rerouteEach(event: MotionEvent): MotionEvent? {
        val count = event.pointerCount
        var coords: Array<MotionEvent.PointerCoords>? = null
        for (i in 0 until count) {
            val landing = event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && i == event.actionIndex
            if (!reroute(event.getX(i), event.getY(i), landing)) continue
            val all = coords ?: Array(count) { at ->
                MotionEvent.PointerCoords().also { event.getPointerCoords(at, it) }
            }.also { coords = it }
            all[i].x = routed.x
            all[i].y = routed.y
        }
        val moved = coords ?: return null
        val pointers = Array(count) { at ->
            MotionEvent.PointerProperties().also { event.getPointerProperties(at, it) }
        }
        return MotionEvent.obtain(event.downTime, event.eventTime, event.action, count, pointers, moved,
            event.metaState, event.buttonState, event.xPrecision, event.yPrecision,
            event.deviceId, event.edgeFlags, event.source, event.flags)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (resizing) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                visits.clear()
                if (!symbols && !shiftState.singleShift && glideEnabled()) letterAt(event.x, event.y, false)?.let { visits.append(it) }
            }
            MotionEvent.ACTION_MOVE -> if (visits.isNotEmpty()) {
                recordMove(event)
                return visits.length > 1  // Android cancels the button's pending click.
            }
            else -> visits.clear()
        }
        return false
    }

    // Only intercepted glides and resize gestures reach this parent. Buttons own clicks.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (resizing) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (visits.isNotEmpty()) recordMove(event)
            MotionEvent.ACTION_UP -> {
                val end = letterAt(event.x, event.y, false)
                if (visits.isNotEmpty() && end != null) {
                    profile.interrupt()
                    recordLetter(end)
                    val capitalize = shifted
                    consumeShift()
                    onGlide(visits.toString(), capitalize)
                }
                visits.clear()
            }
            else -> visits.clear()
        }
        return true
    }

    private fun recordMove(event: MotionEvent) {
        for (i in 0 until event.historySize) {
            letterAt(event.getHistoricalX(i), event.getHistoricalY(i), true)?.let(::recordLetter)
        }
        letterAt(event.x, event.y, true)?.let(::recordLetter)
    }

    private fun recordLetter(letter: Char) {
        if (visits.length < 33 && visits.lastOrNull() != letter) visits.append(letter)
    }

    private fun letterAt(x: Float, y: Float, centerOnly: Boolean): Char? {
        for (index in letters) {
            val key = getChildAt(index)
            val marginX = if (centerOnly) key.width * 0.23f else 0f
            val marginY = if (centerOnly) key.height * 0.23f else 0f
            if (x >= key.left + marginX && x < key.right - marginX &&
                y >= key.top + marginY && y < key.bottom - marginY) return keys[index].code.toChar()
        }
        return null
    }

    fun rowHeightPx(percent: Int): Int = portrait?.rowHeight(percent) ?: resources.configuration.let {
        dp(keyboardRowHeight(it.screenHeightDp, percent, it.orientation == Configuration.ORIENTATION_LANDSCAPE))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        // Keep room for the editor on short displays, including landscape.
        val height = resolveSize(rowHeightPx(heightPercent) * rows.size + paddingTop + paddingBottom, heightMeasureSpec)
        val (weights, keyCells) = grid
        val cells = fit(weights, width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)
        bounds = cells
        if (cells != null && !symbols) letters.forEachIndexed { index, key ->
            val offset = keyCells[key] * 4
            cells.copyInto(letterBounds, index * 4, offset, offset + 4)
        }
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val insetX = dp(keycapInsetX(keycapSize))
        fun insetY(size: Int) =
            (resources.displayMetrics.density * keycapInsetY(size, landscape)).roundToInt().coerceAtLeast(1)
        val extraX = 2 * (insetX - dp(keycapInsetX(DEFAULT_KEYCAP_SIZE)))
        val gapY = if (portrait == null) insetY(keycapSize) * 2 else
            (portrait.gapY + 2 * (insetY(keycapSize) - insetY(DEFAULT_KEYCAP_SIZE))).coerceAtLeast(2)
        for (i in 0 until childCount) {
            if (keyCells[i] < 0) continue
            val offset = keyCells[i] * 4
            val w = if (cells == null) 0 else cells[offset + 2] - cells[offset]
            val h = if (cells == null) 0 else cells[offset + 3] - cells[offset + 1]
            val key = getChildAt(i) as Button
            val gapX = if (portrait == null) insetX * 2 else {
                val gap = when (keys[i].code) {
                    shiftCode, BACKSPACE -> w - portrait.shiftWidth
                    in 'a'.code..'z'.code -> w - portrait.letterWidth
                    in '0'.code..'9'.code -> w - portrait.letterWidth
                    else -> if (!symbols && i in marks) w - portrait.letterWidth else portrait.gapX
                }
                (gap + extraX).coerceAtLeast(2)
            }
            // Align the outer faces with Q and P without moving the shared
            // touch boundaries beside Z and M.
            val faceOffset = if (portrait == null) 0 else when (keys[i].code) {
                shiftCode -> (portrait.gapX - (w - portrait.shiftWidth)) / 2
                BACKSPACE -> ((w - portrait.shiftWidth) - portrait.gapX) / 2
                else -> 0
            }
            (key.background as Keycap).setGaps(gapX, gapY, faceOffset.coerceIn(-gapX / 2, gapX / 2))
            val nominalSp = when (keys[i].code) {
                in '0'.code..'9'.code -> 19f
                ENTER -> 14f
                symbolsCode -> if (portrait != null) 16.5f else 15f
                '.'.code -> if (portrait != null) 24f else 22f
                ' '.code, LANGUAGE -> 15f
                shiftCode -> if (symbols || !inputLanguage.hasCase) 13f else 22f
                else -> 22f
            }
            // Measured key cells include the background insets; fit labels inside the keycap.
            val capHeight = (h - gapY).coerceAtLeast(0)
            val capWidth = (w - gapX).coerceAtLeast(0)
            val metrics = resources.displayMetrics
            if (portrait != null) when (keys[i].code) {
                '.'.code -> key.setPadding(0, 0, 0, capHeight / 6)
                symbolsCode -> key.setPadding(0, 0, 0, capHeight / 38)
                shiftCode -> key.setPadding(0, 0, (-2 * faceOffset).coerceIn(0, gapX), 0)
            }
            if (portrait != null && keys[i].code in 'a'.code..'z'.code) {
                // Centre lowercase by x-height. Capitals and symbols use
                // the normal centred baseline.
                val lower = !symbols && !shifted
                key.setPadding(0, 0, 0, if (lower) (capHeight * 0.09f).roundToInt() else 0)
                val stretch = if (lower) 1.02f else 1f
                if (key.textScaleX != stretch) key.textScaleX = stretch
            }
            labelPaint.set(key.paint)
            labelPaint.textSize = when {
                portrait == null -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, nominalSp, metrics) *
                    capHeight / dp(if (landscape) 34 else 44)
                keys[i].code == ' '.code -> {
                    key.setPadding(0, 0, gapX / 2 + capHeight / 8, gapY / 2 + capHeight / 14)
                    capHeight * 0.285f
                }
                // At standard font scale the reference has a 72 px em
                // on a 135 px face. Honour Android's font size preference.
                else -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, nominalSp, metrics) /
                    (22f * metrics.density) * capHeight * (72f / 135f)
            }
            labelPaint.getFontMetrics(labelMetrics)
            val labelHeight = labelMetrics.bottom - labelMetrics.top
            val labelWidth = labelPaint.measureText(key.text, 0, key.text.length)
            val scale = minOf(1f, (capHeight - dp(2)).coerceAtLeast(0) / labelHeight.coerceAtLeast(1f),
                (capWidth - dp(2)).coerceAtLeast(0) / labelWidth.coerceAtLeast(1f))
            val sizePx = labelPaint.textSize * scale
            if (key.textSize != sizePx) key.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
            key.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val cells = bounds
        val keyCells = grid.keyCells
        for (i in 0 until childCount) {
            val offset = keyCells[i] * 4
            val child: View = getChildAt(i)
            if (cells == null || offset < 0) child.layout(0, 0, 0, 0)
            else child.layout(paddingLeft + cells[offset], paddingTop + cells[offset + 1],
                paddingLeft + cells[offset + 2], paddingTop + cells[offset + 3])
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (resizing) canvas.drawRect(paddingLeft.toFloat(), 1f,
            (width - paddingRight).toFloat(), (height - paddingBottom).toFloat(), resizeOutline)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
}
