package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

internal class EmojiBar(
    context: Context,
    private val prefs: SharedPreferences,
    private val palette: KeyboardTheme,
    private val onOpen: (Boolean, Boolean) -> Unit,
    private val insert: (String) -> Boolean,
) : LinearLayout(context) {
    private val groups = catalog.map { it.group }.distinct() + "Recent"
    private var group = "Faces"
    private var query = ""
    private var searching = false
    private var allowHistory = false
    private val items = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply { addView(items) }
    private val tabs = LinearLayout(context)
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
        text = "Search"
        setOnClickListener {
            searching = !searching
            query = ""
            onOpen(true, searching)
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
                text = "ABC"
                contentDescription = "Return to letters"
                setOnClickListener { close() }
            }, dp(52), -1)
        }, -1, dp(44))
        addView(scroll, -1, dp(132))
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabs)
        }, -1, dp(44))
    }

    fun close() {
        if (visibility != View.VISIBLE) return
        visibility = View.GONE
        onOpen(false, false)
        query = ""
        group = "Faces"
        searching = false
        items.removeAllViews()
    }

    fun handle(key: Int, allowHistory: Boolean): Boolean {
        if (visibility != View.VISIBLE) {
            if (key != EMOJI) return false
            visibility = View.VISIBLE
            this.allowHistory = allowHistory
            onOpen(true, false)
        } else when (key) {
            BACKSPACE -> query = query.dropLast(1)
            in 'a'.code..'z'.code, ' '.code -> query = (query + key.toChar()).take(32)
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
        header.text = if (searching) query.ifEmpty { "Type to search emoji" } else group
        search.text = if (searching) "Browse" else "Search"
        scroll.layoutParams = scroll.layoutParams.apply { height = dp(if (searching) 48 else 132) }
        val save = allowHistory && prefs.getBoolean(SAVE_RECENTS, false)
        val recent = if (save) prefs.getString(RECENTS, null)?.split(" ").orEmpty() else emptyList()
        items.removeAllViews()
        scroll.scrollTo(0, 0)
        tabs.removeAllViews()
        tabs.visibility = if (searching) GONE else VISIBLE
        for (label in groups) tabs.addView(button().apply {
            isAllCaps = false
            text = label
            isSelected = label == group
            setOnClickListener { group = label; render() }
        }, dp(68), dp(44))
        val matches = searchEmoji(query, group, recent)
        if (matches.isEmpty()) items.addView(TextView(context).apply {
            setTextColor(palette.ink)
            text = if (group == "Recent" && !save && query.isEmpty()) "History off" else "No matches"
        })
        val columns = (resources.configuration.screenWidthDp / 44).coerceIn(4, 10)
        for (row in matches.chunked(columns)) items.addView(LinearLayout(context).apply {
            weightSum = columns.toFloat()
            for (emoji in row) addView(button().apply {
                text = emoji.glyph
                textSize = 23f
                contentDescription = emoji.words
                minWidth = 0
                minimumWidth = 0
                setOnClickListener {
                    if (this@EmojiBar.visibility == VISIBLE && insert(emoji.glyph)) {
                        val updated = rememberEmoji(recent, emoji.glyph, save)
                        if (updated != recent) prefs.edit().putString(RECENTS, updated.joinToString(" ")).apply()
                        close()
                    }
                }
            }, LayoutParams(0, dp(44), 1f))
        })
    }

    @android.annotation.TargetApi(30)
    private fun updateBottomInset(insets: WindowInsets) {
        val bottom = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        setPadding(0, 0, 0, if (searching) 0 else bottom)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
