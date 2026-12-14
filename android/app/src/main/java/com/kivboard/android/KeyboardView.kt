package com.kivboard.android

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import kotlin.math.roundToInt

internal class KeyboardView(context: Context, onKey: (Int) -> Unit) : ViewGroup(context) {
    private data class Key(val label: String, val code: Int, val weight: Int = 1, val description: String? = null)

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").map { letters ->
        letters.map { Key(it.toString(), it.code) }
    } + listOf(listOf(Key("VI", LANGUAGE), Key("⌫", BACKSPACE, description = "Backspace"),
        Key("Space", ' '.code, weight = 4), Key("↵", ENTER, description = "Enter")))
    private lateinit var language: Button
    private val weights = rows.flatMapIndexed { index, row ->
        (if (index == 0) emptyList() else listOf(0)) + row.map { it.weight }
    }.toIntArray()
    private var bounds: IntArray? = null
    private external fun fit(weights: IntArray, width: Int, height: Int): IntArray?

    init {
        setBackgroundColor(0xFF1C232A.toInt())
        setPadding(dp(4), dp(4), dp(4), dp(4))
        if (Build.VERSION.SDK_INT >= 30) {
            setOnApplyWindowInsetsListener { view, insets ->
                val safe = (view.rootWindowInsets ?: insets)
                    .getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(4) + safe.left, dp(4), dp(4) + safe.right, dp(4) + safe.bottom)
                insets
            }
        }
        for (key in rows.flatten()) {
            addView(Button(context).apply {
                text = key.label
                contentDescription = key.description
                isAllCaps = false
                textSize = if (key.code == ' '.code) 14f else 18f
                setTextColor(Color.WHITE)
                minWidth = 0
                minimumWidth = 0
                setPadding(0, 0, 0, 0)
                val cap = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(when (key.code) {
                        ENTER -> 0xFF355C4C.toInt()
                        BACKSPACE, ' '.code -> 0xFF3C4754.toInt()
                        else -> 0xFF2B343F.toInt()
                    })
                }
                backgroundTintList = null
                background = InsetDrawable(RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), cap, null), dp(2))
                setOnClickListener { onKey(key.code) }
                if (key.code == LANGUAGE) language = this
            })
        }
    }

    fun showLanguage(telex: Boolean) {
        language.text = if (telex) "VI" else "EN"
        language.contentDescription = if (telex) "Vietnamese. Switch to English" else "English. Switch to Vietnamese"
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
