package com.kivboard.android

import android.content.SharedPreferences
import java.security.MessageDigest

// Each entry holds a digest of the previous word and a confirmed dictionary
// suggestion. No sentence, editor identifier or cursor history is persisted.
internal class Habits(saved: String = "") {
    private val counts = linkedMapOf<String, Int>()
    var dirty = false
        private set

    init {
        saved.lineSequence().take(128).forEach { line ->
            val count = line.substringAfterLast(' ').toIntOrNull() ?: return@forEach
            val key = line.substringBeforeLast(' ')
            if (count in 1..15 && key.indexOf(' ') == 32 && valid(key.substringAfter(' ')))
                counts[key] = count
        }
    }

    private fun valid(word: String) = word.length in 1..24 && word.all { it.isLetter() }

    private fun prefix(context: String): String? {
        val word = context.substringAfterLast(' ').lowercase()
        if (!valid(word)) return null
        val bytes = MessageDigest.getInstance("SHA-256").digest(word.toByteArray())
        val digits = "0123456789abcdef"
        return buildString(33) {
            for (i in 0 until 16) {
                val b = bytes[i].toInt()
                append(digits[(b ushr 4) and 15])
                append(digits[b and 15])
            }
            append(' ')
        }
    }

    fun record(context: String, knownWord: String) {
        val word = knownWord.lowercase()
        if (!valid(word)) return
        val key = (prefix(context) ?: return) + word
        counts[key] = ((counts.remove(key) ?: 0) + 1).coerceAtMost(15)
        if (counts.size > 128) counts.remove(counts.keys.first())
        dirty = true
    }

    fun rank(context: String, options: List<String>): List<String> {
        if (counts.isEmpty()) return options
        val start = prefix(context) ?: return options
        var best = 1
        var favorite: String? = null
        for ((key, count) in counts) {
            if (count >= best && count >= 2 && key.startsWith(start)) {
                best = count
                favorite = key.substringAfter(' ')
            }
        }
        val word = favorite ?: return options
        return (listOf(word) + options.filterNot { it.equals(word, true) }).take(3)
    }

    fun snapshot(): String = counts.entries.joinToString("\n") { "${it.key} ${it.value}" }
    fun markSaved() { dirty = false }
}

internal fun SharedPreferences.Editor.clearTypingHistory(): SharedPreferences.Editor =
    remove("learned_vi").remove("learned_en").remove("habits_vi").remove("habits_en")
        .putLong("history_reset", System.nanoTime())
