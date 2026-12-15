package com.kivboard.android

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import kotlin.math.abs
import kotlin.math.roundToInt

internal class KeyboardView(
    context: Context,
    val palette: KeyboardTheme,
    val letterRows: List<String>,
    onKey: (Int) -> Unit,
    openSettings: () -> Unit,
    private val glideEnabled: () -> Boolean,
    private val onGlide: (String) -> Unit,
    private val cursorEnabled: () -> Boolean,
    private val moveCursor: (Int) -> Unit,
) : ViewGroup(context) {
    private data class Key(val label: String, val code: Int, val weight: Int = 1, val description: String? = null)

    private val rows = letterRows.map { letters ->
        letters.map { Key(it.toString(), it.code) }
    } + listOf(listOf(Key("VI", LANGUAGE), Key("⌫", BACKSPACE, description = "Backspace"),
        Key("☺", EMOJI, description = "Emoji search"), Key("Mic", VOICE), Key("Paste", PASTE), Key("Space", ' '.code, weight = 3), Key("↵", ENTER, description = "Enter")))
    private lateinit var emoji: Button
    private lateinit var paste: Button
    private lateinit var microphone: Button
    private lateinit var language: Button
    private val weights = rows.flatMapIndexed { index, row ->
        (if (index == 0) emptyList() else listOf(0)) + row.map { it.weight }
    }.toIntArray()
    private var bounds: IntArray? = null
    private val keys = rows.flatten()
    private val letterCount = keys.indexOfFirst { it.code < 0 }
    private var adapt = false
    private var bias = 0f
    private val visits = StringBuilder()
    private external fun fit(weights: IntArray, width: Int, height: Int): IntArray?
    private external fun adaptTap(bounds: IntArray, letters: Int, index: Int, x: Float, y: Float, bias: Float): FloatArray?

    init {
        setBackgroundColor(palette.surface)
        setPadding(dp(4), dp(4), dp(4), dp(4))
        if (Build.VERSION.SDK_INT >= 30) {
            setOnApplyWindowInsetsListener { view, insets ->
                val safe = (view.rootWindowInsets ?: insets)
                    .getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(4) + safe.left, dp(4), dp(4) + safe.right, dp(4) + safe.bottom)
                insets
            }
        }
        for ((index, key) in keys.withIndex()) {
            addView(Button(context).apply {
                text = key.label
                contentDescription = key.description
                isAllCaps = false
                textSize = if (key.code == PASTE) 11f else if (key.code == ' '.code || key.code == VOICE) 14f else 18f
                setTextColor(palette.ink)
                minWidth = 0
                minimumWidth = 0
                setPadding(0, 0, 0, 0)
                val cap = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(when (key.code) {
                        ENTER -> palette.enter
                        BACKSPACE, ' '.code -> palette.action
                        else -> palette.letter
                    })
                }
                backgroundTintList = null
                background = InsetDrawable(RippleDrawable(ColorStateList.valueOf(palette.ripple), cap, null), dp(2))
                var touchX = Float.NaN
                var touchY = Float.NaN
                if (index < letterCount) setOnTouchListener { _, event ->
                    touchX = if (event.actionMasked == MotionEvent.ACTION_UP) event.x else Float.NaN
                    touchY = if (event.actionMasked == MotionEvent.ACTION_UP) event.y else Float.NaN
                    false // Let Button own taps, feedback, and accessibility clicks.
                }
                if (key.code == ' '.code) enableCursorDrag(this)
                setOnClickListener {
                    val cells = bounds
                    val result = if (adapt && cells != null && touchX.isFinite()) {
                        adaptTap(cells, letterCount, index, left - this@KeyboardView.paddingLeft + touchX,
                            top - this@KeyboardView.paddingTop + touchY, bias)
                    } else null
                    touchX = Float.NaN
                    if (result != null) bias = result[1]
                    onKey(if (result == null) key.code else keys[result[0].toInt()].code)
                }
                if (key.code == EMOJI) emoji = this
                if (key.code == PASTE) paste = this
                if (key.code == VOICE) microphone = this
                if (key.code == LANGUAGE) {
                    language = this
                    setOnLongClickListener {
                        openSettings()
                        true
                    }
                }
            })
        }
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
                if (cursorEnabled() && (action == left.id || action == right.id)) {
                    moveCursor(if (action == left.id) -1 else 1)
                    return true
                }
                return super.performAccessibilityAction(host, action, args)
            }
        }
        val step = dp(20)
        var anchor = Float.NaN
        var startY = 0f
        var dragging = false
        space.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    anchor = if (cursorEnabled()) event.x else Float.NaN
                    startY = event.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> if (event.pointerCount == 1 && anchor.isFinite() && cursorEnabled()) {
                    val delta = event.x - anchor
                    val steps = (delta / step).toInt()
                    if (steps != 0 && (dragging || abs(delta) > abs(event.y - startY))) {
                        if (!dragging) {
                            val cancel = MotionEvent.obtain(event)
                            cancel.action = MotionEvent.ACTION_CANCEL
                            view.onTouchEvent(cancel)
                            cancel.recycle()
                            dragging = true
                        }
                        anchor += steps * step
                        moveCursor(steps)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> anchor = Float.NaN
            }
            dragging
        }
    }

    fun resetTouch(adapt: Boolean) {
        emoji.isEnabled = adapt
        emoji.alpha = if (adapt) 1f else 0.4f
        paste.isEnabled = adapt
        paste.alpha = if (adapt) 1f else 0.4f
        microphone.isEnabled = adapt
        microphone.alpha = if (adapt) 1f else 0.4f
        this.adapt = adapt
        bias = 0f
        visits.clear()
    }

    fun showListening(active: Boolean) {
        microphone.text = if (active) "×" else "Mic"
        microphone.contentDescription = if (active) "Cancel dictation" else "Voice input"
    }

    fun showLanguage(telex: Boolean) {
        language.text = if (telex) "VI" else "EN"
        val action = if (telex) "Vietnamese. Switch to English" else "English. Switch to Vietnamese"
        language.contentDescription = "$action. Hold for settings"
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                visits.clear()
                if (glideEnabled()) letterAt(event.x, event.y, false)?.let { visits.append(it) }
            }
            MotionEvent.ACTION_MOVE -> if (visits.isNotEmpty()) {
                recordMove(event)
                return visits.length > 1  // Android cancels the button's pending click.
            }
            else -> visits.clear()
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (visits.isNotEmpty()) recordMove(event)
            MotionEvent.ACTION_UP -> {
                val end = letterAt(event.x, event.y, false)
                if (visits.isNotEmpty() && end != null) {
                    recordLetter(end)
                    onGlide(visits.toString())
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
        for (index in 0 until letterCount) {
            val key = getChildAt(index)
            val marginX = if (centerOnly) key.width * 0.23f else 0f
            val marginY = if (centerOnly) key.height * 0.23f else 0f
            if (x >= key.left + marginX && x < key.right - marginX &&
                y >= key.top + marginY && y < key.bottom - marginY) return keys[index].code.toChar()
        }
        return null
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        // Keep room for the editor on short displays, including landscape.
        val rowHeight = (resources.configuration.screenHeightDp / 8).coerceIn(36, 52)
        val height = resolveSize(dp(rowHeight) * rows.size + paddingTop + paddingBottom, heightMeasureSpec)
        val cells = fit(weights, width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)
        bounds = cells
        for (i in 0 until childCount) {
            val offset = i * 4
            val w = if (cells == null) 0 else cells[offset + 2] - cells[offset]
            val h = if (cells == null) 0 else cells[offset + 3] - cells[offset + 1]
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val cells = bounds
        for (i in 0 until childCount) {
            val offset = i * 4
            val child: View = getChildAt(i)
            if (cells == null) child.layout(0, 0, 0, 0)
            else child.layout(paddingLeft + cells[offset], paddingTop + cells[offset + 1],
                paddingLeft + cells[offset + 2], paddingTop + cells[offset + 3])
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
}
