package com.twofold.app.domain

import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * This phone's choice about subscription renewal reminders (stored on the phone, not synced, so each partner decides
 * for themselves). [daysBefore] is how many days before the billing date the reminder is shown, at [FIRE_TIME].
 */
data class RenewalSettings(val enabled: Boolean = true, val daysBefore: Int = DEFAULT_DAYS_BEFORE) {
    fun normalized(): RenewalSettings = copy(daysBefore = daysBefore.coerceIn(0, MAX_DAYS_BEFORE))

    companion object {
        const val DEFAULT_DAYS_BEFORE = 3
        const val MAX_DAYS_BEFORE = 30

        /** The choices offered on screen. */
        val OPTIONS = listOf(0, 1, 2, 3, 7, 14)

        /** Local wall-clock time of day the reminder is shown. */
        val FIRE_TIME: LocalTime = LocalTime.of(9, 0)
    }
}

/** One reminder to show: [daysLeft] is counted from today to [billingDate] (0 = today). [key] is unique per billing date. */
data class RenewalNotice(
    val key: String,
    val subscriptionId: String,
    val name: String,
    val amountMinor: Long,
    val currency: String,
    val billingDate: LocalDate,
    val daysLeft: Int,
)

data class RenewalPlan(val due: List<RenewalNotice>, val nextWakeUp: Instant?)

/**
 * Decides which renewal reminders are due now and when to wake up next. Pure: no clock, no storage. A reminder for a
 * billing date is shown once (its [RenewalNotice.key] is remembered by the caller), from [RenewalSettings.daysBefore]
 * days before the date at 09:00 until the end of the billing day. A phone that was off at 09:00 still shows it later the
 * same day; one that stays off past the billing day skips it. Only active subscriptions are reminded.
 */
object RenewalReminderPlanner {
    fun plan(
        subscriptions: List<Subscription>,
        settings: RenewalSettings,
        now: Instant,
        zone: ZoneId,
        alreadyShown: Set<String>,
    ): RenewalPlan {
        if (!settings.enabled) return RenewalPlan(emptyList(), null)
        val today = now.atZone(zone).toLocalDate()
        val due = mutableListOf<RenewalNotice>()
        var next: Instant? = null

        for (sub in subscriptions) {
            if (sub.status != SubscriptionStatus.ACTIVE) continue
            val billing = sub.nextBilling
            val key = keyFor(sub.id, billing, settings.daysBefore)
            if (key in alreadyShown) continue
            val trigger = billing.minusDays(settings.daysBefore.toLong()).atTime(RenewalSettings.FIRE_TIME).atZone(zone).toInstant()
            val expires = billing.plusDays(1).atStartOfDay(zone).toInstant()
            when {
                !now.isBefore(expires) -> Unit
                !now.isBefore(trigger) -> due += RenewalNotice(
                    key = key,
                    subscriptionId = sub.id,
                    name = sub.name,
                    amountMinor = sub.amountMinor,
                    currency = sub.currency,
                    billingDate = billing,
                    daysLeft = ChronoUnit.DAYS.between(today, billing).toInt().coerceAtLeast(0),
                )
                else -> if (next == null || trigger.isBefore(next)) next = trigger
            }
        }
        return RenewalPlan(due.sortedWith(compareBy({ it.billingDate }, { it.name.lowercase() })), next)
    }

    fun keyFor(subscriptionId: String, billingDate: LocalDate, daysBefore: Int): String =
        "renewal:$subscriptionId:$billingDate:$daysBefore"
}
