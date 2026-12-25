package com.kivboard.android

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

internal const val VNI = "vni"

/** VNI needs digits, so it shows the number row until the user sets the switch themselves. */
internal fun android.content.SharedPreferences.showsNumberRow() = getBoolean(NUMBER_ROW, getBoolean(VNI, false))
internal const val HAND = "hand"
internal const val SWIPE_DELETE = "swipe_delete"
internal const val SHORTCUTS = "shortcuts"
internal const val TOOLS = "toolbar_order"

internal enum class Tool(val label: Int) {
    EMOJI(R.string.tool_emoji), CLIPBOARD(R.string.clip_title), RESIZE(R.string.tool_resize),
    SETTINGS(R.string.tool_settings), MORE(R.string.tool_more), MIC(R.string.tool_voice),
    GIF(R.string.tool_gif), TRANSLATE(R.string.tool_translate)
}

internal fun toolbarOrder(value: String?): List<Tool> {
    val saved = value.orEmpty().split(',').mapNotNull { name -> Tool.entries.find { it.name == name } }
    return (saved + Tool.entries).distinct()
}

internal fun shortcuts(value: String): Map<String, String>? {
    val entries = mutableMapOf<String, String>()
    for (line in value.lines().filterNot { it.isBlank() }) {
        val key = line.substringBefore('=').trim().lowercase()
        val expansion = line.substringAfter('=', "").trim()
        if (key.length !in 1..32 || key.any { it !in 'a'..'z' } || key in entries ||
            expansion.length !in 1..256 || entries.size >= 100) return null
        entries[key] = expansion
    }
    return entries
}

internal fun Activity.editShortcuts(prefs: SharedPreferences) {
    val field = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        minLines = 3
        maxLines = 7
        setText(prefs.getString(SHORTCUTS, ""))
        setHint(R.string.shortcut_example)
    }
    val panel = LinearLayout(this).apply {
        setPadding(pixels(20), 0, pixels(20), 0)
        addView(field, -1, -2)
    }
    val dialog = AlertDialog.Builder(this).setTitle(R.string.shortcuts).setMessage(R.string.shortcut_help)
        .setView(panel).setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(android.R.string.ok, null).show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val value = field.text.toString().trim()
        if (shortcuts(value) == null) field.error = getString(R.string.shortcut_help)
        else {
            prefs.edit().putString(SHORTCUTS, value).apply()
            dialog.dismiss()
        }
    }
}

internal fun Activity.editToolbar(prefs: SharedPreferences) {
    val order = toolbarOrder(prefs.getString(TOOLS, null)).toMutableList()
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pixels(24), pixels(8), pixels(20), 0)
    }
    fun render() {
        panel.removeAllViews()
        for ((i, tool) in order.withIndex()) {
            val row = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            row.addView(android.widget.TextView(this).apply {
                setText(tool.label)
                textSize = 16f
            }, LinearLayout.LayoutParams(0, -2, 1f))
            for (step in listOf(-1, 1)) {
                row.addView(android.widget.Button(this).apply {
                    text = if (step < 0) "↑" else "↓"
                    contentDescription = getString(if (step < 0) R.string.move_up else R.string.move_down, getString(tool.label))
                    isEnabled = i + step in order.indices
                    setOnClickListener {
                        java.util.Collections.swap(order, i, i + step)
                        render()
                    }
                }, pixels(52), pixels(48))
            }
            panel.addView(row)
        }
    }
    render()
    AlertDialog.Builder(this).setTitle(R.string.toolbar_order).setView(ScrollView(this).apply { addView(panel) })
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(android.R.string.ok) { _, _ ->
            prefs.edit().putString(TOOLS, order.joinToString(",") { it.name }).apply()
        }.show()
}
