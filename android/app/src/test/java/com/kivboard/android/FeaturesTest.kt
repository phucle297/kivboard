package com.kivboard.android

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FeaturesTest {
    @Test fun portraitLetterFacesFollowTheSafariReference() {
        val reference = PortraitKeys(738, "phone")
        assertEquals(62, reference.letterWidth)
        assertEquals(77, reference.rowHeight(100) - reference.gapY)
        assertEquals(96, reference.rowHeight(100))
        assertEquals(6, reference.sidePadding)
        assertEquals(13f, reference.cornerRadius, 0.5f)
        val weights = reference.spaceRowWeights
        assertEquals(738 - 2 * reference.sidePadding, weights.sum())
        assertEquals(listOf(91, 91, 342, 76, 126), weights)
    }

    @Test fun periodIsWiderThanALetterWithoutMovingReturn() {
        val keys = PortraitKeys(1440, "PKU110")
        val weights = keys.spaceRowWeights
        val usable = 1440 - 2 * keys.sidePadding
        // Layout.fit rounds each shared boundary down once.
        fun edge(count: Int) = keys.sidePadding + usable * weights.take(count).sum() / weights.sum()
        assertTrue(edge(4) - edge(3) < edge(2) - edge(1))
        assertTrue(edge(4) - edge(3) > keys.letterWidth + keys.gapX)
        assertTrue(edge(3) - edge(2) > 3 * (edge(4) - edge(3)))
        assertEquals(1178, edge(4))
    }

    @Test fun portraitUtilitiesKeepTheirCentresAndBothSymbolLayoutsOfferComma() {
        val keys = PortraitKeys(738, "phone")
        for (hide in listOf(false, true)) {
            val weights = keys.utilityWeights(hide)
            assertEquals(if (hide) 4 else 3, weights.size)
            assertEquals(726, weights.sum())
            assertEquals(73, keys.sidePadding + weights.first() / 2)
            assertEquals(665, 738 - keys.sidePadding - weights.last() / 2)
        }
        for (numberRow in listOf(false, true)) {
            val page = primarySymbols(numberRow, includeComma = true)
            assertEquals(26, page.toSet().size)
            assertEquals(1, page.count { it == ',' })
            assertEquals(primarySymbols(numberRow), page.replace(',', '='))
        }
    }

    @Test fun pku110ScalesByPhysicalPanelWidthAtEachRenderingResolution() {
        val native = PortraitKeys(1440, "PKU110")
        assertEquals(120, native.letterWidth)
        assertEquals(150, native.rowHeight(DEFAULT_KEYBOARD_HEIGHT) - native.gapY)
        assertEquals(186, native.rowHeight(100))
        assertEquals(17, native.sidePadding)
        assertEquals(162, native.shiftWidth)
        assertEquals(25.5f, native.cornerRadius, 0.01f)
        assertEquals(PortraitKeys.IconSize(78, 72, 1), native.shiftIcon)
        assertEquals(PortraitKeys.IconSize(75, 84, 1), native.deleteIcon)
        assertEquals(PortraitKeys.IconSize(72, 73, -2), native.emojiIcon)
        assertEquals(PortraitKeys.IconSize(103, 102, 28), native.globeIcon)
        assertEquals(PortraitKeys.IconSize(102, 105, 26), native.voiceIcon)
        for (width in listOf(720, 1080, 1264, 1440)) {
            val keys = PortraitKeys(width, "pku110")
            val pixelsPerReferencePixel = (width / 1440.0) * 510 / 460
            assertEquals(108 * pixelsPerReferencePixel, keys.letterWidth.toDouble(), 0.5)
            assertEquals(135 * pixelsPerReferencePixel, (keys.rowHeight(100) - keys.gapY).toDouble(), 0.5)
            assertEquals(1269 * pixelsPerReferencePixel, (width - 2 * keys.sidePadding).toDouble(), 1.0)
            assertTrue(keys.rowHeight(80) < keys.rowHeight(100))
            assertTrue(keys.rowHeight(100) < keys.rowHeight(125))
        }
    }

    @Test fun touchProfilesIsolatePosturesAndOnlySaveAggregates() {
        val keys = (0..2).map { touchProfileKey(false, false, it) } +
            listOf(touchProfileKey(true, false, 0), touchProfileKey(true, true, 0))
        assertEquals(5, keys.distinct().size)
        val profile = TouchProfile(null)
        profile.state[0] = 5f
        assertNull(profile.checkpoint())
        profile.state[0] = 10f
        profile.state[1] = -0.1234f
        profile.state[2] = 1f
        profile.state[3] = 0.2f
        val restored = TouchProfile(profile.checkpoint())
        assertEquals(-0.123f, restored.state[1], 0.00001f)
        assertEquals(0f, restored.state[3], 0f)
        assertTrue(TouchProfile("bad").state.all { it == 0f })
    }

    @Test fun touchProfilesFollowLayoutAndProtectThePeriodCentre() {
        val profiles = letterPresets.values.map { touchProfileKey(false, false, 0, it) }
        assertEquals(profiles.size, profiles.toSet().size)
        val p = TouchProfile(null)
        assertEquals(16, p.state.size)
        p.state[5] = .2f
        assertEquals(0f, p.spaceExtension(100), 0f)
        p.state[4] = 12f
        assertEquals(12f, p.spaceExtension(100), .01f)
        p.state[5] = -.2f
        assertEquals(0f, p.spaceExtension(100), 0f)
    }

    @Test fun onlyImmediateDeleteDiscardsTheLastTouch() {
        val profile = TouchProfile(null)
        profile.beforeTap(100)
        profile.state[0] = 1f
        profile.interrupt(true, 200)
        assertEquals(0f, profile.state[0], 0f)
        profile.beforeTap(300)
        profile.state[0] = 1f
        profile.interrupt(true, 2000)
        assertEquals(1f, profile.state[0], 0f)
        profile.beforeTap(3000)
        profile.state[0] = 2f
        profile.interrupt()
        profile.interrupt(true, 3100)
        assertEquals(2f, profile.state[0], 0f)
    }

    @Test fun backspaceAfterSpaceReopensUnchangedVietnameseWords() {
        assertEquals(SpaceUndo("mon", "mon", "mon"), spaceUndo("mon", "mon", "mon", true))
        assertEquals(SpaceUndo("món", "món", "mons"), spaceUndo("món", "món", "mons", true))
        assertNull(spaceUndo("mon", "mon", "mon", false))
        assertEquals(SpaceUndo("brb", "Hello", "brb"), spaceUndo("brb", "Hello", "brb", false))
    }

    @Test fun toneCanResumeOnlyAfterErasingTheNextWord() {
        val space = spaceUndo("do", "do", "do", true)!!
        assertFalse(space.resumesOn('f'.code))
        val typed = space.afterEdit("q", 'q'.code)!!
        assertFalse(typed.resumesOn('f'.code))
        val erased = typed.afterEdit("", BACKSPACE)!!
        assertTrue(erased.resumesOn('f'.code))
        assertFalse(erased.resumesOn('b'.code))
        assertNull(SpaceUndo("brb", "Hello", "brb").afterEdit("q", 'q'.code))
    }

    @Test fun pinnedClipsSurviveExpiryAndCopiesDoNotUnpinThem() {
        val now = CLIP_LIFETIME * 2
        val pinned = Clip("favorite", 1, true)
        val clips = listOf(Clip("favorite", now), Clip("new", now), pinned, Clip("expired", 1))
        assertEquals(listOf(pinned, Clip("new", now)), recentClips(clips, now))
        assertEquals(pinned, recentClips((1..25).map { Clip(it.toString(), now) } + pinned, now).first())
    }

    @Test fun shortcutDefinitionsValidateKeysAndKeepPunctuation() {
        assertEquals(mapOf("dc" to "địa chỉ", "url" to "a=b"), shortcuts("DC=địa chỉ\nurl=a=b"))
        assertEquals(emptyMap<String, String>(), shortcuts(""))
        for (invalid in listOf("foo", "a=", "=b", "two words=x", "ab=x\nAB=y", "z=" + "a".repeat(257))) {
            assertNull(shortcuts(invalid))
        }
    }

    @Test fun toolbarPreservesChosenOrderAndRestoresMissingActions() {
        assertEquals(Tool.entries, toolbarOrder(null))
        val order = toolbarOrder("MIC,CLIPBOARD,BAD,MIC")
        assertEquals(listOf(Tool.MIC, Tool.CLIPBOARD), order.take(2))
        assertEquals(Tool.entries.toSet(), order.toSet())
        assertEquals(Tool.entries.size, order.size)
    }

    @Test fun keyboardColorsDoNotRecolorTheToolbarOrDarkMode() {
        val light = KeyboardTheme(false)
        assertEquals("#E1E2E8", colorHex(light.surface))
        assertEquals("#F6F6F8", colorHex(light.action))
        assertEquals("#FFFFFF", colorHex(light.modifier))
        assertEquals(listOf("#D5D8DD", "#DFE2E7", "#E0E3E8"), light.keyBackgroundColors().map(::colorHex))
        assertEquals("#BEC2C5", colorHex(light.doneFill))
        assertNotEquals(contrastInk(light.doneFill), contrastInk(light.doneInk))
        val dark = KeyboardTheme(true)
        assertTrue(dark.keyBackgroundColors().all { it == dark.surface })
        assertEquals(dark.action, dark.modifier)
        assertEquals(dark.fill, dark.doneFill)
        assertEquals(dark.ink, dark.doneInk)
    }

    @Test fun doneUsesAnArrowAndOtherEditorActionsKeepTheirIconsOrLabels() {
        assertEquals(R.drawable.key_done, editorActionIcon(EditorInfo.IME_ACTION_DONE))
        assertEquals(R.drawable.key_search, editorActionIcon(EditorInfo.IME_ACTION_SEARCH))
        assertEquals(R.drawable.key_enter, editorActionIcon(EditorInfo.IME_ACTION_NONE))
        assertEquals(R.drawable.key_enter, editorActionIcon(EditorInfo.IME_ACTION_UNSPECIFIED))
        for (action in listOf(EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_PREVIOUS)) {
            assertNull(editorActionIcon(action))
        }
    }

    @Test fun customHighlightsRoundTripAndKeepTheMostRecentFive() {
        val rgb = 0xFFFFCE25.toInt()
        assertEquals(rgb, parseHex(" #ffce25 "))
        assertEquals("#FFCE25", colorHex(rgb))
        assertEquals(rgb, resolveTheme("light", false, "YELLOW").accent)
        assertEquals(rgb, resolveTheme("dark", false, "#FFCE25").accent)
        assertEquals(listOf(rgb, -1, -16777216, -16777215, -16777214),
            savedColors("FFCE25,#ffce25,bad,FFFFFF,000000,000001,000002,000003"))
        for (invalid in listOf(null, "#FFF", "invalid", "FFCCGG", "FFFFFFFF", "-12345")) {
            assertNull(parseHex(invalid))
            assertEquals(Highlight.BLUE.strong, resolveTheme(null, false, invalid).accent)
        }
    }

    @Test fun checkMarksContrastWithYellowAndCustomColors() {
        assertEquals(-16777216, contrastInk(Highlight.YELLOW.strong))
        assertEquals(-16777216, contrastInk(-1))
        assertEquals(-1, contrastInk(-16777216))
        for (dark in listOf(true, false)) {
            for (color in listOf("#000000", "#FFFFFF", "#FFCE25", "#0066FF")) {
                val theme = resolveTheme("system", dark, color)
                assertEquals(contrastInk(theme.letter), contrastInk(theme.fill))
            }
        }
    }

    @Test fun highlightDefaultsToBlueAndFollowsTheSelectedTheme() {
        assertEquals(Highlight.BLUE, resolveTheme(null, false).highlight)
        assertEquals(Highlight.BLUE, resolveTheme("dark", false, "unknown").highlight)
        for (color in Highlight.entries) {
            assertEquals(color.strong, resolveTheme("light", true, color.name).accent)
            assertEquals(color.bright, resolveTheme("system", true, color.name).accent)
        }
    }

    @Test fun clipboardKeepsOnlyRecentDistinctTextNewestFirst() {
        val now = CLIP_LIFETIME * 2
        val entries = listOf(Clip("   ", now), Clip("old", now - CLIP_LIFETIME),
            Clip("x".repeat(4097), now), Clip("future", now + 1),
            Clip("a", now), Clip("b", now - 1), Clip("a", now - 2))
        assertEquals(listOf(Clip("a", now), Clip("b", now - 1)), recentClips(entries, now))
        val many = (1..25).map { Clip(it.toString(), now - it) }
        assertEquals(many.take(20), recentClips(many, now))
    }

    @Test fun passwordsAllowPasteWithoutRecordingClipboard() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(canRecordClipboard(text, 0))
        assertTrue(canRecordClipboard(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 0))
        assertFalse(canRecordClipboard(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(canRecordClipboard(InputType.TYPE_CLASS_NUMBER, 0))
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)) {
            assertTrue(canPaste(text or variation))
            assertFalse(canRecordClipboard(text or variation, 0))
        }
    }

    @Test fun numberPadSymbolsCoverSignsAndDecimalsOnce() {
        val symbols = NUMBER_PAD_SYMBOLS.joinToString("")
        // Each button is found by its character, so a page can't hold it twice.
        assertEquals(symbols.length, symbols.toSet().size)
        assertTrue("#+-*/.".all { it in symbols })
        assertFalse('!' in symbols)
    }

    @Test fun numberPadFollowsNumericAndPhoneClasses() {
        val number = InputType.TYPE_CLASS_NUMBER
        val signed = InputType.TYPE_NUMBER_FLAG_SIGNED
        val decimal = InputType.TYPE_NUMBER_FLAG_DECIMAL
        assertEquals(NumberPad(phone = false), numberPadFor(number))
        assertEquals(NumberPad(phone = false), numberPadFor(number or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(NumberPad(phone = false), numberPadFor(number or signed))
        assertEquals(NumberPad(phone = false), numberPadFor(number or decimal))
        assertEquals(NumberPad(phone = false), numberPadFor(number or signed or decimal))
        assertNull(numberPadFor(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS))
        assertEquals(NumberPad(phone = true), numberPadFor(InputType.TYPE_CLASS_PHONE))
        assertFalse(editorPolicy(InputType.TYPE_CLASS_PHONE, EditorInfo.IME_ACTION_SEARCH).compose)
        assertNull(numberPadFor(InputType.TYPE_CLASS_DATETIME))
        assertNull(numberPadFor(InputType.TYPE_NULL))
    }

    @Test fun capsLockSurvivesLettersAndSentenceBoundariesUntilOneTap() {
        for (initial in listOf(true, false)) {
            val shift = ShiftState(300)
            shift.setAutomatic(initial)
            shift.tap(500)
            assertEquals(!initial, shift.shifted)
            shift.tap(700)
            assertTrue(shift.locked)
            repeat(3) {
                shift.consume()
                shift.setAutomatic(it == 1)
                assertTrue(shift.shifted)
            }
            shift.tap(800)
            assertFalse(shift.locked)
            assertFalse(shift.shifted)
        }
    }

    @Test fun singleShiftExpiresAndOnlyConsecutiveQuickTapsLock() {
        val shift = ShiftState(300)
        shift.tap(100)
        shift.consume()
        assertFalse(shift.shifted)
        shift.tap(200)
        assertTrue(shift.singleShift)
        shift.tap(501)
        assertFalse(shift.locked)
        shift.interruptDoubleTap()
        shift.tap(600)
        assertFalse(shift.locked)
        shift.tap(700)
        assertTrue(shift.locked)
        shift.reset()
        assertFalse(shift.shifted)
        assertFalse(shift.locked)
    }

    @Test fun optionalNumbersLeaveAllLetterSlotsAvailableForSymbols() {
        assertEquals("1234567890", DIGITS)
        assertEquals(DIGITS, primarySymbols(false).take(10))
        assertEquals(26, primarySymbols(false).length)
        assertEquals(26, primarySymbols(true).length)
        assertFalse(primarySymbols(true).any { it.isDigit() })
        assertEquals(26, primarySymbols(true).toSet().size)
        assertTrue(primarySymbols(false).drop(10).all { it in primarySymbols(true) })
    }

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

    @Test fun urlAndSearchUriSupportCompositionWithoutSuggestions() {
        val uri = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        val search = EditorInfo.IME_ACTION_SEARCH
        assertEquals(EditorPolicy(true, false, true), editorPolicy(uri, search or EditorInfo.IME_FLAG_NO_EXTRACT_UI))
        assertEquals(EditorPolicy(true, false, true), editorPolicy(uri, EditorInfo.IME_ACTION_GO))
        assertEquals(EditorPolicy(true, false, true), editorPolicy(uri, EditorInfo.IME_ACTION_NONE))
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)) {
            assertFalse(editorPolicy(InputType.TYPE_CLASS_TEXT or variation, search).compose)
        }
        assertFalse(editorPolicy(InputType.TYPE_CLASS_NUMBER, search).compose)
        assertFalse(editorPolicy(InputType.TYPE_CLASS_TEXT, search or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).suggest)
    }

    @Test fun liveQueriesWithoutSearchActionStillSupportTelex() {
        val query = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        assertEquals(EditorPolicy(true, false, true), editorPolicy(query, EditorInfo.IME_ACTION_DONE))
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)) {
            assertEquals(EditorPolicy(false, false, false), editorPolicy(query or variation, EditorInfo.IME_ACTION_SEARCH))
        }
    }

    @Test fun searchRestartsKeepTheWordOnlyUntilSelectionOrTextChanges() {
        assertTrue(keepSearchWord(3, 3, null))
        assertTrue(keepSearchWord(3, 3, true))
        assertFalse(keepSearchWord(3, 3, false))
        assertFalse(keepSearchWord(1, 3, null))
        assertFalse(keepSearchWord(1, 3, true))
    }

    @Test fun directEditsRequireTheExactWordBeforeACollapsedCursor() {
        val query = "áo tiếng việt"
        assertTrue(matchesWordBeforeCursor(query, 8, 8, "tiếng"))
        assertFalse(matchesWordBeforeCursor(query, 8, 9, "tiếng"))
        assertFalse(matchesWordBeforeCursor(query, 7, 7, "tiếng"))
        assertFalse(matchesWordBeforeCursor(query, 8, 8, "tiêng"))
        assertFalse(matchesWordBeforeCursor(query, -1, -1, "tiếng"))
        assertFalse(matchesWordBeforeCursor(query, 30, 30, "tiếng"))
    }

    @Test fun literalSpellingIsBoundedAndResetsOnEdit() {
        var raw = ""
        for (key in "test") raw = literalKeys(raw, raw, key.code)
        assertEquals("test", raw)
        assertEquals("tes", literalKeys(raw, "test", BACKSPACE))
        assertEquals("", literalKeys(raw, "tét", BACKSPACE))
        assertEquals("", literalKeys("", "tét", 'a'.code))
        assertEquals("", literalKeys("a".repeat(32), "â", 'a'.code))
    }

    @Test fun backspacePreservesTheOriginOfIdenticalTelexLetters() {
        val spellings = mapOf("w" to "ư", "uw" to "ư", "how" to "hơ")
        assertEquals("w", telexPrefix("wa", "ư", spellings::get))
        assertEquals("uw", telexPrefix("uwa", "ư", spellings::get))
        // Deleting the escaped w from "how" leaves "ho", not "hơ".
        assertEquals("", telexPrefix("howw", "ho", spellings::get))
        assertEquals("", telexPrefix("uw", "", spellings::get))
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
        assertEquals(listOf("Recent", "Faces", "People", "Nature", "Food", "Travel", "Activity", "Objects", "Symbols", "Flags"),
            emoji.groups)
    }

    @Test fun emojiColumnsStartEachSectionAfresh() {
        val columns = EmojiColumns(listOf(5, 8, 1), rows = 4, cell = 10, gap = 3)
        assertEquals(listOf(0, 23, 46), (0..2).map(columns::left))
        assertEquals(listOf(20, 43, 56), (0..2).map(columns::right))
        assertEquals(56, columns.width)
        assertEquals(listOf(0, 0, 1, 2), listOf(0, 22, 23, 500).map(columns::sectionAt))
        assertEquals(20, EmojiColumns(listOf(1, 5), rows = 4, cell = 10, gap = 3, least = 2).right(0))
        val seen = mutableListOf<List<Int>>()
        columns.forEachCell(-100, 100) { section, item, x, row -> seen.add(listOf(section, item, x, row)) }
        assertEquals(14, seen.size)
        assertTrue(listOf(0, 4, 10, 0) in seen)
        assertTrue(listOf(1, 7, 33, 3) in seen)
        // Only the columns in view are visited.
        seen.clear()
        columns.forEachCell(12, 24) { section, item, x, row -> seen.add(listOf(section, item, x, row)) }
        assertEquals(listOf(0, 1, 1, 1, 1), seen.map { it[0] })
    }

    @Test fun recentsArePrivateBoundedAndUnique() {
        val old = emoji.search("", "Faces", emptyList()).take(20).map { it.glyph }
        assertEquals(old, rememberEmoji(old, "🔥", false))
        val recent = rememberEmoji(rememberEmoji(old, "🔥", true), "🔥", true)
        assertEquals(20, recent.size)
        assertEquals(1, recent.count { it == "🔥" })
        assertEquals(recent, emoji.search("", "Recent", recent).map { it.glyph })
    }

    @Test fun themesFollowSystemOnlyWhenRequested() {
        assertEquals(KeyboardTheme(false), resolveTheme(null, true))
        assertEquals(KeyboardTheme(false), resolveTheme("invalid", false))
        assertEquals(KeyboardTheme(true), resolveTheme("dark", false))
        assertEquals(KeyboardTheme(false), resolveTheme("light", true))
        assertEquals(KeyboardTheme(true), resolveTheme("system", true))
        assertEquals(KeyboardTheme(false), resolveTheme("system", false))
    }

    @Test fun presetsKeepTheirLetterRowsAndAllTwentySixSymbolSlots() {
        assertEquals(qwertyRows, letterPresets["QWERTY"])
        assertEquals(KeyboardLanguage.FR.layout, letterPresets["AZERTY"])
        assertEquals(KeyboardLanguage.DE.layout, letterPresets["QWERTZ"])
        assertEquals(listOf("pyfgcrl", "aoeuidhtns", "qjkxbmwvz"), letterPresets["Dvorak"])
        assertEquals("arstdhneio", letterPresets.getValue("Colemak")[1])
        assertEquals("xcdvzkh", letterPresets.getValue("Colemak-DH")[2])
        assertEquals("crstbfneia", letterPresets.getValue("Canary")[1])
        assertEquals("ashtgyneoi", letterPresets.getValue("Workman")[1])
        for ((name, rows) in letterPresets) {
            assertEquals(name, ('a'..'z').toList(), rows.joinToString("").toList().sorted())
            val slots = symbolSlotRows(rows)
            assertEquals(name, listOf(10, 9, 7), slots.map { it.length })
            assertEquals(name, rows.joinToString(""), slots.joinToString(""))
        }
    }

    @Test fun mobileLayoutsFillTenColumnsWithoutLosingLetters() {
        for ((name, letters) in letterPresets) {
            val mobile = MobileLayout(letters)
            assertEquals(10, mobile.rows[0].length)
            assertTrue(mobile.rows[1].length in 9..10)
            assertEquals(7, mobile.rows[2].length)
            val chars = mobile.rows.joinToString("") + mobile.besideSpace
            assertEquals(name, ('a'..'z').toList(), chars.filter { it.isLetter() }.toList().sorted())
            when (name) {
                "Dvorak" -> {
                    assertEquals(listOf("',.pyfgcrl", "aoeuidhtns", "jkxbmwv"), mobile.rows)
                    assertEquals("qz", mobile.besideSpace)
                }
                "Colemak", "Colemak-DH", "Canary", "Workman" -> assertEquals(letters[0] + ";", mobile.rows[0])
                else -> assertEquals(letters, mobile.rows)
            }
        }
        assertEquals("\"<>:", "',.;".mapNotNull(::shiftedMark).joinToString(""))
    }

    @Test fun dvorakKeepsReturnAtItsQwertyWidth() {
        val p = PortraitKeys(1440, "PKU110")
        assertEquals(p.spaceRowWeights.sum(), p.dvorakSpaceWeights.sum())
        assertEquals(p.spaceRowWeights.first(), p.dvorakSpaceWeights.first())
        assertEquals(p.spaceRowWeights.last(), p.dvorakSpaceWeights.last())
        assertEquals(p.dvorakSpaceWeights[1], p.dvorakSpaceWeights[3])
    }

    @Test fun layoutSettingsRejectCorruptionAndRestoreQwerty() {
        assertEquals(qwertyRows, parseLetterRows(null) ?: qwertyRows)
        val saved = "qwertyuiop\nasdfghjkl\nzxcvbnm"
        assertEquals(qwertyRows, parseLetterRows(saved))
        assertNull(parseLetterRows(saved.replace('a', 'q')))
        assertNull(parseLetterRows(saved.replace("\n", "")))
    }

    @Test fun enabledLanguagesSkipUnavailablePacksAndRespectRemoval() {
        assertEquals(listOf(KeyboardLanguage.EN), availableLanguages(null, true))
        assertEquals(listOf(KeyboardLanguage.EN), availableLanguages(null, false))
        assertEquals(listOf(KeyboardLanguage.EN, KeyboardLanguage.VI), availableLanguages(setOf("en", "vi"), true))
        assertEquals(listOf(KeyboardLanguage.FR, KeyboardLanguage.DE), availableLanguages(setOf("fr", "vi", "de"), false))
        assertEquals(listOf(KeyboardLanguage.FR), availableLanguages(setOf("fr"), true))
        assertEquals(listOf(KeyboardLanguage.EN), availableLanguages(setOf("vi"), false))
    }

    @Test fun allLanguagesFitTheirRowsAndCanSwitchToBothSymbolPages() {
        val all = KeyboardLanguage.entries
        assertEquals(all.size, all.map { it.tag }.toSet().size)
        for (language in all) {
            val rows = language.layout
            val letters = rows.joinToString("")
            assertEquals(language.tag, 3, rows.size)
            assertTrue(language.tag, letters.length >= 26)
            assertEquals(language.tag, letters.length, letters.toSet().size)
            assertTrue(language.tag, language.extraPages().all { it.length in 1..26 })
            assertTrue(language.tag, language.defaultLayoutName.isNotBlank())
            assertEquals(language.tag, listOf(10, 9, 7), symbolSlotRows(rows).map { it.length })
            assertEquals(language.tag, rows, MobileLayout(rows).rows)
            if (language.latin) assertEquals(26, letters.length)
        }
        assertTrue(KeyboardLanguage.RU.matches("Russian", java.util.Locale.US))
        assertTrue(KeyboardLanguage.VI.matches("tieng viet", java.util.Locale.US))
        assertTrue(KeyboardLanguage.AR.matches("عرب", java.util.Locale.US))
        assertEquals('İ', KeyboardLanguage.TR.capital('i'))
        assertEquals(listOf('ñ'), KeyboardLanguage.ES.variants()['n'])
        assertTrue('é' in KeyboardLanguage.FR.variants().getValue('e'))
        assertEquals(listOf('ł'), KeyboardLanguage.PL.variants()['l'])
        assertTrue(KeyboardLanguage.EN.variants().isEmpty())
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

    @Test fun emailFieldsAndInlineAddressesAvoidSentenceShift() {
        val text = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        assertTrue(isEmailField(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, null))
        assertTrue(isEmailField(text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, null))
        assertTrue(isEmailField(text, "Địa chỉ email"))
        assertTrue(isEmailField(text or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT, "E-mail address"))
        assertFalse(isEmailField(InputType.TYPE_CLASS_NUMBER, "Email"))
        assertFalse(isEmailField(text, "Message"))
        assertFalse(sentenceStart("Contact me@example."))
        assertFalse(sentenceStart("name@sub.example."))
        assertTrue(sentenceStart("name@example.com. "))
        assertFalse(sentenceStart("abc."))
        assertFalse(sentenceStart("Hello?"))
        assertTrue(sentenceStart("Hello. "))
        assertTrue(sentenceStart("Hello\n"))
        assertTrue(sentenceStart("Hi! "))
        assertTrue(sentenceStart(""))
        assertFalse(sentenceStart(null))
    }

    @Test fun fiveKeycapStopsEndWithSmallerGapsThanTheDefault() {
        val stops = MIN_KEYCAP_SIZE..MAX_KEYCAP_SIZE
        assertEquals(5, stops.count())
        assertEquals(DEFAULT_KEYCAP_SIZE, stops.elementAt(3))
        for (landscape in listOf(false, true)) {
            for ((a, b) in stops.zipWithNext()) {
                assertTrue(keycapInsetX(a) >= keycapInsetX(b))
                assertTrue(keycapInsetY(a, landscape) > keycapInsetY(b, landscape))
            }
        }
        assertEquals(2, keycapInsetX(DEFAULT_KEYCAP_SIZE))
        assertEquals(1, keycapInsetX(MAX_KEYCAP_SIZE))
    }

    @Test fun keyboardHeightScalesFromStandardWithoutCrowdingShortScreens() {
        assertEquals(100, DEFAULT_KEYBOARD_HEIGHT)
        assertEquals(49, keyboardRowHeight(900, DEFAULT_KEYBOARD_HEIGHT))
        assertEquals(38, keyboardRowHeight(600, 100, landscape = true))
        assertEquals(100, rescaleLegacyHeight(90))
        assertEquals(54, keyboardRowHeight(900, rescaleLegacyHeight(100)))
        assertEquals(39, keyboardRowHeight(900, MIN_KEYBOARD_HEIGHT))
        assertEquals(61, keyboardRowHeight(900, MAX_KEYBOARD_HEIGHT))
        assertEquals(42, keyboardRowHeight(300, MAX_KEYBOARD_HEIGHT))
        assertEquals(39, keyboardRowHeight(900, 0))
    }

    @Test fun findsOneTimeCodesInMessages() {
        for ((message, code) in mapOf(
            "Your Uber code is 1234. Never share it." to "1234",
            "G-482913 is your Google verification code." to "482913",
            "WhatsApp code: 123-456" to "123456",
            "Mã OTP của quý khách là 905512. Hiệu lực 5 phút." to "905512",
            "Ma xac thuc giao dich 2500000 VND tai TK xxx1234 la 778812" to "778812",
            "OTP for card ending 1234 is 567890" to "567890",
            "Microsoft account\nSecurity code: 0048213" to "0048213",
            "Mã đăng nhập Zalo:\n445566" to "445566",
        )) assertEquals(message, code, oneTimeCode(message))
        for (message in listOf(
            "Lunch at 1230?", "Use promo code 20241 today", "Call 123-456-7890 for your code",
            "Đơn hàng 123456 đã giao", "Your order 88213 has shipped", "Sensitive notification content hidden",
        )) assertNull(message, oneTimeCode(message))
    }

    @Test fun sharedMessagesNeedNoCodeWord() {
        assertNull(oneTimeCode("Acme: 482913"))
        assertEquals("482913", oneTimeCode("Acme: 482913", shared = true))
        assertEquals("482913", oneTimeCode("Acme 2024: 482913 is your code", shared = true))
        assertNull(oneTimeCode("Hello", shared = true))
    }

    @Test fun textMessagesAreWatchedOnlyWhileSigningIn() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(expectsSms(InputType.TYPE_CLASS_PHONE, 0, ""))
        assertTrue(expectsSms(InputType.TYPE_CLASS_NUMBER, 0, ""))
        assertTrue(expectsSms(text, 0, "Mã xác thực"))
        assertTrue(expectsSms(text or InputType.TYPE_TEXT_VARIATION_PASSWORD, 0, ""))
        assertFalse(expectsSms(text, 0, "Name"))
        assertFalse(expectsSms(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 0, "Enter code"))
    }

    @Test fun usedAndExpiredCodesAreNotOfferedAgain() {
        OneTimeCodes.clear()
        OneTimeCodes.offer("123456", 1_000_000)
        assertEquals("123456", OneTimeCodes.current(1_000_001))
        OneTimeCodes.markUsed(1_000_002)
        OneTimeCodes.offer("123456", 1_000_003)
        assertNull(OneTimeCodes.current(1_000_004))
        OneTimeCodes.offer("654321", 1_000_005)
        assertEquals("654321", OneTimeCodes.current(1_000_006))
        assertNull(OneTimeCodes.current(1_000_005 + CODE_LIFETIME))
        OneTimeCodes.clear()
    }

    @Test fun signInFieldsOfferFillingAndMessageBoxesDoNot() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(isSecretField(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, null))
        assertTrue(isSecretField(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, null))
        assertTrue(isSecretField(text, "Tên đăng nhập"))
        assertTrue(isSecretField(InputType.TYPE_CLASS_NUMBER, "Card number"))
        assertFalse(isSecretField(text, "Message"))
        assertFalse(isSecretField(InputType.TYPE_CLASS_NUMBER, "Quantity"))
        assertTrue(acceptsCode(InputType.TYPE_CLASS_NUMBER, 0))
        assertTrue(acceptsCode(text, EditorInfo.IME_ACTION_DONE))
        assertFalse(acceptsCode(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 0))
        assertFalse(acceptsCode(text, EditorInfo.IME_ACTION_SEARCH))
        assertFalse(acceptsCode(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 0))
    }
}
