package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate

/** What kind of place it is. The key is what is stored; never rename a key (old data would stop matching). */
enum class PlaceCategory(val key: String) {
    RESTAURANT("restaurant"),
    CAFE("cafe"),
    PARK("park"),
    MUSEUM("museum"),
    SHOPPING("shopping"),
    NIGHTLIFE("nightlife"),
    VIEWPOINT("viewpoint"),
    STAY("stay"),
    EVENT("event"),
    OTHER("other");

    companion object {
        fun fromKey(key: String?): PlaceCategory? = entries.firstOrNull { it.key == key }
    }
}

/** Where a place is in the couple's story: somewhere they want to go, or somewhere they have been. */
enum class PlaceStatus(val key: String) {
    WANT("want"),
    VISITED("visited");

    companion object {
        fun fromKey(key: String?): PlaceStatus? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A place the couple wants to go to or has been to. Places are always shared: both partners can see and edit them.
 * There are no photos and no map data: the name and the free-text [area] / [address] are enough for the phone's own
 * maps app to find it (see [PlaceLogic.mapsSearchText]).
 *
 * [visitedOn] is a calendar date (no time of day), and [rating] is 0 (not rated) to 5; both only mean something once
 * the place is [PlaceStatus.VISITED] and are always cleared while it is still [PlaceStatus.WANT].
 */
data class Place(
    val id: String,
    val name: String,
    val category: PlaceCategory,
    val area: String,
    val address: String,
    val notes: String,
    val status: PlaceStatus,
    val visitedOn: LocalDate?,
    val rating: Int,
    val favourite: Boolean,
    /** Who added it; shown as "Added by ...". */
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

/** The user-editable part of a place. */
data class PlaceEdit(
    val name: String,
    val category: PlaceCategory = PlaceCategory.OTHER,
    val area: String = "",
    val address: String = "",
    val notes: String = "",
    val status: PlaceStatus = PlaceStatus.WANT,
    val visitedOn: LocalDate? = null,
    val rating: Int = 0,
    val favourite: Boolean = false,
)

enum class PlaceValidationError {
    NameEmpty,
    NameTooLong,
    AreaTooLong,
    AddressTooLong,
    NotesTooLong,
    RatingOutOfRange,
}

object PlaceValidation {
    const val MAX_NAME = 80
    const val MAX_AREA = 80
    const val MAX_ADDRESS = 200
    const val MAX_NOTES = 2000
    const val MAX_RATING = 5

    fun validate(edit: PlaceEdit): PlaceValidationError? = when {
        edit.name.trim().isEmpty() -> PlaceValidationError.NameEmpty
        edit.name.trim().length > MAX_NAME -> PlaceValidationError.NameTooLong
        edit.area.trim().length > MAX_AREA -> PlaceValidationError.AreaTooLong
        edit.address.trim().length > MAX_ADDRESS -> PlaceValidationError.AddressTooLong
        edit.notes.trim().length > MAX_NOTES -> PlaceValidationError.NotesTooLong
        edit.rating !in 0..MAX_RATING -> PlaceValidationError.RatingOutOfRange
        else -> null
    }

    /** Trims the text, and drops the visit date and rating of a place that has not been visited yet. */
    fun normalize(edit: PlaceEdit): PlaceEdit {
        val trimmed = edit.copy(
            name = edit.name.trim(),
            area = edit.area.trim(),
            address = edit.address.trim(),
            notes = edit.notes.trim(),
        )
        return if (trimmed.status == PlaceStatus.WANT) trimmed.copy(visitedOn = null, rating = 0) else trimmed
    }
}

sealed class PlaceException(message: String) : Exception(message) {
    class NoActiveSpace : PlaceException("No active couple space")
    class NotFound : PlaceException("Place not found")
    class Invalid(val error: PlaceValidationError) : PlaceException("Invalid place: $error")
}

/** What the list is narrowed down to. */
data class PlaceFilter(
    val status: PlaceStatus? = null,
    val category: PlaceCategory? = null,
    val favouritesOnly: Boolean = false,
    val query: String = "",
) {
    val isActive: Boolean get() = status != null || category != null || favouritesOnly || query.isNotBlank()
}

data class PlaceStats(val total: Int, val want: Int, val visited: Int, val favourites: Int)

/** Pure functions about places. */
object PlaceLogic {
    fun matches(place: Place, filter: PlaceFilter): Boolean {
        if (filter.status != null && place.status != filter.status) return false
        if (filter.category != null && place.category != filter.category) return false
        if (filter.favouritesOnly && !place.favourite) return false
        val q = filter.query.trim()
        if (q.isNotEmpty()) {
            val hit = listOf(place.name, place.area, place.address, place.notes).any { it.contains(q, ignoreCase = true) }
            if (!hit) return false
        }
        return true
    }

    /**
     * Places still to go to come first, then the ones already visited. Within each group favourites lead; visited
     * places then run most recent first (those with no known date last). Ties fall back to name, then id, so the
     * order never jumps around.
     */
    fun ordered(places: List<Place>): List<Place> {
        val epoch = LocalDate.of(1970, 1, 1)
        return places.sortedWith(
            compareBy<Place> { it.status.ordinal }
                .thenByDescending { it.favourite }
                .thenByDescending { if (it.status == PlaceStatus.VISITED) it.visitedOn ?: epoch else epoch }
                .thenBy { it.name.lowercase() }
                .thenBy { it.id },
        )
    }

    fun apply(places: List<Place>, filter: PlaceFilter): List<Place> = ordered(places.filter { matches(it, filter) })

    fun stats(places: List<Place>): PlaceStats = PlaceStats(
        total = places.size,
        want = places.count { it.status == PlaceStatus.WANT },
        visited = places.count { it.status == PlaceStatus.VISITED },
        favourites = places.count { it.favourite },
    )

    /** Categories that are actually in use, in the built-in order, for the filter menu. */
    fun categoriesInUse(places: List<Place>): List<PlaceCategory> {
        val used = places.mapTo(HashSet()) { it.category }
        return PlaceCategory.entries.filter { it in used }
    }

    /**
     * The text handed to the phone's maps app: the name plus the address (or, failing that, the area), so the search
     * finds the right place. No data leaves the app except through the user tapping "Open in Maps".
     */
    fun mapsSearchText(place: Place): String =
        listOf(place.name, place.address.ifBlank { place.area }).filter { it.isNotBlank() }.joinToString(", ")
}
