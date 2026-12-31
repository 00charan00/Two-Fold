package com.twofold.app.domain

import com.twofold.app.domain.model.BillingFrequency
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RenewalReminderPlannerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val billing = LocalDate.of(2027, 2, 10)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant()

    private fun sub(id: String = "s1", next: LocalDate = billing, status: SubscriptionStatus = SubscriptionStatus.ACTIVE, name: String = "Netflix") =
        Subscription(
            id = id, name = name, amountMinor = 64900, currency = "INR", frequency = BillingFrequency.MONTHLY, customEvery = 1,
            customUnit = IntervalUnit.MONTH, billingAnchor = next, nextBilling = next, category = SubscriptionCategory.OTHER,
            paymentMethod = "", paidBy = "alice", notes = "", status = status, cancelledOn = null, lastRenewedOn = null,
            createdBy = "alice", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
        )

    private val threeDays = RenewalSettings(enabled = true, daysBefore = 3)

    @Test
    fun beforeTheReminderTime_nothingIsDue_andTheWakeUpIsThatMorningAtNine() {
        val plan = RenewalReminderPlanner.plan(listOf(sub()), threeDays, at(billing.minusDays(4), 12), zone, emptySet())

        assertTrue(plan.due.isEmpty())
        assertEquals(at(billing.minusDays(3), 9), plan.nextWakeUp)
    }

    @Test
    fun fromNineOnTheReminderDay_itIsDue_withTheDaysLeft() {
        val plan = RenewalReminderPlanner.plan(listOf(sub()), threeDays, at(billing.minusDays(3), 9), zone, emptySet())

        val notice = plan.due.single()
        assertEquals(3, notice.daysLeft)
        assertEquals(billing, notice.billingDate)
        assertEquals("Netflix", notice.name)
        assertNull(plan.nextWakeUp)
    }

    @Test
    fun aPhoneSwitchedOnLater_stillShowsItUntilTheEndOfTheBillingDay_thenSkipsIt() {
        val onBillingDay = RenewalReminderPlanner.plan(listOf(sub()), threeDays, at(billing, 22), zone, emptySet())
        assertEquals(0, onBillingDay.due.single().daysLeft)

        val dayAfter = RenewalReminderPlanner.plan(listOf(sub()), threeDays, at(billing.plusDays(1), 0, 1), zone, emptySet())
        assertTrue(dayAfter.due.isEmpty())
        assertNull(dayAfter.nextWakeUp)
    }

    @Test
    fun aReminderAlreadyShown_isNotShownAgain_butTheNextBillingDateIs() {
        val key = RenewalReminderPlanner.keyFor("s1", billing, 3)
        val shown = RenewalReminderPlanner.plan(listOf(sub()), threeDays, at(billing.minusDays(2), 10), zone, setOf(key))
        assertTrue(shown.due.isEmpty())

        val renewed = sub(next = billing.plusMonths(1))
        val later = RenewalReminderPlanner.plan(listOf(renewed), threeDays, at(billing.plusMonths(1).minusDays(3), 9), zone, setOf(key))
        assertEquals(1, later.due.size)
    }

    @Test
    fun changingTheNumberOfDays_makesANewReminderPossible() {
        val key = RenewalReminderPlanner.keyFor("s1", billing, 3)
        val oneDay = RenewalSettings(enabled = true, daysBefore = 1)
        val plan = RenewalReminderPlanner.plan(listOf(sub()), oneDay, at(billing.minusDays(1), 9), zone, setOf(key))
        assertEquals(1, plan.due.size)
    }

    @Test
    fun onlyActiveSubscriptionsAreReminded() {
        val subs = listOf(
            sub("a"),
            sub("p", status = SubscriptionStatus.PAUSED),
            sub("c", status = SubscriptionStatus.CANCELLED),
            sub("e", status = SubscriptionStatus.EXPIRED),
        )
        val plan = RenewalReminderPlanner.plan(subs, threeDays, at(billing.minusDays(1), 10), zone, emptySet())
        assertEquals(listOf("a"), plan.due.map { it.subscriptionId })
    }

    @Test
    fun whenSwitchedOff_nothingIsDueAndNoAlarmIsNeeded() {
        val plan = RenewalReminderPlanner.plan(listOf(sub()), RenewalSettings(enabled = false), at(billing, 10), zone, emptySet())
        assertTrue(plan.due.isEmpty())
        assertNull(plan.nextWakeUp)
    }

    @Test
    fun theNextWakeUpIsTheEarliestOfSeveral_andDueOnesAreOrderedByDate() {
        val subs = listOf(sub("late", billing.plusDays(5), name = "Late"), sub("soon", billing.plusDays(1), name = "Soon"), sub("now", billing.minusDays(2), name = "Now"))
        val plan = RenewalReminderPlanner.plan(subs, threeDays, at(billing.minusDays(4), 12), zone, emptySet())

        assertEquals(listOf("now"), plan.due.map { it.subscriptionId })
        assertEquals(at(billing.minusDays(2), 9), plan.nextWakeUp)
    }

    @Test
    fun zeroDaysBefore_remindsOnTheBillingDayAtNine() {
        val today = RenewalSettings(enabled = true, daysBefore = 0)
        assertTrue(RenewalReminderPlanner.plan(listOf(sub()), today, at(billing, 8), zone, emptySet()).due.isEmpty())
        assertEquals(1, RenewalReminderPlanner.plan(listOf(sub()), today, at(billing, 9), zone, emptySet()).due.size)
    }

    @Test
    fun settingsAreKeptInRange() {
        assertEquals(30, RenewalSettings(true, 99).normalized().daysBefore)
        assertEquals(0, RenewalSettings(true, -4).normalized().daysBefore)
    }
}
