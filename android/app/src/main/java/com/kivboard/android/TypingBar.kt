package com.kivboard.android

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

// Constructed only by the IME with required callbacks, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
internal class TypingBar(
    context: Context,
    private val palette: KeyboardTheme,
    accept: (String) -> Unit,
    showEmoji: () -> Unit,
    showClipboard: () -> Unit,
    voice: () -> Unit,
    resize: () -> Unit,
    openSettings: () -> Unit,
    val order: List<Tool>,
    hasHideKey: Boolean,
    toggleHideKey: () -> Unit,
) : LinearLayout(context) {
    private val slotHeight = dp(40)
    private val toggle = context.toolIcon(palette, R.drawable.tool_back, R.string.tools_hide) {
        expand(tools.visibility != VISIBLE && options.visibility != VISIBLE)
    }.apply {
        setColorFilter(palette.onAccent)
        scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.accent)
        }
    }
    private val words = LinearLayout(context)
    private val tools = LinearLayout(context)
    private val options = button("Dismiss key · ${if (hasHideKey) "On" else "Off"}", 14f, true).apply {
        contentDescription = "Keyboard dismiss key, ${if (hasHideKey) "on" else "off"}"
        setOnClickListener { toggleHideKey() }
    }
    private val language = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(palette.ink)
        textSize = 13f
    }
    private val typed = button("", 16f).apply { setOnClickListener { accept(text.toString()) } }
    private val correction = button("", 16f, true).apply { setOnClickListener { accept(text.toString()) } }
    private val alternative = button("", 16f).apply { setOnClickListener { accept(text.toString()) } }
    private val emoji = context.toolIcon(palette, R.drawable.key_emoji, R.string.tool_emoji, showEmoji)
    private val clipboard = context.toolIcon(palette, R.drawable.tool_clipboard, R.string.clip_title, showClipboard)
    private val mic = context.toolIcon(palette, R.drawable.key_mic, R.string.tool_voice, voice)
    private var collapsed = false

    init {
        setBackgroundColor(palette.surface)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(2), dp(6), 0)
        addView(android.widget.FrameLayout(context).apply {
            addView(toggle, android.widget.FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
            setOnClickListener { toggle.performClick() }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(dp(44), slotHeight))
        addView(language, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(words, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(tools, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addSlot(options)
        words.gravity = Gravity.CENTER_VERTICAL
        tools.gravity = Gravity.CENTER_VERTICAL
        words.addSlot(typed)
        words.addSlot(correction)
        words.addSlot(alternative)
        for (tool in order) tools.addSlot(when (tool) {
            Tool.EMOJI -> emoji
            Tool.CLIPBOARD -> clipboard
            Tool.RESIZE -> context.toolIcon(palette, R.drawable.tool_resize, tool.label, resize)
            Tool.SETTINGS -> context.toolIcon(palette, R.drawable.tool_settings, tool.label, openSettings)
            Tool.MORE -> context.toolIcon(palette, R.drawable.tool_more, tool.label) {
                tools.visibility = GONE
                options.visibility = VISIBLE
            }
            Tool.MIC -> mic
        })
        correction.visibility = GONE
        expand(true)
    }

    fun showLanguage(inputLanguage: KeyboardLanguage, allowEmoji: Boolean, allowVoice: Boolean, vni: Boolean) {
        val title = if (vni)
            context.getString(R.string.vni_title) else inputLanguage.title
        language.text = if (allowEmoji) "$title · Start typing" else title
        emoji.visibility = if (allowEmoji) VISIBLE else GONE
        mic.visibility = if (allowVoice && inputLanguage.hasDictionary) VISIBLE else GONE
    }

    fun allowClipboard(allowed: Boolean) {
        clipboard.visibility = if (allowed) VISIBLE else GONE
    }

    fun showListening(active: Boolean) {
        mic.alpha = if (active) 0.5f else 1f
        mic.setImageResource(if (active) android.R.drawable.ic_menu_close_clear_cancel else R.drawable.key_mic)
    }

    fun showWords(word: String, suggestions: List<String>) {
        val predicting = word.isEmpty()
        val replacement = suggestions.getOrNull(if (predicting) 1 else 0)
        alternative.text = suggestions.getOrNull(if (predicting) 2 else 1).orEmpty()
        alternative.visibility = if (alternative.text.isEmpty()) GONE else VISIBLE
        typed.text = if (predicting) suggestions.firstOrNull().orEmpty() else word
        correction.text = replacement.orEmpty()
        correction.visibility = if (replacement == null) GONE else VISIBLE
        if (options.visibility == VISIBLE && predicting) return
        if (typed.text.isNotEmpty()) render(false) else render(!collapsed)
    }

    fun expand(open: Boolean) {
        collapsed = !open
        render(open)
    }

    private fun render(open: Boolean) {
        toggle.rotation = if (open) 0f else 180f
        toggle.contentDescription = context.getString(if (open) R.string.tools_hide else R.string.tools_show)
        options.visibility = GONE
        tools.visibility = if (open) VISIBLE else GONE
        val hasWord = typed.text.isNotEmpty()
        words.visibility = if (!open && hasWord) VISIBLE else GONE
        language.visibility = if (!open && !hasWord) VISIBLE else GONE
    }

    private fun LinearLayout.addSlot(button: android.view.View) {
        if (button is ImageButton) {
            // Keep the full slot tappable while centering a 20dp icon.
            val inset = (slotHeight - dp(20)) / 2
            button.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            button.setPadding(0, inset, 0, inset)
        }
        addView(button, LayoutParams(0, slotHeight, 1f).apply { marginStart = dp(2) })
    }

    private fun button(label: String, size: Float, filled: Boolean = false) = Button(context).apply {
        text = label
        textSize = size
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(4), 0, dp(4), 0)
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
