package com.kivboard.android

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineTest {
    @Test fun namesAndAddressesComposeWithoutCorrectionOrLearning() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PERSON_NAME, InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS)) {
            val policy = editorPolicy(InputType.TYPE_CLASS_TEXT or variation, EditorInfo.IME_ACTION_NEXT)
            assertTrue(policy.compose)
            assertFalse(policy.suggest)
        }
        val subject = editorPolicy(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT, EditorInfo.IME_ACTION_NEXT)
        assertTrue(subject.compose && subject.suggest)
    }

    @Test fun punctuationUndoesOnlyAChangedWord() {
        assertNull(endingUndo("the", "the", "the", ".", false))
        assertEquals(".", endingUndo("teh", "the", "teh", ".", false)?.ending)
        assertTrue(endsWord('.'.code) && endsWord('?'.code))
        assertFalse(endsWord('@'.code) || endsWord('\''.code) || endsWord(-1))
    }

    @Test fun pasteIsOfferedOnceForAFewMinutes() {
        assertTrue(offersPaste(1000, 0, 2000, true))
        assertFalse(offersPaste(1000, 0, 2000, false))
        assertFalse(offersPaste(1000, 1500, 2000, true))
        assertFalse(offersPaste(1000, 0, 1001 + PASTE_WINDOW, true))
        assertFalse(offersPaste(3000, 0, 2000, true))
    }

    @Test fun klipyRequestsCarryOnlyTheSearchAndRegion() {
        assertEquals("https://api.klipy.com/api/v1/key/stickers/search?page=2&per_page=24&content_filter=high" +
            "&format_filter=gif,webp&locale=vn&q=ch%C3%BAc%20m%E1%BB%ABng", klipyUrl("key", true, " chúc mừng ", 2, "VN"))
        val trending = klipyUrl("key", false, "", 1, "")
        assertTrue("/gifs/trending?" in trending)
        assertFalse("customer_id" in trending || "ad-" in trending || "locale" in trending)
    }

    @Test fun gifsKeepTheirOrderAndUseOnlyKlipyMedia() {
        fun file(url: String, size: Int) = """{"gif":{"url":"$url","size":$size}}"""
        val json = """{"result":true,"data":{"has_next":true,"data":[
            {"title":"b","file":{"xs":${file("https://static.klipy.com/b.gif", 9)},"md":${file("https://static.klipy.com/bm.gif", 99)}}},
            {"type":"ad","content":"<html>"},
            {"title":"evil","file":{"xs":${file("https://klipy.com.example.org/x.gif", 9)}}},
            {"title":"a","file":{"sm":${file("https://static2.klipy.com/a.gif", 9)}}}]}}"""
        val page = parseGifs(json)
        assertEquals(listOf("b", "a"), page.items.map { it.title })
        assertTrue(page.hasNext)
        assertEquals("https://static.klipy.com/bm.gif", page.items[0].fileFor(listOf("image/*"))?.url)
        assertNull(page.items[0].fileFor(listOf("image/png")))
        assertNull(page.items[0].fileFor(emptyList()))
        assertFalse(isKlipyMedia("http://static.klipy.com/a.gif") || isKlipyMedia("nonsense url"))
    }

    @Test fun aiRequestKeepsTheTextApartFromTheInstruction() {
        val request = JSONObject(claudeRequest(AiAction.PROOFREAD, "chào \"bạn\"\n"))
        assertEquals("claude-opus-5-6", request.getString("model"))
        assertFalse(request.has("temperature") || request.has("thinking"))
        val content = request.getJSONArray("messages").getJSONObject(0).getString("content")
        assertTrue(content.endsWith("<text>\nchào \"bạn\"\n\n</text>"))
    }

    @Test fun aiRepliesAreUsedOnlyWhenComplete() {
        fun reply(stop: String) = """{"stop_reason":"$stop","content":[{"type":"thinking","thinking":""},{"type":"text","text":"Chào bạn."}]}"""
        assertEquals(AiReply.Text("Chào bạn."), parseClaudeReply(reply("end_turn")))
        assertEquals(AiReply.Failed(R.string.ai_refused), parseClaudeReply(reply("refusal")))
        assertEquals(AiReply.Failed(R.string.ai_failed), parseClaudeReply(reply("max_tokens")))
        assertEquals(AiReply.Failed(R.string.ai_failed), parseClaudeReply("<html>"))
        assertEquals(R.string.ai_bad_key, claudeError(401, ""))
        assertEquals(R.string.ai_no_credit, claudeError(400, "Your credit balance is too low"))
        assertEquals(R.string.ai_busy, claudeError(529, ""))
    }

    @Test fun geminiKeepsTheTextApartAndUsesOnlyCompleteReplies() {
        val request = JSONObject(geminiRequest(AiAction.PROOFREAD, "chào \"bạn\""))
        assertTrue(request.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0)
            .getString("text").endsWith("<text>\nchào \"bạn\"\n</text>"))
        assertTrue(request.has("systemInstruction"))
        fun reply(reason: String) = """{"candidates":[{"finishReason":"$reason","content":{"parts":[
            {"text":"nghĩ","thought":true},{"text":"Chào "},{"text":"bạn."}]}}]}"""
        assertEquals(AiReply.Text("Chào bạn."), parseGeminiReply(reply("STOP")))
        assertEquals(AiReply.Failed(R.string.ai_failed), parseGeminiReply(reply("MAX_TOKENS")))
        assertEquals(AiReply.Failed(R.string.ai_refused), parseGeminiReply(reply("SAFETY")))
        assertEquals(AiReply.Failed(R.string.ai_refused), parseGeminiReply("""{"promptFeedback":{"blockReason":"SAFETY"}}"""))
        assertEquals(AiReply.Failed(R.string.ai_failed), parseGeminiReply("{}"))
        assertEquals(R.string.ai_bad_key, geminiError(400, "API_KEY_INVALID"))
        assertEquals(R.string.ai_region, geminiError(400, "FAILED_PRECONDITION"))
        assertEquals(R.string.ai_busy, geminiError(429, ""))
    }

    @Test fun translationPicksVietnameseFromItsOwnLetters() {
        val supported = listOf("en", "vi", "fr", "tl")
        assertEquals("vi", sourceLanguage("Tôi được", "en", supported))
        assertEquals("fr", sourceLanguage("déjà", "fr", supported))
        assertEquals("tl", sourceLanguage("kumusta", "fil", supported))
        assertEquals("en", sourceLanguage("hello", "xx", supported))
        assertEquals("en", targetLanguage("vi", "vi"))
        assertEquals("vi", targetLanguage("en", null))
        assertEquals("ja", targetLanguage("vi", "ja"))
    }
}
