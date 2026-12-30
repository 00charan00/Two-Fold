package com.twofold.app.domain

import com.twofold.app.domain.model.AddedByFilter
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceEdit
import com.twofold.app.domain.model.PlaceFilter
import com.twofold.app.domain.model.PlaceLogic
import com.twofold.app.domain.model.PlaceSort
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidation
import com.twofold.app.domain.model.PlaceValidationError
import com.twofold.app.domain.model.ScopeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class PlaceModelTest {

    private fun place(
        id: String,
        name: String = id,
        category: PlaceCategory = PlaceCategory.CAFE,
        status: PlaceStatus = PlaceStatus.WANT,
        plannedOn: LocalDate? = null,
        visitedOn: LocalDate? = null,
        favourite: Boolean = false,
        area: String = "",
        address: String = "",
        notes: String = "",
        scope: ItemScope = ItemScope.SHARED,
        createdBy: String = "alice",
        createdAt: Instant = Instant.EPOCH,
    ) = Place(
        id = id, scope = scope, ownerUid = createdBy, name = name, category = category, area = area, address = address,
        notes = notes, status = status, plannedOn = plannedOn, visitedOn = visitedOn, rating = 0, favourite = favourite,
        createdBy = createdBy, createdAt = createdAt, updatedAt = createdAt, pendingSync = false,
    )

    /** The signed-in person in these tests is "alice". */
    private fun applyFilter(places: List<Place>, filter: PlaceFilter, me: String? = "alice") =
        PlaceLogic.apply(places, filter, me)

    private fun edit(
        name: String = "Cafe",
        area: String = "",
        address: String = "",
        notes: String = "",
        status: PlaceStatus = PlaceStatus.WANT,
        visitedOn: LocalDate? = null,
        rating: Int = 0,
    ) = PlaceEdit(name = name, area = area, address = address, notes = notes, status = status, visitedOn = visitedOn, rating = rating)

    // ---- keys ------------------------------------------------------------------------------------------------

    @Test
    fun categoryAndStatusKeys_roundTrip_andUnknownKeysAreNull() {
        PlaceCategory.entries.forEach { assertEquals(it, PlaceCategory.fromKey(it.key)) }
        PlaceStatus.entries.forEach { assertEquals(it, PlaceStatus.fromKey(it.key)) }
        assertNull(PlaceCategory.fromKey("spaceport"))
        assertNull(PlaceCategory.fromKey(null))
        assertNull(PlaceStatus.fromKey("maybe"))
    }

    @Test
    fun categoryKeys_areTheOnesTheSecurityRulesAccept() {
        // Mirrors `d.category in [...]` in firestore.rules. If this fails, update the rules too.
        val inRules = setOf("restaurant", "cafe", "attraction", "park", "beach", "shopping", "adventure", "entertainment", "other")
        assertEquals(inRules, PlaceCategory.entries.map { it.key }.toSet())
    }

    // ---- validation -----------------------------------------------------------------------------------------

    @Test
    fun validation_acceptsAGoodPlaceAndTheBoundaries() {
        assertNull(PlaceValidation.validate(edit()))
        assertNull(
            PlaceValidation.validate(
                edit(name = "x".repeat(80), area = "y".repeat(80), address = "a".repeat(200), notes = "n".repeat(2000)),
            ),
        )
        assertNull(PlaceValidation.validate(edit(status = PlaceStatus.VISITED, rating = 5)))
        assertNull(PlaceValidation.validate(edit(status = PlaceStatus.VISITED, rating = 0)))
    }

    @Test
    fun validation_rejectsEachBadFieldWithItsOwnError() {
        assertEquals(PlaceValidationError.NameEmpty, PlaceValidation.validate(edit(name = "   ")))
        assertEquals(PlaceValidationError.NameTooLong, PlaceValidation.validate(edit(name = "x".repeat(81))))
        assertEquals(PlaceValidationError.AreaTooLong, PlaceValidation.validate(edit(area = "x".repeat(81))))
        assertEquals(PlaceValidationError.AddressTooLong, PlaceValidation.validate(edit(address = "x".repeat(201))))
        assertEquals(PlaceValidationError.NotesTooLong, PlaceValidation.validate(edit(notes = "x".repeat(2001))))
        assertEquals(PlaceValidationError.RatingOutOfRange, PlaceValidation.validate(edit(rating = 6)))
        assertEquals(PlaceValidationError.RatingOutOfRange, PlaceValidation.validate(edit(rating = -1)))
    }

    // ---- map link ---------------------------------------------------------------------------------------

    @Test
    fun extractMapLink_findsTheFirstHttpsLinkInPastedText() {
        assertEquals("https://maps.app.goo.gl/AbC", PlaceValidation.extractMapLink("https://maps.app.goo.gl/AbC"))
        assertEquals("https://maps.app.goo.gl/AbC", PlaceValidation.extractMapLink("Blue Door Cafe\nhttps://maps.app.goo.gl/AbC"))
        assertEquals("https://a.example/1", PlaceValidation.extractMapLink("see https://a.example/1 and https://b.example/2"))
        assertNull(PlaceValidation.extractMapLink("http://insecure.example/a"))
        assertNull(PlaceValidation.extractMapLink("javascript:alert(1)"))
        assertNull(PlaceValidation.extractMapLink("no link here"))
        assertNull(PlaceValidation.extractMapLink(""))
    }

    @Test
    fun mapLink_isOptional_andMustContainAnHttpsLinkWhenGiven() {
        assertNull(PlaceValidation.validate(edit().copy(mapLink = "")))
        assertNull(PlaceValidation.validate(edit().copy(mapLink = "   ")))
        assertNull(PlaceValidation.validate(edit().copy(mapLink = "https://maps.app.goo.gl/AbC")))
        assertNull(PlaceValidation.validate(edit().copy(mapLink = "Blue Door https://maps.app.goo.gl/AbC")))
        assertEquals(PlaceValidationError.MapLinkInvalid, PlaceValidation.validate(edit().copy(mapLink = "not a link")))
        assertEquals(PlaceValidationError.MapLinkInvalid, PlaceValidation.validate(edit().copy(mapLink = "http://x.example/a")))
        assertEquals(PlaceValidationError.MapLinkInvalid, PlaceValidation.validate(edit().copy(mapLink = "javascript:alert(1)")))
    }

    @Test
    fun mapLink_isLimitedToFiveHundredCharacters() {
        val ok = "https://www.google.com/maps/" + "x".repeat(500 - "https://www.google.com/maps/".length)
        assertEquals(500, ok.length)
        assertNull(PlaceValidation.validate(edit().copy(mapLink = ok)))
        assertEquals(PlaceValidationError.MapLinkTooLong, PlaceValidation.validate(edit().copy(mapLink = ok + "y")))
    }

    @Test
    fun normalize_keepsJustTheLink_orNothing() {
        assertEquals("https://maps.app.goo.gl/AbC", PlaceValidation.normalize(edit().copy(mapLink = "Cafe\nhttps://maps.app.goo.gl/AbC ")).mapLink)
        assertEquals("", PlaceValidation.normalize(edit().copy(mapLink = "  ")).mapLink)
    }

    @Test
    fun validation_countsTrimmedLength() {
        assertNull(PlaceValidation.validate(edit(name = "  " + "x".repeat(80) + "  ")))
    }

    @Test
    fun normalize_trimsText() {
        val n = PlaceValidation.normalize(edit(name = " A ", area = " B ", address = " C ", notes = " D "))
        assertEquals(listOf("A", "B", "C", "D"), listOf(n.name, n.area, n.address, n.notes))
    }

    @Test
    fun normalize_clearsVisitDateAndRatingWhileStillWanted() {
        val n = PlaceValidation.normalize(edit(status = PlaceStatus.WANT, visitedOn = LocalDate.of(2027, 5, 4), rating = 4))
        assertNull(n.visitedOn)
        assertEquals(0, n.rating)
    }

    @Test
    fun normalize_dropsThePlannedDateOnceVisited_butKeepsItWhileWanted() {
        val day = LocalDate.of(2027, 5, 4)
        assertNull(PlaceValidation.normalize(edit(status = PlaceStatus.VISITED, visitedOn = day).copy(plannedOn = day)).plannedOn)
        assertEquals(day, PlaceValidation.normalize(edit(status = PlaceStatus.WANT).copy(plannedOn = day)).plannedOn)
    }

    @Test
    fun normalize_keepsVisitDateAndRatingOnceVisited() {
        val day = LocalDate.of(2027, 5, 4)
        val n = PlaceValidation.normalize(edit(status = PlaceStatus.VISITED, visitedOn = day, rating = 4))
        assertEquals(day, n.visitedOn)
        assertEquals(4, n.rating)
    }

    // ---- filtering ------------------------------------------------------------------------------------------

    @Test
    fun filter_byStatusCategoryAndFavourites() {
        val a = place("a", category = PlaceCategory.CAFE, favourite = true)
        val b = place("b", category = PlaceCategory.PARK, status = PlaceStatus.VISITED)
        val c = place("c", category = PlaceCategory.CAFE, status = PlaceStatus.VISITED)
        val all = listOf(a, b, c)

        assertEquals(listOf("a"), applyFilter(all, PlaceFilter(status = PlaceStatus.WANT)).map { it.id })
        assertEquals(listOf("b", "c"), applyFilter(all, PlaceFilter(status = PlaceStatus.VISITED)).map { it.id })
        assertEquals(listOf("a", "c"), applyFilter(all, PlaceFilter(category = PlaceCategory.CAFE)).map { it.id })
        assertEquals(listOf("a"), applyFilter(all, PlaceFilter(favouritesOnly = true)).map { it.id })
        assertEquals(listOf("c"), applyFilter(all, PlaceFilter(status = PlaceStatus.VISITED, category = PlaceCategory.CAFE)).map { it.id })
        assertEquals(3, applyFilter(all, PlaceFilter()).size)
    }

    @Test
    fun search_looksInNameAreaAddressAndNotes_ignoringCaseAndSpaces() {
        val all = listOf(
            place("n", name = "Sunrise Point"),
            place("a", name = "x", area = "Harbour District"),
            place("d", name = "y", address = "9 Sunset Blvd"),
            place("t", name = "z", notes = "Ask for the SUNROOM table"),
            place("none", name = "Other"),
        )
        assertEquals(listOf("n"), applyFilter(all, PlaceFilter(query = " sunrise ")).map { it.id })
        assertEquals(listOf("a"), applyFilter(all, PlaceFilter(query = "harbour")).map { it.id })
        assertEquals(listOf("d"), applyFilter(all, PlaceFilter(query = "SUNSET")).map { it.id })
        assertEquals(listOf("t"), applyFilter(all, PlaceFilter(query = "sunroom")).map { it.id })
        assertEquals(5, applyFilter(all, PlaceFilter(query = "   ")).size)
    }

    @Test
    fun filter_byScope() {
        val shared = place("s")
        val mine = place("m", scope = ItemScope.PERSONAL)
        val all = listOf(shared, mine)
        assertEquals(listOf("m", "s"), applyFilter(all, PlaceFilter()).map { it.id })
        assertEquals(listOf("s"), applyFilter(all, PlaceFilter(scope = ScopeFilter.SHARED)).map { it.id })
        assertEquals(listOf("m"), applyFilter(all, PlaceFilter(scope = ScopeFilter.MINE)).map { it.id })
    }

    @Test
    fun filter_byWhoAddedIt() {
        val mine = place("mine", createdBy = "alice")
        val theirs = place("theirs", createdBy = "bob")
        val all = listOf(mine, theirs)
        assertEquals(listOf("mine", "theirs"), applyFilter(all, PlaceFilter(addedBy = AddedByFilter.ANYONE)).map { it.id })
        assertEquals(listOf("mine"), applyFilter(all, PlaceFilter(addedBy = AddedByFilter.ME)).map { it.id })
        assertEquals(listOf("theirs"), applyFilter(all, PlaceFilter(addedBy = AddedByFilter.PARTNER)).map { it.id })
    }

    @Test
    fun filter_whoAddedIt_withUnknownMe_matchesNobodyAsMe() {
        val all = listOf(place("a", createdBy = "alice"))
        assertTrue(applyFilter(all, PlaceFilter(addedBy = AddedByFilter.ME), me = null).isEmpty())
    }

    @Test
    fun filter_plannedOnly_keepsPlacesWithAPlannedDate() {
        val planned = place("p", plannedOn = LocalDate.of(2027, 8, 1))
        val plain = place("n")
        assertEquals(listOf("p"), applyFilter(listOf(planned, plain), PlaceFilter(plannedOnly = true)).map { it.id })
    }

    @Test
    fun filterIsActive_onlyWhenSomethingIsChosen() {
        assertFalse(PlaceFilter().isActive)
        assertFalse(PlaceFilter(query = "  ").isActive)
        assertTrue(PlaceFilter(query = "a").isActive)
        assertTrue(PlaceFilter(favouritesOnly = true).isActive)
        assertTrue(PlaceFilter(status = PlaceStatus.WANT).isActive)
        assertTrue(PlaceFilter(category = PlaceCategory.PARK).isActive)
        assertTrue(PlaceFilter(scope = ScopeFilter.MINE).isActive)
        assertTrue(PlaceFilter(addedBy = AddedByFilter.PARTNER).isActive)
        assertTrue(PlaceFilter(plannedOnly = true).isActive)
        assertFalse(PlaceFilter(sort = PlaceSort.RECENT).isActive) // the order alone does not narrow the list
    }

    // ---- ordering -------------------------------------------------------------------------------------------

    @Test
    fun ordering_wantFirst_favouritesLead_visitedMostRecentFirst() {
        val wantPlain = place("want-b", name = "Beta")
        val wantFav = place("want-fav", name = "Zeta", favourite = true)
        val wantAlpha = place("want-a", name = "alpha")
        val visitedOld = place("v-old", status = PlaceStatus.VISITED, visitedOn = LocalDate.of(2026, 1, 1))
        val visitedNew = place("v-new", status = PlaceStatus.VISITED, visitedOn = LocalDate.of(2027, 1, 1))
        val visitedNoDate = place("v-none", status = PlaceStatus.VISITED)
        val visitedFav = place("v-fav", status = PlaceStatus.VISITED, visitedOn = LocalDate.of(2025, 1, 1), favourite = true)

        val ordered = PlaceLogic.ordered(listOf(visitedOld, wantPlain, visitedNoDate, visitedNew, wantFav, visitedFav, wantAlpha))
        assertEquals(
            listOf("want-fav", "want-a", "want-b", "v-fav", "v-new", "v-old", "v-none"),
            ordered.map { it.id },
        )
    }

    @Test
    fun ordering_placesToVisit_runSoonestPlannedFirst_unplannedLast() {
        val later = place("later", name = "A", plannedOn = LocalDate.of(2027, 9, 1))
        val sooner = place("sooner", name = "B", plannedOn = LocalDate.of(2027, 6, 1))
        val none = place("none", name = "C")
        assertEquals(listOf("sooner", "later", "none"), PlaceLogic.ordered(listOf(none, later, sooner)).map { it.id })
    }

    @Test
    fun ordering_favouritesStillBeatPlannedDates() {
        val planned = place("planned", plannedOn = LocalDate.of(2027, 6, 1))
        val favourite = place("fav", favourite = true)
        assertEquals(listOf("fav", "planned"), PlaceLogic.ordered(listOf(planned, favourite)).map { it.id })
    }

    @Test
    fun recentSort_putsTheNewestAddedFirst_whateverTheStatus() {
        val old = place("old", createdAt = Instant.parse("2027-01-01T00:00:00Z"))
        val newVisited = place("new", status = PlaceStatus.VISITED, createdAt = Instant.parse("2027-03-01T00:00:00Z"))
        val mid = place("mid", favourite = true, createdAt = Instant.parse("2027-02-01T00:00:00Z"))
        val sorted = applyFilter(listOf(old, newVisited, mid), PlaceFilter(sort = PlaceSort.RECENT))
        assertEquals(listOf("new", "mid", "old"), sorted.map { it.id })
    }

    @Test
    fun ordering_isStableForEqualPlaces() {
        val a = place("1", name = "Same")
        val b = place("2", name = "same")
        assertEquals(listOf("1", "2"), PlaceLogic.ordered(listOf(b, a)).map { it.id })
    }

    // ---- stats, categories, maps text ------------------------------------------------------------------------

    @Test
    fun stats_countsEachGroup() {
        val stats = PlaceLogic.stats(
            listOf(
                place("a", favourite = true),
                place("b", status = PlaceStatus.VISITED, favourite = true),
                place("c", status = PlaceStatus.VISITED),
            ),
        )
        assertEquals(3, stats.total)
        assertEquals(1, stats.want)
        assertEquals(2, stats.visited)
        assertEquals(2, stats.favourites)
        assertEquals(0, PlaceLogic.stats(emptyList()).total)
    }

    @Test
    fun categoriesInUse_areInBuiltInOrderWithoutDuplicates() {
        val used = PlaceLogic.categoriesInUse(
            listOf(place("a", category = PlaceCategory.PARK), place("b", category = PlaceCategory.CAFE), place("c", category = PlaceCategory.PARK)),
        )
        assertEquals(listOf(PlaceCategory.CAFE, PlaceCategory.PARK), used)
        assertTrue(PlaceLogic.categoriesInUse(emptyList()).isEmpty())
    }

    @Test
    fun mapsSearchText_prefersTheAddress_thenTheArea_andSkipsBlanks() {
        assertEquals("Blue Door, 12 Market St", PlaceLogic.mapsSearchText(place("a", name = "Blue Door", area = "Old Town", address = "12 Market St")))
        assertEquals("Blue Door, Old Town", PlaceLogic.mapsSearchText(place("a", name = "Blue Door", area = "Old Town")))
        assertEquals("Blue Door", PlaceLogic.mapsSearchText(place("a", name = "Blue Door")))
    }
}
