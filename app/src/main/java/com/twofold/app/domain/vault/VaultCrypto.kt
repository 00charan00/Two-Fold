package com.twofold.app.domain.vault

import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** What one saved login holds. Everything in it is encrypted before it leaves the phone. */
data class VaultSecret(
    val name: String,
    val username: String = "",
    val password: String = "",
    val website: String = "",
    val category: String = "",
    val note: String = "",
)

/** The vault key, locked with the couple's vault passphrase. This is what is stored in Firestore (never the key itself). */
data class WrappedVaultKey(
    val keyId: String,
    val wrapped: String,
    val salt: String,
    val iv: String,
    val iterations: Int,
)

/**
 * The encryption for the password vault, in plain Kotlin so it can be tested without a phone.
 *
 * Two layers:
 *  - every saved login is encrypted with the **vault key** (a random 256-bit AES key) using AES-256-GCM, a fresh random
 *    IV each time, and the entry's id as additional authenticated data (so one entry's ciphertext cannot be pasted into
 *    another entry);
 *  - the vault key itself is locked with a key made from the **vault passphrase** (PBKDF2-HMAC-SHA-256, 210,000
 *    rounds, random salt) and stored in Firestore, so both partners can unlock the same key with the same passphrase.
 *    Changing the passphrase only locks the vault key again; no entry has to be rewritten.
 *
 * Firebase therefore only ever holds scrambled text. A lost passphrase cannot be recovered.
 */
object VaultCrypto {
    const val ITERATIONS = 210_000
    private const val KEY_BYTES = 32
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_ID_BYTES = 9
    private const val PBKDF2 = "PBKDF2WithHmacSHA256"
    private const val AAD_KEY = "twofold-vault-key:1"
    private const val AAD_ENTRY = "twofold-vault-entry:1:"
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 2_000_000
    const val MIN_PASSPHRASE = 8

    private val random = SecureRandom()
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    fun newVaultKey(): ByteArray = ByteArray(KEY_BYTES).also(random::nextBytes)

    /** A short random label for a vault key, so a mismatch between a key and an entry is noticed. */
    fun newKeyId(): String = ByteArray(KEY_ID_BYTES).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    /** Locks [vaultKey] with [passphrase]. */
    fun wrap(vaultKey: ByteArray, keyId: String, passphrase: CharArray, iterations: Int = ITERATIONS): WrappedVaultKey {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, passphraseKey(passphrase, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD((AAD_KEY + keyId).toByteArray(Charsets.UTF_8))
        return WrappedVaultKey(
            keyId = keyId,
            wrapped = encoder.encodeToString(cipher.doFinal(vaultKey)),
            salt = encoder.encodeToString(salt),
            iv = encoder.encodeToString(iv),
            iterations = iterations,
        )
    }

    /** The vault key, or null when the passphrase is wrong (or the stored data was changed). */
    fun unwrap(wrapped: WrappedVaultKey, passphrase: CharArray): ByteArray? {
        if (wrapped.iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                passphraseKey(passphrase, decoder.decode(wrapped.salt), wrapped.iterations),
                GCMParameterSpec(TAG_BITS, decoder.decode(wrapped.iv)),
            )
            cipher.updateAAD((AAD_KEY + wrapped.keyId).toByteArray(Charsets.UTF_8))
            cipher.doFinal(decoder.decode(wrapped.wrapped)).takeIf { it.size == KEY_BYTES }
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** One saved login as scrambled text: base64 of the random IV followed by the ciphertext and its tag. */
    fun encrypt(secret: VaultSecret, vaultKey: ByteArray, entryId: String): String {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(vaultKey, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD((AAD_ENTRY + entryId).toByteArray(Charsets.UTF_8))
        val sealed = cipher.doFinal(toJson(secret).toByteArray(Charsets.UTF_8))
        return encoder.encodeToString(iv + sealed)
    }

    /** The saved login, or null when this entry was not locked with [vaultKey] (or was changed). */
    fun decrypt(cipherText: String, vaultKey: ByteArray, entryId: String): VaultSecret? = try {
        val bytes = decoder.decode(cipherText)
        if (bytes.size <= IV_BYTES) {
            null
        } else {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(vaultKey, "AES"), GCMParameterSpec(TAG_BITS, bytes.copyOfRange(0, IV_BYTES)))
            cipher.updateAAD((AAD_ENTRY + entryId).toByteArray(Charsets.UTF_8))
            fromJson(String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8))
        }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: JSONException) {
        null
    }

    private fun passphraseKey(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BYTES * 8)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance(PBKDF2).generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun toJson(s: VaultSecret): String = JSONObject()
        .put("n", s.name).put("u", s.username).put("p", s.password).put("w", s.website).put("c", s.category).put("t", s.note)
        .toString()

    private fun fromJson(text: String): VaultSecret {
        val o = JSONObject(text)
        return VaultSecret(
            name = o.optString("n"), username = o.optString("u"), password = o.optString("p"),
            website = o.optString("w"), category = o.optString("c"), note = o.optString("t"),
        )
    }
}

/** Limits for one saved login, mirrored by the server rules (which can only check the size of the scrambled text). */
object VaultValidation {
    const val MAX_NAME = 60
    const val MAX_USERNAME = 120
    const val MAX_PASSWORD = 200
    const val MAX_WEBSITE = 200
    const val MAX_NOTE = 500
    const val MAX_CATEGORY = 30

    /** The scrambled text is roughly 4/3 of the plain text plus 40 bytes; this is the room the rules allow. */
    const val MAX_CIPHER_CHARS = 3_000

    fun problem(s: VaultSecret): VaultProblem? = when {
        s.name.isBlank() -> VaultProblem.NameEmpty
        s.name.trim().length > MAX_NAME -> VaultProblem.TooLong
        s.username.length > MAX_USERNAME || s.password.length > MAX_PASSWORD || s.website.length > MAX_WEBSITE ||
            s.note.length > MAX_NOTE || s.category.length > MAX_CATEGORY -> VaultProblem.TooLong
        s.password.isEmpty() && s.username.isBlank() -> VaultProblem.NothingToSave
        else -> null
    }
}

enum class VaultProblem { NameEmpty, TooLong, NothingToSave }
