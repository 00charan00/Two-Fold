package com.twofold.app.domain

import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingItem
import com.twofold.app.domain.model.PackingLogic
import com.twofold.app.domain.model.PackingProgress
import com.twofold.app.domain.model.PackingValidation
import com.twofold.app.domain.model.PackingValidationError
import com.twofold.app.domain.model.TemplateValidation
import com.twofold.app.domain.model.TemplateValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PackingModelTest {
    private fun item(
        id: String,
        name: String = "Item $id",
        packed: Boolean = false,
        createdAtMs: Long = 0,
        category: PackingCategory = PackingCategory.OTHER,
    ) = PackingItem(
        id = id, tripId = "t", name = name, packed = packed, category = category, createdBy = "u1",
        createdAt = Instant.ofEpochMilli(createdAtMs), updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun entries(vararg names: String) = names.map { PackingEntry(it) }

    // ---- item validation ----------------------------------------------------------------------

    @Test
    fun validName_hasNoError_andBoundariesAreAccepted() {
        assertNull(PackingValidation.validateName("Passport"))
        assertNull(PackingValidation.validateName("x".repeat(80)))
    }

    @Test
    fun blankOrOverlongName_isRejected() {
        assertEquals(PackingValidationError.NameEmpty, PackingValidation.validateName(""))
        assertEquals(PackingValidationError.NameEmpty, PackingValidation.validateName("  \n "))
        assertEquals(PackingValidationError.NameTooLong, PackingValidation.validateName("x".repeat(81)))
    }

    @Test
    fun clean_trimsAndTurnsLineBreaksIntoSpaces() {
        assertEquals("Phone charger", PackingValidation.clean("  Phone\ncharger "))
        assertEquals("Phone charger", PackingValidation.clean("Phone\rcharger"))
        assertFalse(PackingValidation.clean("a\nb\r\nc").contains('\n'))
    }

    // ---- categories ---------------------------------------------------------------------------

    @Test
    fun categoryKeys_roundTrip_andMatchTheSecurityRules() {
        PackingCategory.entries.forEach { assertEquals(it, PackingCategory.fromKey(it.key)) }
        assertNull(PackingCategory.fromKey("food"))
        assertNull(PackingCategory.fromKey(null))
        // Mirrors `d.category in [...]` in firestore.rules. If this fails, update the rules too.
        assertEquals(
            setOf("clothing", "toiletries", "electronics", "documents", "medicines", "accessories", "other"),
            PackingCategory.entries.map { it.key }.toSet(),
        )
    }

    @Test
    fun grouped_listsCategoriesInTheBuiltInOrder_otherLast_skippingEmptyOnes() {
        val groups = PackingLogic.grouped(
            listOf(
                item("o", category = PackingCategory.OTHER),
                item("d", category = PackingCategory.DOCUMENTS),
                item("c1", category = PackingCategory.CLOTHING),
                item("c2", category = PackingCategory.CLOTHING),
            ),
        )
        assertEquals(listOf(PackingCategory.CLOTHING, PackingCategory.DOCUMENTS, PackingCategory.OTHER), groups.map { it.category })
        assertEquals(listOf("c1", "c2"), groups.first().items.map { it.id })
    }

    @Test
    fun grouped_putsStillToPackFirstInsideEachCategory_andCountsProgressPerCategory() {
        val groups = PackingLogic.grouped(
            listOf(
                item("done", packed = true, createdAtMs = 1, category = PackingCategory.CLOTHING),
                item("todo", createdAtMs = 2, category = PackingCategory.CLOTHING),
                item("other", category = PackingCategory.OTHER),
            ),
        )
        val clothing = groups.first { it.category == PackingCategory.CLOTHING }
        assertEquals(listOf("todo", "done"), clothing.items.map { it.id })
        assertEquals(PackingProgress(packed = 1, total = 2), clothing.progress)
        assertEquals(PackingProgress(packed = 0, total = 1), groups.first { it.category == PackingCategory.OTHER }.progress)
    }

    @Test
    fun grouped_ofNothingIsEmpty() {
        assertTrue(PackingLogic.grouped(emptyList()).isEmpty())
    }

    // ---- ordering and progress ----------------------------------------------------------------

    @Test
    fun ordered_putsUnpackedFirstInWrittenOrder_thenPacked() {
        val first = item("a", "Zebra toy", createdAtMs = 10)
        val second = item("b", "Apple", createdAtMs = 20)
        val donePassport = item("c", "Passport", packed = true, createdAtMs = 5)
        val doneBook = item("d", "Book", packed = true, createdAtMs = 1)

        val ids = PackingLogic.ordered(listOf(donePassport, second, doneBook, first)).map { it.id }

        assertEquals(listOf("a", "b", "d", "c"), ids)
    }

    @Test
    fun ordered_isStableForTies() {
        val ids = PackingLogic.ordered(listOf(item("b", "Same"), item("a", "Same"), item("c", "Same"))).map { it.id }
        assertEquals(listOf("a", "b", "c"), ids)
    }

    @Test
    fun progress_countsPackedItems() {
        val progress = PackingLogic.progress(listOf(item("a", packed = true), item("b"), item("c", packed = true), item("d")))
        assertEquals(PackingProgress(packed = 2, total = 4), progress)
        assertEquals(50, progress.percent)
        assertFalse(progress.isComplete)
    }

    @Test
    fun progress_ofAnEmptyListIsZeroAndNotComplete_andAFullListIsComplete() {
        assertEquals(0, PackingLogic.progress(emptyList()).percent)
        assertFalse(PackingLogic.progress(emptyList()).isComplete)
        assertTrue(PackingLogic.progress(listOf(item("a", packed = true))).isComplete)
        assertEquals(33, PackingProgress(1, 3).percent)
    }

    // ---- adding names without duplicates ------------------------------------------------------

    @Test
    fun namesToAdd_skipsWhatIsAlreadyThere_ignoringCaseAndSpacing() {
        val result = PackingLogic.namesToAdd(
            existing = listOf("Passport", "  sunscreen "),
            wanted = listOf("passport", "Sunscreen", "Towel"),
        )
        assertEquals(listOf("Towel"), result)
    }

    @Test
    fun namesToAdd_removesRepeatsAndBlanks_andKeepsOrder() {
        val result = PackingLogic.namesToAdd(emptyList(), listOf("Towel", " ", "Hat", "towel", "", "Goggles", "HAT"))
        assertEquals(listOf("Towel", "Hat", "Goggles"), result)
    }

    @Test
    fun namesToAdd_withNothingNew_isEmpty() {
        assertTrue(PackingLogic.namesToAdd(listOf("A", "B"), listOf("a", "b")).isEmpty())
    }

    @Test
    fun entriesToAdd_keepsTheCategoryOfTheFirstOccurrence() {
        val result = PackingLogic.entriesToAdd(
            existing = listOf("Passport"),
            wanted = listOf(
                PackingEntry("passport", PackingCategory.DOCUMENTS),
                PackingEntry(" Hat ", PackingCategory.ACCESSORIES),
                PackingEntry("hat", PackingCategory.CLOTHING),
                PackingEntry("  "),
            ),
        )
        assertEquals(listOf(PackingEntry("Hat", PackingCategory.ACCESSORIES)), result)
    }

    // ---- templates ----------------------------------------------------------------------------

    @Test
    fun validTemplate_hasNoError() {
        assertNull(TemplateValidation.validate("Beach weekend", entries("Sunscreen", "Towel")))
    }

    @Test
    fun template_needsANameAndAtLeastOneItem() {
        assertEquals(TemplateValidationError.NameEmpty, TemplateValidation.validate("  ", entries("a")))
        assertEquals(TemplateValidationError.NameTooLong, TemplateValidation.validate("x".repeat(61), entries("a")))
        assertNull(TemplateValidation.validate("x".repeat(60), entries("a")))
        assertEquals(TemplateValidationError.NoItems, TemplateValidation.validate("Beach", emptyList()))
        assertEquals(TemplateValidationError.NoItems, TemplateValidation.validate("Beach", entries(" ", "")))
    }

    @Test
    fun template_limitsItemCountAndItemLength() {
        val hundred = (1..100).map { PackingEntry("Item $it") }
        assertNull(TemplateValidation.validate("Big", hundred))
        assertEquals(TemplateValidationError.TooManyItems, TemplateValidation.validate("Big", hundred + PackingEntry("One more")))
        assertEquals(TemplateValidationError.ItemTooLong, TemplateValidation.validate("Long", entries("x".repeat(81))))
        assertNull(TemplateValidation.validate("Long", entries("x".repeat(80))))
    }

    @Test
    fun template_countsItemsAfterRemovingRepeats() {
        // 101 entries but only 100 distinct ones: fine.
        val items = (1..100).map { PackingEntry("Item $it") } + PackingEntry("item 1")
        assertNull(TemplateValidation.validate("Big", items))
    }

    @Test
    fun templateStorageText_roundTripsOneItemPerLine() {
        val text = TemplateValidation.toStorageText(entries(" Sunscreen ", "Towel", "sunscreen", "Swim\nsuit"))
        assertEquals("Sunscreen\nTowel\nSwim suit", text)
        assertEquals(entries("Sunscreen", "Towel", "Swim suit"), TemplateValidation.fromStorageText(text))
        assertTrue(TemplateValidation.fromStorageText("").isEmpty())
    }

    @Test
    fun templateStorageText_writesTheCategoryInFrontOfTheName_exceptForOther() {
        val items = listOf(
            PackingEntry("Swimsuit", PackingCategory.CLOTHING),
            PackingEntry("Towel"),
            PackingEntry("Passport", PackingCategory.DOCUMENTS),
        )
        val text = TemplateValidation.toStorageText(items)
        assertEquals("clothing|Swimsuit\nTowel\ndocuments|Passport", text)
        assertEquals(items, TemplateValidation.fromStorageText(text))
    }

    @Test
    fun templateStorageText_readsOlderNamesOnlyTemplatesAsOther() {
        assertEquals(entries("Sunscreen", "Towel"), TemplateValidation.fromStorageText("Sunscreen\nTowel"))
    }

    @Test
    fun templateStorageText_aNameWithABarIsNeverMistakenForACategory() {
        val items = listOf(
            PackingEntry("rock|paper"),
            PackingEntry("clothing|jacket", PackingCategory.OTHER),
            PackingEntry("a|b", PackingCategory.CLOTHING),
        )
        val text = TemplateValidation.toStorageText(items)
        assertEquals(items, TemplateValidation.fromStorageText(text))
    }

    @Test
    fun templateStorageText_aTextWithAnUnknownPrefixIsKeptWhole() {
        assertEquals(listOf(PackingEntry("food|Snacks")), TemplateValidation.fromStorageText("food|Snacks"))
        assertEquals(listOf(PackingEntry("|odd")), TemplateValidation.fromStorageText("|odd"))
    }

    @Test
    fun largestTemplate_fitsTheSizeLimitInTheSecurityRules() {
        // 100 different items of the maximum 80 characters, each with the longest category prefix ("accessories|"), joined
        // by 99 line breaks: 100 * (12 + 80) + 99 = 9299 characters.
        val items = (1..100).map { PackingEntry("item-$it-".padEnd(80, 'x'), PackingCategory.ACCESSORIES) }
        assertNull(TemplateValidation.validate("Largest", items))
        val text = TemplateValidation.toStorageText(items)
        assertEquals(9299, text.length)
        assertTrue("must fit the 10000-character limit in firestore.rules", text.length <= 10000)
    }
}
