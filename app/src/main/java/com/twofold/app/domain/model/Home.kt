package com.twofold.app.domain.model

import java.time.Instant

enum class Greeting { MORNING, AFTERNOON, EVENING }

/** Which module a "recently added" line came from. */
enum class RecentKind { REMINDER, BUCKET, TRIP, PLACE, WATCH, SUBSCRIPTION }

/** One line of "Recently added": something a partner created, newest first. */
data class RecentItem(val kind: RecentKind, val title: String, val byUid: String, val at: Instant)

/** How far through the bucket list and wishlist the couple is. */
data class BucketProgress(val done: Int, val total: Int) {
    /** Whole percent, 0 when the list is empty. */
    val percent: Int get() = if (total == 0) 0 else done * 100 / total
}

/**
 * Pure rules for the Home dashboard, kept out of the view-model so they can be tested. The dashboard only reads data the
 * phone already holds (the local database that the sync keeps up to date), so it never fetches whole collections.
 */
object HomeLogic {
    fun greetingFor(hourOfDay: Int): Greeting = when (hourOfDay) {
        in 5..11 -> Greeting.MORNING
        in 12..17 -> Greeting.AFTERNOON
        else -> Greeting.EVENING
    }

    /**
     * The newest [limit] items. Ties on time fall back to the title and kind so the order never flickers. The dashboard
     * shows what was *added*; edits and deletions are not recorded anywhere, so they never appear here.
     */
    fun recent(items: List<RecentItem>, limit: Int): List<RecentItem> =
        items.sortedWith(compareByDescending<RecentItem> { it.at }.thenBy { it.title.lowercase() }.thenBy { it.kind.ordinal })
            .take(limit)

    fun bucketProgress(items: List<BucketItem>): BucketProgress =
        BucketProgress(done = items.count { it.completed }, total = items.size)
}
