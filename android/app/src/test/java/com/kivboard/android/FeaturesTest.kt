package com.kivboard.android

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FeaturesTest {
    @Test fun predictionUsesOnlyCompletedWordsInTheCurrentSentence() {
        assertEquals("mua điện thoại", predictionContext("mua điện thoại "))
        assertEquals("hai ba bốn năm sáu bảy", predictionContext("một hai ba bốn năm sáu bảy "))
        assertEquals("Xin chào", predictionContext("được rồi! Xin  chào  "))
        assertEquals("mai", predictionContext("hôm nay\nmai "))
        for (input in listOf(null, "", "xin", "xin. ", "xin\n", "xin! ", "123 ", "   "))
            assertEquals("", predictionContext(input))
    }

    @Test fun repeatedConfirmedChoicesAreLocalAndBounded() {
        val vi = Habits()
        val choices = listOf("chào", "lỗi", "hãy")
        vi.record("Xin", "phép")
        assertEquals(choices, vi.rank("xin", choices))
        vi.record("cho mình xin", "phép")
        assertEquals(listOf("phép", "chào", "lỗi"), Habits(vi.snapshot()).rank("xin", choices))
        assertFalse(vi.snapshot().contains("xin"))
        assertEquals(choices, vi.rank("hẹn", choices))
        val en = Habits()
        repeat(2) { en.record("good", "evening") }
        assertEquals("evening", en.rank("good", listOf("morning")).first())
        assertTrue(en.rank("xin", emptyList()).isEmpty())
        repeat(280) { vi.record("xin", "a".repeat(it / 20 + 1) + ('a' + it % 20)) }
        assertEquals(256, vi.snapshot().lines().size)
        assertEquals(choices, vi.rank("xin", choices))
        assertTrue(Habits("broken").snapshot().isEmpty())
    }

    @Test fun longerConfirmedContextBeatsFrequentPair() {
        val profile = Habits()
        repeat(5) { profile.record("đi", "học") }
        repeat(2) { profile.record("mai đi", "làm", "mai đi") }
        val saved = Habits(profile.snapshot())
        assertEquals("làm", saved.rank("ngày mai đi", emptyList()).first())
        assertEquals("học", saved.rank("đang đi", emptyList()).first())
        assertFalse(profile.snapshot().contains("mai"))
    }

    @Test fun searchUriSupportsOnlyComposition() {
        val uri = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        val search = EditorInfo.IME_ACTION_SEARCH
        assertEquals(EditorPolicy(true, false, true), editorPolicy(uri, search or EditorInfo.IME_FLAG_NO_EXTRACT_UI))
        assertFalse(editorPolicy(uri, EditorInfo.IME_ACTION_GO).compose)
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)) {
            assertFalse(editorPolicy(InputType.TYPE_CLASS_TEXT or variation, search).compose)
        }
        assertFalse(editorPolicy(InputType.TYPE_CLASS_NUMBER, search).compose)
        assertFalse(editorPolicy(InputType.TYPE_CLASS_TEXT, search or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).suggest)
    }

    @Test fun literalSpellingIsBoundedAndResetsOnEdit() {
        var raw = ""
        for (key in "test") raw = literalKeys(raw, raw.isEmpty(), key.code)
        assertEquals("test", raw)
        assertEquals("", literalKeys(raw, false, BACKSPACE))
        assertEquals("", literalKeys("", false, 'a'.code))
        assertEquals("", literalKeys("a".repeat(32), false, 'a'.code))
    }

    private val emoji by lazy { EmojiCatalog(File("src/main/assets/emoji.tsv").inputStream()) }

    @Test fun searchMatchesBothLanguagesWithoutSplittingSequences() {
        for (word in listOf("LẬP TRÌNH", "lap trinh", "developer")) {
            assertTrue(emoji.search(word, "Faces", emptyList()).any { it.glyph == "👩🏽‍💻" })
        }
        assertEquals("🐈", emoji.search("cat", "Faces", emptyList()).first().glyph)
        assertTrue(emoji.search("Việt Nam", "Faces", emptyList()).any { it.glyph == "🇻🇳" })
    }

    @Test fun categoriesOfferBaseEmojiAndSkinTonesSeparately() {
        val people = emoji.search("", "People", emptyList())
        val thumbsUp = people.single { it.glyph == "👍" }
        assertFalse(people.any { it.glyph == "👍🏽" })
        assertEquals(listOf("👍🏻", "👍🏼", "👍🏽", "👍🏾", "👍🏿"), emoji.variantsOf(thumbsUp).map { it.glyph })
        assertEquals(listOf("Faces", "People", "Nature", "Food", "Travel", "Activity", "Objects", "Symbols", "Flags", "Recent"),
            emoji.groups)
    }

    @Test fun recentsArePrivateBoundedAndUnique() {
        val old = emoji.search("", "Faces", emptyList()).take(16).map { it.glyph }
        assertEquals(old, rememberEmoji(old, "🔥", false))
        val recent = rememberEmoji(rememberEmoji(old, "🔥", true), "🔥", true)
        assertEquals(16, recent.size)
        assertEquals(1, recent.count { it == "🔥" })
        assertEquals(recent, emoji.search("", "Recent", recent).map { it.glyph })
    }

    @Test fun themesFollowSystemOnlyWhenRequested() {
        assertEquals(KeyboardTheme.LIGHT, resolveTheme(null, true))
        assertEquals(KeyboardTheme.LIGHT, resolveTheme("invalid", false))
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

    @Test fun enabledLanguagesSkipUnavailablePacksAndRespectRemoval() {
        assertEquals(listOf(KeyboardLanguage.EN, KeyboardLanguage.VI), availableLanguages(null, true))
        assertEquals(listOf(KeyboardLanguage.FR, KeyboardLanguage.DE), availableLanguages(setOf("fr", "vi", "de"), false))
        assertEquals(listOf(KeyboardLanguage.FR), availableLanguages(setOf("fr"), true))
        assertEquals(listOf(KeyboardLanguage.EN), availableLanguages(setOf("vi"), false))
    }

    @Test fun verticalCaretStaysInsideExplicitLines() {
        val text = "alpha\nx\n🙂earth"
        assertEquals(7, verticalCaret(text, 4, 1))
        assertEquals(13, verticalCaret(text, 4, 2))
        assertEquals(1, verticalCaret(text, 7, -1))
        assertNull(verticalCaret(text, 4, -1))
        assertNull(verticalCaret(text, 13, 1))
        assertNull(verticalCaret("single line", 6, 1))
        assertEquals(6, verticalCaret("🙂b\n🙂", 2, 1))
    }

    @Test fun keyboardHeightScalesFromStandardWithoutCrowdingShortScreens() {
        assertEquals(54, keyboardRowHeight(900, DEFAULT_KEYBOARD_HEIGHT))
        assertEquals(43, keyboardRowHeight(900, MIN_KEYBOARD_HEIGHT))
        assertEquals(68, keyboardRowHeight(900, MAX_KEYBOARD_HEIGHT))
        assertEquals(42, keyboardRowHeight(300, MAX_KEYBOARD_HEIGHT))
        assertEquals(43, keyboardRowHeight(900, 0))
    }
}
