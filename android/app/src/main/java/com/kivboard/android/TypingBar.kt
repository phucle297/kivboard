package com.kivboard.android

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

internal class TypingBar(
    context: Context,
    private val palette: KeyboardTheme,
    accept: (String) -> Unit,
    showEmoji: () -> Unit,
    resize: () -> Unit,
    openSettings: () -> Unit,
) : LinearLayout(context) {
    private val toggle = button("+", 24f, true)
    private val words = LinearLayout(context)
    private val tools = LinearLayout(context)
    private val language = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(palette.ink)
        textSize = 13f
    }
    private val typed = button("", 16f).apply { setOnClickListener { accept(text.toString()) } }
    private val correction = button("", 16f, true).apply { setOnClickListener { accept(text.toString()) } }
    private val emoji = button("Emoji", 13f, true).apply { setOnClickListener { showEmoji() } }

    init {
        setBackgroundColor(palette.surface)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(5), 0, dp(5), 0)
        addView(toggle, LayoutParams(dp(44), dp(44)))
        addView(language, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(words, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(tools, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        words.gravity = Gravity.CENTER_VERTICAL
        tools.gravity = Gravity.CENTER_VERTICAL
        words.addSlot(typed)
        words.addSlot(correction)
        tools.addSlot(emoji)
        tools.addSlot(button("Resize", 13f, true).apply { setOnClickListener { resize() } })
        tools.addSlot(button("Settings", 13f, true).apply { setOnClickListener { openSettings() } })
        toggle.setOnClickListener { expand(tools.visibility != VISIBLE) }
        correction.visibility = GONE
        expand(false)
    }

    fun showLanguage(telex: Boolean, allowEmoji: Boolean) {
        language.text = if (telex) "Tiếng Việt" else "English"
        emoji.visibility = if (allowEmoji) VISIBLE else GONE
    }

    fun showWords(word: String, replacement: String?) {
        typed.text = word
        correction.text = replacement.orEmpty()
        correction.visibility = if (replacement == null) GONE else VISIBLE
        expand(word.isEmpty() && tools.visibility == VISIBLE)
    }

    fun expand(open: Boolean) {
        toggle.text = if (open) "‹" else "+"
        toggle.contentDescription = if (open) "Hide keyboard tools" else "Show keyboard tools"
        tools.visibility = if (open) VISIBLE else GONE
        val hasWord = typed.text.isNotEmpty()
        words.visibility = if (!open && hasWord) VISIBLE else GONE
        language.visibility = if (!open && !hasWord) VISIBLE else GONE
    }

    private fun LinearLayout.addSlot(button: Button) {
        addView(button, LayoutParams(0, dp(44), 1f).apply { marginStart = dp(4) })
    }

    private fun button(label: String, size: Float, filled: Boolean = false) = Button(context).apply {
        text = label
        textSize = size
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(6), 0, dp(6), 0)
        setSingleLine()
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(palette.ink)
        stateListAnimator = null
        val shape = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (filled) palette.action else palette.surface)
        }
        background = RippleDrawable(ColorStateList.valueOf(palette.ripple), shape, null)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
