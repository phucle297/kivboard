package com.kivboard.android

import java.io.InputStream
import java.text.Normalizer

internal const val EMOJI = -7
internal const val SAVE_RECENTS = "save_recent_emoji"
internal const val RECENTS = "recent_emoji"
internal const val RECENT = "Recent"

private val marks = Regex("\\p{M}+")
private fun fold(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    .replace(marks, "").replace('đ', 'd').trim()

internal data class Emoji(val glyph: String, val group: String, val label: String, val words: String, val parent: String) {
    val terms = fold(words)
}

internal class EmojiCatalog(input: InputStream) {
    private val all = input.bufferedReader().useLines { lines ->
        lines.map { line ->
            val (glyph, group, label, words, parent) = line.split('\t', limit = 5)
            Emoji(glyph, group, label, words, parent)
        }.toList()
    }
    private val byGlyph = all.associateBy { it.glyph }
    private val base = all.filter { it.parent == "-" }.groupBy { it.group }
    private val variants = all.filter { it.parent != "-" }.groupBy { it.parent }
    val groups = listOf(RECENT) + base.keys

    fun variantsOf(emoji: Emoji) = variants[if (emoji.parent == "-") emoji.glyph else emoji.parent].orEmpty()

    fun search(query: String, group: String, recent: List<String>): List<Emoji> {
        val term = fold(query)
        if (term.isEmpty()) return if (group == RECENT) recent.mapNotNull(byGlyph::get) else base[group].orEmpty()
        val matches = all.filter { term in it.terms }
        return matches.sortedBy { if (it.parent != "-") 2 else if (fold(it.label) == term) 0 else 1 }
    }
}

internal fun rememberEmoji(previous: List<String>, glyph: String, allowed: Boolean) =
    if (allowed) (listOf(glyph) + previous).distinct().take(20) else previous
