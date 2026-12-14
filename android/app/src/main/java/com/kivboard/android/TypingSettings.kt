package com.kivboard.android

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

class TypingSettings : Activity() {
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(inset + safe.left, inset + safe.top, inset + safe.right, inset + safe.bottom)
                insets
            }
            addView(TextView(context).apply { text = "Typing settings"; textSize = 24f })
            addView(preferenceSwitch("Autocorrect", "correction"))
            addView(TextView(context).apply { text = "Correct nearby dictionary words when you press Space or Enter. Off by default." })
            val clear = Button(context).apply {
                text = "Clear learned words"
                isEnabled = preferences.getBoolean("personalization", false)
                setOnClickListener {
                    preferences.edit().remove("learned_vi").remove("learned_en").apply()
                    android.widget.Toast.makeText(context, "Learned words cleared", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            addView(preferenceSwitch("Learn typed words", "personalization").apply {
                setOnCheckedChangeListener { _, checked ->
                    preferences.edit().putBoolean("personalization", checked).apply {
                        if (!checked) remove("learned_vi").remove("learned_en")
                    }.apply()
                    clear.isEnabled = checked
                }
            })
            addView(TextView(context).apply { text = "Prefer dictionary words you type. Stays on this device and skips private fields." })
            addView(clear)
        })
    }

    private fun preferenceSwitch(label: String, key: String) = Switch(this).apply {
        text = label
        minHeight = (52 * resources.displayMetrics.density).toInt()
        isChecked = preferences.getBoolean(key, false)
        setOnCheckedChangeListener { _, checked -> preferences.edit().putBoolean(key, checked).apply() }
    }
}
