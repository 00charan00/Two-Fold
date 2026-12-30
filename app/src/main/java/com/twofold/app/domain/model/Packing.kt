package com.twofold.app.domain.model

import java.time.Instant

/** One thing to pack for a trip. Shared by both partners; either can tick it off. */
data class PackingItem(
    val id: String,
    val tripId: String,
    val name: String,
    val packed: Boolean,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

enum class PackingValidationError {
    NameEmpty,
    NameTooLong,
}

object PackingValidation {
    const val MAX_NAME = 80

    /** Mirrors the limit in `firestore.rules` (validPackingItem). */
    fun validateName(name: String): PackingValidationError? = when {
        clean(name).isEmpty() -> PackingValidationError.NameEmpty
        clean(name).length > MAX_NAME -> PackingValidationError.NameTooLong
        else -> null
    }

    /** Trims, and turns any line break into a space so a name is always one line. */
    fun clean(name: String): String = name.replace('\n', ' ').replace('\r', ' ').trim()
}

sealed class PackingException(message: String) : Exception(message) {
    class NoActiveSpace : PackingException("No active couple space")
    class NotFound : PackingException("Packing item not found")
    class TripNotFound : PackingException("Trip not found")
    class Invalid(val error: PackingValidationError) : PackingException("Invalid packing item: $error")
}

/** How much of a list is packed. */
data class PackingProgress(val packed: Int, val total: Int) {
    val percent: Int get() = if (total == 0) 0 else packed * 100 / total
    val isComplete: Boolean get() = total > 0 && packed == total
}

object PackingLogic {
    /** Still to pack first (oldest first, so the list keeps the order it was written in), then packed ones. */
    fun ordered(items: List<PackingItem>): List<PackingItem> = items.sortedWith(
        compareBy<PackingItem> { it.packed }
            .thenBy { if (it.packed) 0L else it.createdAt.toEpochMilli() }
            .thenBy { it.name.lowercase() }
            .thenBy { it.id },
    )

    fun progress(items: List<PackingItem>): PackingProgress = PackingProgress(items.count { it.packed }, items.size)

    /**
     * Which of the [wanted] names are worth adding to a list that already holds [existing]: cleaned, blanks removed,
     * and anything already on the list (or repeated in [wanted]) left out, ignoring upper/lower case. Order is kept.
     */
    fun namesToAdd(existing: Collection<String>, wanted: List<String>): List<String> {
        val seen = existing.mapTo(HashSet()) { PackingValidation.clean(it).lowercase() }
        val result = mutableListOf<String>()
        for (raw in wanted) {
            val name = PackingValidation.clean(raw)
            if (name.isNotEmpty() && seen.add(name.lowercase())) result += name
        }
        return result
    }
}

/** A reusable packing list ("Beach weekend") that can be added to any trip. Shared by both partners. */
data class PackingTemplate(
    val id: String,
    val name: String,
    val items: List<String>,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

enum class TemplateValidationError {
    NameEmpty,
    NameTooLong,
    NoItems,
    TooManyItems,
    ItemTooLong,
}

object TemplateValidation {
    const val MAX_NAME = 60
    const val MAX_ITEMS = 100

    /**
     * Mirrors `firestore.rules` (validPackingTemplate). The rules cannot look inside a list, so the items are stored
     * as one text and the rules limit its total size; the per-item limit here is what keeps each entry sensible.
     */
    fun validate(name: String, items: List<String>): TemplateValidationError? {
        val cleanName = PackingValidation.clean(name)
        val cleanItems = normalizeItems(items)
        return when {
            cleanName.isEmpty() -> TemplateValidationError.NameEmpty
            cleanName.length > MAX_NAME -> TemplateValidationError.NameTooLong
            cleanItems.isEmpty() -> TemplateValidationError.NoItems
            cleanItems.size > MAX_ITEMS -> TemplateValidationError.TooManyItems
            cleanItems.any { it.length > PackingValidation.MAX_NAME } -> TemplateValidationError.ItemTooLong
            else -> null
        }
    }

    fun normalizeName(name: String): String = PackingValidation.clean(name)

    /** Cleaned, blanks removed, repeats (any case) removed, order kept. */
    fun normalizeItems(items: List<String>): List<String> = PackingLogic.namesToAdd(emptyList(), items)

    /** The text form stored in Firestore and Room: one item per line. Items never contain a line break. */
    fun toStorageText(items: List<String>): String = normalizeItems(items).joinToString("\n")

    fun fromStorageText(text: String): List<String> = if (text.isEmpty()) emptyList() else text.split('\n')
}

sealed class TemplateException(message: String) : Exception(message) {
    class NoActiveSpace : TemplateException("No active couple space")
    class NotFound : TemplateException("Template not found")
    class Invalid(val error: TemplateValidationError) : TemplateException("Invalid template: $error")
}
