package com.kivboard.android

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout

private const val COMMIT = -1
private const val BACKSPACE = -2
private const val ENTER = -3

class KivBoardIme : InputMethodService() {
    private var composing = ""
    private var canCompose = false
    private external fun edit(composing: String, key: Int): String?

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("kivboard_android")
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        composing = ""
        val type = attribute?.inputType ?: InputType.TYPE_NULL
        val variation = type and InputType.TYPE_MASK_VARIATION
        canCompose = (type and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
            (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0 &&
            variation in listOf(InputType.TYPE_TEXT_VARIATION_NORMAL,
                InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE)
    }

    override fun onFinishInput() {
        composing = ""
        canCompose = false
        super.onFinishInput()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        composing = ""
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            composing = ""
            currentInputConnection?.finishComposingText()
        }
    }

    override fun onCreateInputView(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        if (Build.VERSION.SDK_INT >= 30) {
            setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                view.setPadding(safe.left, 0, safe.right, safe.bottom)
                insets
            }
        }
        for (letters in listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")) {
            addView(LinearLayout(context).apply {
                for (letter in letters) addKey(letter.toString(), letter.code)
            })
        }
        addView(LinearLayout(context).apply {
            addKey("⌫", BACKSPACE, description = "Backspace")
            addKey("Space", ' '.code, weight = 3f)
            addKey("↵", ENTER, description = "Enter")
        })
    }

    private fun LinearLayout.addKey(label: String, key: Int, weight: Float = 1f, description: String? = null) {
        addView(Button(context).apply {
            text = label
            contentDescription = description
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener { type(key) }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight))
    }

    private fun type(key: Int) {
        val connection = currentInputConnection ?: run { composing = ""; return }
        if (key == BACKSPACE && composing.isEmpty()) {
            sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL)
            return
        }
        if (key == ENTER || key == ' '.code) {
            if (composing.isNotEmpty()) {
                val text = edit(composing, COMMIT) ?: return
                if (!connection.commitText(text, 1)) { composing = ""; return }
                composing = ""
            }
            if (key == ENTER) {
                if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_ENTER)
            } else {
                connection.commitText(" ", 1)
            }
            return
        }
        if (!canCompose) {
            connection.commitText(key.toChar().toString(), 1)
            return
        }
        val next = edit(composing, key) ?: return
        composing = if (connection.setComposingText(next, 1)) next else ""
        if (next.isEmpty()) connection.finishComposingText()
    }
}
