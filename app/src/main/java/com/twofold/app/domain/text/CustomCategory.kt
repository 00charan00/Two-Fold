package com.twofold.app.domain.text

/**
 * A category that is not in the list ("Custom") is stored in the same text column as the listed ones, so no database
 * change is needed: `other|My own words`. The part before the bar is always the listed key (`other`), the part after it
 * is the item's own text. It belongs to that one item and is never added to any list of options.
 */
object CustomCategory {
    const val MAX_LENGTH = 30
    private const val SEPARATOR = '|'
    const val OTHER_KEY = "other"

    /** The value to store for the listed [baseKey] with an optional custom text (blank or null means no custom text). */
    fun encode(baseKey: String, custom: String?): String {
        val text = custom?.let { EmojiGuard.strip(it).replace(SEPARATOR.toString(), "").trim().take(MAX_LENGTH) }
        return if (text.isNullOrEmpty()) baseKey else "$OTHER_KEY$SEPARATOR$text"
    }

    /** The listed key of a stored value (`other|x` gives `other`). */
    fun baseKey(stored: String): String = stored.substringBefore(SEPARATOR)

    /** The custom text of a stored value, or null when it is a plain listed key. */
    fun customText(stored: String): String? =
        if (stored.indexOf(SEPARATOR) >= 0) stored.substringAfter(SEPARATOR).takeIf { it.isNotEmpty() } else null
}
