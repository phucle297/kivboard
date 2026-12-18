package com.kivboard.android

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

internal fun Activity.pickColor(initial: Int, editing: Boolean, accent: Int, save: (Int?) -> Unit) {
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pixels(24), pixels(8), pixels(24), pixels(8))
    }
    val preview = TextView(this).apply {
        gravity = Gravity.CENTER
        textSize = 18f
        background = GradientDrawable().apply { cornerRadius = pixels(12).toFloat() }
    }
    panel.addView(preview, -1, pixels(54))
    val hex = EditText(this).apply {
        backgroundTintList = ColorStateList.valueOf(accent)
        hint = "#RRGGBB"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        setSingleLine()
        setSelectAllOnFocus(true)
    }
    panel.addView(hex)
    val channels = listOf(R.string.rgb_red, R.string.rgb_green, R.string.rgb_blue)
    val bars = channels.mapIndexed { index, label ->
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(this).apply { setText(label) }, pixels(60), -2)
        val bar = SeekBar(this).apply {
            contentDescription = getString(label)
            max = 255
            val tint = ColorStateList.valueOf(listOf(0xFFE04A4A, 0xFF229961, 0xFF3982E6)[index].toInt())
            progressTintList = tint
            thumbTintList = tint
        }
        row.addView(bar, LinearLayout.LayoutParams(0, pixels(48), 1f))
        panel.addView(row)
        bar
    }
    hex.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun afterTextChanged(s: Editable?) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            val color = parseHex(s.toString()) ?: return
            preview.text = colorHex(color)
            preview.setTextColor(contrastInk(color))
            (preview.background as GradientDrawable).setColor(color)
            bars.forEachIndexed { i, bar -> bar.progress = (color ushr (16 - i * 8)) and 255 }
        }
    })
    hex.setText(colorHex(initial))
    for (bar in bars) bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
            if (fromUser) hex.setText(colorHex(bars.fold(0) { rgb, slider -> (rgb shl 8) or slider.progress }))
        }
        override fun onStartTrackingTouch(view: SeekBar) = Unit
        override fun onStopTrackingTouch(view: SeekBar) = Unit
    })
    val dialog = AlertDialog.Builder(this)
        .setTitle(if (editing) R.string.custom_colors else R.string.add_color)
        .setView(ScrollView(this).apply { addView(panel) })
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.save_color, null)
    if (editing) dialog.setNeutralButton(R.string.delete_color) { _, _ -> save(null) }
    val shown = dialog.show()
    for (id in listOf(AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_POSITIVE)) {
        shown.getButton(id).setTextColor(accent)
    }
    shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val color = parseHex(hex.text.toString())
        if (color == null) {
            hex.error = getString(R.string.invalid_hex)
        } else {
            shown.dismiss()
            save(color)
        }
    }
}
