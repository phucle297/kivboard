package com.kivboard.android

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.roundToInt

internal val RESIZE_ACCENT = 0xFF395BDE.toInt()

// Constructed only by the IME with required callbacks, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
internal class ResizeBar(
    context: Context,
    palette: KeyboardTheme,
    private val keyboard: KeyboardView,
    save: (Int) -> Unit,
) : LinearLayout(context) {
    private var original = DEFAULT_KEYBOARD_HEIGHT
    private val handle = button(palette, "").apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        setTextColor(Color.WHITE)
        (background as GradientDrawable).setColor(RESIZE_ACCENT)
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                val step = when (action) {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 5
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -5
                    else -> return super.performAccessibilityAction(host, action, args)
                }
                setHeightPercent(keyboard.heightPercent + step)
                return true
            }
        }
        var startY = 0f
        var startPercent = 0
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    startPercent = keyboard.heightPercent
                }
                MotionEvent.ACTION_MOVE -> {
                    val standard = keyboard.rowHeightPx(DEFAULT_KEYBOARD_HEIGHT) * keyboard.rowCount
                    setHeightPercent(startPercent + ((startY - event.rawY) * 100 / standard).roundToInt())
                }
                MotionEvent.ACTION_UP -> performClick()
                MotionEvent.ACTION_CANCEL -> setHeightPercent(startPercent)
            }
            true
        }
    }

    init {
        visibility = GONE
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(palette.surface)
        val side = (72 * resources.displayMetrics.density).roundToInt()
        val height = (36 * resources.displayMetrics.density).roundToInt()
        val gap = (8 * resources.displayMetrics.density).roundToInt()
        setPadding(gap, 0, gap, 0)
        addView(button(palette, "Reset").apply { setOnClickListener { setHeightPercent(DEFAULT_KEYBOARD_HEIGHT) } }, side, height)
        addView(handle, LayoutParams(0, height, 1f).apply { setMargins(gap, 0, gap, 0) })
        addView(button(palette, "OK").apply { setOnClickListener { save(keyboard.heightPercent) } }, side, height)
    }

    fun begin() {
        original = keyboard.heightPercent
        setHeightPercent(original)
        visibility = VISIBLE
    }

    fun end() {
        if (visibility != VISIBLE) return
        keyboard.heightPercent = original
        visibility = GONE
    }

    private fun setHeightPercent(percent: Int) {
        keyboard.heightPercent = percent.coerceIn(MIN_KEYBOARD_HEIGHT, MAX_KEYBOARD_HEIGHT)
        handle.text = context.getString(R.string.resize_percent, keyboard.heightPercent)
        handle.contentDescription = context.getString(R.string.keyboard_height_percent, keyboard.heightPercent)
    }

    private fun button(palette: KeyboardTheme, label: String) = Button(context).apply {
        setTextColor(palette.ink)
        background = GradientDrawable().apply {
            cornerRadius = 16 * resources.displayMetrics.density
            setColor(palette.action)
        }
        setPadding(0, 0, 0, 0)
        minimumWidth = 0
        minWidth = 0
        isAllCaps = false
        text = label
    }
}
