package com.kivboard.android

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.roundToInt

internal class ResizeBar(
    context: Context,
    palette: KeyboardTheme,
    private val keyboard: KeyboardView,
    save: (Int) -> Unit,
) : LinearLayout(context) {
    private var original = DEFAULT_KEYBOARD_HEIGHT
    private val handle = button(palette, "").apply {
        contentDescription = "Keyboard height"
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
                host.announceForAccessibility(text)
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
                    val standard = keyboardRowHeight(resources.configuration.screenHeightDp, DEFAULT_KEYBOARD_HEIGHT) *
                        resources.displayMetrics.density * 5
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
        addView(button(palette, "Reset").apply { setOnClickListener { setHeightPercent(DEFAULT_KEYBOARD_HEIGHT) } }, side, -1)
        addView(handle, LayoutParams(0, -1, 1f))
        addView(button(palette, "Done").apply { setOnClickListener { save(keyboard.heightPercent) } }, side, -1)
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
        handle.text = "↕  Drag · ${keyboard.heightPercent}%"
    }

    private fun button(palette: KeyboardTheme, label: String) = Button(context).apply {
        setTextColor(palette.ink)
        backgroundTintList = ColorStateList.valueOf(palette.action)
        setPadding(0, 0, 0, 0)
        minimumWidth = 0
        minWidth = 0
        isAllCaps = false
        text = label
    }
}
