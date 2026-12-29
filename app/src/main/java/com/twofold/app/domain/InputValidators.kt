package com.twofold.app.domain

/** Shared input validation (kept pure so it is unit-testable). Firestore rules re-check server-side. */
object InputValidators {
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_NAME_LENGTH = 40

    private val emailRegex = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = emailRegex.matches(email.trim())

    fun isValidPassword(password: String): Boolean = password.length >= MIN_PASSWORD_LENGTH

    /** Returns the trimmed name if it is 1..[MAX_NAME_LENGTH] characters, otherwise null. */
    fun cleanDisplayName(name: String): String? =
        name.trim().takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
}
