package com.twofold.app.domain.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class VaultCryptoTest {
    private val secret = VaultSecret("Netflix", "sharu@example.com", "Abcdef123456", "netflix.com", "Streaming", "family plan")
    private val key = VaultCrypto.newVaultKey()

    // The wrapping uses a low round count here only so the tests are quick; the app uses VaultCrypto.ITERATIONS.
    private val fastRounds = 10_000

    @Test
    fun anEntryRoundTrips() {
        val sealed = VaultCrypto.encrypt(secret, key, "entry1")
        assertEquals(secret, VaultCrypto.decrypt(sealed, key, "entry1"))
    }

    @Test
    fun theScrambledTextShowsNothingOfTheLogin() {
        val sealed = VaultCrypto.encrypt(secret, key, "entry1")
        listOf("Netflix", "sharu@example.com", "Abcdef123456", "netflix.com", "family").forEach { assertFalse(sealed.contains(it)) }
        // The password is also not in the decoded bytes in readable form.
        assertFalse(String(Base64.getDecoder().decode(sealed), Charsets.ISO_8859_1).contains("Abcdef123456"))
    }

    @Test
    fun twoEncryptionsOfTheSameLoginDiffer() {
        assertFalse(VaultCrypto.encrypt(secret, key, "e") == VaultCrypto.encrypt(secret, key, "e"))
    }

    @Test
    fun aTwelveCharacterPasswordEntryIsAboutAThirdOfAKilobyte() {
        val sealed = VaultCrypto.encrypt(VaultSecret("Netflix", "a@b.com", "123456789012"), key, "e")
        // The stored value is a few hundred characters at most: far below the 1 GB free allowance.
        assertTrue("size was ${sealed.length}", sealed.length in 80..400)
    }

    @Test
    fun aDifferentKeyOrADifferentEntryIdCannotOpenIt() {
        val sealed = VaultCrypto.encrypt(secret, key, "entry1")
        assertNull(VaultCrypto.decrypt(sealed, VaultCrypto.newVaultKey(), "entry1"))
        // Pasting one entry's text into another entry is noticed.
        assertNull(VaultCrypto.decrypt(sealed, key, "entry2"))
    }

    @Test
    fun aChangedEntryIsRefused() {
        val sealed = VaultCrypto.encrypt(secret, key, "entry1")
        val bytes = Base64.getDecoder().decode(sealed)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 1).toByte()
        assertNull(VaultCrypto.decrypt(Base64.getEncoder().encodeToString(bytes), key, "entry1"))
        assertNull(VaultCrypto.decrypt("not base64 !!", key, "entry1"))
        assertNull(VaultCrypto.decrypt("", key, "entry1"))
    }

    @Test
    fun theVaultKeyUnlocksWithTheRightPassphraseOnly() {
        val keyId = VaultCrypto.newKeyId()
        val wrapped = VaultCrypto.wrap(key, keyId, "correct horse".toCharArray(), fastRounds)
        assertArrayEquals(key, VaultCrypto.unwrap(wrapped, "correct horse".toCharArray()))
        assertNull(VaultCrypto.unwrap(wrapped, "wrong horse".toCharArray()))
    }

    @Test
    fun theWrappedKeyIsBoundToItsKeyId() {
        val wrapped = VaultCrypto.wrap(key, "keyA", "correct horse".toCharArray(), fastRounds)
        assertNull(VaultCrypto.unwrap(wrapped.copy(keyId = "keyB"), "correct horse".toCharArray()))
    }

    @Test
    fun changingThePassphraseKeepsTheSameKeyAndSoEveryOldEntryStillOpens() {
        val sealed = VaultCrypto.encrypt(secret, key, "entry1")
        val keyId = VaultCrypto.newKeyId()
        val first = VaultCrypto.wrap(key, keyId, "old passphrase".toCharArray(), fastRounds)
        val unlocked = VaultCrypto.unwrap(first, "old passphrase".toCharArray())!!
        val second = VaultCrypto.wrap(unlocked, keyId, "new passphrase".toCharArray(), fastRounds)
        assertNull(VaultCrypto.unwrap(second, "old passphrase".toCharArray()))
        assertEquals(secret, VaultCrypto.decrypt(sealed, VaultCrypto.unwrap(second, "new passphrase".toCharArray())!!, "entry1"))
    }

    @Test
    fun absurdRoundCountsInStoredDataAreRefused() {
        val wrapped = VaultCrypto.wrap(key, "k", "passphrase1".toCharArray(), fastRounds)
        assertNull(VaultCrypto.unwrap(wrapped.copy(iterations = 5), "passphrase1".toCharArray()))
        assertNull(VaultCrypto.unwrap(wrapped.copy(iterations = Int.MAX_VALUE), "passphrase1".toCharArray()))
    }

    @Test
    fun keyIdsAreShortAndDifferent() {
        val a = VaultCrypto.newKeyId()
        assertNotNull(a)
        assertTrue(a.length in 8..16)
        assertFalse(a == VaultCrypto.newKeyId())
    }

    @Test
    fun validationRefusesEmptyNamesAndOversizedFields() {
        assertEquals(VaultProblem.NameEmpty, VaultValidation.problem(VaultSecret("  ", "u", "p")))
        assertEquals(VaultProblem.TooLong, VaultValidation.problem(VaultSecret("n", "u", "p".repeat(VaultValidation.MAX_PASSWORD + 1))))
        assertEquals(VaultProblem.NothingToSave, VaultValidation.problem(VaultSecret("n")))
        assertNull(VaultValidation.problem(VaultSecret("n", "u", "p")))
    }
}
