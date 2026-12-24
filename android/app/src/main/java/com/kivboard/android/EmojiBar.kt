package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

private data class Category(val icon: String, val title: Int)

private val categories = mapOf(
    "Faces" to Category("😀", R.string.emoji_faces),
    "People" to Category("👋", R.string.emoji_people),
    "Nature" to Category("🐻", R.string.emoji_nature),
    "Food" to Category("🍎", R.string.emoji_food),
    "Travel" to Category("🚗", R.string.emoji_travel),
    "Activity" to Category("⚽", R.string.emoji_activity),
    "Objects" to Category("💡", R.string.emoji_objects),
    "Symbols" to Category("❤️", R.string.emoji_symbols),
    "Flags" to Category("🏁", R.string.emoji_flags),
    "Recent" to Category("🕒", R.string.emoji_recent),
)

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
    private val catalog by lazy { EmojiCatalog(context.assets.open("emoji.tsv")) }
    private val paint = Paint()
    private val supported = mutableMapOf<String, Boolean>()
    private var group = "Faces"
    private var query = ""
    private var searching = false
    private var allowHistory = false
    private var tones: List<Emoji>? = null
    private var matches = emptyList<Emoji>()
    private val grid = GridView(context).apply {
        numColumns = GridView.AUTO_FIT
        columnWidth = dp(44)
        stretchMode = GridView.STRETCH_COLUMN_WIDTH
        setPadding(dp(6), 0, dp(6), 0)
        isVerticalScrollBarEnabled = false
    }
    private val empty = TextView(context).apply {
        setTextColor(palette.ink)
        gravity = Gravity.CENTER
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

    private val magnifier = context.getDrawable(R.drawable.key_search)?.mutate()?.apply { setTint(palette.ink) }
    private val search = button().apply {
        setPadding(dp(12), 0, dp(10), 0)
        setOnClickListener {
            if (tones != null) tones = null else {
                searching = !searching
                query = ""
                onOpen(true, searching)
            }
            render()
        }
    }

    init {
        setBackgroundColor(palette.surface)
        orientation = VERTICAL
        visibility = View.GONE
        if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { _, insets ->
            updateBottomInset(insets)
            insets
        }
        addView(LinearLayout(context).apply {
            setPadding(dp(6), 0, dp(6), 0)
            addView(header, LayoutParams(0, -1, 1f))
            addView(search, LayoutParams(0, -1, 2f))
        }, LayoutParams(-1, dp(48)).apply { topMargin = dp(6) })
        addView(android.widget.FrameLayout(context).apply {
            addView(grid, -1, -1)
            addView(empty, -1, -1)
        }, -1, dp(176))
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
            addView(mic, dp(64), -1)
        }, -1, dp(48))
        grid.emptyView = empty
        grid.adapter = object : BaseAdapter() {
            override fun getCount() = matches.size
            override fun getItem(position: Int) = matches[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val emoji = getItem(position)
                return ((convertView as? TextView) ?: TextView(context).apply {
                    gravity = Gravity.CENTER
                    textSize = 27f
                    includeFontPadding = false
                    layoutParams = AbsListView.LayoutParams(-1, dp(44))
                }).apply {
                    text = emoji.glyph
                    val hasTones = tones == null && catalog.variantsOf(emoji).any(::hasGlyph)
                    contentDescription = if (hasTones) context.getString(R.string.emoji_hold_tones, emoji.label) else emoji.label
                }
            }
        }
        grid.setOnItemClickListener { _, _, position, _ ->
            val glyph = matches[position].glyph
            if (visibility == View.VISIBLE && insert(glyph)) {
                val save = allowHistory && prefs.getBoolean(SAVE_RECENTS, false)
                if (save) {
                    prefs.edit().putString(RECENTS, rememberEmoji(recent(), glyph, true).joinToString(" ")).apply()
                }
                if (tones != null || (save && group == "Recent" && !searching)) {
                    tones = null
                    render()
                }
            }
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            val variants = catalog.variantsOf(matches[position]).filter(::hasGlyph)
            if (tones != null || variants.isEmpty()) false else {
                tones = variants
                render()
                true
            }
        }
    }

    fun close() {
        if (visibility != View.VISIBLE) return
        visibility = View.GONE
        onOpen(false, false)
        query = ""
        group = "Faces"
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
        header.visibility = if (searching || tones != null) VISIBLE else GONE
        search.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        header.text = when {
            tones != null -> context.getString(R.string.emoji_tones)
            searching -> query.ifEmpty { context.getString(R.string.emoji_prompt) }
            else -> context.getString(categories.getValue(group).title)
        }
        search.setText(when {
            tones != null -> R.string.emoji_back
            searching -> R.string.emoji_browse
            else -> R.string.emoji_search
        })
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(if (tones == null && !searching) magnifier else null,
            null, null, null)
        val resultRows = when {
            !searching && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE -> 2
            !searching -> 4
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE -> 1
            else -> 2
        }
        (grid.parent as View).let { pane ->
            val height = dp(44) * resultRows
            if (pane.layoutParams.height != height) pane.layoutParams = pane.layoutParams.apply { this.height = height }
        }
        val save = allowHistory && prefs.getBoolean(SAVE_RECENTS, false)
        footer.visibility = if (searching) GONE else VISIBLE
        categoryRow.visibility = if (searching || tones != null) GONE else VISIBLE
        if (tabs.childCount == 0) for (label in catalog.groups) tabs.addView(button().apply {
            val category = categories.getValue(label)
            text = category.icon
            contentDescription = context.getString(category.title)
            textSize = 20f
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_selected), chip(palette.fill, 1))
                addState(intArrayOf(), chip(palette.surface, 1))
            }
            setOnClickListener { group = label; render() }
        }, LayoutParams(dp(36), dp(44), 1f))
        for (index in 0 until tabs.childCount) (tabs.getChildAt(index) as Button).apply {
            isSelected = catalog.groups[index] == group
            alpha = if (isSelected) 1f else 0.72f
        }
        matches = (tones ?: catalog.search(query, group, if (save) recent() else emptyList())).filter(::hasGlyph)
        empty.setText(if (!searching && group == "Recent" && !save) R.string.emoji_history_off else R.string.emoji_empty)
        (grid.adapter as BaseAdapter).notifyDataSetChanged()
        grid.setSelection(0)
    }

    private fun recent() = prefs.getString(RECENTS, null)?.split(" ").orEmpty()

    private fun hasGlyph(emoji: Emoji) = supported.getOrPut(emoji.glyph) { paint.hasGlyph(emoji.glyph) }

    private fun updateBottomInset(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT < 30) return
        val bottom = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        setPadding(0, 0, 0, if (searching) 0 else bottom)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
