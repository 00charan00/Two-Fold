package com.twofold.app.domain.model

/**
 * Who can see and edit a record. Shared by all modules that have both personal and shared records.
 * (Reminders predate this and still use their own identical `ReminderScope`; unify when convenient.)
 */
enum class ItemScope(val key: String) {
    /** Visible to and editable by its owner only. */
    PERSONAL("personal"),

    /** Visible to and editable by both partners. */
    SHARED("shared"),
    ;

    companion object {
        fun fromKey(key: String?): ItemScope? = entries.firstOrNull { it.key == key }
    }
}

enum class ScopeFilter {
    ALL,
    SHARED,

    /** The user's own personal records (the data layer only ever holds one's own personal records). */
    MINE,
    ;

    fun matches(scope: ItemScope): Boolean = when (this) {
        ALL -> true
        SHARED -> scope == ItemScope.SHARED
        MINE -> scope == ItemScope.PERSONAL
    }
}
