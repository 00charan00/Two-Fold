package com.twofold.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteCodeTest {

    @Test
    fun generate_producesTenCharactersFromTheAlphabetOnly() {
        repeat(500) {
            val code = InviteCode.generate()
            assertEquals(InviteCode.LENGTH, code.length)
            assertTrue(code.all { it in InviteCode.ALPHABET })
        }
    }

    @Test
    fun generate_hasNoCollisionsInAReasonableSample() {
        val codes = List(5_000) { InviteCode.generate() }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun alphabet_excludesAmbiguousCharacters() {
        assertTrue("IL O01".none { it in InviteCode.ALPHABET })
        assertEquals(31, InviteCode.ALPHABET.length)
        assertEquals(InviteCode.ALPHABET.length, InviteCode.ALPHABET.toSet().size)
    }

    @Test
    fun alphabet_matchesTheCharacterClassInTheSecurityRules() {
        // firestore.rules: code.matches('[A-HJKMNP-Z2-9]{10}')
        val rulesClass = Regex("[A-HJKMNP-Z2-9]")
        assertTrue(InviteCode.ALPHABET.all { rulesClass.matches(it.toString()) })
        assertTrue(('A'..'Z').filter { it !in InviteCode.ALPHABET }.all { it in "ILO" })
    }

    @Test
    fun normalize_acceptsFormattedAndMessyInput() {
        assertEquals("ABCDEFGHJK", InviteCode.normalize("ABCDE-FGHJK"))
        assertEquals("ABCDEFGHJK", InviteCode.normalize("  abcde fghjk "))
        assertEquals("ABCDEFGHJK", InviteCode.normalize("abcdefghjk"))
    }

    @Test
    fun normalize_rejectsWrongLengthOrForbiddenCharacters() {
        assertNull(InviteCode.normalize(""))
        assertNull(InviteCode.normalize("ABCDEFGHJ"))
        assertNull(InviteCode.normalize("ABCDEFGHJKM"))
        assertNull(InviteCode.normalize("ABCDEFGHIJ")) // contains I
        assertNull(InviteCode.normalize("ABCDEFGHJ0")) // contains 0
    }

    @Test
    fun format_insertsADashInTheMiddle() {
        assertEquals("ABCDE-FGHJK", InviteCode.format("ABCDEFGHJK"))
    }

    @Test
    fun normalize_roundTripsFormat() {
        val code = InviteCode.generate()
        assertEquals(code, InviteCode.normalize(InviteCode.format(code)))
    }
}
