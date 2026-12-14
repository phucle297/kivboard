package com.kivboard.android.m00

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.BaseInputConnection
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class ProbeEditor : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        if (Build.VERSION.SDK_INT >= 35) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            window.insetsController?.setSystemBarsAppearance(light, light)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (16 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            if (Build.VERSION.SDK_INT >= 35) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(inset + safe.left, inset + safe.top, inset + safe.right, inset + safe.bottom)
                    insets
                }
            }
        }
        val ordinary = EditText(this).apply {
            hint = "Ordinary text"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }
        val password = EditText(this).apply {
            hint = "Password (dummy only)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
            isSaveEnabled = false
        }
        val result = TextView(this)
        content.addView(TextView(this).apply { text = "M00 · Rust / IME probe" })
        content.addView(ordinary)
        content.addView(password)
        content.addView(Button(this).apply {
            text = "Inspect ordinary text"
            isFocusable = false
            setOnClickListener {
                val text = ordinary.text
                val start = BaseInputConnection.getComposingSpanStart(text)
                val end = BaseInputConnection.getComposingSpanEnd(text)
                result.text = "Composing UTF-16 range: $start..$end"
            }
        })
        content.addView(result)
        setContentView(content)
    }
}
