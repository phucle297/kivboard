package com.kivboard.android

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.speech.ModelDownloadListener
import android.speech.SpeechRecognizer
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.view.Gravity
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
    private lateinit var languageList: LinearLayout
    private lateinit var editLanguages: Button
    private lateinit var addLanguage: Button
    private lateinit var dismissKeySwitch: Switch
    private lateinit var numberRowSwitch: Switch
    private val dismissKeyListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == "hide_keyboard_key") dismissKeySwitch.isChecked = prefs.getBoolean(key, false)
    }
    private var editingLanguages = false
    private var downloadingVietnamese: Boolean
        get() = preferences.getBoolean("vi_requested", false)
        set(value) { preferences.edit().putBoolean("vi_requested", value).apply() }
    private var vietnameseAvailable = false
    private lateinit var packStatus: TextView
    private var confirmingSession = 0
    private val packListener = SplitInstallStateUpdatedListener { state ->
        if (VIETNAMESE_PACK !in state.moduleNames()) return@SplitInstallStateUpdatedListener
        if (!downloadingVietnamese) return@SplitInstallStateUpdatedListener
        when (state.status()) {
            SplitInstallSessionStatus.INSTALLED -> {
                downloadingVietnamese = false
                updateLanguage(KeyboardLanguage.VI, add = true, activate = true)
            }
            SplitInstallSessionStatus.FAILED -> showPackError(state.errorCode())
            SplitInstallSessionStatus.CANCELED -> {
                downloadingVietnamese = false
                renderLanguages(getString(R.string.pack_canceled))
            }
            SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION -> {
                downloadingVietnamese = true
                renderLanguages(getString(R.string.pack_confirm))
                if (confirmingSession != state.sessionId()) {
                    confirmingSession = state.sessionId()
                    if (!delivery.startConfirmationDialogForResult(state, this, 17)) {
                        downloadingVietnamese = false
                        renderLanguages(getString(R.string.pack_confirm_failed))
                    }
                }
            }
            else -> {
                downloadingVietnamese = true
                renderLanguages(getString(R.string.pack_downloading))
            }
        }
    }
    private var packDownloader: SpeechRecognizer? = null
    private val palette by lazy { keyboardTheme(preferences) }
    private val dark get() = palette.dark
    private val cardColor get() = if (dark) palette.surface else -1
    private val ink get() = if (dark) 0xFFF1F4F8.toInt() else 0xFF20242C.toInt()
    private val accent get() = palette.accent
    private val dangerInk get() = if (dark) 0xFFFFDAD6.toInt() else 0xFF8C1D18.toInt()
    private val canvasColor get() = if (dark) 0xFF10151B.toInt() else 0xFFF2F4F8.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        if (dark) setTheme(R.style.Settings_Dark)
        super.onCreate(savedInstanceState)
        preferences.migrateLayouts()
        preferences.removeAiSettings()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = dp(16)
            setPadding(inset, inset, inset, inset)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(cardColor)
                setPadding(dp(16), dp(12), dp(16), dp(12))
                addView(android.widget.ImageView(context).apply {
                    setImageResource(R.mipmap.kivboard_icon)
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(12) })
                addView(TextView(context).apply {
                    text = getString(R.string.app_title)
                    textSize = 24f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(ink)
                    setAccessibilityHeadingCompat()
                })
            })
            addLanguageSettings(this)
            section(getString(R.string.section_keyboard)) {
                addView(preferenceSwitch(getString(R.string.show_toolbar), "show_typing_bar", true))
                addView(actionButton(getString(R.string.toolbar_order)).apply {
                    setOnClickListener { editToolbar(preferences) }
                })
                addView(preferenceSwitch(getString(R.string.paste_suggestion), PASTE_SUGGESTION, true))
                addView(TextView(context).apply { setText(R.string.paste_suggestion_help) })
                addView(preferenceSwitch(getString(R.string.sms_codes), SMS_CODES, true))
                addView(TextView(context).apply { setText(R.string.sms_codes_help) })
                addView(actionButton(getString(R.string.code_access)).apply { setOnClickListener { explainCodeAccess() } })
                addView(TextView(context).apply { setText(R.string.code_help) })
                addView(preferenceSwitch(getString(R.string.save_recent_emoji), SAVE_RECENTS, true).apply {
                    setOnCheckedChangeListener { _, checked ->
                        preferences.edit().putBoolean(SAVE_RECENTS, checked).apply { if (!checked) remove(RECENTS) }.apply()
                    }
                })
                val hands = arrayOf(R.string.hand_off, R.string.hand_left, R.string.hand_right).map { getString(it) }.toTypedArray()
                addView(actionButton(getString(R.string.one_hand)).apply {
                    setOnClickListener {
                        AlertDialog.Builder(context).setTitle(R.string.one_hand)
                            .setSingleChoiceItems(hands, preferences.getInt(HAND, 0)) { dialog, index ->
                                preferences.edit().putInt(HAND, index).apply()
                                dialog.dismiss()
                            }.show()
                    }
                })
                numberRowSwitch = preferenceSwitch(getString(R.string.number_row), NUMBER_ROW, preferences.showsNumberRow())
                addView(numberRowSwitch)
                addView(actionButton(getString(R.string.reset_touch)).apply {
                    setOnClickListener {
                        AlertDialog.Builder(context).setTitle(R.string.reset_touch).setMessage(R.string.reset_touch_help)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok) { _, _ ->
                                val edit = preferences.edit()
                                preferences.all.keys.filter { it.startsWith("touch_v") }.forEach { edit.remove(it) }
                                edit.putLong("reset_touch", android.os.SystemClock.elapsedRealtime()).apply()
                            }.show()
                    }
                })
                dismissKeySwitch = preferenceSwitch(getString(R.string.show_dismiss), "hide_keyboard_key")
                addView(dismissKeySwitch)
                addView(EditText(context).apply {
                    hint = getString(R.string.try_keyboard)
                    setSingleLine(true)
                    inputType = InputType.TYPE_CLASS_TEXT
                    isSaveEnabled = false
                    textSize = 16f
                    backgroundTintList = ColorStateList.valueOf(accent)
                })
            }
            section(getString(R.string.section_typing)) {
            addView(preferenceSwitch(getString(R.string.swipe_delete), SWIPE_DELETE))
            addView(actionButton(getString(R.string.shortcuts)).apply {
                setOnClickListener { editShortcuts(preferences) }
            })
            addView(preferenceSwitch(getString(R.string.autocorrect), "correction"))
            addView(preferenceSwitch(getString(R.string.vibrate), "vibrate", true))
            addView(preferenceSwitch(getString(R.string.next_word), "next_word", true))
            addView(preferenceSwitch(getString(R.string.key_preview), "key_preview"))
            addView(preferenceSwitch(getString(R.string.auto_capitalize), "auto_capitalize", true))
            addView(preferenceSwitch(getString(R.string.double_space), "double_space_period", true))
            addView(preferenceSwitch(getString(R.string.glide), "glide"))
            addView(TextView(context).apply { text = getString(R.string.glide_help) })
            }
            section(getString(R.string.section_dictionary)) {
            val clear = actionButton(getString(R.string.clear_learned)).apply {
                isEnabled = preferences.getBoolean("personalization", false)
                setOnClickListener {
                    preferences.edit().clearTypingHistory().apply()
                    android.widget.Toast.makeText(context, getString(R.string.learned_cleared), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            addView(preferenceSwitch(getString(R.string.learn_words), "personalization").apply {
                setOnCheckedChangeListener { _, checked ->
                    preferences.edit().putBoolean("personalization", checked).apply {
                        if (!checked) clearTypingHistory()
                    }.apply()
                    clear.isEnabled = checked
                }
            })
            addView(TextView(context).apply { text = getString(R.string.learning_help) })
            addView(clear)
            }
            addOnlineSettings(this)
            section(getString(R.string.section_voice)) {
            addView(TextView(context).apply {
                text = getString(R.string.voice_help)
            })
            addView(actionButton(getString(if (hasDictation()) R.string.mic_access else R.string.speech_unavailable)).apply {
                isEnabled = context.hasDictation()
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
                for ((language, telex) in listOf(getString(R.string.language_vi) to true, getString(R.string.language_en) to false)) {
                    addView(actionButton(getString(R.string.download_pack, language)).apply {
                        setOnClickListener { downloadSpeechPack(language, telex, status) }
                    })
                }
                addView(status)
            }
            }
            section(getString(R.string.section_size)) { addSizeControl(this) }
            section(getString(R.string.section_theme)) {
            addView(android.widget.RadioGroup(context).apply {
                val choices = listOf("dark", "light", "system")
                val selected = preferences.getString(THEME, null)?.takeIf { it in choices } ?: "light"
                for (choice in choices) {
                    addView(android.widget.RadioButton(context).apply {
                        id = View.generateViewId()
                        setText(when (choice) {
                            "dark" -> R.string.theme_dark
                            "light" -> R.string.theme_light
                            else -> R.string.theme_system
                        })
                        buttonTintList = ColorStateList.valueOf(accent)
                        isChecked = choice == selected
                        setOnClickListener {
                            if (choice != selected) {
                                preferences.edit().putString(THEME, choice).apply()
                                recreate()
                            }
                        }
                    })
                }
            })
            }
            section(getString(R.string.highlight_color)) { addHighlightPicker(this) }
            section(getString(R.string.section_manage)) {
            addView(actionButton(getString(R.string.dictionary_credits)).apply {
                setOnClickListener {
                    val credits = assets.open("tatoeba.txt").bufferedReader().use { it.readLines() }
                    android.app.AlertDialog.Builder(context)
                        .setTitle(R.string.dictionary_credits)
                        .setItems(credits.toTypedArray(), null)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            })
            addView(actionButton(getString(R.string.privacy_policy)).apply {
                setOnClickListener {
                    android.app.AlertDialog.Builder(context)
                        .setMessage(assets.open("privacy.txt").bufferedReader().use { it.readText() })
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.view_online) { _, _ ->
                            val url = "https://github.com/phucle297/kivboard/blob/main/android/app/src/main/assets/privacy.txt"
                            try {
                                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                            } catch (_: android.content.ActivityNotFoundException) {
                                android.widget.Toast.makeText(context, url, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }.show()
                }
            })
            addView(actionButton(getString(R.string.app_info)).apply {
                setOnClickListener {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                }
            })
            addView(actionButton(getString(R.string.reset_settings)).apply {
                setTextColor(dangerInk)
                setOnClickListener {
                    android.app.AlertDialog.Builder(context)
                        .setTitle(R.string.reset_title)
                        .setMessage(R.string.reset_help)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.reset) { _, _ ->
                            getSharedPreferences(CLIP_PREFS, MODE_PRIVATE).edit().clear().putBoolean("enabled", false).apply()
                            preferences.edit().clear().apply()
                            recreate()
                        }.show()
                }
            })
            }
        }
        val scroll = ScrollView(this).apply {
            id = android.R.id.list
            // Takes the first focus itself: focusing a child scrolls the title under the status bar.
            isFocusableInTouchMode = true
            descendantFocusability = android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS
            addView(panel)
        }
        setContentView(android.widget.FrameLayout(this).apply {
            setBackgroundColor(canvasColor)
            addView(scroll)
            // A ScrollView ignores its own padding when it reveals the focused field, so the frame holds the
            // insets. The keyboard then shrinks the ScrollView, which scrolls the field clear.
            if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
        })
        scroll.requestFocus()
        if (Build.VERSION.SDK_INT >= 30) {
            val lightBars = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (dark) 0 else lightBars, lightBars)
        }
    }

    override fun onStart() {
        super.onStart()
        dismissKeySwitch.isChecked = preferences.getBoolean("hide_keyboard_key", false)
        // The language page can change this default. Showing it must not save it as the user's choice.
        numberRowSwitch.setOnCheckedChangeListener(null)
        numberRowSwitch.isChecked = preferences.showsNumberRow()
        numberRowSwitch.setOnCheckedChangeListener { _, checked -> preferences.edit().putBoolean(NUMBER_ROW, checked).apply() }
        preferences.registerOnSharedPreferenceChangeListener(dismissKeyListener)
        delivery.registerListener(packListener)
        renderLanguages()
        if (!downloadingVietnamese) return
        if (vietnameseAvailable) {
            downloadingVietnamese = false
            updateLanguage(KeyboardLanguage.VI, add = true, activate = true)
            return
        }
        delivery.sessionStates.addOnSuccessListener(this) { sessions ->
            if (!downloadingVietnamese) return@addOnSuccessListener
            sessions.firstOrNull {
                VIETNAMESE_PACK in it.moduleNames() && (it.status() in
                    SplitInstallSessionStatus.PENDING..SplitInstallSessionStatus.INSTALLING ||
                    it.status() == SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION)
            }?.let(packListener::onStateUpdate) ?: run {
                downloadingVietnamese = false
                if (vietnameseCorpus() != null) updateLanguage(KeyboardLanguage.VI, add = true, activate = true)
                else renderLanguages()
            }
        }.addOnFailureListener(this) { if (downloadingVietnamese) showPackError(null) }
    }

    override fun onStop() {
        preferences.unregisterOnSharedPreferenceChangeListener(dismissKeyListener)
        delivery.unregisterListener(packListener)
        super.onStop()
    }

    private fun renderLanguages(message: String? = null) {
        vietnameseAvailable = vietnameseCorpus() != null
        val enabled = preferences.enabledLanguages(vietnameseAvailable)
        editLanguages.setText(if (editingLanguages) R.string.languages_done else R.string.languages_edit)
        editLanguages.isEnabled = editingLanguages || enabled.size > 1
        languageList.removeAllViews()
        for (language in enabled) {
            languageList.addView(View(this).apply { setBackgroundColor(canvasColor) }, -1, dp(1))
            languageList.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                val title = when {
                    language != KeyboardLanguage.VI -> language.title
                    preferences.getBoolean(VNI, false) -> getString(R.string.vni_title)
                    else -> getString(R.string.vietnamese_pack_title)
                }
                addView(layoutPicker(language, title), LinearLayout.LayoutParams(0, -2, 1f))
                if (editingLanguages && enabled.size > 1) addView(actionButton(getString(R.string.languages_remove)).apply {
                    setTextColor(dangerInk)
                    contentDescription = "${getString(R.string.languages_remove)} $title"
                    setOnClickListener { updateLanguage(language, add = false) }
                })
            })
        }
        addLanguage.visibility = if (editingLanguages) View.GONE else View.VISIBLE
        addLanguage.isEnabled = addableLanguages().isNotEmpty()
        packStatus.text = message ?: if (downloadingVietnamese) getString(R.string.pack_downloading) else
            getString(if (enabled.size > 1) R.string.languages_switch else R.string.languages_hint)
    }

    private fun addLanguageSettings(panel: LinearLayout) = with(panel) {
        editLanguages = actionButton(getString(R.string.languages_edit)).apply {
            setOnClickListener {
                editingLanguages = !editingLanguages
                renderLanguages()
            }
        }
        section(getString(R.string.languages_title), editLanguages) {
            languageList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            addView(languageList)
            addLanguage = actionButton(getString(R.string.languages_add)).apply {
                setOnClickListener { chooseLanguage() }
            }
            addView(addLanguage)
            packStatus = TextView(context).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
            addView(packStatus)
        }
    }

    private fun addOnlineSettings(panel: LinearLayout) = panel.section(getString(R.string.online_title)) {
        fun note(text: Int) = addView(TextView(context).apply { setText(text) })
        note(R.string.online_help)
        addView(preferenceSwitch(getString(R.string.tool_gif), ONLINE_GIF))
        note(R.string.online_gif_help)
        if (BuildConfig.KLIPY_API_KEY.isEmpty()) addView(keyButton(R.string.klipy_key, KLIPY_KEY))
        addView(preferenceSwitch(getString(R.string.tool_translate), ONLINE_TRANSLATE))
        note(R.string.online_translate_help)
    }

    // Say what is read before Android asks for the permission.
    private fun explainCodeAccess() {
        AlertDialog.Builder(this).setTitle(R.string.code_access)
            .setMessage(getString(R.string.code_help) + "\n\n" + getString(R.string.code_disclosure))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.code_continue) { _, _ ->
                val list = android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                try {
                    if (Build.VERSION.SDK_INT >= 30) startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                            android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                            android.content.ComponentName(this, CodeListener::class.java).flattenToString()))
                    else startActivity(list)
                } catch (_: android.content.ActivityNotFoundException) {
                    startActivity(list)
                }
            }.show()
    }

    private fun keyButton(name: Int, key: String): Button {
        val secrets = SecretStore(preferences)
        fun title() = if (secrets.has(key)) getString(R.string.key_set, getString(name)) else getString(name)
        return actionButton(title()).apply {
            setOnClickListener {
                val field = EditText(context).apply {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    isSaveEnabled = false
                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                    setPadding(dp(24), dp(16), dp(24), dp(12))
                }
                val dialog = AlertDialog.Builder(context).setTitle(name).setMessage(R.string.key_help).setView(field)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        if (!secrets.put(key, field.text.toString().trim())) {
                            android.widget.Toast.makeText(context, R.string.key_not_saved, android.widget.Toast.LENGTH_LONG).show()
                        }
                        text = title()
                    }.create()
                dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                dialog.show()
            }
        }
    }

    private fun actionButton(label: String) = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTypeface(typeface, Typeface.BOLD)
        val enabledStates = arrayOf(intArrayOf(android.R.attr.state_enabled), intArrayOf())
        setTextColor(ColorStateList(enabledStates,
            intArrayOf(palette.ink, if (dark) 0xFF9BA8B8.toInt() else 0xFF5B6470.toInt())))
        fun shape() = GradientDrawable().apply { cornerRadius = dp(8).toFloat() }
        val fill = shape().apply {
            color = ColorStateList(enabledStates,
                intArrayOf(palette.fill, if (dark) 0xFF2B343F.toInt() else 0xFFE9ECF1.toInt()))
        }
        // The inset separates stacked buttons while the whole height stays tappable.
        background = InsetDrawable(RippleDrawable(ColorStateList.valueOf(palette.ripple), fill,
            shape().apply { setColor(-1) }), 0, dp(7), 0, dp(7))
        setPadding(dp(16), dp(12), dp(16), dp(12))
        minHeight = dp(48)
        minimumHeight = dp(48)
        // As wide as the label: a full-width button is too heavy next to the switches.
        layoutParams = LinearLayout.LayoutParams(-2, -2)
    }

    private fun addableLanguages(): List<KeyboardLanguage> {
        val enabled = preferences.enabledLanguages(vietnameseAvailable)
        return KeyboardLanguage.entries.filter {
            it !in enabled && !(it == KeyboardLanguage.VI && downloadingVietnamese)
        }
    }

    private fun chooseLanguage() {
        val locale = resources.configuration.locales[0]
        val choices = addableLanguages().sortedBy { it.localName(locale) }
        val labels = choices.associateWith {
            val local = it.localName(locale)
            // Telex or VNI is chosen on the language page, after adding it.
            val name = if (it == KeyboardLanguage.VI) "Tiếng Việt" else it.title
            val title = if (name.equals(local, ignoreCase = true)) name else "$name · $local"
            if (it == KeyboardLanguage.VI && !vietnameseAvailable) "$title · Google Play" else title
        }
        val adapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1)
        val search = EditText(this).apply {
            hint = getString(R.string.language_search, choices.size)
            setSingleLine()
            isSaveEnabled = false
            setPadding(dp(24), dp(16), dp(24), dp(12))
        }
        var visible = choices
        fun filter(query: String) {
            visible = choices.filter { it.matches(query, locale) }
            adapter.clear()
            adapter.addAll(visible.map(labels::getValue))
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = filter(s.toString())
        })
        filter("")
        val dialog = AlertDialog.Builder(this).setCustomTitle(search).setAdapter(adapter) { _, index ->
            val language = visible[index]
            if (language == KeyboardLanguage.VI && !vietnameseAvailable) {
                downloadingVietnamese = true
                renderLanguages(getString(R.string.pack_requesting))
                delivery.startInstall(SplitInstallRequest.newBuilder().addModule(VIETNAMESE_PACK).build())
                    .addOnFailureListener(this) { showPackError((it as? SplitInstallException)?.errorCode) }
            } else updateLanguage(language, add = true, activate = true)
        }.setNegativeButton(android.R.string.cancel, null).show()
        // AlertDialog checks the content for text editors, not its custom title.
        dialog.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    }

    private fun updateLanguage(language: KeyboardLanguage, add: Boolean, activate: Boolean = false) {
        val before = preferences.enabledLanguages(vietnameseAvailable)
        if (!add && before.size == 1) return
        val active = preferences.activeLanguage(before)
        val tags = before.map { it.tag }.toSet().let { if (add) it + language.tag else it - language.tag }
        val next = availableLanguages(tags, vietnameseAvailable || activate)
        preferences.edit().putStringSet(ENABLED_LANGUAGES, tags)
            .putString(ACTIVE_LANGUAGE, (if (activate) language else active.takeIf { it in next } ?: next.first()).tag)
            .apply()
        renderLanguages()
    }

    private fun showPackError(code: Int?) {
        downloadingVietnamese = false
        renderLanguages(when (code) {
            SplitInstallErrorCode.APP_NOT_OWNED, SplitInstallErrorCode.API_NOT_AVAILABLE,
            SplitInstallErrorCode.PLAY_STORE_NOT_FOUND, SplitInstallErrorCode.MODULE_UNAVAILABLE ->
                getString(R.string.pack_not_owned)
            SplitInstallErrorCode.NETWORK_ERROR -> getString(R.string.pack_network)
            SplitInstallErrorCode.INSUFFICIENT_STORAGE -> getString(R.string.pack_storage)
            else -> getString(R.string.pack_failed)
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

    private fun LinearLayout.section(title: String, action: View? = null, content: LinearLayout.() -> Unit) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cardColor)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            val heading = TextView(context).apply {
                text = title
                textSize = 18f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ink)
                setAccessibilityHeadingCompat()
            }
            if (action == null) addView(heading) else addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
                addView(action)
            })
            content()
        }
        addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun addHighlightPicker(panel: LinearLayout) = with(panel) {
        val saved = savedColors(preferences.getString(CUSTOM_COLORS, null))
        fun select(value: String) {
            preferences.edit().putString(HIGHLIGHT, value).apply()
            recreate()
        }
        fun editColor(old: Int?) {
            pickColor(old ?: palette.accent, old != null, palette.accentText) { color ->
                val updated = (listOfNotNull(color) + saved.filter { it != old }).distinct().take(5)
                val editor = preferences.edit().putString(CUSTOM_COLORS, updated.joinToString(",") { colorHex(it) })
                if (color != null) editor.putString(HIGHLIGHT, colorHex(color))
                else if (palette.custom == old) editor.remove(HIGHLIGHT)
                editor.apply()
                recreate()
            }
        }
        fun LinearLayout.swatch(rgb: Int, label: String, selected: Boolean, preset: Highlight? = null) {
            val dot = TextView(context).apply {
                contentDescription = label
                isSelected = selected
                gravity = Gravity.CENTER
                textSize = 21f
                setTextColor(contrastInk(rgb))
                text = if (selected) "✓" else ""
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(rgb)
                    setStroke(dp(1), if (dark) 0x44FFFFFF else 0x22000000)
                }
                setOnClickListener { if (!selected) select(preset?.name ?: colorHex(rgb)) }
                if (preset == null) setOnLongClickListener { editColor(rgb); true }
            }
            addView(android.widget.FrameLayout(context).apply {
                addView(dot, android.widget.FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
                setOnClickListener { dot.performClick() }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
        addView(TextView(context).apply {
            text = palette.custom?.let(::colorHex) ?: getString(palette.highlight.label)
            setTextColor(palette.accentText)
        })
        addView(LinearLayout(context).apply {
            for (color in Highlight.entries) {
                swatch(if (dark) color.bright else color.strong, getString(color.label),
                    palette.custom == null && palette.highlight == color, color)
            }
        })
        addView(actionButton(getString(R.string.add_color_button)).apply {
            setOnClickListener { editColor(null) }
        })
        if (saved.isNotEmpty()) {
            addView(LinearLayout(context).apply {
                weightSum = 5f
                for (rgb in saved) swatch(rgb, colorHex(rgb), palette.custom == rgb)
            })
            addView(TextView(context).apply { setText(R.string.edit_color_hint) })
        }
    }

    private fun addSizeControl(panel: LinearLayout) = with(panel) {
        addView(TextView(context).apply {
            text = getString(R.string.resize_help)
        })
        addView(preferenceSwitch(getString(R.string.split_landscape), SPLIT_LANDSCAPE))
        val sizeLabel = TextView(context).apply { setTextColor(ink) }
        fun showLevel(level: Int) {
            sizeLabel.text = getString(R.string.key_size_help, level, MAX_KEYCAP_SIZE)
        }
        val keycapSlider = android.widget.SeekBar(context).apply {
            id = View.generateViewId()
            min = MIN_KEYCAP_SIZE
            max = MAX_KEYCAP_SIZE
            progress = preferences.savedKeycapSize()
            keyProgressIncrement = 1
            tickMark = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
                setSize(dp(5), dp(5))
            }
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            minimumHeight = dp(48)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar, progress: Int, fromUser: Boolean) {
                    showLevel(progress)
                    if (fromUser) preferences.edit().putInt(KEYCAP_SIZE, progress).apply()
                }
                override fun onStartTrackingTouch(bar: android.widget.SeekBar) = Unit
                override fun onStopTrackingTouch(bar: android.widget.SeekBar) = Unit
            })
        }
        showLevel(keycapSlider.progress)
        sizeLabel.labelFor = keycapSlider.id
        addView(sizeLabel)
        addView(keycapSlider)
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
            val requested = getString(R.string.speech_requested, language)
            status.text = requested
            if (Build.VERSION.SDK_INT >= 34) {
                downloader.triggerModelDownload(request, mainExecutor, object : ModelDownloadListener {
                    private fun update(text: String) {
                        if (packDownloader === downloader) status.text = text
                    }

                    override fun onSuccess() = update(getString(R.string.speech_ready, language))
                    override fun onProgress(progress: Int) = update(getString(R.string.speech_progress, language, progress))
                    override fun onScheduled() = update(requested)
                    override fun onError(error: Int) = update(when (error) {
                        SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> requested
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> getString(R.string.speech_unsupported, language)
                        else -> getString(R.string.speech_download_failed, language)
                    })
                })
            } else {
                downloader.triggerModelDownload(request)
            }
        } catch (_: RuntimeException) {
            status.text = getString(R.string.speech_failed, language)
        }
    }

    private fun layoutPicker(language: KeyboardLanguage, title: String): View {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            setBackgroundResource(android.R.drawable.list_selector_background)
            setPadding(0, dp(10), 0, dp(10))
            if (!editingLanguages) setOnClickListener {
                startActivity(android.content.Intent(context, LayoutSettings::class.java).putExtra(ACTIVE_LANGUAGE, language.tag))
            }
        }
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = title
                setTextColor(ink)
                textSize = 16f
            })
            val layoutName = TextView(context).apply {
                val mode = preferences.layoutMode(language)
                text = if (mode == BY_LANGUAGE) language.defaultLayoutName else layoutTitle(mode)
                setTextColor(palette.accentText)
                textSize = 14f
            }
            addView(layoutName)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (editingLanguages) return row
        val layoutPreview = LayoutPreview(this, palette).apply { rows = preferences.letterRows(language) }
        row.addView(layoutPreview, dp(100), -2)
        row.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.tool_back)
            setColorFilter(palette.accentText)
            rotation = 180f
        }, dp(24), dp(24))
        return row
    }

    private fun preferenceSwitch(label: String, key: String, default: Boolean = false) = Switch(this).apply {
        text = label
        minHeight = dp(52)
        textSize = 16f
        setTextColor(ink)
        splitTrack = false
        switchMinWidth = dp(44)
        trackDrawable = GradientDrawable().apply {
            setColor(-1)
            setSize(dp(44), dp(24))
            cornerRadius = dp(12).toFloat()
        }
        thumbDrawable = object : InsetDrawable(GradientDrawable().apply {
            setColor(-1)
            setSize(dp(18), dp(18))
            shape = GradientDrawable.OVAL
        }, dp(3)) {
            // Keep the inset inside the thumb bounds rather than adding it to switch layout padding.
            override fun getPadding(padding: android.graphics.Rect): Boolean {
                padding.setEmpty()
                return false
            }
        }
        trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(palette.fill, if (dark) 0xFF414B55.toInt() else 0xFFD1D7DF.toInt()))
        thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(accent, 0xFF7A828E.toInt()))
        isChecked = preferences.getBoolean(key, default)
        setOnCheckedChangeListener { _, checked -> preferences.edit().putBoolean(key, checked).apply() }
    }
}
