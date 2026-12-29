package com.twofold.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputValidatorsTest {

    @Test
    fun email_acceptsCommonAddressesAndTrimsWhitespace() {
        assertTrue(InputValidators.isValidEmail("a@b.co"))
        assertTrue(InputValidators.isValidEmail("  first.last+tag@example.com "))
    }

    @Test
    fun email_rejectsMalformedAddresses() {
        listOf("", "plain", "a@b", "@b.com", "a@.com", "a b@c.com").forEach {
            assertFalse("'$it' should be invalid", InputValidators.isValidEmail(it))
        }
    }

    @Test
    fun password_requiresMinimumLength() {
        assertFalse(InputValidators.isValidPassword("1234567"))
        assertTrue(InputValidators.isValidPassword("12345678"))
    }

    @Test
    fun displayName_isTrimmedAndLengthChecked() {
        assertEquals("Sam", InputValidators.cleanDisplayName("  Sam "))
        assertNull(InputValidators.cleanDisplayName("   "))
        assertNull(InputValidators.cleanDisplayName(""))
        assertEquals(40, InputValidators.cleanDisplayName("x".repeat(40))?.length)
        assertNull(InputValidators.cleanDisplayName("x".repeat(41)))
    }
}
