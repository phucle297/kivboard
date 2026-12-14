package com.kivboard.android.m00

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout

class ProbeIme : InputMethodService() {
    private var composition: Pair<Int, String>? = null
    private var controls: LinearLayout? = null
    private external fun edit(composing: String, insert: String?): String?

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("kivboard_m00")
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        composition = null
        refreshControls()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        composition = null
        refreshControls()
    }

    override fun onFinishInput() {
        composition = null
        controls?.let { for (i in 0 until it.childCount) it.getChildAt(i).isEnabled = false }
        super.onFinishInput()
    }

    override fun onCreateInputView(): View = LinearLayout(this).also { row ->
        if (Build.VERSION.SDK_INT >= 35) {
            row.setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                view.setPadding(safe.left, 0, safe.right, safe.bottom)
                insets
            }
        }
        listOf("Compose", "Replace", "Commit").forEachIndexed { index, title ->
            row.addView(Button(this).apply {
                text = title
                setOnClickListener { send(index) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        controls = row
        refreshControls()
    }

    private fun refreshControls() {
        val allowed = allowsComposition(currentInputEditorInfo)
        controls?.let { row ->
            row.getChildAt(0).isEnabled = allowed && composition == null
            row.getChildAt(1).isEnabled = allowed && composition?.first == 0
            row.getChildAt(2).isEnabled = allowed && composition != null
        }
    }

    private fun send(action: Int) {
        if (!allowsComposition(currentInputEditorInfo)) return
        val connection = currentInputConnection ?: return
        val insert = when (action) {
            0 -> if (composition == null) "Tie\u0302\u0301ng" else return
            1 -> if (composition?.first == 0) " Việt 🚀" else return
            2 -> if (composition != null) null else return
            else -> return
        }
        val result = edit(composition?.second.orEmpty(), insert) ?: return
        val text = result.substring(1)
        when (result[0]) {
            'S' -> if (connection.setComposingText(text, 1)) composition = action to text
            'C' -> if (connection.commitText(text, 1)) composition = null
        }
        refreshControls()
    }

    private fun allowsComposition(editor: EditorInfo?): Boolean {
        val type = editor?.inputType ?: return false
        if ((type and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false
        return when (type and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> false
            else -> true
        }
    }
}
