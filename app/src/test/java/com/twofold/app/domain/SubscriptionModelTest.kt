package com.twofold.app.domain

import com.twofold.app.domain.model.BillingFrequency
import com.twofold.app.domain.model.BillingInterval
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionEdit
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.domain.model.SubscriptionValidation
import com.twofold.app.domain.model.SubscriptionValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SubscriptionModelTest {
    private fun sub(
        id: String = "s",
        amount: Long = 1000,
        currency: String = "USD",
        frequency: BillingFrequency = BillingFrequency.MONTHLY,
        every: Int = 1,
        unit: IntervalUnit = IntervalUnit.MONTH,
        anchor: LocalDate = LocalDate.of(2027, 1, 31),
        next: LocalDate = anchor,
        status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
        paidBy: String = "alice",
        name: String = "Sub $id",
    ) = Subscription(
        id = id, name = name, amountMinor = amount, currency = currency, frequency = frequency, customEvery = every,
        customUnit = unit, billingAnchor = anchor, nextBilling = next, category = SubscriptionCategory.OTHER,
        paymentMethod = "", paidBy = paidBy, notes = "", status = status, cancelledOn = null, lastRenewedOn = null,
        createdBy = "alice", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    // ---- intervals and the billing day anchor

    @Test
    fun fixedFrequenciesHaveTheirIntervals() {
        assertEquals(BillingInterval(1, IntervalUnit.WEEK), SubscriptionLogic.interval(BillingFrequency.WEEKLY, 9, IntervalUnit.DAY))
        assertEquals(BillingInterval(3, IntervalUnit.MONTH), SubscriptionLogic.interval(BillingFrequency.QUARTERLY, 9, IntervalUnit.DAY))
        assertEquals(BillingInterval(6, IntervalUnit.MONTH), SubscriptionLogic.interval(BillingFrequency.HALF_YEARLY, 9, IntervalUnit.DAY))
        assertEquals(BillingInterval(1, IntervalUnit.YEAR), SubscriptionLogic.interval(BillingFrequency.YEARLY, 9, IntervalUnit.DAY))
        assertEquals(BillingInterval(45, IntervalUnit.DAY), SubscriptionLogic.interval(BillingFrequency.CUSTOM, 45, IntervalUnit.DAY))
    }

    @Test
    fun monthEndBillingDoesNotDrift() {
        val monthly = BillingInterval(1, IntervalUnit.MONTH)
        val anchor = d(2027, 1, 31)
        assertEquals(d(2027, 2, 28), SubscriptionLogic.occurrence(anchor, monthly, 1))
        // Counting from the anchor, March is the 31st again; counting from February's 28th it would be the 28th.
        assertEquals(d(2027, 3, 31), SubscriptionLogic.occurrence(anchor, monthly, 2))
        assertEquals(d(2027, 4, 30), SubscriptionLogic.occurrence(anchor, monthly, 3))
        assertEquals(d(2028, 2, 29), SubscriptionLogic.occurrence(anchor, monthly, 13))
    }

    @Test
    fun nextAfterFindsTheFirstDateStrictlyAfter() {
        val monthly = BillingInterval(1, IntervalUnit.MONTH)
        val anchor = d(2027, 1, 31)
        assertEquals(d(2027, 2, 28), SubscriptionLogic.nextAfter(anchor, monthly, d(2027, 1, 31)))
        assertEquals(d(2027, 3, 31), SubscriptionLogic.nextAfter(anchor, monthly, d(2027, 2, 28)))
        assertEquals(d(2027, 3, 31), SubscriptionLogic.nextAfter(anchor, monthly, d(2027, 3, 1)))
        assertEquals(d(2030, 6, 30), SubscriptionLogic.nextAfter(anchor, monthly, d(2030, 6, 1)))
        // An anchor in the future is itself the next date.
        assertEquals(anchor, SubscriptionLogic.nextAfter(anchor, monthly, d(2026, 12, 1)))
    }

    @Test
    fun weeklyDailyAndYearlyAdvance() {
        assertEquals(d(2027, 1, 8), SubscriptionLogic.nextAfter(d(2027, 1, 1), BillingInterval(1, IntervalUnit.WEEK), d(2027, 1, 1)))
        assertEquals(d(2027, 2, 15), SubscriptionLogic.nextAfter(d(2027, 1, 1), BillingInterval(45, IntervalUnit.DAY), d(2027, 1, 20)))
        // Yearly from a leap day: after 1 March 2027 the next date is the leap day of 2028.
        assertEquals(d(2028, 2, 29), SubscriptionLogic.nextAfter(d(2024, 2, 29), BillingInterval(1, IntervalUnit.YEAR), d(2027, 3, 1)))
    }

    @Test
    fun yearlyFromLeapDayFallsBackThenReturns() {
        val yearly = BillingInterval(1, IntervalUnit.YEAR)
        val anchor = d(2024, 2, 29)
        assertEquals(d(2025, 2, 28), SubscriptionLogic.occurrence(anchor, yearly, 1))
        assertEquals(d(2028, 2, 29), SubscriptionLogic.occurrence(anchor, yearly, 4))
    }

    @Test
    fun renewalMovesToTheFollowingCycle() {
        val s = sub(next = d(2027, 1, 31))
        // Paid on time or early: the next cycle after the one due.
        assertEquals(d(2027, 2, 28), SubscriptionLogic.afterRenewal(s, d(2027, 1, 31)))
        assertEquals(d(2027, 2, 28), SubscriptionLogic.afterRenewal(s, d(2027, 1, 20)))
        // Paid very late: never leaves a date in the past.
        assertEquals(d(2027, 5, 31), SubscriptionLogic.afterRenewal(s, d(2027, 5, 2)))
    }

    @Test
    fun daysUntilCountsCalendarDays() {
        val s = sub(next = d(2027, 3, 10))
        assertEquals(5, SubscriptionLogic.daysUntil(s, d(2027, 3, 5)))
        assertEquals(0, SubscriptionLogic.daysUntil(s, d(2027, 3, 10)))
        assertEquals(-2, SubscriptionLogic.daysUntil(s, d(2027, 3, 12)))
    }

    // ---- calculated equivalents

    @Test
    fun equivalentsForEveryFrequency() {
        // 1200 minor units each time.
        assertEquals(1200L, SubscriptionLogic.monthlyMinor(sub(amount = 1200)))
        assertEquals(14400L, SubscriptionLogic.yearlyMinor(sub(amount = 1200)))
        assertEquals(400L, SubscriptionLogic.monthlyMinor(sub(amount = 1200, frequency = BillingFrequency.QUARTERLY)))
        assertEquals(4800L, SubscriptionLogic.yearlyMinor(sub(amount = 1200, frequency = BillingFrequency.QUARTERLY)))
        assertEquals(200L, SubscriptionLogic.monthlyMinor(sub(amount = 1200, frequency = BillingFrequency.HALF_YEARLY)))
        assertEquals(2400L, SubscriptionLogic.yearlyMinor(sub(amount = 1200, frequency = BillingFrequency.HALF_YEARLY)))
        assertEquals(100L, SubscriptionLogic.monthlyMinor(sub(amount = 1200, frequency = BillingFrequency.YEARLY)))
        assertEquals(1200L, SubscriptionLogic.yearlyMinor(sub(amount = 1200, frequency = BillingFrequency.YEARLY)))
    }

    @Test
    fun weeklyCountsFiftyTwoWeeksAYear() {
        val weekly = sub(amount = 100, frequency = BillingFrequency.WEEKLY)
        assertEquals(5200L, SubscriptionLogic.yearlyMinor(weekly))
        // 5200 / 12 = 433.33 rounds to 433.
        assertEquals(433L, SubscriptionLogic.monthlyMinor(weekly))
    }

    @Test
    fun customIntervalsAreCalculatedFromTheirUnit() {
        // Every 45 days: 365 / 45 times a year.
        val days = sub(amount = 4500, frequency = BillingFrequency.CUSTOM, every = 45, unit = IntervalUnit.DAY)
        assertEquals(36500L, SubscriptionLogic.yearlyMinor(days))
        // Every 2 weeks: 26 times a year.
        val weeks = sub(amount = 1000, frequency = BillingFrequency.CUSTOM, every = 2, unit = IntervalUnit.WEEK)
        assertEquals(26000L, SubscriptionLogic.yearlyMinor(weeks))
        // Every 2 years: half a payment a year.
        val years = sub(amount = 1000, frequency = BillingFrequency.CUSTOM, every = 2, unit = IntervalUnit.YEAR)
        assertEquals(500L, SubscriptionLogic.yearlyMinor(years))
        assertEquals(42L, SubscriptionLogic.monthlyMinor(years))
    }

    // ---- overview, ordering, upcoming

    @Test
    fun overviewCountsOnlyActiveAndKeepsCurrenciesApart() {
        val subs = listOf(
            sub("a", amount = 1000, currency = "USD", paidBy = "alice"),
            sub("b", amount = 2400, currency = "USD", frequency = BillingFrequency.YEARLY, paidBy = "bob"),
            sub("c", amount = 500, currency = "EUR", paidBy = "alice"),
            sub("d", amount = 9999, currency = "USD", status = SubscriptionStatus.PAUSED),
            sub("e", amount = 9999, currency = "USD", status = SubscriptionStatus.CANCELLED),
            sub("f", amount = 9999, currency = "USD", status = SubscriptionStatus.EXPIRED),
        )
        val overview = SubscriptionLogic.overview(subs)
        assertEquals(3, overview.activeCount)
        assertEquals(listOf("EUR", "USD"), overview.totals.map { it.currency })
        val usd = overview.totals.first { it.currency == "USD" }
        assertEquals(1200L, usd.monthlyMinor) // 1000 + 2400/12
        assertEquals(14400L, usd.yearlyMinor) // 12000 + 2400
        assertEquals(2, usd.count)
        val byPayer = overview.byPayer.associate { (it.payerUid + it.currency) to it.monthlyMinor }
        assertEquals(1000L, byPayer["aliceUSD"])
        assertEquals(200L, byPayer["bobUSD"])
        assertEquals(500L, byPayer["aliceEUR"])
    }

    @Test
    fun emptyOverview() {
        val overview = SubscriptionLogic.overview(emptyList())
        assertEquals(0, overview.activeCount)
        assertEquals(emptyList<Any>(), overview.totals)
    }

    @Test
    fun orderingPutsActiveSoonestFirstThenTheRest() {
        val subs = listOf(
            sub("x", name = "Zed", status = SubscriptionStatus.CANCELLED),
            sub("y", name = "Later", next = d(2027, 5, 1)),
            sub("z", name = "Sooner", next = d(2027, 2, 1)),
            sub("p", name = "Paused", status = SubscriptionStatus.PAUSED, next = d(2027, 1, 1)),
            sub("e", name = "Old", status = SubscriptionStatus.EXPIRED),
        )
        assertEquals(listOf("z", "y", "p", "x", "e"), SubscriptionLogic.ordered(subs).map { it.id })
    }

    @Test
    fun upcomingListsActiveRenewalsWithinTheWindowIncludingOverdue() {
        val today = d(2027, 3, 1)
        val subs = listOf(
            sub("soon", next = d(2027, 3, 10)),
            sub("edge", next = d(2027, 3, 31)),
            sub("far", next = d(2027, 4, 1)),
            sub("overdue", next = d(2027, 2, 25)),
            sub("paused", next = d(2027, 3, 5), status = SubscriptionStatus.PAUSED),
        )
        assertEquals(listOf("overdue", "soon", "edge"), SubscriptionLogic.upcoming(subs, today, 30).map { it.id })
    }

    // ---- validation

    private fun edit(
        name: String = "Netflix",
        amount: Long = 1599,
        currency: String = "usd",
        frequency: BillingFrequency = BillingFrequency.MONTHLY,
        every: Int = 1,
        payer: String = "alice",
    ) = SubscriptionEdit(
        name = name, amountMinor = amount, currency = currency, frequency = frequency, customEvery = every,
        nextBilling = d(2027, 1, 15), paidBy = payer,
    )

    @Test
    fun validationAcceptsAGoodEditAndNormalizes() {
        assertNull(SubscriptionValidation.validate(edit()))
        val clean = SubscriptionValidation.normalize(edit(name = "  Netflix  ", currency = " usd "))
        assertEquals("Netflix", clean.name)
        assertEquals("USD", clean.currency)
    }

    @Test
    fun validationRejectsBadValues() {
        assertEquals(SubscriptionValidationError.NameEmpty, SubscriptionValidation.validate(edit(name = "  ")))
        assertEquals(SubscriptionValidationError.NameTooLong, SubscriptionValidation.validate(edit(name = "x".repeat(81))))
        assertEquals(SubscriptionValidationError.AmountNotPositive, SubscriptionValidation.validate(edit(amount = 0)))
        assertEquals(SubscriptionValidationError.AmountTooLarge, SubscriptionValidation.validate(edit(amount = 100_000_000_000L)))
        assertEquals(SubscriptionValidationError.CurrencyInvalid, SubscriptionValidation.validate(edit(currency = "US")))
        assertEquals(SubscriptionValidationError.CurrencyInvalid, SubscriptionValidation.validate(edit(currency = "ZZZ")))
        assertEquals(SubscriptionValidationError.PayerMissing, SubscriptionValidation.validate(edit(payer = "")))
    }

    @Test
    fun customIntervalIsOnlyCheckedForCustomFrequency() {
        assertEquals(
            SubscriptionValidationError.CustomIntervalInvalid,
            SubscriptionValidation.validate(edit(frequency = BillingFrequency.CUSTOM, every = 0)),
        )
        assertEquals(
            SubscriptionValidationError.CustomIntervalInvalid,
            SubscriptionValidation.validate(edit(frequency = BillingFrequency.CUSTOM, every = 366)),
        )
        assertNull(SubscriptionValidation.validate(edit(frequency = BillingFrequency.CUSTOM, every = 365)))
        // A leftover value is ignored for a fixed frequency and reset when saving.
        assertNull(SubscriptionValidation.validate(edit(frequency = BillingFrequency.MONTHLY, every = 0)))
        assertEquals(1, SubscriptionValidation.normalize(edit(frequency = BillingFrequency.MONTHLY, every = 0)).customEvery)
    }
}
