package com.twofold.app.domain

import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketEdit
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketValidation
import com.twofold.app.domain.model.BucketValidationError
import com.twofold.app.domain.model.BuiltInCategory
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.ScopeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BucketModelTest {
    private fun edit(
        title: String = "See the northern lights",
        description: String = "",
        notes: String = "",
        category: BucketCategory = BucketCategory.BuiltIn(BuiltInCategory.TRAVEL),
    ) = BucketEdit(kind = BucketKind.BUCKET, title = title, description = description, notes = notes, category = category)

    // ---- categories -------------------------------------------------------------------------

    @Test
    fun parse_recognisesBuiltInKeys_inAnyCase() {
        assertEquals(BucketCategory.BuiltIn(BuiltInCategory.TRAVEL), BucketCategory.parse("travel"))
        assertEquals(BucketCategory.BuiltIn(BuiltInCategory.TRAVEL), BucketCategory.parse(" TRAVEL "))
        assertEquals(
            BucketCategory.BuiltIn(BuiltInCategory.RELATIONSHIP_MILESTONES),
            BucketCategory.parse("relationship_milestones"),
        )
    }

    @Test
    fun parse_treatsAnythingElseAsACustomName() {
        assertEquals(BucketCategory.Custom("Date nights"), BucketCategory.parse("  Date nights "))
    }

    @Test
    fun storageKey_roundTripsThroughParse() {
        BuiltInCategory.entries.forEach {
            val category = BucketCategory.BuiltIn(it)
            assertEquals(category, BucketCategory.parse(category.storageKey))
        }
        val custom = BucketCategory.Custom("Date nights")
        assertEquals(custom, BucketCategory.parse(custom.storageKey))
    }

    @Test
    fun sameAs_ignoresCaseForCustomNames_butNeverEqualsABuiltIn() {
        assertTrue(BucketCategory.Custom("Date nights").sameAs(BucketCategory.Custom("date NIGHTS")))
        assertFalse(BucketCategory.Custom("Date nights").sameAs(BucketCategory.Custom("Date night")))
        assertFalse(BucketCategory.Custom("Travel x").sameAs(BucketCategory.BuiltIn(BuiltInCategory.TRAVEL)))
        assertTrue(BucketCategory.BuiltIn(BuiltInCategory.FOOD).sameAs(BucketCategory.BuiltIn(BuiltInCategory.FOOD)))
    }

    // ---- validation -------------------------------------------------------------------------

    @Test
    fun aNormalItem_isValid() = assertNull(BucketValidation.validate(edit()))

    @Test
    fun title_mustBePresent_andAtMost120CharactersAfterTrimming() {
        assertEquals(BucketValidationError.TitleEmpty, BucketValidation.validate(edit(title = "   ")))
        assertNull(BucketValidation.validate(edit(title = " " + "x".repeat(120) + " ")))
        assertEquals(BucketValidationError.TitleTooLong, BucketValidation.validate(edit(title = "x".repeat(121))))
    }

    @Test
    fun descriptionAndNotes_haveLimits() {
        assertNull(BucketValidation.validate(edit(description = "x".repeat(1000), notes = "y".repeat(2000))))
        assertEquals(BucketValidationError.DescriptionTooLong, BucketValidation.validate(edit(description = "x".repeat(1001))))
        assertEquals(BucketValidationError.NotesTooLong, BucketValidation.validate(edit(notes = "y".repeat(2001))))
    }

    @Test
    fun customCategory_mustBeNonBlankAndAtMost30Characters() {
        assertNull(BucketValidation.validate(edit(category = BucketCategory.Custom("x".repeat(30)))))
        assertEquals(
            BucketValidationError.CategoryInvalid,
            BucketValidation.validate(edit(category = BucketCategory.Custom("   "))),
        )
        assertEquals(
            BucketValidationError.CategoryInvalid,
            BucketValidation.validate(edit(category = BucketCategory.Custom("x".repeat(31)))),
        )
    }

    @Test
    fun normalize_trimsText_andResolvesACustomNameThatIsReallyABuiltIn() {
        val normalized = BucketValidation.normalize(
            edit(title = "  Trip ", description = " d ", notes = " n ", category = BucketCategory.Custom("Travel")),
        )
        assertEquals("Trip", normalized.title)
        assertEquals("d", normalized.description)
        assertEquals("n", normalized.notes)
        assertEquals(BucketCategory.BuiltIn(BuiltInCategory.TRAVEL), normalized.category)
    }

    // ---- scope ------------------------------------------------------------------------------

    @Test
    fun scopeFilter_matchesAsDocumented() {
        assertTrue(ScopeFilter.ALL.matches(ItemScope.SHARED) && ScopeFilter.ALL.matches(ItemScope.PERSONAL))
        assertTrue(ScopeFilter.SHARED.matches(ItemScope.SHARED))
        assertFalse(ScopeFilter.SHARED.matches(ItemScope.PERSONAL))
        assertTrue(ScopeFilter.MINE.matches(ItemScope.PERSONAL))
        assertFalse(ScopeFilter.MINE.matches(ItemScope.SHARED))
    }
}
