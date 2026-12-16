package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

internal class EmojiBar(
    context: Context,
    private val prefs: SharedPreferences,
    private val palette: KeyboardTheme,
    private val onOpen: (Boolean) -> Unit,
    private val insert: (String) -> Boolean,
) : LinearLayout(context) {
    private val groups = catalog.map { it.group }.distinct() + "Recent"
    private var group = 0
    private var query = ""
    private val items = LinearLayout(context)
    private val scroll = HorizontalScrollView(context).apply { addView(items) }
    private fun button() = Button(context).apply {
        setTextColor(palette.ink)
        backgroundTintList = android.content.res.ColorStateList.valueOf(palette.action)
        setPadding(0, 0, 0, 0)
    }

    private val category = button().apply {
        isAllCaps = false
        textSize = 12f
        setOnClickListener {
            group = if (query.isEmpty()) (group + 1) % groups.size else 0
            query = ""
            render()
        }
    }

    init {
        setBackgroundColor(palette.surface)
        visibility = View.GONE
        addView(category)
        addView(scroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(button().apply {
            text = "×"
            contentDescription = "Close emoji search"
            setOnClickListener { close() }
        }, (44 * resources.displayMetrics.density).toInt(), LayoutParams.MATCH_PARENT)
    }

    fun close() {
        if (visibility != View.VISIBLE) return
        visibility = View.GONE
        onOpen(false)
        query = ""
        group = 0
        items.removeAllViews()
        category.text = ""
    }

    fun handle(key: Int): Boolean {
        if (visibility != View.VISIBLE) {
            if (key != EMOJI) return false
            visibility = View.VISIBLE
            onOpen(true)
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
        category.text = query.ifEmpty { groups[group] }
        category.maxLines = 1
        category.maxWidth = (108 * resources.displayMetrics.density).toInt()
        category.contentDescription = if (query.isEmpty()) "Next category. Type to search" else "Clear search"
        val save = prefs.getBoolean(SAVE_RECENTS, false)
        val recent = if (save) prefs.getString(RECENTS, null)?.split(" ").orEmpty() else emptyList()
        items.removeAllViews()
        scroll.scrollTo(0, 0)
        val matches = searchEmoji(query, groups[group], recent)
        if (matches.isEmpty()) items.addView(TextView(context).apply {
            setTextColor(palette.ink)
            text = if (groups[group] == "Recent" && !save && query.isEmpty()) "History off" else "No matches"
        })
        for (emoji in matches) items.addView(button().apply {
            text = emoji.glyph
            textSize = 21f
            contentDescription = emoji.words
            minWidth = 0
            minimumWidth = 0
            setOnClickListener {
                if (visibility == View.VISIBLE && this@EmojiBar.visibility == View.VISIBLE &&
                    parent === items && insert(emoji.glyph)) {
                    val updated = rememberEmoji(recent, emoji.glyph, prefs.getBoolean(SAVE_RECENTS, false))
                    if (updated != recent) prefs.edit().putString(RECENTS, updated.joinToString(" ")).apply()
                    close()
                }
            }
        })
    }
}
