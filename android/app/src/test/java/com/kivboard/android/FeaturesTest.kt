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
}
