package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

private const val TRANSLATE_TARGET = "translate_target"

/** Shows the text, waits for a tap, previews the translation, then replaces. */
@android.annotation.SuppressLint("ViewConstructor")
internal class TranslatePanel(
    context: Context,
    private val preferences: SharedPreferences,
    private val palette: KeyboardTheme,
    private val close: () -> Unit,
    private val replace: (SourceText, String) -> Boolean,
) : LinearLayout(context) {
    private var generation = 0
    private var translator: OnDeviceTranslator? = null
    private var from = "en"
    private var to = "vi"
    private val title = label(17f).apply { setText(R.string.tool_translate) }
    private val body = label(16f).apply {
        setPadding(context.pixels(16), context.pixels(4), context.pixels(16), context.pixels(12))
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val scroll = ScrollView(context).apply { addView(body) }
    private val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    init {
        visibility = GONE
        orientation = VERTICAL
        setBackgroundColor(palette.surface)
        val size = context.pixels(48)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(context.toolIcon(palette, R.drawable.tool_back, R.string.emoji_letters, close), size, size)
            addView(title, LayoutParams(0, -2, 1f))
        }, -1, size)
        addView(scroll, LayoutParams(-1, 0, 1f))
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(context.pixels(8), 0, context.pixels(8), 0)
            addView(actions)
        }, -1, -2)
    }

    val isOpen get() = visibility == VISIBLE

    fun show(height: Int, text: SourceText?, keyboard: String) {
        begin(height, text)
        if (text == null) return
        from = sourceLanguage(text.text, keyboard, OnDeviceTranslator.languages)
        to = targetLanguage(from, preferences.getString(TRANSLATE_TARGET, null)?.takeIf { it in OnDeviceTranslator.languages })
        translateChoices(text)
    }

    fun hide() {
        generation++
        visibility = GONE
        body.text = ""
        actions.removeAllViews()
        translator?.close()
        translator = null
    }

    private fun begin(height: Int, text: SourceText?) {
        generation++
        layoutParams = layoutParams.apply { this.height = height }
        visibility = VISIBLE
        actions.removeAllViews()
        if (text == null) body.setText(R.string.translate_no_text) else body.text = text.text
        scroll.scrollTo(0, 0)
    }

    private fun languageName(tag: String) =
        Locale.forLanguageTag(tag).getDisplayLanguage(resources.configuration.locales[0]).replaceFirstChar { it.uppercase() }

    private fun pickLanguage(anchor: TextView, picked: (String) -> Unit) = PopupMenu(context, anchor).apply {
        val sorted = OnDeviceTranslator.languages.sortedBy(::languageName)
        sorted.forEachIndexed { index, tag -> menu.add(0, index, index, languageName(tag)) }
        setOnMenuItemClickListener { picked(sorted[it.itemId]); true }
        show()
    }

    private fun translateChoices(text: SourceText) {
        fun again() = translateChoices(text)
        val fromChip = chip(languageName(from)) {}
        fromChip.setOnClickListener { pickLanguage(fromChip) { from = it; to = targetLanguage(it, to); again() } }
        val toChip = chip(languageName(to)) {}
        toChip.setOnClickListener {
            pickLanguage(toChip) {
                if (it == from) from = to
                to = it
                preferences.edit().putString(TRANSLATE_TARGET, it).apply()
                again()
            }
        }
        val swap = chip("⇄") { from = to.also { to = from }; again() }
            .apply { contentDescription = context.getString(R.string.translate_swap) }
        choices(fromChip, swap, toChip, chip(context.getString(R.string.tool_translate), true) { translate(text) })
    }

    private fun translate(text: SourceText) {
        val engine = translator ?: OnDeviceTranslator(context).also { translator = it }
        val source = from
        val target = to
        val current = working(context.getString(R.string.translate_working))
        fun run() = engine.translate(source, target, text.text) { reply ->
            if (current != generation) return@translate
            if (reply == null) failure(text, R.string.translate_failed)
            else result(text, reply)
        }
        engine.missing(source, target) { missing ->
            if (current != generation) return@missing
            if (missing == null) failure(text, R.string.translate_failed)
            else if (missing.isEmpty()) run()
            else {
                body.text = context.getString(R.string.translate_download, missing.joinToString(" + ", transform = ::languageName))
                choices(
                    backChip(text),
                    chip(context.getString(R.string.download), true) {
                        body.setText(R.string.translate_downloading)
                        actions.removeAllViews()
                        engine.download(source, target) { ok ->
                            if (current == generation) {
                                if (ok) run() else failure(text, R.string.offline)
                            }
                        }
                    },
                )
            }
        }
    }

    private fun backChip(text: SourceText) = chip(context.getString(R.string.emoji_back)) {
        generation++
        body.text = text.text
        translateChoices(text)
    }

    private fun working(message: String): Int {
        actions.removeAllViews()
        body.text = message
        return ++generation
    }

    private fun result(text: SourceText, reply: String) {
        body.text = reply
        scroll.scrollTo(0, 0)
        choices(
            backChip(text),
            chip(context.getString(R.string.translate_replace), true) {
                if (replace(text, reply)) close() else body.setText(R.string.translate_changed)
            },
        )
    }

    private fun failure(text: SourceText, message: Int) {
        body.setText(message)
        choices(backChip(text))
    }

    private fun choices(vararg chips: TextView) {
        actions.removeAllViews()
        for (chip in chips) actions.addView(chip, LayoutParams(-2, context.pixels(48)))
    }

    private fun chip(text: String, primary: Boolean = false, action: () -> Unit) = label(15f).apply {
        this.text = text
        gravity = Gravity.CENTER
        minWidth = context.pixels(48)
        // An inset background replaces the padding, so it goes first.
        background = InsetDrawable(GradientDrawable().apply {
            cornerRadius = context.pixels(12).toFloat()
            setColor(if (primary) palette.fill else palette.letter)
        }, context.pixels(3), context.pixels(5), context.pixels(3), context.pixels(5))
        setPadding(context.pixels(14), 0, context.pixels(14), 0)
        setOnClickListener { action() }
    }

    private fun label(size: Float) = TextView(context).apply {
        setTextColor(palette.ink)
        textSize = size
    }
}
