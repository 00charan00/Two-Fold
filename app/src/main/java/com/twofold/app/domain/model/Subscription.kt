package com.twofold.app.domain.model

import com.twofold.app.domain.text.CustomCategory
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How often a subscription bills. Custom uses the subscription's own "every N days/weeks/months/years". */
enum class BillingFrequency(val key: String) {
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    QUARTERLY("quarterly"),
    HALF_YEARLY("half_yearly"),
    YEARLY("yearly"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromKey(key: String?): BillingFrequency? = entries.firstOrNull { it.key == key }
    }
}

enum class IntervalUnit(val key: String) {
    DAY("day"),
    WEEK("week"),
    MONTH("month"),
    YEAR("year"),
    ;

    companion object {
        fun fromKey(key: String?): IntervalUnit? = entries.firstOrNull { it.key == key }
    }
}

/** "Every [count] [unit]s". */
data class BillingInterval(val count: Int, val unit: IntervalUnit)

enum class SubscriptionStatus(val key: String) {
    ACTIVE("active"),
    PAUSED("paused"),
    CANCELLED("cancelled"),
    EXPIRED("expired"),
    ;

    /** Active and paused subscriptions are "current"; cancelled and expired ones are history. */
    val isCurrent: Boolean get() = this == ACTIVE || this == PAUSED

    companion object {
        fun fromKey(key: String?): SubscriptionStatus? = entries.firstOrNull { it.key == key }
    }
}

enum class SubscriptionCategory(val key: String) {
    ENTERTAINMENT("entertainment"),
    MUSIC("music"),
    SOFTWARE("software"),
    UTILITIES("utilities"),
    HEALTH("health"),
    EDUCATION("education"),
    SHOPPING("shopping"),
    NEWS("news"),
    OTHER("other"),
    ;

    companion object {
        fun fromKey(key: String?): SubscriptionCategory? = entries.firstOrNull { it.key == key }
    }
}

data class Subscription(
    val id: String,
    val name: String,
    /** What is actually paid each time, in minor units of [currency]. Never a calculated value. */
    val amountMinor: Long,
    val currency: String,
    val frequency: BillingFrequency,
    /** Only used when [frequency] is custom; otherwise ignored. */
    val customEvery: Int,
    val customUnit: IntervalUnit,
    /**
     * The date every billing date is counted from. Dates are always "anchor plus N intervals", never "last date plus
     * one interval", so a subscription billed on the 31st goes back to the 31st after a short month.
     */
    val billingAnchor: LocalDate,
    val nextBilling: LocalDate,
    val category: SubscriptionCategory,
    /** Free text such as "Visa ending 4242"; never a card number. */
    val paymentMethod: String,
    /** uid of the partner who pays. */
    val paidBy: String,
    val notes: String,
    val status: SubscriptionStatus,
    val cancelledOn: LocalDate?,
    val lastRenewedOn: LocalDate?,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
    /** The category typed under "Custom" (then [category] is OTHER); belongs to this subscription only. */
    val customCategory: String? = null,
) {
    val interval: BillingInterval get() = SubscriptionLogic.interval(frequency, customEvery, customUnit)
}

/** The user-editable part of a subscription. */
data class SubscriptionEdit(
    val name: String,
    val amountMinor: Long,
    val currency: String,
    val frequency: BillingFrequency = BillingFrequency.MONTHLY,
    val customEvery: Int = 1,
    val customUnit: IntervalUnit = IntervalUnit.MONTH,
    val nextBilling: LocalDate,
    val category: SubscriptionCategory = SubscriptionCategory.OTHER,
    val paymentMethod: String = "",
    val paidBy: String,
    val notes: String = "",
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    /** Text typed under "Custom"; only kept when [category] is OTHER. */
    val customCategory: String? = null,
)

enum class SubscriptionValidationError {
    NameEmpty,
    NameTooLong,
    AmountNotPositive,
    AmountTooLarge,
    CurrencyInvalid,
    CustomIntervalInvalid,
    PaymentTooLong,
    NotesTooLong,
    PayerMissing,
}

object SubscriptionValidation {
    const val MAX_NAME = 80
    const val MAX_PAYMENT = 80
    const val MAX_NOTES = 500
    const val MAX_CUSTOM_EVERY = 365

    /** Mirrors the limits in `firestore.rules` (validSubscription). */
    fun validate(edit: SubscriptionEdit): SubscriptionValidationError? = when {
        edit.name.trim().isEmpty() -> SubscriptionValidationError.NameEmpty
        edit.name.trim().length > MAX_NAME -> SubscriptionValidationError.NameTooLong
        edit.amountMinor <= 0 -> SubscriptionValidationError.AmountNotPositive
        edit.amountMinor > Money.MAX_MINOR -> SubscriptionValidationError.AmountTooLarge
        !Money.isKnownCurrency(edit.currency.trim().uppercase()) -> SubscriptionValidationError.CurrencyInvalid
        edit.frequency == BillingFrequency.CUSTOM && edit.customEvery !in 1..MAX_CUSTOM_EVERY ->
            SubscriptionValidationError.CustomIntervalInvalid
        edit.paymentMethod.trim().length > MAX_PAYMENT -> SubscriptionValidationError.PaymentTooLong
        edit.notes.trim().length > MAX_NOTES -> SubscriptionValidationError.NotesTooLong
        edit.paidBy.isBlank() -> SubscriptionValidationError.PayerMissing
        else -> null
    }

    /** Trims text, upper-cases the currency and keeps the custom interval neutral for the fixed frequencies. */
    fun normalize(edit: SubscriptionEdit): SubscriptionEdit {
        val custom = edit.frequency == BillingFrequency.CUSTOM
        return edit.copy(
            name = edit.name.trim(),
            currency = edit.currency.trim().uppercase(),
            paymentMethod = edit.paymentMethod.trim(),
            notes = edit.notes.trim(),
            customCategory = if (edit.category == SubscriptionCategory.OTHER) {
                CustomCategory.customText(CustomCategory.encode(SubscriptionCategory.OTHER.key, edit.customCategory))
            } else {
                null
            },
            customEvery = if (custom) edit.customEvery else 1,
            customUnit = if (custom) edit.customUnit else IntervalUnit.MONTH,
        )
    }
}

sealed class SubscriptionException(message: String) : Exception(message) {
    class NoActiveSpace : SubscriptionException("No active couple space")
    class NotFound : SubscriptionException("Subscription not found")
    class NotActive : SubscriptionException("Only an active subscription can be marked as renewed")
    class Invalid(val error: SubscriptionValidationError) : SubscriptionException("Invalid subscription: $error")
}

/** What a set of subscriptions costs, per currency. Amounts are calculated equivalents, not what is actually charged. */
data class CurrencyTotal(val currency: String, val monthlyMinor: Long, val yearlyMinor: Long, val count: Int)

/** One partner's share of the monthly cost in one currency. */
data class PayerTotal(val payerUid: String, val currency: String, val monthlyMinor: Long)

data class SubscriptionOverview(
    val activeCount: Int,
    val totals: List<CurrencyTotal>,
    val byPayer: List<PayerTotal>,
)

object SubscriptionLogic {

    fun interval(frequency: BillingFrequency, customEvery: Int, customUnit: IntervalUnit): BillingInterval = when (frequency) {
        BillingFrequency.WEEKLY -> BillingInterval(1, IntervalUnit.WEEK)
        BillingFrequency.MONTHLY -> BillingInterval(1, IntervalUnit.MONTH)
        BillingFrequency.QUARTERLY -> BillingInterval(3, IntervalUnit.MONTH)
        BillingFrequency.HALF_YEARLY -> BillingInterval(6, IntervalUnit.MONTH)
        BillingFrequency.YEARLY -> BillingInterval(1, IntervalUnit.YEAR)
        BillingFrequency.CUSTOM -> BillingInterval(customEvery.coerceAtLeast(1), customUnit)
    }

    /** The [k]-th billing date: the anchor plus [k] intervals, always counted from the anchor (no month-end drift). */
    fun occurrence(anchor: LocalDate, interval: BillingInterval, k: Long): LocalDate {
        val n = interval.count * k
        return when (interval.unit) {
            IntervalUnit.DAY -> anchor.plusDays(n)
            IntervalUnit.WEEK -> anchor.plusWeeks(n)
            IntervalUnit.MONTH -> anchor.plusMonths(n)
            IntervalUnit.YEAR -> anchor.plusYears(n)
        }
    }

    /** The first billing date strictly after [after] (the anchor itself if that is already later). */
    fun nextAfter(anchor: LocalDate, interval: BillingInterval, after: LocalDate): LocalDate {
        if (anchor.isAfter(after)) return anchor
        val estimate = when (interval.unit) {
            IntervalUnit.DAY -> ChronoUnit.DAYS.between(anchor, after) / interval.count
            IntervalUnit.WEEK -> ChronoUnit.WEEKS.between(anchor, after) / interval.count
            IntervalUnit.MONTH -> ChronoUnit.MONTHS.between(anchor, after) / interval.count
            IntervalUnit.YEAR -> ChronoUnit.YEARS.between(anchor, after) / interval.count
        }
        var k = (estimate - 1).coerceAtLeast(0)
        while (!occurrence(anchor, interval, k).isAfter(after)) k++
        return occurrence(anchor, interval, k)
    }

    /**
     * The next billing date after paying the one that is due: the first date after both the current next billing date and
     * [today], so paying early moves to the following cycle and paying very late does not leave a date in the past.
     */
    fun afterRenewal(sub: Subscription, today: LocalDate): LocalDate {
        val after = if (sub.nextBilling.isAfter(today)) sub.nextBilling else today
        return nextAfter(sub.billingAnchor, sub.interval, after)
    }

    /** Whole days from [today] to the next billing date; negative when it is overdue. */
    fun daysUntil(sub: Subscription, today: LocalDate): Int = ChronoUnit.DAYS.between(today, sub.nextBilling).toInt()

    /** How many times a year [interval] bills, as a fraction (numerator, denominator). A week counts as 52 a year. */
    private fun perYear(interval: BillingInterval): Pair<Long, Long> = when (interval.unit) {
        IntervalUnit.DAY -> 365L to interval.count.toLong()
        IntervalUnit.WEEK -> 52L to interval.count.toLong()
        IntervalUnit.MONTH -> 12L to interval.count.toLong()
        IntervalUnit.YEAR -> 1L to interval.count.toLong()
    }

    private fun roundedDiv(value: Long, divisor: Long): Long = (value + divisor / 2) / divisor

    /** A calculated yearly equivalent of what is charged (rounded to the nearest minor unit). */
    fun yearlyMinor(sub: Subscription): Long = yearlyMinor(sub.amountMinor, sub.interval)

    fun yearlyMinor(amountMinor: Long, interval: BillingInterval): Long {
        val (times, per) = perYear(interval)
        return roundedDiv(amountMinor * times, per)
    }

    /** A calculated monthly equivalent of what is charged (rounded to the nearest minor unit). */
    fun monthlyMinor(sub: Subscription): Long = monthlyMinor(sub.amountMinor, sub.interval)

    fun monthlyMinor(amountMinor: Long, interval: BillingInterval): Long {
        val (times, per) = perYear(interval)
        return roundedDiv(amountMinor * times, per * 12)
    }

    /** Active first (soonest renewal first), then paused, cancelled, expired; ties by name so the order is stable. */
    fun ordered(subs: List<Subscription>): List<Subscription> = subs.sortedWith(
        compareBy<Subscription> { it.status.ordinal }
            .thenBy { if (it.status.isCurrent) it.nextBilling else LocalDate.MAX }
            .thenBy { it.name.lowercase() }
            .thenBy { it.id },
    )

    /** Active subscriptions renewing from [today] up to and including [withinDays] days ahead (overdue ones too). */
    fun upcoming(subs: List<Subscription>, today: LocalDate, withinDays: Int): List<Subscription> =
        subs.filter { it.status == SubscriptionStatus.ACTIVE && daysUntil(it, today) <= withinDays }
            .sortedWith(compareBy<Subscription> { it.nextBilling }.thenBy { it.name.lowercase() }.thenBy { it.id })

    /** Only active subscriptions count; paused, cancelled and expired ones cost nothing. Currencies are never mixed. */
    fun overview(subs: List<Subscription>): SubscriptionOverview {
        val active = subs.filter { it.status == SubscriptionStatus.ACTIVE }
        val totals = active.groupBy { it.currency }
            .map { (currency, list) ->
                CurrencyTotal(currency, list.sumOf { monthlyMinor(it) }, list.sumOf { yearlyMinor(it) }, list.size)
            }
            .sortedBy { it.currency }
        val byPayer = active.groupBy { it.paidBy to it.currency }
            .map { (key, list) -> PayerTotal(key.first, key.second, list.sumOf { monthlyMinor(it) }) }
            .sortedWith(compareBy<PayerTotal> { it.currency }.thenBy { it.payerUid })
        return SubscriptionOverview(active.size, totals, byPayer)
    }
}
