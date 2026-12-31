package com.twofold.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class BackupSecurityTest {
    private fun file() = BackupFile(
        schemaVersion = BackupCodec.CURRENT_VERSION,
        createdAt = "2026-12-31T10:00:00Z",
        appVersion = "1.0",
        coupleId = "couple-1",
        exportedByUid = "u1",
        exportedByName = "Sharu",
        tables = mapOf(
            "weights" to listOf(mapOf("id" to "w1", "kg" to 60.0, "note" to "x \"quoted\" é", "count" to 3L, "flag" to true, "none" to null)),
            "trips" to listOf(mapOf("id" to "t1", "name" to "Goa")),
        ),
    )

    @Test
    fun theChecksumSurvivesWritingAndReadingTheFile() {
        // 60.0 is written as 60 in JSON and read back as a whole number: the checksum must not care.
        val decoded = BackupCodec.decode(BackupCodec.encode(file())).getOrThrow()
        assertEquals(BackupChecksum.of(file().tables), BackupChecksum.of(decoded.tables))
    }

    @Test
    fun aChangedValueIsRefused() {
        val text = BackupCodec.encode(file()).replace("\"Goa\"", "\"Gaa\"")
        val error = BackupCodec.decode(text).exceptionOrNull()
        assertTrue(error is BackupException.Malformed)
    }

    @Test
    fun aFileWithoutAChecksumStillOpens() {
        val text = BackupCodec.encode(file()).lines().filterNot { it.contains("\"checksum\"") }.joinToString("\n")
        assertTrue(BackupCodec.decode(text).isSuccess)
    }

    @Test
    fun encryptedTextRoundTripsAndLooksNothingLikeTheOriginal() {
        val plain = BackupCodec.encode(file())
        val sealed = BackupCrypto.encrypt(plain, "correct horse".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(sealed))
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertFalse(sealed.contains("Sharu"))
        assertEquals(plain, BackupCrypto.decrypt(sealed, "correct horse".toCharArray()))
    }

    @Test
    fun twoEncryptionsOfTheSameTextDiffer() {
        val a = BackupCrypto.encrypt("same", "pass12".toCharArray())
        val b = BackupCrypto.encrypt("same", "pass12".toCharArray())
        assertFalse(a == b)
    }

    @Test
    fun aWrongPasswordIsReportedAsSuch() {
        val sealed = BackupCrypto.encrypt("secret", "right-one".toCharArray())
        try {
            BackupCrypto.decrypt(sealed, "wrong-one".toCharArray())
            fail("expected a wrong password")
        } catch (e: BackupException.WrongPassword) {
            // expected
        }
    }

    @Test
    fun aChangedEncryptedFileIsRefused() {
        val sealed = BackupCrypto.encrypt("secret", "right-one".toCharArray())
        val marker = "\"ciphertext\": \""
        val at = sealed.indexOf(marker) + marker.length
        val flipped = sealed.substring(0, at) + (if (sealed[at] == 'A') 'B' else 'A') + sealed.substring(at + 1)
        try {
            BackupCrypto.decrypt(flipped, "right-one".toCharArray())
            fail("expected a refusal")
        } catch (e: BackupException) {
            // wrong password or damaged: either way it is refused and nothing is read
        }
    }

    @Test
    fun onlyOurOwnOldFilesAreEverChosenForDeletion() {
        val names = listOf(
            "twofold-auto-2026-12-01.json", "twofold-auto-2026-12-02.json", "twofold-auto-2026-12-03.json",
            "twofold-auto-2026-12-04-encrypted.json", "twofold-auto-2026-12-05.json", "twofold-auto-2026-12-06.json",
            "twofold-auto-2026-12-07.json", "twofold-auto-2026-12-08.json", "twofold-auto-2026-12-09.json",
            "holiday-photos.json", "twofold-backup-2026-01-01.json",
        )
        assertEquals(
            listOf("twofold-auto-2026-12-02.json", "twofold-auto-2026-12-01.json").sortedDescending(),
            AutoBackupNaming.toDelete(names).sortedDescending(),
        )
        assertTrue(AutoBackupNaming.toDelete(names.take(3)).isEmpty())
    }

    @Test
    fun fileNamesCarryTheDateAndTheEncryptedMark() {
        assertEquals("twofold-auto-2026-12-31.json", AutoBackupNaming.fileName(LocalDate.of(2026, 12, 31), false))
        assertEquals("twofold-auto-2026-12-31-encrypted.json", AutoBackupNaming.fileName(LocalDate.of(2026, 12, 31), true))
    }
}
