package com.twofold.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

class WatchModelTest {

    private fun item(
        id: String,
        title: String = "Title $id",
        type: WatchType = WatchType.MOVIE,
        genre: String = "",
        language: String = "",
        platform: String = "",
        status: WatchStatus = WatchStatus.WANT,
        rating: Int = 0,
        watchedOn: LocalDate? = null,
        scope: ItemScope = ItemScope.SHARED,
        createdBy: String = "alice",
        createdAtSeconds: Long = 100,
        description: String = "",
        notes: String = "",
    ) = WatchItem(
        id = id, scope = scope, ownerUid = createdBy, title = title, type = type, genre = genre, language = language,
        platform = platform, releaseYear = null, description = description, notes = notes, status = status,
        rating = rating, watchedOn = watchedOn, createdBy = createdBy, createdAt = Instant.ofEpochSecond(createdAtSeconds),
        updatedAt = Instant.ofEpochSecond(createdAtSeconds), pendingSync = false,
    )

    // ---- validation

    @Test
    fun validate_acceptsAMinimalAndAFullEntry() {
        assertNull(WatchValidation.validate(WatchEdit(title = "Dune")))
        assertNull(
            WatchValidation.validate(
                WatchEdit(
                    title = "x".repeat(100), genre = "g".repeat(40), language = "l".repeat(40), platform = "p".repeat(40),
                    releaseYear = 1888, description = "d".repeat(500), notes = "n".repeat(2000),
                    status = WatchStatus.WATCHED, rating = 5, watchedOn = LocalDate.of(2027, 1, 1),
                ),
            ),
        )
        assertNull(WatchValidation.validate(WatchEdit(title = "Future", releaseYear = 2100)))
    }

    @Test
    fun validate_reportsEachProblem() {
        fun error(edit: WatchEdit) = WatchValidation.validate(edit)
        assertEquals(WatchValidationError.TitleEmpty, error(WatchEdit(title = "   ")))
        assertEquals(WatchValidationError.TitleTooLong, error(WatchEdit(title = "x".repeat(101))))
        assertEquals(WatchValidationError.GenreTooLong, error(WatchEdit(title = "a", genre = "x".repeat(41))))
        assertEquals(WatchValidationError.LanguageTooLong, error(WatchEdit(title = "a", language = "x".repeat(41))))
        assertEquals(WatchValidationError.PlatformTooLong, error(WatchEdit(title = "a", platform = "x".repeat(41))))
        assertEquals(WatchValidationError.YearOutOfRange, error(WatchEdit(title = "a", releaseYear = 1887)))
        assertEquals(WatchValidationError.YearOutOfRange, error(WatchEdit(title = "a", releaseYear = 2101)))
        assertEquals(WatchValidationError.DescriptionTooLong, error(WatchEdit(title = "a", description = "x".repeat(501))))
        assertEquals(WatchValidationError.NotesTooLong, error(WatchEdit(title = "a", notes = "x".repeat(2001))))
        assertEquals(WatchValidationError.RatingOutOfRange, error(WatchEdit(title = "a", rating = 6)))
        assertEquals(WatchValidationError.RatingOutOfRange, error(WatchEdit(title = "a", rating = -1)))
    }

    @Test
    fun validate_measuresTheTrimmedText() {
        assertNull(WatchValidation.validate(WatchEdit(title = "  " + "x".repeat(100) + "  ")))
    }

    @Test
    fun progress_dropsWhatDoesNotApplyToTheStatus() {
        val day = LocalDate.of(2027, 3, 1)
        assertEquals(null to 0, WatchValidation.progress(WatchStatus.WANT, day, 4))
        assertEquals(day to 4, WatchValidation.progress(WatchStatus.WATCHED, day, 4))
        assertEquals(null to 4, WatchValidation.progress(WatchStatus.WATCHING, day, 4))
        assertEquals(null to 2, WatchValidation.progress(WatchStatus.DROPPED, day, 2))
        assertEquals(null to 3, WatchValidation.progress(WatchStatus.ON_HOLD, day, 3))
    }

    @Test
    fun normalize_trimsAndAppliesTheStatusRules() {
        val clean = WatchValidation.normalize(
            WatchEdit(
                title = "  Dune ", genre = " Sci-fi ", language = " English", platform = "Prime ", description = " d ", notes = " n ",
                status = WatchStatus.WANT, rating = 4, watchedOn = LocalDate.of(2027, 1, 1),
            ),
        )
        assertEquals("Dune", clean.title)
        assertEquals("Sci-fi", clean.genre)
        assertEquals("English", clean.language)
        assertEquals("Prime", clean.platform)
        assertEquals("d", clean.description)
        assertEquals("n", clean.notes)
        assertEquals(0, clean.rating)
        assertNull(clean.watchedOn)
    }

    // ---- filtering

    private val all = listOf(
        item("1", "Dune", WatchType.MOVIE, "Sci-fi", "English", "Prime", WatchStatus.WANT),
        item("2", "Dark", WatchType.SERIES, "Thriller", "German", "Netflix", WatchStatus.WATCHING, createdBy = "bob"),
        item("3", "Amélie", WatchType.MOVIE, "Romance", "French", "Netflix", WatchStatus.WATCHED, 5, LocalDate.of(2027, 2, 1)),
        item("4", "Planet Earth", WatchType.DOCUMENTARY, "Nature", "English", "Netflix", WatchStatus.DROPPED, scope = ItemScope.PERSONAL),
        item("5", "Mirzapur", WatchType.WEB_SERIES, "Crime", "Hindi", "Prime", WatchStatus.ON_HOLD, createdBy = "bob"),
    )

    private fun titles(filter: WatchFilter, me: String? = "alice") = WatchLogic.apply(all, filter, me).map { it.title }.toSet()

    @Test
    fun filter_byStatusTypeGenreLanguageAndPlatform_ignoringCase() {
        assertEquals(setOf("Dune"), titles(WatchFilter(status = WatchStatus.WANT)))
        assertEquals(setOf("Dark", "Mirzapur"), titles(WatchFilter(status = null, type = null, platform = null, language = null, genre = null, addedBy = WatchAddedBy.PARTNER)))
        assertEquals(setOf("Dune", "Amélie"), titles(WatchFilter(type = WatchType.MOVIE)))
        assertEquals(setOf("Dark"), titles(WatchFilter(genre = "thriller")))
        assertEquals(setOf("Dune", "Planet Earth"), titles(WatchFilter(language = "ENGLISH")))
        assertEquals(setOf("Dark", "Amélie", "Planet Earth"), titles(WatchFilter(platform = "netflix")))
    }

    @Test
    fun filter_combinesAllConditions() {
        assertEquals(setOf("Planet Earth"), titles(WatchFilter(platform = "Netflix", language = "English")))
        assertEquals(emptySet<String>(), titles(WatchFilter(platform = "Netflix", language = "Hindi")))
    }

    @Test
    fun filter_byScopeAndAddedBy() {
        assertEquals(setOf("Planet Earth"), titles(WatchFilter(scope = ScopeFilter.MINE)))
        assertEquals(setOf("Dune", "Dark", "Amélie", "Mirzapur"), titles(WatchFilter(scope = ScopeFilter.SHARED)))
        assertEquals(setOf("Dune", "Amélie", "Planet Earth"), titles(WatchFilter(addedBy = WatchAddedBy.ME)))
        assertEquals(setOf("Dark", "Mirzapur"), titles(WatchFilter(addedBy = WatchAddedBy.PARTNER)))
    }

    @Test
    fun filter_searchFindsTitleGenrePlatformDescriptionAndReview() {
        val withText = listOf(
            item("a", "Alpha", description = "A heist in Rome"),
            item("b", "Beta", notes = "Loved the ending"),
            item("c", "Gamma", genre = "Horror"),
            item("d", "Delta", platform = "Hotstar"),
        )
        fun hits(q: String) = WatchLogic.apply(withText, WatchFilter(query = q), "alice").map { it.title }
        assertEquals(listOf("Alpha"), hits("rome"))
        assertEquals(listOf("Beta"), hits("ENDING"))
        assertEquals(listOf("Gamma"), hits("horror"))
        assertEquals(listOf("Delta"), hits("hotstar"))
        assertEquals(4, hits("   ").size)
    }

    @Test
    fun filterIsActive_ignoresTheSortOrder() {
        assertFalse(WatchFilter(sort = WatchSort.ALPHABETICAL).isActive)
        assertTrue(WatchFilter(genre = "x").isActive)
        assertTrue(WatchFilter(query = "x").isActive)
        assertTrue(WatchFilter(addedBy = WatchAddedBy.ME).isActive)
    }

    // ---- ordering

    @Test
    fun order_recentIsNewestFirst_thenTitle() {
        val list = listOf(
            item("1", "B", createdAtSeconds = 10),
            item("2", "A", createdAtSeconds = 30),
            item("3", "C", createdAtSeconds = 30),
        )
        assertEquals(listOf("A", "C", "B"), WatchLogic.ordered(list, WatchSort.RECENT).map { it.title })
    }

    @Test
    fun order_alphabeticalIgnoresCase() {
        val list = listOf(item("1", "banana"), item("2", "Apple"), item("3", "cherry"))
        assertEquals(listOf("Apple", "banana", "cherry"), WatchLogic.ordered(list, WatchSort.ALPHABETICAL).map { it.title })
    }

    @Test
    fun order_watchHistoryIsMostRecentlyWatchedFirst_undatedLast() {
        val list = listOf(
            item("1", "Old", status = WatchStatus.WATCHED, watchedOn = LocalDate.of(2026, 1, 1)),
            item("2", "New", status = WatchStatus.WATCHED, watchedOn = LocalDate.of(2027, 6, 1)),
            item("3", "Undated", status = WatchStatus.WANT, createdAtSeconds = 500),
            item("4", "WatchedNoDate", status = WatchStatus.WATCHED, createdAtSeconds = 400),
        )
        assertEquals(listOf("New", "Old", "Undated", "WatchedNoDate"), WatchLogic.ordered(list, WatchSort.WATCHED).map { it.title })
    }

    // ---- stats and filter menus

    @Test
    fun stats_countsEachStatus() {
        val s = WatchLogic.stats(all)
        assertEquals(5, s.total)
        assertEquals(1, s.want)
        assertEquals(1, s.watching)
        assertEquals(1, s.watched)
    }

    @Test
    fun valuesInUse_areDistinctIgnoringCase_sorted_withoutBlanks() {
        val list = listOf(
            item("1", genre = "thriller"), item("2", genre = "Thriller"), item("3", genre = ""),
            item("4", genre = "Comedy"), item("5", genre = "  "),
        )
        assertEquals(listOf("Comedy", "thriller"), WatchLogic.genresInUse(list))
        assertEquals(listOf("English", "French"), WatchLogic.languagesInUse(listOf(item("1", language = "French"), item("2", language = "English"))))
        assertEquals(listOf("Netflix"), WatchLogic.platformsInUse(listOf(item("1", platform = "Netflix"), item("2", platform = "netflix"))))
    }

    // ---- random picker

    @Test
    fun pickerCandidates_areOnlyWantToWatch() {
        val ids = WatchLogic.pickerCandidates(all, PickerCriteria()).map { it.id }
        assertEquals(listOf("1"), ids)
    }

    @Test
    fun pickerCandidates_respectTypeGenreAndLanguage() {
        val list = listOf(
            item("1", type = WatchType.MOVIE, genre = "Comedy", language = "English"),
            item("2", type = WatchType.SERIES, genre = "Comedy", language = "English"),
            item("3", type = WatchType.MOVIE, genre = "Drama", language = "Hindi"),
            item("4", type = WatchType.MOVIE, genre = "comedy", language = "hindi", status = WatchStatus.WATCHED),
        )
        fun ids(c: PickerCriteria) = WatchLogic.pickerCandidates(list, c).map { it.id }.toSet()
        assertEquals(setOf("1", "2", "3"), ids(PickerCriteria()))
        assertEquals(setOf("1", "3"), ids(PickerCriteria(type = WatchType.MOVIE)))
        assertEquals(setOf("1", "2"), ids(PickerCriteria(genre = "COMEDY")))
        assertEquals(setOf("3"), ids(PickerCriteria(language = "hindi")))
        assertEquals(setOf("1"), ids(PickerCriteria(type = WatchType.MOVIE, genre = "Comedy", language = "English")))
        assertEquals(emptySet<String>(), ids(PickerCriteria(type = WatchType.DOCUMENTARY)))
    }

    @Test
    fun pick_returnsNullWhenThereIsNothingToChoose() {
        assertNull(WatchLogic.pick(emptyList(), Random(1)))
    }

    @Test
    fun pick_alwaysReturnsAnEntryFromTheList_andEventuallyEveryOne() {
        val list = listOf(item("1"), item("2"), item("3"))
        val random = Random(42)
        val seen = (1..200).map { WatchLogic.pick(list, random)!!.id }.toSet()
        assertEquals(setOf("1", "2", "3"), seen)
    }

    @Test
    fun pick_neverRepeatsTheTitleJustShown_unlessItIsTheOnlyOne() {
        val list = listOf(item("1"), item("2"), item("3"))
        val random = Random(7)
        repeat(100) { assertTrue(WatchLogic.pick(list, random, avoid = "2")!!.id != "2") }
        val only = listOf(item("9"))
        assertEquals("9", WatchLogic.pick(only, Random(1), avoid = "9")!!.id)
    }
}
