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
    pasteCopied: () -> Unit,
    showGifs: () -> Unit,
    showTranslate: () -> Unit,
    showAi: () -> Unit,
    val order: List<Tool>,
    hasHideKey: Boolean,
    toggleHideKey: () -> Unit,
) : LinearLayout(context) {
    private val slotHeight = dp(36)
    private val toggle = context.toolIcon(palette, R.drawable.tool_back, R.string.tools_hide) {
        expand(toolStrip.visibility != VISIBLE && options.visibility != VISIBLE)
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
    // Scrolls when every optional tool is on, so each icon keeps a usable width.
    private val toolStrip = android.widget.HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        // Hints that more tools follow past the edge.
        isHorizontalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(56))
        isFillViewport = true
        addView(tools)
    }
    private val autofill = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val autofillStrip = object : android.widget.HorizontalScrollView(context) {
        // Suggestions draw on their own surfaces, which ignore this view's edges.
        fun clip() {
            for (i in 0 until autofill.childCount) autofill.getChildAt(i).let { child ->
                child.clipBounds = android.graphics.Rect(scrollX - child.left, 0, scrollX + width - child.left, child.height)
            }
        }
        override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
            super.onScrollChanged(l, t, oldl, oldt)
            clip()
        }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            clip()
        }
    }.apply {
        isHorizontalScrollBarEnabled = false
        visibility = GONE
        addView(autofill, android.widget.FrameLayout.LayoutParams(-2, -1))
    }
    private val paste = button(context.getString(R.string.paste_copied), 14f, true).apply {
        setPadding(dp(12), 0, dp(12), 0)
        visibility = GONE
        setOnClickListener { pasteCopied() }
    }
    private var canPasteCopied = false
    // The arrow swaps autofill suggestions for the tools until new suggestions arrive.
    private var toolsOverAutofill = false
    private val options = button(context.getString(if (hasHideKey) R.string.dismiss_on else R.string.dismiss_off), 14f, true).apply {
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
    private val gif = context.toolIcon(palette, R.drawable.tool_gif, R.string.tool_gif, showGifs)
    private val translate = context.toolIcon(palette, R.drawable.tool_translate, R.string.tool_translate, showTranslate)
    private val ai = context.toolIcon(palette, R.drawable.tool_ai, R.string.tool_ai, showAi)
    private var collapsed = false

    init {
        setBackgroundColor(palette.surface)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(2), dp(6), 0)
        addView(android.widget.FrameLayout(context).apply {
            addView(toggle, android.widget.FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            setOnClickListener { toggle.performClick() }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(dp(44), slotHeight))
        addView(language, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(words, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(paste, LayoutParams(LayoutParams.WRAP_CONTENT, slotHeight).apply { marginEnd = dp(4) })
        addView(toolStrip, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(autofillStrip, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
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
                toolStrip.visibility = GONE
                options.visibility = VISIBLE
            }
            Tool.MIC -> mic
            Tool.GIF -> gif
            Tool.TRANSLATE -> translate
            Tool.AI -> ai
        }.apply { minimumWidth = dp(40) })
        correction.visibility = GONE
        expand(true)
    }

    fun showLanguage(inputLanguage: KeyboardLanguage, allowEmoji: Boolean, allowVoice: Boolean, vni: Boolean) {
        val title = if (vni)
            context.getString(R.string.vni_title) else inputLanguage.title
        language.text = if (allowEmoji) context.getString(R.string.start_typing, title) else title
        emoji.visibility = if (allowEmoji) VISIBLE else GONE
        mic.visibility = if (allowVoice && inputLanguage.hasDictionary) VISIBLE else GONE
    }

    fun allowClipboard(allowed: Boolean) {
        clipboard.visibility = if (allowed) VISIBLE else GONE
    }

    fun allowOnline(gifs: Boolean, translation: Boolean, assistant: Boolean) {
        gif.visibility = if (gifs) VISIBLE else GONE
        translate.visibility = if (translation) VISIBLE else GONE
        ai.visibility = if (assistant) VISIBLE else GONE
    }

    fun offerPaste(available: Boolean) {
        canPasteCopied = available
        render(!collapsed && typed.text.isEmpty())
    }

    fun showAutofill(suggestions: List<android.view.View>) {
        autofill.removeAllViews()
        for (view in suggestions) {
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            autofill.addView(view, LayoutParams(-2, -2).apply { marginEnd = dp(4) })
        }
        autofillStrip.scrollTo(0, 0)
        toolsOverAutofill = false
        render(!collapsed && typed.text.isEmpty())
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
        toolsOverAutofill = open
        render(open)
    }

    private fun render(open: Boolean) {
        options.visibility = GONE
        val hasWord = typed.text.isNotEmpty()
        val filling = autofill.childCount > 0 && !hasWord && !toolsOverAutofill
        autofillStrip.visibility = if (filling) VISIBLE else GONE
        paste.visibility = if (canPasteCopied && !hasWord && !filling) VISIBLE else GONE
        val showTools = open && !filling
        toggle.rotation = if (showTools) 0f else 180f
        toggle.contentDescription = context.getString(if (showTools) R.string.tools_hide else R.string.tools_show)
        toolStrip.visibility = if (showTools) VISIBLE else GONE
        words.visibility = if (!open && hasWord) VISIBLE else GONE
        language.visibility = if (!open && !hasWord && !filling) VISIBLE else GONE
    }

    private fun LinearLayout.addSlot(button: android.view.View) {
        if (button is ImageButton) {
            // Keep the full slot tappable while centering the icon.
            val inset = (slotHeight - dp(18)) / 2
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
        setPadding(dp(3), 0, dp(3), 0)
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
