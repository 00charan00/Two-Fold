package com.twofold.app.domain

import java.security.SecureRandom

/**
 * Invite codes: 10 characters from a 31-symbol alphabet (no I, L, O, 0, 1) ≈ 49.5 bits of entropy,
 * generated with [SecureRandom].
 *
 * The alphabet and length are mirrored in `firestore.rules` (`code.matches('[A-HJKMNP-Z2-9]{10}')`);
 * change both together.
 */
object InviteCode {
    const val LENGTH = 10
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    private val secureRandom = SecureRandom()

    fun generate(random: SecureRandom = secureRandom): String =
        buildString(LENGTH) { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** Accepts user input such as "abcde-fghjk " and returns the canonical code, or null if it cannot be valid. */
    fun normalize(input: String): String? {
        val cleaned = input.filter { it.isLetterOrDigit() }.uppercase()
        if (cleaned.length != LENGTH) return null
        return cleaned.takeIf { code -> code.all { it in ALPHABET } }
    }

    /** "ABCDEFGHJK" -> "ABCDE-FGHJK" for display. */
    fun format(code: String): String =
        if (code.length == LENGTH) "${code.substring(0, 5)}-${code.substring(5)}" else code
}
