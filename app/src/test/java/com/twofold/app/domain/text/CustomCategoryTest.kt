package com.twofold.app.domain.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomCategoryTest {
    @Test
    fun listedKeyWithoutCustomTextIsStoredAsIs() {
        assertEquals("cafe", CustomCategory.encode("cafe", null))
        assertEquals("cafe", CustomCategory.encode("cafe", "   "))
        assertEquals("cafe", CustomCategory.encode("cafe", ""))
    }

    @Test
    fun customTextIsStoredUnderOther() {
        assertEquals("other|Rooftop bars", CustomCategory.encode("other", " Rooftop bars "))
    }

    @Test
    fun theSeparatorAndEmojiAreRemovedAndLengthIsLimited() {
        assertEquals("other|ab", CustomCategory.encode("other", "a|b😀"))
        assertEquals(CustomCategory.MAX_LENGTH + "other|".length, CustomCategory.encode("other", "x".repeat(80)).length)
    }

    @Test
    fun readingBack() {
        assertEquals("other", CustomCategory.baseKey("other|Gym"))
        assertEquals("Gym", CustomCategory.customText("other|Gym"))
        assertEquals("food", CustomCategory.baseKey("food"))
        assertNull(CustomCategory.customText("food"))
        assertNull(CustomCategory.customText("other|"))
    }
}
