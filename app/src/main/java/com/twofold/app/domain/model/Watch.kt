package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

/** What kind of title it is. The key is what is stored; never rename a key (old data would stop matching). */
enum class WatchType(val key: String) {
    MOVIE("movie"),
    SERIES("series"),
    WEB_SERIES("web_series"),
    DOCUMENTARY("documentary"),
    OTHER("other");

    companion object {
        fun fromKey(key: String?): WatchType? = entries.firstOrNull { it.key == key }
    }
}

/** Where a title is for the couple. The declaration order is the order used for sorting and menus. */
enum class WatchStatus(val key: String) {
    WANT("want"),
    WATCHING("watching"),
    WATCHED("watched"),
    ON_HOLD("on_hold"),
    DROPPED("dropped");

    companion object {
        fun fromKey(key: String?): WatchStatus? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A movie, series or other title on the couple's watchlist. Text only: no posters and no movie database, everything is
 * typed in by the couple. Like places it is either [ItemScope.SHARED] (both see and edit it) or [ItemScope.PERSONAL]
 * (only [ownerUid] sees it); the scope is chosen when the title is added and never changes.
 *
 * [genre], [language] and [platform] are free text (so the couple's own words work); the filter menus offer the values
 * already in use. [rating] is 0 (not rated) to 5 and only exists once the title is no longer just "want to watch";
 * [watchedOn] is a date (no time of day) and only exists while [status] is [WatchStatus.WATCHED]. [notes] is the review.
 */
data class WatchItem(
    val id: String,
    val scope: ItemScope,
    val ownerUid: String,
    val title: String,
    val type: WatchType,
    val genre: String,
    val language: String,
    val platform: String,
    val releaseYear: Int?,
    val description: String,
    val notes: String,
    val status: WatchStatus,
    val rating: Int,
    val watchedOn: LocalDate?,
    /** Who added it; shown as "Added by ...". */
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

/** The user-editable part of a watchlist entry. */
data class WatchEdit(
    val title: String,
    val type: WatchType = WatchType.MOVIE,
    val genre: String = "",
    val language: String = "",
    val platform: String = "",
    val releaseYear: Int? = null,
    val description: String = "",
    val notes: String = "",
    val status: WatchStatus = WatchStatus.WANT,
    val rating: Int = 0,
    val watchedOn: LocalDate? = null,
)

/** A new entry: who can see it, and its content. */
data class WatchDraft(val scope: ItemScope, val edit: WatchEdit)

enum class WatchValidationError {
    TitleEmpty,
    TitleTooLong,
    GenreTooLong,
    LanguageTooLong,
    PlatformTooLong,
    YearOutOfRange,
    DescriptionTooLong,
    NotesTooLong,
    RatingOutOfRange,
}

object WatchValidation {
    const val MAX_TITLE = 100
    const val MAX_GENRE = 40
    const val MAX_LANGUAGE = 40
    const val MAX_PLATFORM = 40
    const val MAX_DESCRIPTION = 500
    const val MAX_NOTES = 2000
    const val MAX_RATING = 5
    const val MIN_YEAR = 1888
    const val MAX_YEAR = 2100

    fun validate(edit: WatchEdit): WatchValidationError? = when {
        edit.title.trim().isEmpty() -> WatchValidationError.TitleEmpty
        edit.title.trim().length > MAX_TITLE -> WatchValidationError.TitleTooLong
        edit.genre.trim().length > MAX_GENRE -> WatchValidationError.GenreTooLong
        edit.language.trim().length > MAX_LANGUAGE -> WatchValidationError.LanguageTooLong
        edit.platform.trim().length > MAX_PLATFORM -> WatchValidationError.PlatformTooLong
        edit.releaseYear != null && edit.releaseYear !in MIN_YEAR..MAX_YEAR -> WatchValidationError.YearOutOfRange
        edit.description.trim().length > MAX_DESCRIPTION -> WatchValidationError.DescriptionTooLong
        edit.notes.trim().length > MAX_NOTES -> WatchValidationError.NotesTooLong
        edit.rating !in 0..MAX_RATING -> WatchValidationError.RatingOutOfRange
        else -> null
    }

    /**
     * What survives a status: a title still to watch has no rating and no watched date; only a watched title keeps the
     * date it was watched. The rating stays for every other status (a dropped film can still get one star).
     */
    fun progress(status: WatchStatus, watchedOn: LocalDate?, rating: Int): Pair<LocalDate?, Int> = when (status) {
        WatchStatus.WANT -> null to 0
        WatchStatus.WATCHED -> watchedOn to rating
        else -> null to rating
    }

    /** Trims the text and keeps only what applies to the status (see [progress]). */
    fun normalize(edit: WatchEdit): WatchEdit {
        val (watchedOn, rating) = progress(edit.status, edit.watchedOn, edit.rating)
        return edit.copy(
            title = edit.title.trim(),
            genre = edit.genre.trim(),
            language = edit.language.trim(),
            platform = edit.platform.trim(),
            description = edit.description.trim(),
            notes = edit.notes.trim(),
            watchedOn = watchedOn,
            rating = rating,
        )
    }
}

sealed class WatchException(message: String) : Exception(message) {
    class NoActiveSpace : WatchException("No active couple space")
    class NotFound : WatchException("Watchlist entry not found")

    /** A "just me" entry of the other partner: visible, but only its owner can change it. */
    class NotYours : WatchException("Only the owner can change this entry")
    class Invalid(val error: WatchValidationError) : WatchException("Invalid watchlist entry: $error")
}

/** Who added the entry. */
enum class WatchAddedBy { ANYONE, ME, PARTNER }

enum class WatchSort {
    /** Newest added first. */
    RECENT,

    /** A to Z by title. */
    ALPHABETICAL,

    /** Watch history: most recently watched first, titles with no watched date after them. */
    WATCHED,
}

/** What the list is narrowed down to, and how it is ordered. Text filters compare ignoring case. */
data class WatchFilter(
    val status: WatchStatus? = null,
    val type: WatchType? = null,
    val genre: String? = null,
    val language: String? = null,
    val platform: String? = null,
    val scope: ScopeFilter = ScopeFilter.ALL,
    val addedBy: WatchAddedBy = WatchAddedBy.ANYONE,
    val query: String = "",
    val sort: WatchSort = WatchSort.RECENT,
) {
    /** True when something narrows the list (the sort order alone does not). */
    val isActive: Boolean
        get() = status != null || type != null || genre != null || language != null || platform != null ||
            scope != ScopeFilter.ALL || addedBy != WatchAddedBy.ANYONE || query.isNotBlank()
}

data class WatchStats(val total: Int, val want: Int, val watching: Int, val watched: Int)

/** Narrows the random picker. Null means "anything". */
data class PickerCriteria(
    val type: WatchType? = null,
    val genre: String? = null,
    val language: String? = null,
)

/** Pure functions about the watchlist. `myUid` is the signed-in person, to tell "added by me" from "my partner". */
object WatchLogic {
    fun matches(item: WatchItem, filter: WatchFilter, myUid: String?): Boolean {
        if (filter.status != null && item.status != filter.status) return false
        if (filter.type != null && item.type != filter.type) return false
        if (filter.genre != null && !item.genre.equals(filter.genre, ignoreCase = true)) return false
        if (filter.language != null && !item.language.equals(filter.language, ignoreCase = true)) return false
        if (filter.platform != null && !item.platform.equals(filter.platform, ignoreCase = true)) return false
        if (!filter.scope.matches(item.scope)) return false
        when (filter.addedBy) {
            WatchAddedBy.ANYONE -> Unit
            WatchAddedBy.ME -> if (item.createdBy != myUid) return false
            WatchAddedBy.PARTNER -> if (item.createdBy == myUid) return false
        }
        val q = filter.query.trim()
        if (q.isNotEmpty()) {
            val hit = listOf(item.title, item.genre, item.platform, item.description, item.notes)
                .any { it.contains(q, ignoreCase = true) }
            if (!hit) return false
        }
        return true
    }

    /** Ties always fall back to title, then id, so the order never jumps around. */
    fun ordered(items: List<WatchItem>, sort: WatchSort = WatchSort.RECENT): List<WatchItem> = when (sort) {
        WatchSort.RECENT ->
            items.sortedWith(compareByDescending<WatchItem> { it.createdAt }.thenBy { it.title.lowercase() }.thenBy { it.id })
        WatchSort.ALPHABETICAL ->
            items.sortedWith(compareBy<WatchItem> { it.title.lowercase() }.thenBy { it.id })
        WatchSort.WATCHED -> {
            val epoch = LocalDate.of(1970, 1, 1)
            items.sortedWith(
                compareByDescending<WatchItem> { it.watchedOn != null }
                    .thenByDescending { it.watchedOn ?: epoch }
                    .thenByDescending { it.createdAt }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id },
            )
        }
    }

    fun apply(items: List<WatchItem>, filter: WatchFilter, myUid: String?): List<WatchItem> =
        ordered(items.filter { matches(it, filter, myUid) }, filter.sort)

    fun stats(items: List<WatchItem>): WatchStats = WatchStats(
        total = items.size,
        want = items.count { it.status == WatchStatus.WANT },
        watching = items.count { it.status == WatchStatus.WATCHING },
        watched = items.count { it.status == WatchStatus.WATCHED },
    )

    /** Genres in use (one spelling per genre, ignoring case), alphabetical, for the filter menu. */
    fun genresInUse(items: List<WatchItem>): List<String> = distinctText(items.map { it.genre })

    fun languagesInUse(items: List<WatchItem>): List<String> = distinctText(items.map { it.language })

    fun platformsInUse(items: List<WatchItem>): List<String> = distinctText(items.map { it.platform })

    private fun distinctText(values: List<String>): List<String> =
        values.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    /** The titles the random picker may choose from: still "want to watch" and matching [criteria]. */
    fun pickerCandidates(items: List<WatchItem>, criteria: PickerCriteria): List<WatchItem> = items.filter {
        it.status == WatchStatus.WANT &&
            (criteria.type == null || it.type == criteria.type) &&
            (criteria.genre == null || it.genre.equals(criteria.genre, ignoreCase = true)) &&
            (criteria.language == null || it.language.equals(criteria.language, ignoreCase = true))
    }

    /**
     * A random title from [candidates], or null when there is none. If [avoid] (the title just shown) is not the only
     * candidate it is left out, so "pick again" never repeats itself.
     */
    fun pick(candidates: List<WatchItem>, random: Random, avoid: String? = null): WatchItem? {
        val pool = candidates.filter { it.id != avoid }.ifEmpty { candidates }
        return if (pool.isEmpty()) null else pool[random.nextInt(pool.size)]
    }
}
