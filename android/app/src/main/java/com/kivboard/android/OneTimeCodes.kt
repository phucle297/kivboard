package com.kivboard.android

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

internal const val CODE_LIFETIME = 5 * 60 * 1000L

private val marks = Regex("\\p{Mn}+")
private val codeWord = Regex(
    """\b(?:otp|passcode|2fa|mfa|one[- ]time|verification|authentication""" +
        """|ma (?:otp|pin|xac (?:thuc|minh|nhan)|bao mat|dang nhap|kich hoat)""" +
        """|(?<!\b(?:promo|discount|coupon|voucher|gift|zip|postal|area|error|qr|country|source|referral|order|booking|tracking|status) )codes?)\b""",
)
private val codeNumber = Regex(
    """(?<![\w.,/+#$€£-])(?:[a-z]{1,3}-)?(\d{3}[- ]\d{3}|\d{4,8})""" +
        """(?![\w%/:-]|[.,]\d| \d{3}\b| ?(?:vnd|usd|eur|dong|d|k|minutes?|phut)\b)""",
)
private val accountBefore = Regex("""\b(?:ending(?: in| with)?|card|account|acct|tk|the|cuoi|hotline)[ :]*$""")
private val introduces = Regex("""(?:\bis|\bla|:)\s*$""")
private val introduced = Regex("""^\s+(?:is|la)\b""")

/** Finds the sign-in code in a message, or null when the message does not say it carries one. */
internal fun oneTimeCode(message: String, shared: Boolean = false): String? {
    val text = java.text.Normalizer.normalize(message.take(2000), java.text.Normalizer.Form.NFD)
        .replace(marks, "").lowercase().replace('đ', 'd')
    val words = codeWord.findAll(text).map { it.range }.toList()
    // The user already agreed to share this message because it holds a code.
    if (words.isEmpty()) return if (shared) codeNumber.find(text)?.groupValues?.get(1)?.filter { it.isDigit() } else null
    return codeNumber.findAll(text).mapNotNull { match ->
        val before = text.substring(0, match.range.first)
        if (accountBefore.containsMatchIn(before.takeLast(24))) return@mapNotNull null
        val gap = words.minOf { maxOf(match.range.first - it.last, it.first - match.range.last) }
        if (gap > 80) return@mapNotNull null
        val stated = introduces.containsMatchIn(before.takeLast(8)) ||
            introduced.containsMatchIn(text.substring(match.range.last + 1).take(8))
        match.groupValues[1].filter { it.isDigit() } to if (stated) gap - 100 else gap
    }.minByOrNull { it.second }?.first
}

/** The newest code, held in memory only. Everything here runs on the main thread. */
internal object OneTimeCodes {
    private var code = ""
    private var postedAt = 0L
    private var used = ""
    private var usedAt = 0L
    var onChange: (() -> Unit)? = null

    fun offer(value: String, time: Long) {
        // Apps often repost a notification that was already used.
        if (time < postedAt || value == used && time - usedAt < CODE_LIFETIME) return
        code = value
        postedAt = time
        onChange?.invoke()
    }

    fun current(now: Long): String? {
        if (now - postedAt !in 0 until CODE_LIFETIME) code = ""
        return code.ifEmpty { null }
    }

    fun expiresIn(now: Long) = postedAt + CODE_LIFETIME - now

    fun markUsed(now: Long) {
        used = code
        usedAt = now
        code = ""
    }

    fun clear() {
        code = ""
        used = ""
        postedAt = 0L
        onChange?.invoke()
    }
}

/** Runs only after the user grants notification access in Android settings. */
class CodeListener : NotificationListenerService() {
    override fun onListenerConnected() {
        // The system can drop the connection between these two calls.
        val active = try { activeNotifications } catch (_: SecurityException) { null }
        active?.sortedBy { it.postTime }?.forEach(::read)
    }

    override fun onNotificationPosted(notification: StatusBarNotification) = read(notification)

    override fun onListenerDisconnected() = OneTimeCodes.clear()

    private fun read(posted: StatusBarNotification) {
        if (posted.packageName == packageName || posted.isOngoing ||
            System.currentTimeMillis() - posted.postTime >= CODE_LIFETIME) return
        // Google Play forbids deriving text message data this way. SmsCodes.kt asks the user for each message instead.
        if (posted.packageName == Telephony.Sms.getDefaultSmsPackage(this)) return
        val extras = posted.notification.extras ?: return
        val parts = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT)
            .mapNotNull { extras.getCharSequence(it)?.toString() }
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty()
        val code = oneTimeCode((parts + lines).distinct().joinToString("\n")) ?: return
        OneTimeCodes.offer(code, posted.postTime)
    }
}
