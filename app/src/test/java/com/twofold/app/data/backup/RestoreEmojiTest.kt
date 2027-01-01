package com.twofold.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreEmojiTest {
    private fun reader(value: Any?) = RowReader("test", mapOf("title" to value))

    @Test
    fun emojiAreRemovedFromRestoredText() {
        assertEquals("Dinner ", reader("Dinner 🍽️").str("title"))
    }

    @Test
    fun textThatWasOnlyEmojiBecomesADash() {
        assertEquals("-", reader("🎉").str("title"))
    }

    @Test
    fun plainTextIsUntouched() {
        assertEquals("Trip to Goa ₹500", reader("Trip to Goa ₹500").str("title"))
    }
}
