package com.twofold.app.domain

import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.Greeting
import com.twofold.app.domain.model.HomeLogic
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.RecentItem
import com.twofold.app.domain.model.RecentKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HomeLogicTest {
    private fun at(ms: Long) = Instant.ofEpochMilli(ms)

    @Test
    fun greetingFollowsTheHourOfTheDay() {
        assertEquals(Greeting.EVENING, HomeLogic.greetingFor(0))
        assertEquals(Greeting.EVENING, HomeLogic.greetingFor(4))
        assertEquals(Greeting.MORNING, HomeLogic.greetingFor(5))
        assertEquals(Greeting.MORNING, HomeLogic.greetingFor(11))
        assertEquals(Greeting.AFTERNOON, HomeLogic.greetingFor(12))
        assertEquals(Greeting.AFTERNOON, HomeLogic.greetingFor(17))
        assertEquals(Greeting.EVENING, HomeLogic.greetingFor(18))
        assertEquals(Greeting.EVENING, HomeLogic.greetingFor(23))
    }

    @Test
    fun recentIsNewestFirstAndLimited() {
        val items = listOf(
            RecentItem(RecentKind.TRIP, "Old trip", "a", at(1_000)),
            RecentItem(RecentKind.PLACE, "New place", "b", at(9_000)),
            RecentItem(RecentKind.WATCH, "Middle show", "a", at(5_000)),
            RecentItem(RecentKind.REMINDER, "Newest reminder", "b", at(10_000)),
        )
        assertEquals(listOf("Newest reminder", "New place", "Middle show"), HomeLogic.recent(items, 3).map { it.title })
        assertEquals(4, HomeLogic.recent(items, 10).size)
        assertEquals(emptyList<RecentItem>(), HomeLogic.recent(emptyList(), 5))
    }

    @Test
    fun recentTiesAreStable() {
        val items = listOf(
            RecentItem(RecentKind.WATCH, "beta", "a", at(1_000)),
            RecentItem(RecentKind.TRIP, "Alpha", "a", at(1_000)),
        )
        assertEquals(listOf("Alpha", "beta"), HomeLogic.recent(items, 5).map { it.title })
        assertEquals(listOf("Alpha", "beta"), HomeLogic.recent(items.reversed(), 5).map { it.title })
    }

    private fun bucket(done: Boolean) = BucketItem(
        id = "x", scope = ItemScope.SHARED, ownerUid = "a", kind = BucketKind.BUCKET, title = "t", description = "", notes = "",
        category = BucketCategory.parse("travel"), priority = BucketPriority.MEDIUM, targetDate = null, completed = done,
        completedAt = null, createdBy = "a", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    @Test
    fun bucketProgressCountsCompletedItems() {
        val none = HomeLogic.bucketProgress(emptyList())
        assertEquals(0, none.total)
        assertEquals(0, none.percent)
        val some = HomeLogic.bucketProgress(listOf(bucket(true), bucket(false), bucket(false), bucket(true)))
        assertEquals(2, some.done)
        assertEquals(4, some.total)
        assertEquals(50, some.percent)
        assertEquals(100, HomeLogic.bucketProgress(listOf(bucket(true))).percent)
    }
}
