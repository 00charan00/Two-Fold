package com.twofold.app.domain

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
    private fun item(id: String, name: String = "Item $id", packed: Boolean = false, createdAtMs: Long = 0) = PackingItem(
        id = id, tripId = "t", name = name, packed = packed, createdBy = "u1",
        createdAt = Instant.ofEpochMilli(createdAtMs), updatedAt = Instant.EPOCH, pendingSync = false,
    )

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

    // ---- templates ----------------------------------------------------------------------------

    @Test
    fun validTemplate_hasNoError() {
        assertNull(TemplateValidation.validate("Beach weekend", listOf("Sunscreen", "Towel")))
    }

    @Test
    fun template_needsANameAndAtLeastOneItem() {
        assertEquals(TemplateValidationError.NameEmpty, TemplateValidation.validate("  ", listOf("a")))
        assertEquals(TemplateValidationError.NameTooLong, TemplateValidation.validate("x".repeat(61), listOf("a")))
        assertNull(TemplateValidation.validate("x".repeat(60), listOf("a")))
        assertEquals(TemplateValidationError.NoItems, TemplateValidation.validate("Beach", emptyList()))
        assertEquals(TemplateValidationError.NoItems, TemplateValidation.validate("Beach", listOf(" ", "")))
    }

    @Test
    fun template_limitsItemCountAndItemLength() {
        val hundred = (1..100).map { "Item $it" }
        assertNull(TemplateValidation.validate("Big", hundred))
        assertEquals(TemplateValidationError.TooManyItems, TemplateValidation.validate("Big", hundred + "One more"))
        assertEquals(TemplateValidationError.ItemTooLong, TemplateValidation.validate("Long", listOf("x".repeat(81))))
        assertNull(TemplateValidation.validate("Long", listOf("x".repeat(80))))
    }

    @Test
    fun template_countsItemsAfterRemovingRepeats() {
        // 101 entries but only 100 distinct ones: fine.
        val items = (1..100).map { "Item $it" } + "item 1"
        assertNull(TemplateValidation.validate("Big", items))
    }

    @Test
    fun templateStorageText_roundTripsOneItemPerLine() {
        val text = TemplateValidation.toStorageText(listOf(" Sunscreen ", "Towel", "sunscreen", "Swim\nsuit"))
        assertEquals("Sunscreen\nTowel\nSwim suit", text)
        assertEquals(listOf("Sunscreen", "Towel", "Swim suit"), TemplateValidation.fromStorageText(text))
        assertTrue(TemplateValidation.fromStorageText("").isEmpty())
    }

    @Test
    fun largestTemplate_fitsTheSizeLimitInTheSecurityRules() {
        // 100 different items of the maximum 80 characters, joined by 99 line breaks: 8099 characters.
        val items = (1..100).map { "item-$it-".padEnd(80, 'x') }
        assertNull(TemplateValidation.validate("Largest", items))
        val text = TemplateValidation.toStorageText(items)
        assertEquals(8099, text.length)
        assertTrue("must fit the 8200-character limit in firestore.rules", text.length <= 8200)
    }
}
