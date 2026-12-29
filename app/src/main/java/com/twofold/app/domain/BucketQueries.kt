package com.twofold.app.domain

import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.BuiltInCategory
import com.twofold.app.domain.model.ScopeFilter

data class BucketFilter(
    val kind: BucketKind? = null,
    val scope: ScopeFilter = ScopeFilter.ALL,
    val category: BucketCategory? = null,
    val priority: BucketPriority? = null,
)

/** Progress numbers. [percent] is whole percent, 0 when there are no items. */
data class BucketStats(val total: Int, val completed: Int) {
    val pending: Int get() = total - completed
    val percent: Int get() = if (total == 0) 0 else completed * 100 / total
}

object BucketQueries {
    /** Kind and scope narrow *what the stats describe*; category and priority only narrow the lists. */
    private fun inScope(item: BucketItem, filter: BucketFilter): Boolean =
        (filter.kind == null || item.kind == filter.kind) && filter.scope.matches(item.scope)

    private fun matches(item: BucketItem, filter: BucketFilter): Boolean =
        inScope(item, filter) &&
            (filter.category == null || item.category.sameAs(filter.category)) &&
            (filter.priority == null || item.priority == filter.priority)

    /** Progress for the items selected by kind and scope (so "3 of 10 done" matches what the user is looking at). */
    fun stats(items: List<BucketItem>, filter: BucketFilter): BucketStats {
        val scoped = items.filter { inScope(it, filter) }
        return BucketStats(total = scoped.size, completed = scoped.count { it.completed })
    }

    /** Open items, most important first, then soonest target date (undated last), then oldest first. */
    fun pending(items: List<BucketItem>, filter: BucketFilter): List<BucketItem> =
        items.filter { !it.completed && matches(it, filter) }.sortedWith(
            compareByDescending<BucketItem> { it.priority.rank }
                .thenBy(nullsLast()) { it.targetDate }
                .thenBy { it.createdAt }
                .thenBy { it.id },
        )

    /** Finished items, most recently completed first. */
    fun completed(items: List<BucketItem>, filter: BucketFilter): List<BucketItem> =
        items.filter { it.completed && matches(it, filter) }.sortedWith(
            compareByDescending<BucketItem> { it.completedAt ?: it.updatedAt }.thenBy { it.id },
        )

    /** Every built-in category plus each custom name in use (one entry per name, ignoring case). */
    fun categories(items: List<BucketItem>): List<BucketCategory> {
        val builtIn = BuiltInCategory.entries.map { BucketCategory.BuiltIn(it) }
        val custom = items.map { it.category }
            .filterIsInstance<BucketCategory.Custom>()
            .distinctBy { it.name.lowercase() }
            .sortedBy { it.name.lowercase() }
        return builtIn + custom
    }

    private fun <T : Comparable<T>> nullsLast(): Comparator<T?> = compareBy<T?> { it == null }.thenBy { it }
}
