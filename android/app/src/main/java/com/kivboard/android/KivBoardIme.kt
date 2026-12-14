package com.kivboard.android

import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo

private const val COMMIT = -1
internal const val BACKSPACE = -2
internal const val ENTER = -3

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

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View = KeyboardView(this, ::type)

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
