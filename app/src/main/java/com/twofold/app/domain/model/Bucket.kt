package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate

/** A bucket-list entry (something to experience or achieve) or a wishlist entry (something to get). */
enum class BucketKind(val key: String) {
    BUCKET("bucket"),
    WISH("wish"),
    ;

    companion object {
        fun fromKey(key: String?): BucketKind? = entries.firstOrNull { it.key == key }
    }
}

enum class BucketPriority(val key: String, val rank: Int) {
    LOW("low", 1),
    MEDIUM("medium", 2),
    HIGH("high", 3),
    ;

    companion object {
        fun fromKey(key: String?): BucketPriority? = entries.firstOrNull { it.key == key }
    }
}

enum class BuiltInCategory(val key: String) {
    EXPERIENCES("experiences"),
    TRAVEL("travel"),
    FOOD("food"),
    ACTIVITIES("activities"),
    PURCHASES("purchases"),
    PERSONAL_GOALS("personal_goals"),
    RELATIONSHIP_MILESTONES("relationship_milestones"),
}

/**
 * A built-in category or a name the couple made up. Stored as one string: the built-in's key, or the custom name.
 * A custom name that equals a built-in key (any case) is the built-in, so the two can never be confused.
 */
sealed interface BucketCategory {
    val storageKey: String

    data class BuiltIn(val type: BuiltInCategory) : BucketCategory {
        override val storageKey: String get() = type.key
    }

    data class Custom(val name: String) : BucketCategory {
        override val storageKey: String get() = name
    }

    /** Case-insensitive for custom names, so "Date nights" and "date nights" are one category. */
    fun sameAs(other: BucketCategory): Boolean = when {
        this is BuiltIn && other is BuiltIn -> type == other.type
        this is Custom && other is Custom -> name.equals(other.name, ignoreCase = true)
        else -> false
    }

    companion object {
        const val MAX_CUSTOM_LENGTH = 30

        fun parse(stored: String): BucketCategory {
            val trimmed = stored.trim()
            val builtIn = BuiltInCategory.entries.firstOrNull { it.key.equals(trimmed, ignoreCase = true) }
            return if (builtIn != null) BuiltIn(builtIn) else Custom(trimmed)
        }
    }
}

data class BucketItem(
    val id: String,
    val scope: ItemScope,
    val ownerUid: String,
    val kind: BucketKind,
    val title: String,
    val description: String,
    val notes: String,
    val category: BucketCategory,
    val priority: BucketPriority,
    /** A calendar date with no time zone, so it can never shift to the day before or after. */
    val targetDate: LocalDate?,
    val completed: Boolean,
    val completedAt: Instant?,
    /** Who added it; shown as "Added by ...". */
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

/** The user-editable part of an item. */
data class BucketEdit(
    val kind: BucketKind,
    val title: String,
    val description: String = "",
    val notes: String = "",
    val category: BucketCategory = BucketCategory.BuiltIn(BuiltInCategory.EXPERIENCES),
    val priority: BucketPriority = BucketPriority.MEDIUM,
    val targetDate: LocalDate? = null,
)

data class BucketDraft(val scope: ItemScope, val edit: BucketEdit)

enum class BucketValidationError {
    TitleEmpty,
    TitleTooLong,
    DescriptionTooLong,
    NotesTooLong,
    CategoryInvalid,
}

object BucketValidation {
    const val MAX_TITLE = 120
    const val MAX_DESCRIPTION = 1000
    const val MAX_NOTES = 2000

    /** Mirrors the limits in `firestore.rules` (validBucketItem). */
    fun validate(edit: BucketEdit): BucketValidationError? {
        val title = edit.title.trim()
        val custom = (edit.category as? BucketCategory.Custom)?.name?.trim()
        return when {
            title.isEmpty() -> BucketValidationError.TitleEmpty
            title.length > MAX_TITLE -> BucketValidationError.TitleTooLong
            edit.description.trim().length > MAX_DESCRIPTION -> BucketValidationError.DescriptionTooLong
            edit.notes.trim().length > MAX_NOTES -> BucketValidationError.NotesTooLong
            custom != null && (custom.isEmpty() || custom.length > BucketCategory.MAX_CUSTOM_LENGTH) ->
                BucketValidationError.CategoryInvalid
            else -> null
        }
    }

    /** Trims text and resolves a custom name that equals a built-in key to that built-in. */
    fun normalize(edit: BucketEdit): BucketEdit = edit.copy(
        title = edit.title.trim(),
        description = edit.description.trim(),
        notes = edit.notes.trim(),
        category = BucketCategory.parse(edit.category.storageKey),
    )
}

sealed class BucketException(message: String) : Exception(message) {
    class NoActiveSpace : BucketException("No active couple space")
    class NotFound : BucketException("Item not found")

    /** A "just me" item of the other partner: visible, but only its owner can change it. */
    class NotYours : BucketException("Only the owner can change this item")
    class Invalid(val error: BucketValidationError) : BucketException("Invalid item: $error")
}
