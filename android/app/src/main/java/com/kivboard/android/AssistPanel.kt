package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.concurrent.thread

private const val TRANSLATE_TARGET = "translate_target"

/** Translate and AI share a panel: show the text, wait for a tap, preview the result, then replace. */
@android.annotation.SuppressLint("ViewConstructor")
internal class AssistPanel(
    context: Context,
    private val preferences: SharedPreferences,
    private val palette: KeyboardTheme,
    private val close: () -> Unit,
    private val openSettings: () -> Unit,
    private val replace: (AssistText, String) -> Boolean,
) : LinearLayout(context) {
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var translator: OnDeviceTranslator? = null
    private var source: AssistText? = null
    private var from = "en"
    private var to = "vi"
    private val title = label(17f)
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

    fun showAi(height: Int, text: AssistText?, service: AiService, key: String?) {
        begin(height, R.string.tool_ai, text)
        title.text = context.getString(R.string.ai_title, service.title)
        if (key == null) {
            body.text = context.getString(R.string.ai_no_key, service.title)
            choices(chip(context.getString(R.string.tool_settings)) { openSettings() })
        } else if (text != null) aiChoices(text, service, key)
    }

    fun showTranslate(height: Int, text: AssistText?, keyboard: String) {
        begin(height, R.string.tool_translate, text)
        if (text == null) return
        from = sourceLanguage(text.text, keyboard, OnDeviceTranslator.languages)
        to = targetLanguage(from, preferences.getString(TRANSLATE_TARGET, null)?.takeIf { it in OnDeviceTranslator.languages })
        translateChoices(text)
    }

    fun hide() {
        generation++
        visibility = GONE
        source = null
        body.text = ""
        actions.removeAllViews()
        translator?.close()
        translator = null
    }

    private fun begin(height: Int, heading: Int, text: AssistText?) {
        generation++
        layoutParams = layoutParams.apply { this.height = height }
        visibility = VISIBLE
        title.setText(heading)
        source = text
        actions.removeAllViews()
        if (text == null) body.setText(R.string.assist_no_text) else body.text = text.text
        scroll.scrollTo(0, 0)
    }

    private fun aiChoices(text: AssistText, service: AiService, key: String): Unit =
        choices(*AiAction.entries.map { action ->
            chip(context.getString(action.label)) {
                val current = working(context.getString(R.string.ai_working, service.title))
                thread(name = "KivBoard-ai") {
                    val reply = askAi(service, key, action, text.text)
                    main.post {
                        if (current == generation) when (reply) {
                            is AiReply.Text -> result(text, reply.text) { aiChoices(text, service, key) }
                            is AiReply.Failed -> failure(text, context.getString(reply.message, service.title)) { aiChoices(text, service, key) }
                        }
                    }
                }
            }
        }.toTypedArray())

    private fun languageName(tag: String) =
        Locale.forLanguageTag(tag).getDisplayLanguage(resources.configuration.locales[0]).replaceFirstChar { it.uppercase() }

    private fun pickLanguage(anchor: TextView, picked: (String) -> Unit) = PopupMenu(context, anchor).apply {
        val sorted = OnDeviceTranslator.languages.sortedBy(::languageName)
        sorted.forEachIndexed { index, tag -> menu.add(0, index, index, languageName(tag)) }
        setOnMenuItemClickListener { picked(sorted[it.itemId]); true }
        show()
    }

    private fun translateChoices(text: AssistText) {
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

    private fun translate(text: AssistText) {
        val engine = translator ?: OnDeviceTranslator(context).also { translator = it }
        val source = from
        val target = to
        val current = working(context.getString(R.string.translate_working))
        fun run() = engine.translate(source, target, text.text) { reply ->
            if (current != generation) return@translate
            if (reply == null) failure(text, context.getString(R.string.translate_failed)) { translateChoices(text) }
            else result(text, reply) { translateChoices(text) }
        }
        engine.missing(source, target) { missing ->
            if (current != generation) return@missing
            if (missing == null) failure(text, context.getString(R.string.translate_failed)) { translateChoices(text) }
            else if (missing.isEmpty()) run()
            else {
                body.text = context.getString(R.string.translate_download, missing.joinToString(" + ", transform = ::languageName))
                choices(
                    chip(context.getString(R.string.emoji_back)) { failureCleared(text); translateChoices(text) },
                    chip(context.getString(R.string.download), true) {
                        body.setText(R.string.translate_downloading)
                        actions.removeAllViews()
                        engine.download(source, target) { ok ->
                            if (current == generation) {
                                if (ok) run() else failure(text, context.getString(R.string.offline)) { translateChoices(text) }
                            }
                        }
                    },
                )
            }
        }
    }

    private fun failureCleared(text: AssistText) {
        generation++
        body.text = text.text
    }

    private fun working(message: String): Int {
        actions.removeAllViews()
        body.text = message
        return ++generation
    }

    private fun result(text: AssistText, reply: String, back: () -> Unit) {
        body.text = reply
        scroll.scrollTo(0, 0)
        choices(
            chip(context.getString(R.string.emoji_back)) { failureCleared(text); back() },
            chip(context.getString(R.string.assist_replace), true) {
                if (replace(text, reply)) close() else body.setText(R.string.assist_changed)
            },
        )
    }

    private fun failure(text: AssistText, message: String, back: () -> Unit) {
        body.text = message
        choices(chip(context.getString(R.string.emoji_back)) { failureCleared(text); back() })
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
