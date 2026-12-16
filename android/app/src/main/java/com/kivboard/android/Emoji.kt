package com.kivboard.android

import java.text.Normalizer

internal const val EMOJI = -7
internal const val SAVE_RECENTS = "save_recent_emoji"
internal const val RECENTS = "recent_emoji"

private val marks = Regex("\\p{M}+")
private fun fold(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    .replace(marks, "").replace('đ', 'd').trim()

internal data class Emoji(val glyph: String, val group: String, val words: String) {
    val terms = fold(words)
}

internal val catalog = listOf(
    Emoji("😀", "Faces", "smile happy cười vui"),
    Emoji("😂", "Faces", "laugh tears cười khóc"),
    Emoji("😍", "Faces", "love heart yêu thích"),
    Emoji("😭", "Faces", "cry sad buồn khóc"),
    Emoji("😎", "Faces", "cool kính ngầu"),
    Emoji("😡", "Faces", "angry giận"),
    Emoji("😄", "Faces", "grin vui vẻ"),
    Emoji("🥰", "Faces", "affection thương"),
    Emoji("😊", "Faces", "blush ngại"),
    Emoji("🤔", "Faces", "thinking suy nghĩ"),
    Emoji("🙃", "Faces", "upside down lộn ngược"),
    Emoji("🙄", "Faces", "eye roll đảo mắt"),
    Emoji("😅", "Faces", "sweat smile nhẹ nhõm"),
    Emoji("🥺", "Faces", "pleading năn nỉ"),
    Emoji("🤩", "Faces", "star struck phấn khích"),
    Emoji("😴", "Faces", "sleep mệt ngủ"),
    Emoji("🤣", "Faces", "rolling laughing cười lăn"),
    Emoji("👩🏽‍💻", "People", "woman developer coder laptop nữ lập trình viên máy tính"),
    Emoji("👨‍💻", "People", "man developer coder laptop nam lập trình viên máy tính"),
    Emoji("👍", "People", "thumbs up like thích tốt"),
    Emoji("👏", "People", "clap vỗ tay"),
    Emoji("🙏", "People", "thanks pray cảm ơn"),
    Emoji("👋", "People", "hello wave chào"),
    Emoji("🐱", "Nature", "cat mèo"),
    Emoji("🐶", "Nature", "dog chó"),
    Emoji("🌸", "Nature", "flower hoa"),
    Emoji("🌞", "Nature", "sun nắng mặt trời"),
    Emoji("🌙", "Nature", "moon trăng"),
    Emoji("🌧️", "Nature", "rain mưa"),
    Emoji("❤️", "Symbols", "heart love trái tim yêu đỏ"),
    Emoji("🔥", "Symbols", "fire lửa"),
    Emoji("⭐", "Symbols", "star sao"),
    Emoji("🎉", "Symbols", "party celebrate chúc mừng"),
    Emoji("✅", "Symbols", "check đúng"),
    Emoji("🇻🇳", "Symbols", "flag vietnam việt nam cờ"),
)

internal fun searchEmoji(query: String, group: String, recent: List<String>): List<Emoji> {
    val term = fold(query)
    return when {
        term.isNotEmpty() -> catalog.filter { term in it.terms }
        group == "Recent" -> recent.mapNotNull { glyph -> catalog.find { it.glyph == glyph } }
        else -> catalog.filter { it.group == group }
    }
}

internal fun rememberEmoji(previous: List<String>, glyph: String, allowed: Boolean) =
    if (allowed) (listOf(glyph) + previous).distinct().take(16) else previous
