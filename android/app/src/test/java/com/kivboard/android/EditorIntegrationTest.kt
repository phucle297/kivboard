package com.kivboard.android

import android.content.SharedPreferences
import android.view.inputmethod.InputConnection
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class EditorIntegrationTest {
    private inline fun <reified T> fake(crossinline invoke: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, args ->
            invoke(method.name, args ?: emptyArray())
        } as T

    @Test fun liveSearchRechecksThePrefixAfterTemporaryReadFailure() {
        var text = "áo "
        var readable = true
        var selected: String? = null
        var batches = 0
        fun newConnection() = fake<InputConnection> { method, args ->
            when (method) {
                "getSelectedText" -> selected
                "getTextBeforeCursor" -> if (readable) text.takeLast(args[0] as Int) else null
                "deleteSurroundingText" -> {
                    assertTrue(readable && selected == null)
                    text = text.dropLast(args[0] as Int)
                    true
                }
                "commitText" -> { text += args[0].toString(); true }
                "beginBatchEdit" -> { batches++; true }
                "endBatchEdit" -> { batches--; true }
                else -> error(method)
            }
        }
        var old = ""
        for (next in listOf("t", "ti", "tie")) {
            assertEquals(SearchEdit.WRITTEN, newConnection().writeSearchWord(old, next))
            old = next
        }
        readable = false
        assertEquals(SearchEdit.UNAVAILABLE, newConnection().writeSearchWord(old, "tiê"))
        assertEquals("áo tie", text)
        newConnection().commitText("e", 1)
        readable = true
        old = "tiee"
        for (next in listOf("tiê", "tiên", "tiêng", "tiếng")) {
            assertEquals(SearchEdit.WRITTEN, newConnection().writeSearchWord(old, next))
            old = next
        }
        assertEquals("áo tiếng", text)
        selected = "áo"
        assertEquals(SearchEdit.CHANGED, newConnection().writeSearchWord(old, "tiêng"))
        selected = null
        text = "áo khác"
        assertEquals(SearchEdit.CHANGED, newConnection().writeSearchWord(old, "tiêng"))
        assertEquals("áo khác", text)
        assertEquals(0, batches)
    }

    @Test fun legacyLayoutMigratesOnceAndChangingVietnameseLeavesEnglishAlone() {
        val values = mutableMapOf<String, Any?>(LETTER_LAYOUT_MODE to "Dvorak", ACTIVE_LANGUAGE to "vi")
        lateinit var edit: SharedPreferences.Editor
        edit = fake { method, args ->
            when (method) {
                "putString", "putStringSet" -> { values[args[0] as String] = args[1]; edit }
                "remove" -> { values.remove(args[0]); edit }
                "apply" -> null
                else -> error(method)
            }
        }
        val preferences = fake<SharedPreferences> { method, args ->
            when (method) {
                "edit" -> edit
                "contains" -> values.containsKey(args[0])
                "getBoolean", "getString", "getStringSet" -> values[args[0]] ?: args[1]
                else -> error(method)
            }
        }
        preferences.migrateLayouts()
        val en = KeyboardLanguage.EN
        val vi = KeyboardLanguage.VI
        assertEquals("Dvorak", preferences.layoutMode(en))
        assertEquals("Dvorak", preferences.layoutMode(vi))
        edit.putString(en.modeKey, "QWERTY").putString(vi.modeKey, "Canary").apply()
        preferences.migrateLayouts()
        assertEquals(qwertyRows, preferences.letterRows(en))
        assertEquals(letterPresets["Canary"], preferences.letterRows(vi))
        assertEquals(letterPresets["AZERTY"], preferences.letterRows(KeyboardLanguage.FR))
        assertEquals(setOf("vi", "en"), preferences.languageTags())
        values.clear()
        assertEquals(listOf(en), preferences.enabledLanguages(true))
    }
}
