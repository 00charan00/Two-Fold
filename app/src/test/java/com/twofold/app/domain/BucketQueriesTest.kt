package com.twofold.app.domain

import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.BuiltInCategory
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.ScopeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BucketQueriesTest {
    private val t0 = Instant.parse("2027-01-01T00:00:00Z")

    private fun item(
        id: String,
        kind: BucketKind = BucketKind.BUCKET,
        scope: ItemScope = ItemScope.SHARED,
        category: BucketCategory = BucketCategory.BuiltIn(BuiltInCategory.EXPERIENCES),
        priority: BucketPriority = BucketPriority.MEDIUM,
        target: String? = null,
        completed: Boolean = false,
        completedAt: String? = null,
        createdAtSeconds: Long = 0,
    ) = BucketItem(
        id = id, scope = scope, ownerUid = "a", kind = kind, title = id, description = "", notes = "",
        category = category, priority = priority, targetDate = target?.let(LocalDate::parse),
        completed = completed, completedAt = completedAt?.let(Instant::parse), createdBy = "a",
        createdAt = t0.plusSeconds(createdAtSeconds), updatedAt = t0, pendingSync = false,
    )

    private fun ids(items: List<BucketItem>) = items.map { it.id }

    // ---- ordering ---------------------------------------------------------------------------

    @Test
    fun pending_isOrderedByPriorityThenTargetDate_withUndatedLast() {
        val items = listOf(
            item("low-soon", priority = BucketPriority.LOW, target = "2027-02-01"),
            item("high-undated", priority = BucketPriority.HIGH),
            item("high-late", priority = BucketPriority.HIGH, target = "2027-12-01"),
            item("high-soon", priority = BucketPriority.HIGH, target = "2027-03-01"),
            item("medium", priority = BucketPriority.MEDIUM, target = "2027-01-15"),
        )
        assertEquals(
            listOf("high-soon", "high-late", "high-undated", "medium", "low-soon"),
            ids(BucketQueries.pending(items, BucketFilter())),
        )
    }

    @Test
    fun pending_breaksTiesByOldestFirst() {
        val items = listOf(item("newer", createdAtSeconds = 20), item("older", createdAtSeconds = 10))
        assertEquals(listOf("older", "newer"), ids(BucketQueries.pending(items, BucketFilter())))
    }

    @Test
    fun completed_isMostRecentlyCompletedFirst_andPendingExcludesDone() {
        val items = listOf(
            item("open"),
            item("done-early", completed = true, completedAt = "2027-02-01T00:00:00Z"),
            item("done-late", completed = true, completedAt = "2027-03-01T00:00:00Z"),
        )
        assertEquals(listOf("done-late", "done-early"), ids(BucketQueries.completed(items, BucketFilter())))
        assertEquals(listOf("open"), ids(BucketQueries.pending(items, BucketFilter())))
    }

    // ---- filtering --------------------------------------------------------------------------

    @Test
    fun filter_byKind() {
        val items = listOf(item("b", kind = BucketKind.BUCKET), item("w", kind = BucketKind.WISH))
        assertEquals(listOf("w"), ids(BucketQueries.pending(items, BucketFilter(kind = BucketKind.WISH))))
        assertEquals(listOf("b"), ids(BucketQueries.pending(items, BucketFilter(kind = BucketKind.BUCKET))))
    }

    @Test
    fun filter_byScope_distinguishesPersonalWishesFromSharedGoals() {
        val items = listOf(item("shared", scope = ItemScope.SHARED), item("mine", scope = ItemScope.PERSONAL))
        assertEquals(listOf("shared"), ids(BucketQueries.pending(items, BucketFilter(scope = ScopeFilter.SHARED))))
        assertEquals(listOf("mine"), ids(BucketQueries.pending(items, BucketFilter(scope = ScopeFilter.MINE))))
    }

    @Test
    fun filter_byCategory_isCaseInsensitiveForCustomNames() {
        val items = listOf(
            item("a", category = BucketCategory.Custom("Date nights")),
            item("b", category = BucketCategory.Custom("date NIGHTS")),
            item("c", category = BucketCategory.BuiltIn(BuiltInCategory.FOOD)),
        )
        val filter = BucketFilter(category = BucketCategory.Custom("Date Nights"))
        assertEquals(listOf("a", "b"), ids(BucketQueries.pending(items, filter)).sorted())
    }

    @Test
    fun filter_byPriority() {
        val items = listOf(item("hi", priority = BucketPriority.HIGH), item("lo", priority = BucketPriority.LOW))
        assertEquals(listOf("hi"), ids(BucketQueries.pending(items, BucketFilter(priority = BucketPriority.HIGH))))
    }

    // ---- stats ------------------------------------------------------------------------------

    @Test
    fun stats_countTotalCompletedPendingAndPercent() {
        val items = listOf(
            item("1", completed = true), item("2", completed = true), item("3"), item("4"),
        )
        val stats = BucketQueries.stats(items, BucketFilter())
        assertEquals(4, stats.total)
        assertEquals(2, stats.completed)
        assertEquals(2, stats.pending)
        assertEquals(50, stats.percent)
    }

    @Test
    fun stats_percentRoundsDown_andIsZeroWithNoItems() {
        val oneOfThree = listOf(item("1", completed = true), item("2"), item("3"))
        assertEquals(33, BucketQueries.stats(oneOfThree, BucketFilter()).percent)
        assertEquals(0, BucketQueries.stats(emptyList(), BucketFilter()).percent)
        assertEquals(0, BucketQueries.stats(emptyList(), BucketFilter()).total)
    }

    @Test
    fun stats_followKindAndScope_butNotCategoryOrPriority() {
        val items = listOf(
            item("bucket-done", kind = BucketKind.BUCKET, completed = true, priority = BucketPriority.LOW),
            item("bucket-open", kind = BucketKind.BUCKET, priority = BucketPriority.HIGH),
            item("wish-open", kind = BucketKind.WISH),
        )
        val bucketOnly = BucketQueries.stats(items, BucketFilter(kind = BucketKind.BUCKET, priority = BucketPriority.HIGH))
        assertEquals(2, bucketOnly.total) // priority does not shrink the progress numbers
        assertEquals(1, bucketOnly.completed)
    }

    // ---- categories in use ------------------------------------------------------------------

    @Test
    fun categories_listsEveryBuiltIn_thenEachCustomNameOnce() {
        val items = listOf(
            item("a", category = BucketCategory.Custom("Date nights")),
            item("b", category = BucketCategory.Custom("date nights")),
            item("c", category = BucketCategory.Custom("Anniversaries")),
        )
        val categories = BucketQueries.categories(items)
        assertEquals(BuiltInCategory.entries.size + 2, categories.size)
        assertEquals(
            listOf("Anniversaries", "Date nights"),
            categories.filterIsInstance<BucketCategory.Custom>().map { it.name },
        )
        assertTrue(categories.take(BuiltInCategory.entries.size).all { it is BucketCategory.BuiltIn })
    }
}
