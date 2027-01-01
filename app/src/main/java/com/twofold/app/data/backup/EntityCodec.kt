package com.twofold.app.data.backup

import com.twofold.app.domain.text.EmojiGuard

/**
 * Reads typed values out of one backup record by column name, with errors that name the column. Used by the per-table
 * builders in [BackupTables]. Nothing here depends on reflection or on the order of fields, which differs between the JVM
 * and Android's runtime and is not kept under code shrinking.
 */
class RowReader(private val owner: String, private val row: BackupRow) {

    private fun bad(name: String, why: String): Nothing = throw BackupException.Malformed("\"$name\" in $owner $why")

    /**
     * A required text value. A missing or null value is an error. The app accepts no emoji, so any emoji in a restored
     * value is removed; a value that was only emoji becomes "-" so that required fields stay filled.
     */
    fun str(name: String): String = when (val value = row[name]) {
        is String -> EmojiGuard.strip(value).let { if (it.isBlank() && value.isNotBlank()) "-" else it }
        null -> bad(name, if (row.containsKey(name)) "is empty" else "is missing")
        else -> bad(name, "has the wrong kind of value")
    }

    /** Text for a column that older backups may not have: [default] when it is absent. */
    fun str(name: String, default: String): String = if (row.containsKey(name)) str(name) else default

    /** Text that may be null (also when the column is absent). */
    fun strOrNull(name: String): String? = if (row[name] == null) null else str(name)

    fun long(name: String): Long = longOrNull(name) ?: bad(name, if (row.containsKey(name)) "is empty" else "is missing")

    fun longOrNull(name: String): Long? = when (val value = row[name]) {
        null -> null
        is Long -> value
        is Double -> if (value == Math.rint(value) && !value.isInfinite()) value.toLong() else bad(name, "is not a whole number")
        else -> bad(name, "is not a whole number")
    }

    fun int(name: String): Int = intOrNull(name) ?: bad(name, if (row.containsKey(name)) "is empty" else "is missing")

    /** A whole number for a column older backups may not have: [default] when absent. */
    fun int(name: String, default: Int): Int = if (row.containsKey(name)) int(name) else default

    fun intOrNull(name: String): Int? {
        val long = longOrNull(name) ?: return null
        if (long !in Int.MIN_VALUE..Int.MAX_VALUE) bad(name, "is out of range")
        return long.toInt()
    }

    /** A decimal number (a weight or height). Whole numbers are accepted too, since JSON may write 62 for 62.0. */
    fun float(name: String): Float = when (val value = row[name]) {
        is Double -> if (value.isNaN() || value.isInfinite()) bad(name, "is not a number") else value.toFloat()
        is Long -> value.toFloat()
        null -> bad(name, if (row.containsKey(name)) "is empty" else "is missing")
        else -> bad(name, "is not a number")
    }

    fun bool(name: String): Boolean = when (val value = row[name]) {
        is Boolean -> value
        is Long -> value != 0L
        null -> bad(name, if (row.containsKey(name)) "is empty" else "is missing")
        else -> bad(name, "has the wrong kind of value")
    }

    /** A yes/no for a column that older backups may not have: [default] when it is absent. */
    fun bool(name: String, default: Boolean): Boolean = if (row.containsKey(name)) bool(name) else default
}
