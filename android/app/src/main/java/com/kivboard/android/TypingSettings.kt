package com.kivboard.android

import android.app.Activity
import android.content.res.ColorStateList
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
import android.widget.Switch
import android.widget.TextView
import com.google.android.play.core.splitinstall.SplitInstallException
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallErrorCode
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus

class TypingSettings : Activity() {
    private val preferences by lazy { getSharedPreferences("typing", MODE_PRIVATE) }
    private val delivery by lazy { SplitInstallManagerFactory.create(applicationContext) }
    private val languageSwitches = mutableMapOf<KeyboardLanguage, Switch>()
    private var vietnameseAvailable = false
    private lateinit var packStatus: TextView
    private lateinit var download: Button
    private var confirmingSession = 0
    private val packListener = SplitInstallStateUpdatedListener { state ->
        if (VIETNAMESE_PACK !in state.moduleNames()) return@SplitInstallStateUpdatedListener
        when (state.status()) {
            SplitInstallSessionStatus.INSTALLED -> {
                val enabled = preferences.enabledLanguages(false).map { it.tag }.toSet()
                preferences.edit().putStringSet(ENABLED_LANGUAGES, enabled + KeyboardLanguage.VI.tag)
                    .putString(ACTIVE_LANGUAGE, KeyboardLanguage.VI.tag).apply()
                renderLanguages()
            }
            SplitInstallSessionStatus.FAILED -> showPackError(state.errorCode())
            SplitInstallSessionStatus.CANCELED -> renderLanguages("Download canceled.")
            SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION -> {
                if (confirmingSession != state.sessionId()) {
                    confirmingSession = state.sessionId()
                    if (!delivery.startConfirmationDialogForResult(state, this, 17)) {
                        renderLanguages("Google Play couldn't open the download confirmation.")
                    }
                }
            }
            else -> {
                packStatus.text = "Downloading Vietnamese from Google Play…"
                download.isEnabled = false
            }
        }
    }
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
            section("Languages") {
                addView(TextView(context).apply {
                    text = "Add or remove keyboards below. Tap the globe to switch. For accented letters, open 123 and use #+=, then àé."
                })
                for (language in KeyboardLanguage.entries) {
                    val choice = Switch(context).apply {
                        text = language.title
                        minHeight = dp(50)
                        setTextColor(ink)
                        setOnClickListener {
                            val before = preferences.enabledLanguages(vietnameseAvailable)
                            val active = preferences.activeLanguage(before)
                            val enabled = before.map { it.tag }.toSet().let {
                                if (isChecked) it + language.tag else it - language.tag
                            }
                            val next = availableLanguages(enabled, vietnameseAvailable)
                            preferences.edit().putStringSet(ENABLED_LANGUAGES, enabled)
                                .putString(ACTIVE_LANGUAGE, (active.takeIf { it in next } ?: next.first()).tag).apply()
                            renderLanguages()
                        }
                    }
                    languageSwitches[language] = choice
                    addView(choice)
                }
                packStatus = TextView(context).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
                addView(packStatus)
                download = Button(context).apply {
                    text = "Download Vietnamese"
                    setOnClickListener {
                        isEnabled = false
                        packStatus.text = "Requesting Vietnamese from Google Play…"
                        delivery.startInstall(SplitInstallRequest.newBuilder().addModule(VIETNAMESE_PACK).build())
                            .addOnFailureListener(this@TypingSettings) { showPackError((it as? SplitInstallException)?.errorCode) }
                    }
                }
                addView(download)
            }
            section("Typing") {
            addView(preferenceSwitch("Autocorrect", "correction"))
            addView(TextView(context).apply { text = "Correct English and Vietnamese dictionary words when you press Space or Enter. Off by default." })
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
                        .setMessage("Restore English, QWERTY, Light and standard size. Erase learned words, recent emoji and custom settings. Downloaded languages and microphone permission stay unchanged.")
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

    override fun onStart() {
        super.onStart()
        delivery.registerListener(packListener)
        renderLanguages()
        delivery.sessionStates.addOnSuccessListener(this) { sessions ->
            sessions.firstOrNull {
                VIETNAMESE_PACK in it.moduleNames() && (it.status() in
                    SplitInstallSessionStatus.PENDING..SplitInstallSessionStatus.INSTALLING ||
                    it.status() == SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION)
            }?.let(packListener::onStateUpdate)
        }
    }

    override fun onStop() {
        delivery.unregisterListener(packListener)
        super.onStop()
    }

    private fun renderLanguages(message: String? = null) {
        vietnameseAvailable = vietnameseCorpus() != null
        val enabled = preferences.enabledLanguages(vietnameseAvailable)
        for ((language, choice) in languageSwitches) {
            choice.isChecked = language in enabled
            choice.isEnabled = (language != KeyboardLanguage.VI || vietnameseAvailable) &&
                (!choice.isChecked || enabled.size > 1)
        }
        download.visibility = if (vietnameseAvailable) View.GONE else View.VISIBLE
        if (message != null || vietnameseAvailable) download.isEnabled = true
        packStatus.text = message ?: if (vietnameseAvailable) "Keep at least one keyboard enabled."
            else "Download Vietnamese once from Google Play to use Telex offline."
    }

    private fun showPackError(code: Int?) {
        renderLanguages(when (code) {
            SplitInstallErrorCode.APP_NOT_OWNED, SplitInstallErrorCode.API_NOT_AVAILABLE,
            SplitInstallErrorCode.PLAY_STORE_NOT_FOUND, SplitInstallErrorCode.MODULE_UNAVAILABLE ->
                "Install KivBoard from Google Play to download Vietnamese."
            SplitInstallErrorCode.NETWORK_ERROR -> "Check your connection and try again."
            SplitInstallErrorCode.INSUFFICIENT_STORAGE -> "Free up space and try again."
            else -> "Couldn't download Vietnamese. Try again."
        })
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
        addView(TextView(context).apply {
            text = "Open KivBoard, tap + → Resize, then drag the top handle. Tap OK to save for the current orientation."
        })
        addView(preferenceSwitch("Split keyboard in landscape", SPLIT_LANDSCAPE))
        val keycapSlider = android.widget.SeekBar(context).apply {
            id = View.generateViewId()
            max = MAX_KEYCAP_SIZE
            progress = preferences.getInt(KEYCAP_SIZE, 0)
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            minimumHeight = dp(48)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) preferences.edit().putInt(KEYCAP_SIZE, progress).apply()
                }
                override fun onStartTrackingTouch(bar: android.widget.SeekBar) = Unit
                override fun onStopTrackingTouch(bar: android.widget.SeekBar) = Unit
            })
        }
        addView(TextView(context).apply {
            text = "Key size · Slide right for smaller gaps"
            labelFor = keycapSlider.id
            setTextColor(ink)
        })
        addView(keycapSlider)
        addView(EditText(context).apply {
            hint = "Tap to open the keyboard"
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
