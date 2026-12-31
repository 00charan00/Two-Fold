package com.twofold.app.data.backup

import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A fingerprint of the records in a backup, written into the file and checked when it is read, so a file that was cut short,
 * edited or damaged is refused instead of half-restored. It covers the table names and every column value in a fixed order
 * (not the JSON text), so it does not depend on spacing or on how a whole number was printed.
 */
object BackupChecksum {
    fun of(tables: Map<String, List<BackupRow>>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun feed(text: String) {
            digest.update(text.toByteArray(Charsets.UTF_8))
            digest.update(0)
        }
        for (name in tables.keys.sorted()) {
            feed("table:$name")
            for (row in tables.getValue(name)) {
                feed("row")
                for (column in row.keys.sorted()) {
                    feed(column)
                    feed(canonical(row[column]))
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 60.0 and 60 are the same value once written to JSON and read back, so whole numbers are always printed without a point. */
    private fun canonical(value: Any?): String = when (value) {
        null -> "z"
        is String -> "s:$value"
        is Boolean -> "b:$value"
        is Double -> "n:" + if (value.isFinite() && value == Math.floor(value) && Math.abs(value) < WHOLE_LIMIT) value.toLong().toString() else value.toString()
        is Float -> canonical(value.toDouble())
        is Number -> "n:$value"
        else -> "s:$value"
    }

    private const val WHOLE_LIMIT = 1e15
}

/**
 * Optional password protection for a backup file: AES-256-GCM with a key made from the password by PBKDF2 (HMAC-SHA-256,
 * a fresh random salt and IV for every file). GCM also detects a wrong password or any change to the file. The result is
 * still a small JSON document (`format` = `twofold-backup-encrypted`) whose payload is the normal backup text, encrypted.
 * There is no way to recover a lost password: that is the point, and the screen says so.
 */
object BackupCrypto {
    const val ENCRYPTED_FORMAT = "twofold-backup-encrypted"
    private const val VERSION = 1
    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 210_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val AAD = "twofold-backup-encrypted:1"

    /** True when [text] is an encrypted backup (so a password is needed), false for plain JSON or anything else. */
    fun isEncrypted(text: String): Boolean {
        if (!text.trimStart().startsWith("{")) return false
        return try {
            JSONObject(text).optString("format") == ENCRYPTED_FORMAT
        } catch (e: JSONException) {
            false
        }
    }

    fun encrypt(plain: String, password: CharArray): String {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, ITERATIONS), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val b64 = Base64.getEncoder()
        return JSONObject()
            .put("format", ENCRYPTED_FORMAT)
            .put("version", VERSION)
            .put("kdf", KDF)
            .put("iterations", ITERATIONS)
            .put("salt", b64.encodeToString(salt))
            .put("iv", b64.encodeToString(iv))
            .put("ciphertext", b64.encodeToString(sealed))
            .toString(2)
    }

    /** The backup text, or a [BackupException]: [BackupException.WrongPassword] for a wrong password, [BackupException.NotABackup] if the file is not ours. */
    fun decrypt(text: String, password: CharArray): String {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException.NotJson()
        }
        if (root.optString("format") != ENCRYPTED_FORMAT) throw BackupException.NotABackup()
        if (root.optInt("version", -1) != VERSION || root.optString("kdf") != KDF) throw BackupException.Unsupported(root.optInt("version", -1))
        val iterations = root.optInt("iterations", -1)
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw BackupException.Malformed("the password settings are not valid")
        val decoder = Base64.getDecoder()
        val salt: ByteArray
        val iv: ByteArray
        val sealed: ByteArray
        try {
            salt = decoder.decode(root.getString("salt"))
            iv = decoder.decode(root.getString("iv"))
            sealed = decoder.decode(root.getString("ciphertext"))
        } catch (e: JSONException) {
            throw BackupException.Malformed("part of the encrypted file is missing")
        } catch (e: IllegalArgumentException) {
            throw BackupException.Malformed("the encrypted file is damaged")
        }
        if (iv.size != IV_BYTES || salt.isEmpty()) throw BackupException.Malformed("the encrypted file is damaged")
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(sealed), Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw BackupException.WrongPassword()
        } catch (e: GeneralSecurityException) {
            throw BackupException.WrongPassword()
        }
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
