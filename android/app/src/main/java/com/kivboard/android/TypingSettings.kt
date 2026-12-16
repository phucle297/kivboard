package com.kivboard.android

import android.app.Activity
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
import android.widget.Switch
import android.widget.TextView

class TypingSettings : Activity() {
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private var packDownloader: SpeechRecognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(inset + safe.left, inset + safe.top, inset + safe.right, inset + safe.bottom)
                insets
            }
            addView(TextView(context).apply { text = "KivBoard settings"; textSize = 24f })
            addView(TextView(context).apply { text = "Hold 🌐 to open settings from the keyboard. Changes apply when you reopen the keyboard." })
            addView(Button(context).apply {
                text = "Android app info"
                setOnClickListener {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                }
            })
            addView(preferenceSwitch("Vietnamese Telex (VI)", "telex", true))
            addView(preferenceSwitch("Autocorrect", "correction"))
            addView(TextView(context).apply { text = "Correct nearby dictionary words when you press Space or Enter. Off by default." })
            addView(preferenceSwitch("Auto-capitalization", "auto_capitalize", true))
            addView(preferenceSwitch("Double-space period", "double_space_period", true))
            addView(preferenceSwitch("Show key preview", "key_preview"))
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
            addView(preferenceSwitch("English glide typing", "glide"))
            addView(TextView(context).apply { text = "Slide across letters in EN mode. Works offline with the starter dictionary." })
            addView(TextView(context).apply {
                text = "Voice input"
                textSize = 20f
            })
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
            addView(TextView(context).apply {
                text = "Emoji"
                textSize = 20f
            })
            addView(preferenceSwitch("Save up to 16 recent emoji on this device", SAVE_RECENTS).apply {
                setOnCheckedChangeListener { _, enabled ->
                    preferences.edit().putBoolean(SAVE_RECENTS, enabled).apply {
                        if (!enabled) remove(RECENTS)
                    }.apply()
                }
            })
            addView(TextView(context).apply {
                text = "Tap ☺ then type an English or unaccented Vietnamese keyword. Tap the category to cycle."
            })
            addView(Button(context).apply {
                text = "Clear recent emoji"
                setOnClickListener {
                    preferences.edit().remove(RECENTS).apply()
                    android.widget.Toast.makeText(context, "Recent emoji cleared", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
            addView(TextView(context).apply { text = "Keyboard theme"; textSize = 20f })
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
            addLayoutEditor(this)
            addView(Button(context).apply {
                text = "Reset keyboard settings"
                setOnClickListener {
                    android.app.AlertDialog.Builder(context)
                        .setTitle("Reset KivBoard?")
                        .setMessage("Restore VI, QWERTY and Light. Erase learned words, recent emoji and custom settings. Android microphone permission stays unchanged.")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Reset") { _, _ ->
                            preferences.edit().clear().apply()
                            recreate()
                        }.show()
                }
            })
        }
        setContentView(ScrollView(this).apply { addView(panel) })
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
            text = "Letter layout"
            textSize = 20f
            setPadding(0, (20 * resources.displayMetrics.density).toInt(), 0, 0)
        })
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
        minHeight = (52 * resources.displayMetrics.density).toInt()
        isChecked = preferences.getBoolean(key, default)
        setOnCheckedChangeListener { _, checked -> preferences.edit().putBoolean(key, checked).apply() }
    }
}
