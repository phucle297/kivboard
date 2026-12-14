package com.kivboard.android

import org.junit.Assert.*
import org.junit.Test

class FeaturesTest {
    @Test fun pasteAcceptsOnlyBoundedNonSensitiveText() {
        assertNull(plainClip(null, false))
        assertNull(plainClip("", false))
        assertNull(plainClip("secret", true))
        assertNull(plainClip("x".repeat(32769), false))
        assertEquals(" Việt\n👩🏽‍💻", plainClip(StringBuilder(" Việt\n👩🏽‍💻"), false))
    }

    @Test fun searchMatchesBothLanguagesWithoutSplittingSequences() {
        for (word in listOf("LẬP TRÌNH", "lap trinh", "developer")) {
            assertEquals("👩🏽‍💻", searchEmoji(word, "Faces", emptyList()).first().glyph)
        }
        assertEquals("✅", searchEmoji("dung", "Faces", emptyList()).single().glyph)
        assertTrue(searchEmoji("", "Nature", emptyList()).all { it.group == "Nature" })
    }

    @Test fun recentsArePrivateBoundedAndUnique() {
        val old = catalog.take(16).map { it.glyph }
        assertEquals(old, rememberEmoji(old, "🔥", false))
        val recent = rememberEmoji(rememberEmoji(old, "🔥", true), "🔥", true)
        assertEquals(16, recent.size)
        assertEquals(1, recent.count { it == "🔥" })
        assertEquals("🔥", searchEmoji("", "Recent", recent).first().glyph)
    }

    @Test fun themesFollowSystemOnlyWhenRequested() {
        assertEquals(KeyboardTheme.DARK, resolveTheme(null, false))
        assertEquals(KeyboardTheme.DARK, resolveTheme("invalid", false))
        assertEquals(KeyboardTheme.DARK, resolveTheme("dark", false))
        assertEquals(KeyboardTheme.LIGHT, resolveTheme("light", true))
        assertEquals(KeyboardTheme.DARK, resolveTheme("system", true))
        assertEquals(KeyboardTheme.LIGHT, resolveTheme("system", false))
    }

    @Test fun layoutSettingsRejectCorruptionAndRestoreQwerty() {
        assertEquals(qwertyRows, parseLetterRows(null) ?: qwertyRows)
        val saved = "qwertyuiop\nasdfghjkl\nzxcvbnm"
        assertEquals(qwertyRows, parseLetterRows(saved))
        assertNull(parseLetterRows(saved.replace('a', 'q')))
        assertNull(parseLetterRows(saved.replace("\n", "")))
    }
}
