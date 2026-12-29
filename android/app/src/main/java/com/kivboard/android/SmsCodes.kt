package com.kivboard.android

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status

internal const val SMS_CODES = "sms_codes"

/**
 * Asks Google Play services to watch for one text message with a code. KivBoard holds no SMS permission:
 * it sees a message only after the user taps Allow on the system prompt for it.
 */
internal class SmsCodes(private val context: Context, private val visible: () -> Boolean) {
    private var startedAt = 0L
    private var prompt: Intent? = null
    private var promptAt = 0L
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
            val status = intent.parcelable(SmsRetriever.EXTRA_STATUS, Status::class.java) ?: return
            startedAt = 0L
            if (status.statusCode != CommonStatusCodes.SUCCESS) return
            prompt = intent.parcelable(SmsRetriever.EXTRA_CONSENT_INTENT, Intent::class.java)
            promptAt = System.currentTimeMillis()
            if (visible()) ask()
        }
    }

    init {
        // Only Play services can send this broadcast.
        androidx.core.content.ContextCompat.registerReceiver(context, receiver, IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION),
            SmsRetriever.SEND_PERMISSION, null, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
    }

    /** Called when the keyboard opens on a field that takes a code, or on one that usually leads to it. */
    fun watch() {
        if (prompt != null) return ask()
        val now = System.currentTimeMillis()
        // Each request lasts five minutes. Renew it, but not on every tap.
        if (now - startedAt in 0 until 60_000L) return
        startedAt = now
        // Fails quietly on phones without Play services.
        SmsRetriever.getClient(context).startSmsUserConsent(null).addOnFailureListener { startedAt = 0L }
    }

    private fun ask() {
        val consent = prompt ?: return
        prompt = null
        if (System.currentTimeMillis() - promptAt >= CODE_LIFETIME) return
        context.startActivity(Intent(context, SmsConsent::class.java).putExtra(Intent.EXTRA_INTENT, consent)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    fun stop() = context.unregisterReceiver(receiver)
}

@Suppress("DEPRECATION")
private fun <T> Intent.parcelable(name: String, type: Class<T>): T? =
    if (android.os.Build.VERSION.SDK_INT >= 34) getParcelableExtra(name, type)
    else getParcelableExtra<android.os.Parcelable>(name)?.let { if (type.isInstance(it)) type.cast(it) else null }

/** An invisible host: only an activity can receive the answer to the system prompt. */
class SmsConsent : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val consent = intent.parcelable(Intent.EXTRA_INTENT, Intent::class.java) ?: return finish()
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(consent, 1)
        } catch (_: android.content.ActivityNotFoundException) {
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val message = if (resultCode == RESULT_OK) data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE) else null
        message?.let { oneTimeCode(it, shared = true) }?.let { OneTimeCodes.offer(it, System.currentTimeMillis()) }
        finish()
    }
}
