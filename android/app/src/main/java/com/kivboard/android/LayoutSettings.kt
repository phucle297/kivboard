package com.kivboard.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

internal fun Context.layoutTitle(mode: String) = when (mode) {
    BY_LANGUAGE -> getString(R.string.layout_auto)
    CUSTOM_LAYOUT -> getString(R.string.layout_custom)
    else -> mode
}

class LayoutSettings : Activity() {
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private val language by lazy {
        KeyboardLanguage.entries.firstOrNull { it.tag == intent.getStringExtra(ACTIVE_LANGUAGE) } ?: KeyboardLanguage.EN
    }
    private val palette by lazy { keyboardTheme(preferences) }
    private val paper get() = if (palette.dark) 0xFF10151B.toInt() else 0xFFF2F4F8.toInt()
    private val cards = mutableMapOf<String, Pair<View, TextView>>()
    private val methodCards = mutableMapOf<Boolean, Pair<View, TextView>>()
    private var vni = false
    private lateinit var applyButton: Button
    private lateinit var customPreview: LayoutPreview
    private lateinit var selected: String
    private lateinit var customRows: List<String>
    private fun dp(value: Int) = (resources.displayMetrics.density * value).roundToInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        if (palette.dark) setTheme(android.R.style.Theme_Material_NoActionBar)
        super.onCreate(savedInstanceState)
        customRows = parseLetterRows(savedInstanceState?.getString(LETTER_LAYOUT)
            ?: preferences.getString(language.rowsKey, null)) ?: language.layout
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(12), dp(4))
            addView(ImageButton(context, null, android.R.attr.borderlessButtonStyle).apply {
                setImageResource(R.drawable.tool_back)
                setColorFilter(palette.ink)
                contentDescription = getString(R.string.emoji_back)
                setOnClickListener { finish() }
            }, dp(48), dp(48))
            addView(label(if (language == KeyboardLanguage.VI) "Tiếng Việt" else
                "${getString(R.string.layout_title)} · ${language.tag.uppercase()}", 20f).apply {
                if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            })
        })
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
        }
        if (language == KeyboardLanguage.VI) addVietnameseOptions(content)
        content.addView(option(BY_LANGUAGE, R.string.layout_auto_hint), margins())
        if (!language.latin) {
            content.addView(LayoutPreview(this, palette).apply { rows = language.layout }, margins())
        }
        val columns = (resources.configuration.screenWidthDp / 160).coerceIn(1, 4)
        val choices = if (language.latin) letterPresets else emptyMap()
        for (entries in choices.entries.chunked(columns)) {
            val row = LinearLayout(this)
            for ((mode, rows) in entries) {
                val check = indicator()
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(9), dp(8), dp(9), dp(8))
                    addView(LayoutPreview(context, palette).apply { this.rows = rows }, -1, -2)
                    addView(LinearLayout(context).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(3), dp(7), dp(2), 0)
                        addView(label(mode, 15f), LinearLayout.LayoutParams(0, -2, 1f))
                        addView(check, dp(19), dp(19))
                    })
                }
                register(tile, mode, check)
                row.addView(tile, margins(1f))
            }
            repeat(columns - entries.size) { row.addView(View(this), margins(1f)) }
            content.addView(row, -1, -2)
        }
        if (language.latin) content.addView(option(CUSTOM_LAYOUT, R.string.layout_custom_hint), margins())
        root.addView(ScrollView(this).apply {
            id = android.R.id.list
            addView(content)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        applyButton = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            isAllCaps = false
            textSize = 16f
            setTextColor(palette.onAccent)
            setTypeface(typeface, Typeface.BOLD)
            background = rounded(palette.accent)
            minHeight = dp(50)
            setOnClickListener {
                val edit = preferences.edit().putString(language.modeKey, selected)
                if (selected == CUSTOM_LAYOUT) edit.putString(language.rowsKey, customRows.joinToString("\n"))
                if (language == KeyboardLanguage.VI) edit.putBoolean(VNI, vni)
                edit.apply()
                finish()
            }
        }
        root.addView(applyButton, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(16), dp(8), dp(16), dp(12))
        })
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (palette.dark) 0 else light, light)
        }
        vni = savedInstanceState?.getBoolean(VNI) ?: preferences.getBoolean(VNI, false)
        if (methodCards.isNotEmpty()) highlight(methodCards, vni)
        select(savedInstanceState?.getString(LETTER_LAYOUT_MODE) ?: preferences.layoutMode(language))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(LETTER_LAYOUT_MODE, selected)
        outState.putBoolean(VNI, vni)
        outState.putString(LETTER_LAYOUT, customRows.joinToString("\n"))
        super.onSaveInstanceState(outState)
    }

    private fun margins(weight: Float = 0f) =
        LinearLayout.LayoutParams(if (weight == 0f) -1 else 0, -2, weight).apply {
            setMargins(dp(6), dp(5), dp(6), dp(5))
        }

    private fun label(title: String, size: Float) = TextView(this).apply {
        text = title
        textSize = size
        setTextColor(palette.ink)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun indicator() = label("", 13f).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(palette.onAccent)
    }

    private fun option(mode: String, hint: Int) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(13), dp(12), dp(13), dp(12))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(layoutTitle(mode), 16f))
            addView(TextView(context).apply {
                text = if (mode == BY_LANGUAGE) language.defaultLayoutName else getString(hint)
                textSize = 13f
                setTextColor(if (palette.dark) 0xFFBFCCD9.toInt() else 0xFF596373.toInt())
            })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (mode == CUSTOM_LAYOUT) {
            customPreview = LayoutPreview(context, palette).apply { rows = customRows }
            addView(customPreview, LinearLayout.LayoutParams(dp(92), -2).apply { marginEnd = dp(12) })
        }
        val check = indicator()
        addView(check, dp(19), dp(19))
        register(this, mode, check)
        contentDescription = "${layoutTitle(mode)}. ${getString(hint)}"
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(16).toFloat()
        setColor(color)
    }

    private fun register(card: View, mode: String, check: TextView) {
        cards[mode] = card to check
        card.contentDescription = layoutTitle(mode)
        card.isFocusable = true
        card.setOnClickListener {
            if (mode == CUSTOM_LAYOUT) editCustom() else select(mode)
        }
    }

    private fun select(mode: String) {
        selected = mode
        highlight(cards, mode)
        showApply()
    }

    private fun selectMethod(useVni: Boolean) {
        vni = useVni
        highlight(methodCards, useVni)
        showApply()
    }

    private fun showApply() {
        val layout = layoutTitle(selected)
        applyButton.text = getString(R.string.layout_apply,
            if (language == KeyboardLanguage.VI) "${if (vni) "VNI" else "Telex"} · $layout" else layout)
    }

    private fun <T> highlight(options: Map<T, Pair<View, TextView>>, chosen: T) {
        val neutral = if (palette.dark) 0xFF8594A3.toInt() else 0xFFB4BDCA.toInt()
        for ((name, pair) in options) {
            val (card, check) = pair
            val active = name == chosen
            card.isSelected = active
            card.background = rounded(if (palette.dark) palette.letter else -1).apply {
                if (active) setStroke(dp(2), palette.accentText)
            }
            check.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (active) setColor(palette.accent) else setStroke(dp(1), neutral)
            }
            check.text = if (active) "✓" else ""
        }
    }

    private fun heading(title: Int) = label(getString(title), 16f).apply {
        setPadding(dp(8), dp(10), dp(8), dp(2))
        if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    private fun addVietnameseOptions(panel: LinearLayout) {
        panel.addView(heading(R.string.typing_method))
        panel.addView(LinearLayout(this).apply {
            for ((useVni, name, hint) in listOf(Triple(false, "Telex", R.string.telex_hint), Triple(true, "VNI", R.string.vni_hint))) {
                val check = indicator()
                val card = LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(13), dp(12), dp(13), dp(12))
                    isFocusable = true
                    contentDescription = "$name. ${getString(hint)}"
                    setOnClickListener { selectMethod(useVni) }
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(label(name, 16f))
                        addView(TextView(context).apply {
                            setText(hint)
                            textSize = 13f
                            setTextColor(if (palette.dark) 0xFFBFCCD9.toInt() else 0xFF596373.toInt())
                        })
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    addView(check, dp(19), dp(19))
                }
                methodCards[useVni] = card to check
                addView(card, margins(1f))
            }
        })
        panel.addView(heading(R.string.layout_title))
    }

    private fun editCustom() {
        val editor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        val fields = addLayoutEditor(editor)
        val dialog = AlertDialog.Builder(this).setTitle(R.string.layout_custom)
            .setView(ScrollView(this).apply { addView(editor) })
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.layout_save, null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val rows = parseLetterRows(fields.joinToString("\n") { it.text.toString().lowercase() })
            if (rows == null) {
                fields.first().error = getString(R.string.layout_error)
            } else {
                customRows = rows
                customPreview.rows = rows
                select(CUSTOM_LAYOUT)
                dialog.dismiss()
            }
        }
    }

    private fun addLayoutEditor(panel: LinearLayout): List<EditText> = with(panel) {
        addView(TextView(context).apply {
            text = getString(R.string.custom_help)
        })
        customRows.mapIndexed { index, row ->
            val field = EditText(context).apply {
                id = View.generateViewId()
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setText(row)
            }
            addView(TextView(context).apply {
                val length = qwertyRows[index].length
                text = resources.getQuantityString(R.plurals.row_length, length, index + 1, length)
                labelFor = field.id
            })
            addView(field)
            field
        }
    }
}
