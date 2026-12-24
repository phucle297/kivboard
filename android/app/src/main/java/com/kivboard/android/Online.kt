package com.kivboard.android

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

// Each online feature has its own switch. All are off until the user turns them on.
internal const val ONLINE_GIF = "online_gif"
internal const val ONLINE_TRANSLATE = "online_translate"
internal const val ONLINE_AI = "online_ai"
internal const val PASTE_SUGGESTION = "paste_suggestion"
internal const val AI_SERVICE = "ai_service"
internal const val GEMINI_KEY = "gemini_key"
internal const val CLAUDE_KEY = "claude_key"
internal const val KLIPY_KEY = "klipy_key"

internal class HttpFailure(val status: Int, val body: String) : IOException("HTTP $status")

private const val MAX_RESPONSE = 8 * 1024 * 1024

/** The only place KivBoard opens a connection. HTTPS only, no cookies and no redirects to other hosts. */
internal fun httpsRequest(
    url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, readTimeoutMs: Int = 20_000,
): ByteArray {
    val connection = URL(url).openConnection() as? HttpsURLConnection ?: throw IOException("HTTPS required")
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10_000
        connection.readTimeout = readTimeoutMs
        connection.useCaches = false
        // The default agent includes the phone model and Android build.
        connection.setRequestProperty("User-Agent", "KivBoard")
        for ((name, value) in headers) connection.setRequestProperty(name, value)
        if (body != null) {
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
        }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val bytes = stream?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > MAX_RESPONSE) throw IOException("Response too large")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: ByteArray(0)
        if (status !in 200..299) throw HttpFailure(status, String(bytes))
        return bytes
    } finally {
        connection.disconnect()
    }
}

/** Encrypts API keys with a key that never leaves the Android Keystore. */
internal class SecretStore(private val preferences: SharedPreferences) {
    private fun masterKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun has(name: String) = preferences.contains(name)

    /** Returns false if this device cannot store the value safely. It is never saved in plain text. */
    fun put(name: String, value: String): Boolean {
        if (value.isEmpty()) {
            preferences.edit().remove(name).apply()
            return true
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, masterKey()) }
            val sealed = cipher.iv + cipher.doFinal(value.toByteArray())
            preferences.edit().putString(name, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
            true
        } catch (_: GeneralSecurityException) {
            false
        }
    }

    fun get(name: String): String? {
        val saved = preferences.getString(name, null) ?: return null
        return try {
            val sealed = Base64.decode(saved, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, sealed, 0, IV_LENGTH))
            String(cipher.doFinal(sealed, IV_LENGTH, sealed.size - IV_LENGTH))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        const val ALIAS = "kivboard_api_keys"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}

internal fun Context.typingPreferences(): SharedPreferences = getSharedPreferences("typing", Context.MODE_PRIVATE)
