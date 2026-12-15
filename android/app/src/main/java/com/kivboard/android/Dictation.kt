package com.kivboard.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

internal const val VOICE = -5

internal fun Context.hasDictation() = Build.VERSION.SDK_INT >= 31 &&
    SpeechRecognizer.isOnDeviceRecognitionAvailable(this)

internal fun Context.hasMicPermission() =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

internal fun dictationRequest(telex: Boolean) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (telex) "vi-VN" else "en-US")
    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
}

// All calls and callbacks run on the IME main thread. A cancelled listener
// must never insert a late result into the next field.
internal class Dictation(
    private val context: Context,
    private val listening: (Boolean) -> Unit,
    private val message: (String) -> Unit,
) {
    private var active: SpeechRecognizer? = null

    fun cancel() {
        val previous = active ?: return
        active = null
        listening(false)
        try {
            previous.cancel()
        } finally {
            previous.destroy()
        }
    }

    fun toggle(telex: Boolean, insert: (String) -> Unit) {
        if (active != null) return cancel()
        if (Build.VERSION.SDK_INT < 31 || !context.hasDictation()) {
            return message("On-device recognition unavailable")
        }
        if (!context.hasMicPermission()) return message("Enable microphone in KivBoard settings")
        try {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            active = recognizer
            listening(true)
            recognizer.setRecognitionListener(object : RecognitionListener {
                private fun finish(text: String?, failure: String = "No speech result") {
                    if (active !== recognizer) return
                    active = null
                    listening(false)
                    recognizer.destroy()
                    if (text.isNullOrBlank()) message(failure)
                    else insert(text)
                }

                override fun onResults(results: Bundle?) =
                    finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
                override fun onError(error: Int) = finish(null, when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> if (Build.VERSION.SDK_INT >= 33) {
                        "Connect to the internet and download the speech pack in KivBoard settings"
                    } else {
                        "Download the offline speech pack in Android voice settings"
                    }
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "This device does not support offline recognition for this language"
                    else -> "No speech result"
                })
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(dictationRequest(telex))
        } catch (_: RuntimeException) {
            cancel()
            message("Cannot start on-device recognition")
        }
    }
}
