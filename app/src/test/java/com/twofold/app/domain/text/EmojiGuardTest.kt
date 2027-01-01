package com.twofold.app.domain.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiGuardTest {
    @Test
    fun plainTextIsNotEmoji() {
        assertFalse(EmojiGuard.containsEmoji("Dinner at 7, bring ₹500 & a smile!"))
        assertFalse(EmojiGuard.containsEmoji(""))
        assertFalse(EmojiGuard.containsEmoji("1234567890 #*"))
    }

    @Test
    fun indianScriptsAndCurrencyAreAllowed() {
        assertFalse(EmojiGuard.containsEmoji("நன்றி")) // Tamil
        assertFalse(EmojiGuard.containsEmoji("नमस्ते")) // Hindi
        assertFalse(EmojiGuard.containsEmoji("₹ € £ © ®"))
        // A zero width joiner inside Malayalam conjuncts is normal text and is kept.
        val malayalam = "ന്‍"
        assertFalse(EmojiGuard.containsEmoji(malayalam))
        assertEquals(malayalam, EmojiGuard.strip(malayalam))
    }

    @Test
    fun commonEmojiAreFound() {
        assertTrue(EmojiGuard.containsEmoji("hi 😀")) // grinning face
        assertTrue(EmojiGuard.containsEmoji("❤️")) // red heart
        assertTrue(EmojiGuard.containsEmoji("☀")) // sun
        assertTrue(EmojiGuard.containsEmoji("⭐")) // star
        assertTrue(EmojiGuard.containsEmoji("🇮🇳")) // flag of India
        assertTrue(EmojiGuard.containsEmoji("👍🏽")) // thumbs up with skin tone
        assertTrue(EmojiGuard.containsEmoji("1️⃣")) // keycap 1
        assertTrue(EmojiGuard.containsEmoji("👨‍👩‍👧")) // family (ZWJ sequence)
    }

    @Test
    fun stripRemovesEveryPartAndKeepsTheText() {
        assertEquals("hi ", EmojiGuard.strip("hi 😀"))
        assertEquals("love", EmojiGuard.strip("lo❤️ve"))
        assertEquals("India ", EmojiGuard.strip("India 🇮🇳"))
        assertEquals("ok", EmojiGuard.strip("ok👍🏽"))
        assertEquals("a1b", EmojiGuard.strip("a1️⃣b")) // digit stays, the keycap parts go
        assertEquals("", EmojiGuard.strip("👨‍👩‍👧"))
    }

    @Test
    fun stripReturnsTheSameTextWhenThereIsNothingToRemove() {
        val text = "Plain text"
        assertSame(text, EmojiGuard.strip(text))
    }
}
