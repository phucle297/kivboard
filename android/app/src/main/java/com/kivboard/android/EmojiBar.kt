package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Paint
import android.os.Build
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

private val categoryIcons = mapOf(
    "Faces" to "😀", "People" to "👋", "Nature" to "🐻", "Food" to "🍎", "Travel" to "🚗",
    "Activity" to "⚽", "Objects" to "💡", "Symbols" to "❤️", "Flags" to "🏁", "Recent" to "🕒",
)

// Constructed only by the IME with required callbacks, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
internal class EmojiBar(
    context: Context,
    private val prefs: SharedPreferences,
    private val palette: KeyboardTheme,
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
        setPadding(dp(4), 0, dp(4), 0)
    }
    private val empty = TextView(context).apply {
        setTextColor(palette.ink)
        gravity = Gravity.CENTER
    }
    private val tabs = LinearLayout(context)
    private val categoryStrip = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(tabs)
    }
    private val header = TextView(context).apply {
        setTextColor(palette.ink)
        gravity = android.view.Gravity.CENTER_VERTICAL
        setPadding(dp(8), 0, dp(4), 0)
        maxLines = 1
    }
    private fun button() = Button(context).apply {
        setTextColor(palette.ink)
        backgroundTintList = android.content.res.ColorStateList.valueOf(palette.action)
        setPadding(0, 0, 0, 0)
    }

    private val search = button().apply {
        text = context.getString(R.string.emoji_search)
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
            addView(header, LayoutParams(0, -1, 1f))
            addView(search, dp(80), -1)
            addView(button().apply {
                text = context.getString(R.string.abc)
                contentDescription = "Return to letters"
                setOnClickListener { close() }
            }, dp(52), -1)
        }, -1, dp(44))
        addView(android.widget.FrameLayout(context).apply {
            addView(grid, -1, -1)
            addView(empty, -1, -1)
        }, -1, dp(176))
        addView(categoryStrip, -1, dp(44))
        grid.emptyView = empty
        grid.adapter = object : BaseAdapter() {
            override fun getCount() = matches.size
            override fun getItem(position: Int) = matches[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val emoji = getItem(position)
                return ((convertView as? TextView) ?: TextView(context).apply {
                    gravity = Gravity.CENTER
                    textSize = 25f
                    layoutParams = AbsListView.LayoutParams(-1, dp(44))
                }).apply {
                    text = emoji.glyph
                    val hasTones = tones == null && catalog.variantsOf(emoji).any(::hasGlyph)
                    contentDescription = if (hasTones) "${emoji.label}, hold for skin tones" else emoji.label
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

    fun handle(key: Int, allowHistory: Boolean): Boolean {
        if (visibility != View.VISIBLE) {
            if (key != EMOJI) return false
            visibility = View.VISIBLE
            this.allowHistory = allowHistory
            onOpen(true, false)
        } else when (key) {
            BACKSPACE -> query = query.dropLast(1)
            in 'a'.code..'z'.code, in 'A'.code..'Z'.code, ' '.code -> {
                tones = null
                query = (query + key.toChar()).take(32)
            }
            else -> {
                close()
                return key == EMOJI || key == ENTER
            }
        }
        render()
        return true
    }

    private fun render() {
        if (Build.VERSION.SDK_INT >= 30) rootWindowInsets?.let(::updateBottomInset)
        header.text = if (tones != null) "Skin tones" else if (searching) query.ifEmpty { "Type to search emoji" } else group
        search.text = if (tones != null) "Back" else if (searching) "Browse" else "Search"
        (grid.parent as View).let { pane -> pane.layoutParams = pane.layoutParams.apply { height = dp(if (searching) 88 else 176) } }
        val save = allowHistory && prefs.getBoolean(SAVE_RECENTS, false)
        categoryStrip.visibility = if (searching || tones != null) GONE else VISIBLE
        if (tabs.childCount == 0) for (label in catalog.groups) tabs.addView(button().apply {
            text = categoryIcons.getValue(label)
            contentDescription = label
            textSize = 17f
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { group = label; render() }
        }, LayoutParams(dp(32), dp(44), 1f))
        for (index in 0 until tabs.childCount) (tabs.getChildAt(index) as Button).apply {
            isSelected = contentDescription == group
            alpha = if (isSelected) 1f else 0.7f
        }
        matches = (tones ?: catalog.search(query, group, if (save) recent() else emptyList())).filter(::hasGlyph)
        empty.text = if (!searching && group == "Recent" && !save) "History off" else "No matches"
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
