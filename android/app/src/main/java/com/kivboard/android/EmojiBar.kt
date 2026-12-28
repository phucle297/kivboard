package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

private class Category(val icon: Int, val title: Int, vararg val groups: String)

// Tab order. Smileys and people share one tab.
private val categories = linkedMapOf(
    RECENT to Category(R.drawable.key_history, R.string.emoji_recent),
    "Faces" to Category(R.drawable.emoji_faces, R.string.emoji_faces, "Faces", "People"),
    "Nature" to Category(R.drawable.emoji_nature, R.string.emoji_nature, "Nature"),
    "Food" to Category(R.drawable.emoji_food, R.string.emoji_food, "Food"),
    "Activity" to Category(R.drawable.emoji_activity, R.string.emoji_activity, "Activity"),
    "Travel" to Category(R.drawable.emoji_travel, R.string.emoji_travel, "Travel"),
    "Objects" to Category(R.drawable.emoji_objects, R.string.emoji_objects, "Objects"),
    "Symbols" to Category(R.drawable.emoji_symbols, R.string.emoji_symbols, "Symbols"),
    "Flags" to Category(R.drawable.emoji_flags, R.string.emoji_flags, "Flags"),
)

// Checking every glyph takes a moment, so load once per process and off the main thread.
private object EmojiData {
    private var catalog: EmojiCatalog? = null
    private var groups = emptyMap<String, List<Emoji>>()
    private val paint = android.graphics.Paint()

    @Synchronized fun load(context: Context): EmojiCatalog = catalog ?: EmojiCatalog(context.assets.open("emoji.tsv")).also { all ->
        groups = categories.mapValues { (_, tab) -> tab.groups.flatMap { all.search("", it, emptyList()) }.filter(::hasGlyph) }
        catalog = all
    }

    @Synchronized fun group(name: String) = groups[name].orEmpty()

    fun hasGlyph(emoji: Emoji) = paint.hasGlyph(emoji.glyph)
}

// Constructed only by the IME with required callbacks, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
internal class EmojiBar(
    context: Context,
    private val prefs: SharedPreferences,
    private val palette: KeyboardTheme,
    private val action: (Int) -> Unit,
    private val onOpen: (Boolean, Boolean) -> Unit,
    private val insert: (String) -> Boolean,
) : LinearLayout(context) {
    private val catalog by lazy { EmojiData.load(context) }
    private var group = ""
    private var query = ""
    private var searching = false
    private var allowHistory = false
    private var tones: List<Emoji>? = null
    // Where browsing resumes after a search or a skin tone.
    private var browseX = 0
    private val strip = EmojiStrip(context, palette.ink, ::describe, ::pick, ::showTones) { key ->
        group = key
        selectTab()
    }
    private val empty = TextView(context).apply {
        setTextColor(palette.ink)
        gravity = Gravity.CENTER
        setText(R.string.emoji_empty)
    }
    private val footer = LinearLayout(context)
    private val categoryRow = LinearLayout(context)
    private val mic = context.toolIcon(palette, R.drawable.key_mic, R.string.tool_voice) {
        close()
        action(VOICE)
    }
    private val tabs = LinearLayout(context)
    private val categoryStrip = HorizontalScrollView(context).apply {
        setBackgroundColor(palette.surface)
        setPadding(dp(4), 0, dp(4), 0)
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(tabs)
    }
    private val header = TextView(context).apply {
        setTextColor(palette.ink)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(6), 0)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 16f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private fun chip(color: Int, inset: Int = 3): RippleDrawable {
        val shape = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(color)
        }
        return RippleDrawable(ColorStateList.valueOf(palette.ripple),
            InsetDrawable(shape, dp(inset), dp(5), dp(inset), dp(5)), null)
    }

    private fun button() = Button(context).apply {
        setTextColor(palette.ink)
        isAllCaps = false
        textSize = 14f
        minWidth = 0
        minimumWidth = 0
        stateListAnimator = null
        backgroundTintList = null
        background = chip(palette.letter)
        setPadding(0, 0, 0, 0)
    }

    // Only a search or a skin tone choice needs the row above the emoji.
    private val headerRow = LinearLayout(context)
    private val search = button().apply {
        setPadding(dp(12), 0, dp(10), 0)
        setOnClickListener { if (tones != null) { tones = null; render() } else toggleSearch() }
    }

    private fun toggleSearch() {
        leaveBrowsing()
        searching = !searching
        query = ""
        onOpen(true, searching)
        render()
    }

    init {
        setBackgroundColor(palette.surface)
        orientation = VERTICAL
        visibility = View.GONE
        if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { _, insets ->
            updateBottomInset(insets)
            insets
        }
        addView(headerRow.apply {
            setPadding(dp(6), 0, dp(6), 0)
            addView(header, LayoutParams(0, -1, 1f))
            addView(search, LayoutParams(0, -1, 2f))
        }, LayoutParams(-1, dp(48)).apply { topMargin = dp(6) })
        addView(android.widget.FrameLayout(context).apply {
            addView(strip, -1, -1)
            addView(empty, -1, -1)
        }, -1, strip.paneHeight(5, true))
        addView(categoryRow.apply {
            addView(categoryStrip, LayoutParams(0, -1, 1f))
            addView(context.toolIcon(palette, R.drawable.key_backspace, R.string.emoji_delete) {
                action(BACKSPACE)
            }, dp(46), -1)
        }, -1, dp(44))
        addView(footer.apply {
            setPadding(dp(4), 0, dp(4), 0)
            addView(button().apply {
                setText(R.string.abc)
                textSize = 16f
                background = chip(palette.surface)
                contentDescription = context.getString(R.string.emoji_letters)
                setOnClickListener { close() }
            }, dp(64), -1)
            addView(View(context), LayoutParams(0, -1, 1f))
            addView(context.toolIcon(palette, R.drawable.key_search, R.string.emoji_search, ::toggleSearch), dp(56), -1)
            addView(mic, dp(64), -1)
        }, -1, dp(48))
        kotlin.concurrent.thread(name = "emoji", priority = Thread.MIN_PRIORITY) { EmojiData.load(context.applicationContext) }
    }

    private val browsing get() = !searching && tones == null
    private val saves get() = allowHistory && prefs.getBoolean(SAVE_RECENTS, true)

    private fun leaveBrowsing() { if (browsing) browseX = strip.scrollX }

    private fun describe(emoji: Emoji) =
        if (tones == null && catalog.variantsOf(emoji).any(EmojiData::hasGlyph)) context.getString(R.string.emoji_hold_tones, emoji.label)
        else emoji.label

    private fun pick(emoji: Emoji) {
        if (visibility != View.VISIBLE || !insert(emoji.glyph)) return
        if (saves) prefs.edit().putString(RECENTS, rememberEmoji(recent(), emoji.glyph, true).joinToString(" ")).apply()
        if (tones != null) {
            tones = null
            render()
        } else if (saves && browsing && (!strip.has(RECENT) || strip.scrollX >= strip.endOf(RECENT))) {
            // Recents changed off screen. Keep the visible emoji where they are.
            val offset = strip.scrollX - strip.startOf("Faces")
            showBrowsing(0)
            strip.resume(offset + strip.startOf("Faces"))
        }
    }

    private fun showTones(emoji: Emoji): Boolean {
        val variants = catalog.variantsOf(emoji).filter(EmojiData::hasGlyph)
        if (tones != null || variants.isEmpty()) return false
        leaveBrowsing()
        tones = variants
        render()
        return true
    }

    fun close() {
        if (visibility != View.VISIBLE) return
        visibility = View.GONE
        onOpen(false, false)
        query = ""
        browseX = 0
        searching = false
        tones = null
        categoryStrip.scrollTo(0, 0)
    }

    fun handle(key: Int, allowHistory: Boolean, allowVoice: Boolean): Boolean {
        if (visibility != View.VISIBLE) {
            if (key != EMOJI) return false
            visibility = View.VISIBLE
            mic.isEnabled = allowVoice
            mic.alpha = if (allowVoice) 1f else 0.4f
            this.allowHistory = allowHistory
            onOpen(true, false)
        } else when (key) {
            BACKSPACE -> if (searching) query = query.dropLast(1) else return false
            in 'a'.code..'z'.code, in 'A'.code..'Z'.code, in '0'.code..'9'.code, ' '.code -> {
                tones = null
                query = (query + key.toChar()).take(32)
            }
            else -> {
                close()
                return key == EMOJI || key == ENTER || key == LANGUAGE
            }
        }
        render()
        return true
    }

    private fun render() {
        if (Build.VERSION.SDK_INT >= 30) rootWindowInsets?.let(::updateBottomInset)
        headerRow.visibility = if (browsing) GONE else VISIBLE
        search.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        header.text = when {
            tones != null -> context.getString(R.string.emoji_tones)
            else -> query.ifEmpty { context.getString(R.string.emoji_prompt) }
        }
        search.setText(if (tones != null) R.string.emoji_back else R.string.emoji_browse)
        (strip.parent as View).let { pane ->
            // Skin tones trade the tabs for the header without changing the panel's height.
            val height = if (tones != null && !searching) strip.paneHeight(rows(), true) + dp(44) - dp(54)
                else strip.paneHeight(rows(), browsing)
            if (pane.layoutParams.height != height) pane.layoutParams = pane.layoutParams.apply { this.height = height }
        }
        footer.visibility = if (searching) GONE else VISIBLE
        categoryRow.visibility = if (browsing) VISIBLE else GONE
        if (tabs.childCount == 0) for (label in categories.keys) tabs.addView(tab(label), LayoutParams(dp(36), dp(44), 1f))
        if (browsing) showBrowsing(browseX) else {
            val matches = tones ?: if (query.isBlank()) sections().first().items else catalog.search(query, "", emptyList()).filter(EmojiData::hasGlyph)
            strip.show(listOf(EmojiSection("", "", matches)), if (tones != null) 1 else rows(), false, 0)
            empty.visibility = if (matches.isEmpty()) VISIBLE else GONE
        }
    }

    private fun rows(): Int {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return if (searching) { if (landscape) 1 else 2 } else if (landscape) 3 else 5
    }

    private fun sections() = categories.map { (label, category) ->
        val items = if (label != RECENT) EmojiData.group(label) else
            catalog.search("", RECENT, if (saves) recent() else emptyList()).filter(EmojiData::hasGlyph)
        EmojiSection(label, context.getString(category.title), items)
    }.filter { it.items.isNotEmpty() }

    private fun showBrowsing(scroll: Int) {
        strip.show(sections(), rows(), true, scroll)
        empty.visibility = GONE
        selectTab()
    }

    private fun tab(label: String): View {
        val category = categories.getValue(label)
        return context.toolIcon(palette, category.icon, category.title) {}.apply {
            tag = label
            scaleType = android.widget.ImageView.ScaleType.CENTER
            val circle = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor((palette.ink and 0xffffff) or 0x24000000)
            }
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_selected), LayerDrawable(arrayOf(circle)).apply {
                    setLayerSize(0, dp(34), dp(34))
                    setLayerGravity(0, Gravity.CENTER)
                })
            }
            setOnClickListener {
                // Picks made while Recent was on screen are not listed yet.
                if (label == RECENT) showBrowsing(0) else strip.jump(label)
            }
        }
    }

    private fun selectTab() {
        for (index in 0 until tabs.childCount) tabs.getChildAt(index).apply {
            isEnabled = strip.has(tag as String)
            isSelected = tag == group
            alpha = if (isSelected) 1f else if (isEnabled) 0.65f else 0.25f
        }
    }

    private fun recent() = prefs.getString(RECENTS, null)?.split(" ").orEmpty()

    private fun updateBottomInset(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT < 30) return
        val bottom = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        setPadding(0, 0, 0, if (searching) 0 else bottom)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
