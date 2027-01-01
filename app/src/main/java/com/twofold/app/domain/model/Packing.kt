package com.twofold.app.domain.model

import java.time.Instant

/**
 * What kind of thing a packing item is. The key is what is stored; never rename a key. The declaration order is the
 * order the categories are listed in on a packing list, with [OTHER] last.
 */
enum class PackingCategory(val key: String) {
    CLOTHING("clothing"),
    TOILETRIES("toiletries"),
    ELECTRONICS("electronics"),
    DOCUMENTS("documents"),
    MEDICINES("medicines"),
    ACCESSORIES("accessories"),
    OTHER("other"),
    ;

    companion object {
        fun fromKey(key: String?): PackingCategory? = entries.firstOrNull { it.key == key }
    }
}

/** One thing to pack for a trip. Shared by both partners; either can tick it off. */
data class PackingItem(
    val id: String,
    val tripId: String,
    val name: String,
    val packed: Boolean,
    /** Items saved before categories existed read as [PackingCategory.OTHER]. */
    val category: PackingCategory = PackingCategory.OTHER,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
    /** The category typed under "Custom" (then [category] is OTHER); belongs to this item only. */
    val customCategory: String? = null,
)

/** A name and its category: what a template holds and what is added to a list. */
data class PackingEntry(val name: String, val category: PackingCategory = PackingCategory.OTHER)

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

/** The items of one category, still-to-pack first, with how many of them are packed. */
data class PackingGroup(
    val category: PackingCategory,
    val items: List<PackingItem>,
    /** Set for the group of items that share one typed "Custom" category; null for the listed categories. */
    val customLabel: String? = null,
) {
    val progress: PackingProgress get() = PackingLogic.progress(items)
}

object PackingLogic {
    /** Still to pack first (oldest first, so the list keeps the order it was written in), then packed ones. */
    fun ordered(items: List<PackingItem>): List<PackingItem> = items.sortedWith(
        compareBy<PackingItem> { it.packed }
            .thenBy { if (it.packed) 0L else it.createdAt.toEpochMilli() }
            .thenBy { it.name.lowercase() }
            .thenBy { it.id },
    )

    /**
     * The list split by category, in the built-in category order ("Other" last), leaving out categories with nothing
     * in them. Inside a category the items are in [ordered] order.
     */
    fun grouped(items: List<PackingItem>): List<PackingGroup> {
        val byCategory = items.filter { it.customCategory == null }.groupBy { it.category }
        val listed = PackingCategory.entries.mapNotNull { category ->
            byCategory[category]?.let { PackingGroup(category, ordered(it)) }
        }
        // Items with their own typed category come after the listed ones, one group per distinct text.
        val custom = items.filter { it.customCategory != null }
            .groupBy { it.customCategory!!.lowercase() }
            .values
            .map { PackingGroup(PackingCategory.OTHER, ordered(it), customLabel = it.first().customCategory) }
            .sortedBy { it.customLabel!!.lowercase() }
        return listed + custom
    }

    fun progress(items: List<PackingItem>): PackingProgress = PackingProgress(items.count { it.packed }, items.size)

    /**
     * Which of the [wanted] names are worth adding to a list that already holds [existing]: cleaned, blanks removed,
     * and anything already on the list (or repeated in [wanted]) left out, ignoring upper/lower case. Order is kept.
     */
    fun namesToAdd(existing: Collection<String>, wanted: List<String>): List<String> =
        entriesToAdd(existing, wanted.map { PackingEntry(it) }).map { it.name }

    /** Like [namesToAdd], for entries: the first occurrence of a name wins, and keeps its category. */
    fun entriesToAdd(existing: Collection<String>, wanted: List<PackingEntry>): List<PackingEntry> {
        val seen = existing.mapTo(HashSet()) { PackingValidation.clean(it).lowercase() }
        val result = mutableListOf<PackingEntry>()
        for (raw in wanted) {
            val name = PackingValidation.clean(raw.name)
            if (name.isNotEmpty() && seen.add(name.lowercase())) result += PackingEntry(name, raw.category)
        }
        return result
    }

}

/** A reusable packing list ("Beach weekend") that can be added to any trip. Shared by both partners. */
data class PackingTemplate(
    val id: String,
    val name: String,
    val items: List<PackingEntry>,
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

    /** Separates the category from the name in the stored text: `clothing|Rain jacket`. */
    private const val CATEGORY_SEPARATOR = '|'

    /**
     * Mirrors `firestore.rules` (validPackingTemplate). The rules cannot look inside a list, so the items are stored
     * as one text and the rules limit its total size; the per-item limit here is what keeps each entry sensible.
     */
    fun validate(name: String, items: List<PackingEntry>): TemplateValidationError? {
        val cleanName = PackingValidation.clean(name)
        val cleanItems = normalizeItems(items)
        return when {
            cleanName.isEmpty() -> TemplateValidationError.NameEmpty
            cleanName.length > MAX_NAME -> TemplateValidationError.NameTooLong
            cleanItems.isEmpty() -> TemplateValidationError.NoItems
            cleanItems.size > MAX_ITEMS -> TemplateValidationError.TooManyItems
            cleanItems.any { it.name.length > PackingValidation.MAX_NAME } -> TemplateValidationError.ItemTooLong
            else -> null
        }
    }

    fun normalizeName(name: String): String = PackingValidation.clean(name)

    /** Cleaned, blanks removed, repeats (any case) removed, order and categories kept. */
    fun normalizeItems(items: List<PackingEntry>): List<PackingEntry> = PackingLogic.entriesToAdd(emptyList(), items)

    /**
     * The text form stored in Firestore and Room: one item per line. An item in a category other than "other" is written
     * `category|name`. A plain `name` line means "other". A name that itself contains `|` is always written with its
     * category (even "other"), so reading it back can never mistake part of the name for a category.
     */
    fun toStorageText(items: List<PackingEntry>): String = normalizeItems(items).joinToString("\n") { entry ->
        if (entry.category == PackingCategory.OTHER && CATEGORY_SEPARATOR !in entry.name) {
            entry.name
        } else {
            entry.category.key + CATEGORY_SEPARATOR + entry.name
        }
    }

    /** Reads [toStorageText] back. Older templates (names only) read as "other". */
    fun fromStorageText(text: String): List<PackingEntry> {
        if (text.isEmpty()) return emptyList()
        return text.split('\n').map { line ->
            val separator = line.indexOf(CATEGORY_SEPARATOR)
            val category = if (separator > 0) PackingCategory.fromKey(line.substring(0, separator)) else null
            if (category != null) PackingEntry(line.substring(separator + 1), category) else PackingEntry(line)
        }
    }
}

sealed class TemplateException(message: String) : Exception(message) {
    class NoActiveSpace : TemplateException("No active couple space")
    class NotFound : TemplateException("Template not found")
    class Invalid(val error: TemplateValidationError) : TemplateException("Invalid template: $error")
}
