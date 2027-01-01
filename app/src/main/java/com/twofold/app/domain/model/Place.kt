package com.twofold.app.domain.model

import com.twofold.app.domain.text.CustomCategory
import java.time.Instant
import java.time.LocalDate

/** What kind of place it is. The key is what is stored; never rename a key (old data would stop matching). */
enum class PlaceCategory(val key: String) {
    RESTAURANT("restaurant"),
    CAFE("cafe"),
    ATTRACTION("attraction"),
    PARK("park"),
    BEACH("beach"),
    SHOPPING("shopping"),
    ADVENTURE("adventure"),
    ENTERTAINMENT("entertainment"),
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
 * A place the couple wants to go to or has been to. A place is either [ItemScope.SHARED] (both partners see and edit it)
 * or [ItemScope.PERSONAL] (only [ownerUid] sees it); the scope is chosen when the place is added and never changes.
 * There are no photos and no map data: the name and the free-text [area] / [address] are enough for the phone's own
 * maps app to find it (see [PlaceLogic.mapsSearchText]).
 *
 * [plannedOn] and [visitedOn] are calendar dates (no time of day). A place still to visit may have a [plannedOn] date; a
 * visited one has a [visitedOn] date and a [rating] of 0 (not rated) to 5. The fields that do not apply are always cleared.
 */
data class Place(
    val id: String,
    val scope: ItemScope,
    val ownerUid: String,
    val name: String,
    val category: PlaceCategory,
    val area: String,
    val address: String,
    /**
     * An optional `https` link to the exact place (for example from Google Maps: Share, then Copy link). When there is one,
     * "Open in Maps" opens it, so the exact place is shown rather than a search. Empty when none was given.
     */
    val mapLink: String = "",
    val notes: String,
    val status: PlaceStatus,
    val plannedOn: LocalDate?,
    val visitedOn: LocalDate?,
    val rating: Int,
    val favourite: Boolean,
    /** Who added it; shown as "Added by ...". */
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
    /** The category typed under "Custom" (then [category] is [PlaceCategory.OTHER]); belongs to this place only. */
    val customCategory: String? = null,
)

/** The user-editable part of a place. */
data class PlaceEdit(
    val name: String,
    val category: PlaceCategory = PlaceCategory.OTHER,
    val area: String = "",
    val address: String = "",
    val notes: String = "",
    val status: PlaceStatus = PlaceStatus.WANT,
    val plannedOn: LocalDate? = null,
    val visitedOn: LocalDate? = null,
    val rating: Int = 0,
    val favourite: Boolean = false,
    /** What was pasted into the map-link box; [PlaceValidation] pulls the link out of it. */
    val mapLink: String = "",
    /** Text typed under "Custom"; only kept when [category] is [PlaceCategory.OTHER]. */
    val customCategory: String? = null,
)

/** A new place: who can see it, and its content. */
data class PlaceDraft(val scope: ItemScope, val edit: PlaceEdit)

enum class PlaceValidationError {
    NameEmpty,
    NameTooLong,
    AreaTooLong,
    AddressTooLong,
    NotesTooLong,
    RatingOutOfRange,

    /** Something was typed in the map-link box but it contains no `https` link. */
    MapLinkInvalid,
    MapLinkTooLong,
}

object PlaceValidation {
    const val MAX_NAME = 80
    const val MAX_AREA = 80
    const val MAX_ADDRESS = 200
    const val MAX_NOTES = 2000
    const val MAX_RATING = 5
    const val MAX_MAP_LINK = 500

    /** The first `https` link in [text], or null if there is none. Share sheets paste "Name https://...", so the link is picked out. */
    fun extractMapLink(text: String): String? = HTTPS_LINK.find(text)?.value

    private val HTTPS_LINK = Regex("""https://\S+""")

    fun validate(edit: PlaceEdit): PlaceValidationError? = when {
        edit.name.trim().isEmpty() -> PlaceValidationError.NameEmpty
        edit.name.trim().length > MAX_NAME -> PlaceValidationError.NameTooLong
        edit.area.trim().length > MAX_AREA -> PlaceValidationError.AreaTooLong
        edit.address.trim().length > MAX_ADDRESS -> PlaceValidationError.AddressTooLong
        edit.notes.trim().length > MAX_NOTES -> PlaceValidationError.NotesTooLong
        edit.rating !in 0..MAX_RATING -> PlaceValidationError.RatingOutOfRange
        edit.mapLink.isNotBlank() && extractMapLink(edit.mapLink) == null -> PlaceValidationError.MapLinkInvalid
        (extractMapLink(edit.mapLink)?.length ?: 0) > MAX_MAP_LINK -> PlaceValidationError.MapLinkTooLong
        else -> null
    }

    /**
     * Trims the text and keeps only what applies to the status: a place still to visit has no visit date and no rating;
     * a visited place no longer has a planned date.
     */
    fun normalize(edit: PlaceEdit): PlaceEdit {
        val trimmed = edit.copy(
            name = edit.name.trim(),
            area = edit.area.trim(),
            address = edit.address.trim(),
            notes = edit.notes.trim(),
            mapLink = extractMapLink(edit.mapLink).orEmpty(),
            customCategory = if (edit.category == PlaceCategory.OTHER) {
                CustomCategory.customText(CustomCategory.encode(PlaceCategory.OTHER.key, edit.customCategory))
            } else {
                null
            },
        )
        return when (trimmed.status) {
            PlaceStatus.WANT -> trimmed.copy(visitedOn = null, rating = 0)
            PlaceStatus.VISITED -> trimmed.copy(plannedOn = null)
        }
    }
}

sealed class PlaceException(message: String) : Exception(message) {
    class NoActiveSpace : PlaceException("No active couple space")
    class NotFound : PlaceException("Place not found")

    /** A "just me" place of the other partner: visible, but only its owner can change it. */
    class NotYours : PlaceException("Only the owner can change this place")
    class Invalid(val error: PlaceValidationError) : PlaceException("Invalid place: $error")
}

/** Who added the place. */
enum class AddedByFilter { ANYONE, ME, PARTNER }

enum class PlaceSort {
    /** Still-to-visit first (favourites, then soonest planned date), then visited (most recent first). */
    DEFAULT,

    /** Newest added first, whatever the status. */
    RECENT,
}

/** What the list is narrowed down to, and how it is ordered. */
data class PlaceFilter(
    val status: PlaceStatus? = null,
    val category: PlaceCategory? = null,
    val scope: ScopeFilter = ScopeFilter.ALL,
    val addedBy: AddedByFilter = AddedByFilter.ANYONE,
    val favouritesOnly: Boolean = false,
    val plannedOnly: Boolean = false,
    val query: String = "",
    val sort: PlaceSort = PlaceSort.DEFAULT,
) {
    /** True when something narrows the list (the sort order alone does not). */
    val isActive: Boolean
        get() = status != null || category != null || scope != ScopeFilter.ALL || addedBy != AddedByFilter.ANYONE ||
            favouritesOnly || plannedOnly || query.isNotBlank()
}

data class PlaceStats(val total: Int, val want: Int, val visited: Int, val favourites: Int)

/** Pure functions about places. `myUid` is the signed-in person, needed to tell "added by me" from "added by my partner". */
object PlaceLogic {
    fun matches(place: Place, filter: PlaceFilter, myUid: String?): Boolean {
        if (filter.status != null && place.status != filter.status) return false
        if (filter.category != null && place.category != filter.category) return false
        if (!filter.scope.matches(place.scope)) return false
        when (filter.addedBy) {
            AddedByFilter.ANYONE -> Unit
            AddedByFilter.ME -> if (place.createdBy != myUid) return false
            AddedByFilter.PARTNER -> if (place.createdBy == myUid) return false
        }
        if (filter.favouritesOnly && !place.favourite) return false
        if (filter.plannedOnly && place.plannedOn == null) return false
        val q = filter.query.trim()
        if (q.isNotEmpty()) {
            val hit = listOf(place.name, place.area, place.address, place.notes).any { it.contains(q, ignoreCase = true) }
            if (!hit) return false
        }
        return true
    }

    /**
     * Default order: places still to visit first, then the ones already visited. Within each group favourites lead; places
     * to visit then run soonest planned date first (unplanned last) and visited places most recent first (no known date
     * last). Ties fall back to name, then id, so the order never jumps around.
     */
    fun ordered(places: List<Place>, sort: PlaceSort = PlaceSort.DEFAULT): List<Place> = when (sort) {
        PlaceSort.RECENT -> places.sortedWith(compareByDescending<Place> { it.createdAt }.thenBy { it.name.lowercase() }.thenBy { it.id })
        PlaceSort.DEFAULT -> {
            val epoch = LocalDate.of(1970, 1, 1)
            val far = LocalDate.of(9999, 12, 31)
            places.sortedWith(
                compareBy<Place> { it.status.ordinal }
                    .thenByDescending { it.favourite }
                    .thenBy { if (it.status == PlaceStatus.WANT) it.plannedOn ?: far else far }
                    .thenByDescending { if (it.status == PlaceStatus.VISITED) it.visitedOn ?: epoch else epoch }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id },
            )
        }
    }

    fun apply(places: List<Place>, filter: PlaceFilter, myUid: String?): List<Place> =
        ordered(places.filter { matches(it, filter, myUid) }, filter.sort)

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
