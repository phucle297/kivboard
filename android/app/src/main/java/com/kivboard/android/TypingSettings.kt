package com.kivboard.android

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.ModelDownloadListener
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class TypingSettings : Activity() {
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private var packDownloader: SpeechRecognizer? = null
    private val ink = 0xFF152F2B.toInt()
    private val accent = 0xFF216C5F.toInt()
    private val canvasColor = 0xFFF1F6F4.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = dp(16)
            setPadding(inset, inset, inset, inset)
            if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(inset + safe.left, inset + safe.top, inset + safe.right, inset + safe.bottom)
                insets
            }
            isFocusableInTouchMode = true
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(ink)
                setPadding(dp(20), dp(16), dp(20), dp(18))
                addView(TextView(context).apply {
                    text = "KivBoard"
                    textSize = 32f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(-1)
                    setAccessibilityHeadingCompat()
                })
                addView(TextView(context).apply {
                    text = "Keyboard settings"
                    textSize = 14f
                    setTextColor(0xFFBDE3D7.toInt())
                })
            })
            section("Keyboard size") { addSizeControl(this) }
            section("Typing") {
            addView(preferenceSwitch("Vietnamese Telex (VI)", "telex", true))
            addView(preferenceSwitch("Autocorrect", "correction"))
            addView(TextView(context).apply { text = "Correct nearby dictionary words when you press Space or Enter. Off by default." })
            addView(preferenceSwitch("Auto-capitalization", "auto_capitalize", true))
            addView(preferenceSwitch("Double-space period", "double_space_period", true))
            addView(preferenceSwitch("Show key preview", "key_preview"))
            addView(preferenceSwitch("English glide typing", "glide"))
            addView(TextView(context).apply { text = "Slide across letters in EN mode. Works offline with the starter dictionary." })
            }
            section("Personal dictionary") {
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
            }
            section("Voice input") {
            addView(TextView(context).apply {
                text = "Voice uses Android on-device recognition only. Tap Mic to start or × to cancel. " +
                    "KivBoard never saves audio or transcripts. Manage access in Android app permissions."
            })
            addView(Button(context).apply {
                isEnabled = context.hasDictation()
                text = if (isEnabled) "Microphone access" else "On-device speech unavailable"
                setOnClickListener {
                    if (!context.hasMicPermission()) {
                        requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 16)
                    } else {
                        startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:$packageName")))
                    }
                }
            })
            if (Build.VERSION.SDK_INT >= 33 && context.hasDictation()) {
                val status = TextView(context).apply {
                    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                }
                for ((language, telex) in listOf("Vietnamese" to true, "English" to false)) {
                    addView(Button(context).apply {
                        text = "Download $language speech pack"
                        setOnClickListener { downloadSpeechPack(language, telex, status) }
                    })
                }
                addView(status)
            }
            }
            section("Emoji") {
            addView(preferenceSwitch("Save up to 16 recent emoji on this device", SAVE_RECENTS).apply {
                setOnCheckedChangeListener { _, enabled ->
                    preferences.edit().putBoolean(SAVE_RECENTS, enabled).apply {
                        if (!enabled) remove(RECENTS)
                    }.apply()
                }
            })
            addView(TextView(context).apply {
                text = "Open ☺ to browse or search in Vietnamese and English. Hold an emoji to see available skin tones."
            })
            addView(Button(context).apply {
                text = "Clear recent emoji"
                setOnClickListener {
                    preferences.edit().remove(RECENTS).apply()
                    android.widget.Toast.makeText(context, "Recent emoji cleared", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
            }
            section("Keyboard theme") {
            addView(android.widget.RadioGroup(context).apply {
                val choices = listOf("dark", "light", "system")
                val selected = preferences.getString(THEME, null)?.takeIf { it in choices } ?: "light"
                for (choice in choices) {
                    addView(android.widget.RadioButton(context).apply {
                        id = View.generateViewId()
                        text = choice.replaceFirstChar { it.uppercase() }
                        isChecked = choice == selected
                        setOnClickListener { preferences.edit().putString(THEME, choice).apply() }
                    })
                }
            })
            }
            section("Letter layout") { addLayoutEditor(this) }
            section("Manage KivBoard") {
            addView(Button(context).apply {
                text = "Android app info"
                setOnClickListener {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                }
            })
            addView(Button(context).apply {
                text = "Reset keyboard settings"
                setOnClickListener {
                    android.app.AlertDialog.Builder(context)
                        .setTitle("Reset KivBoard?")
                        .setMessage("Restore VI, QWERTY, Light and standard size. Erase learned words, recent emoji and custom settings. Android microphone permission stays unchanged.")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Reset") { _, _ ->
                            preferences.edit().clear().apply()
                            recreate()
                        }.show()
                }
            })
            }
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(canvasColor)
            addView(panel)
        })
        if (Build.VERSION.SDK_INT >= 30) {
            val lightStatusBar = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            window.insetsController?.setSystemBarsAppearance(lightStatusBar, lightStatusBar)
        }
        panel.requestFocus()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(16).toFloat()
        setColor(color)
    }

    private fun View.setAccessibilityHeadingCompat() {
        if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    private fun LinearLayout.section(title: String, content: LinearLayout.() -> Unit) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(-1)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(TextView(context).apply {
                text = title
                textSize = 19f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ink)
                setAccessibilityHeadingCompat()
            })
            content()
        }
        addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun addSizeControl(panel: LinearLayout) = with(panel) {
        var percent = preferences.getInt(KEYBOARD_HEIGHT, DEFAULT_KEYBOARD_HEIGHT)
            .coerceIn(MIN_KEYBOARD_HEIGHT, MAX_KEYBOARD_HEIGHT)
        val value = TextView(context).apply {
            setTextColor(accent)
            textSize = 14f
            text = "$percent% of standard height"
        }
        addView(value)
        val preview = object : View(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                val row = dp(keyboardRowHeight(resources.configuration.screenHeightDp, percent)) / 3f
                val bottom = (height - dp(6)).toFloat()
                val top = bottom - row * 5
                paint.color = 0xFFDFEDE8.toInt()
                canvas.drawRoundRect(0f, top, width.toFloat(), bottom, dp(8).toFloat(), dp(8).toFloat(), paint)
                paint.color = accent
                for (index in 0..4) {
                    val keys = when (index) { 0 -> 10; 1 -> 9; 2 -> 8; 3 -> 5; else -> 2 }
                    val unit = (width - dp(12)).toFloat() / keys
                    val y = top + index * row
                    for (key in 0 until keys) {
                        val x = dp(6) + key * unit
                        canvas.drawRoundRect(x + dp(2), y + dp(2), x + unit - dp(2), y + row - dp(2),
                            dp(3).toFloat(), dp(3).toFloat(), paint)
                    }
                }
            }
        }.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        addView(preview, -1, dp(122))
        addView(SeekBar(context).apply {
            contentDescription = "Keyboard height"
            max = (MAX_KEYBOARD_HEIGHT - MIN_KEYBOARD_HEIGHT) / 5
            progress = (percent - MIN_KEYBOARD_HEIGHT) / 5
            thumbTintList = ColorStateList.valueOf(accent)
            progressTintList = ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    percent = MIN_KEYBOARD_HEIGHT + progress * 5
                    value.text = "$percent% of standard height"
                    if (Build.VERSION.SDK_INT >= 30) bar.stateDescription = "$percent%"
                    preview.invalidate()
                    if (fromUser) preferences.edit().putInt(KEYBOARD_HEIGHT, percent).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
            if (Build.VERSION.SDK_INT >= 30) stateDescription = "$percent%"
        }, -1, dp(48))
        addView(TextView(context).apply { text = "Applies when you reopen the keyboard." })
        addView(EditText(context).apply {
            hint = "Tap to try the keyboard"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            isSaveEnabled = false
            textSize = 16f
            backgroundTintList = ColorStateList.valueOf(accent)
        })
    }

    override fun onDestroy() {
        val downloader = packDownloader
        packDownloader = null
        downloader?.destroy()
        super.onDestroy()
    }

    private fun downloadSpeechPack(language: String, telex: Boolean, status: TextView) {
        if (Build.VERSION.SDK_INT < 33) return
        val previous = packDownloader
        packDownloader = null
        previous?.destroy()
        try {
            val downloader = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            packDownloader = downloader
            val request = dictationRequest(telex)
            val requested = "$language pack requested. Keep this device online and try Mic later."
            status.text = requested
            if (Build.VERSION.SDK_INT >= 34) {
                downloader.triggerModelDownload(request, mainExecutor, object : ModelDownloadListener {
                    private fun update(text: String) {
                        if (packDownloader === downloader) status.text = text
                    }

                    override fun onSuccess() = update("$language speech pack is ready offline")
                    override fun onProgress(progress: Int) = update("Downloading $language speech pack: $progress%")
                    override fun onScheduled() = update(requested)
                    override fun onError(error: Int) = update(when (error) {
                        SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> requested
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "$language offline speech is not supported on this device"
                        else -> "Android could not download the $language speech pack. Check your connection and retry."
                    })
                })
            } else {
                downloader.triggerModelDownload(request)
            }
        } catch (_: RuntimeException) {
            status.text = "Could not request the $language speech pack"
        }
    }

    private fun addLayoutEditor(panel: LinearLayout) = with(panel) {
        addView(TextView(context).apply {
            text = "Use every letter a–z once across three rows. Applies when you reopen the keyboard."
        })
        val rows = parseLetterRows(preferences.getString(LETTER_LAYOUT, null)) ?: qwertyRows
        val fields = rows.mapIndexed { index, row ->
            val field = EditText(context).apply {
                id = View.generateViewId()
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setText(row)
            }
            addView(TextView(context).apply {
                text = "Row ${index + 1} · ${qwertyRows[index].length} letters"
                labelFor = field.id
            })
            addView(field)
            field
        }
        val status = TextView(context).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        addView(Button(context).apply {
            text = "Save layout"
            setOnClickListener {
                val encoded = fields.joinToString("\n") { it.text.toString().lowercase() }
                if (parseLetterRows(encoded) == null) {
                    status.text = "Use 10, 9, and 7 letters in order, with no repeats."
                } else {
                    preferences.edit().putString(LETTER_LAYOUT, encoded).apply()
                    status.text = "Layout saved"
                }
            }
        })
        addView(Button(context).apply {
            text = "Restore QWERTY"
            setOnClickListener {
                preferences.edit().remove(LETTER_LAYOUT).apply()
                fields.zip(qwertyRows).forEach { (field, default) -> field.setText(default) }
                status.text = "QWERTY restored"
            }
        })
        addView(status)
    }

    private fun preferenceSwitch(label: String, key: String, default: Boolean = false) = Switch(this).apply {
        text = label
        minHeight = dp(50)
        setTextColor(ink)
        thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(accent, 0xFF7A8884.toInt()))
        isChecked = preferences.getBoolean(key, default)
        setOnCheckedChangeListener { _, checked -> preferences.edit().putBoolean(key, checked).apply() }
    }
}
