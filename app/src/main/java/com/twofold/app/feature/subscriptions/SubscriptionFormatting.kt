package com.twofold.app.feature.subscriptions

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.BillingFrequency
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.domain.model.SubscriptionValidationError
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Date-only values are formatted without a time zone, so they can never show as the wrong day. */
internal fun LocalDate.formatSubscriptionDate(): String = dateFormatter.format(this)

/** An amount in the user's language and style for the given currency. */
@Composable
internal fun moneyText(minor: Long, currency: String): String =
    Money.format(minor, currency, LocalConfiguration.current.locales[0])

@StringRes
internal fun BillingFrequency.labelRes(): Int = when (this) {
    BillingFrequency.WEEKLY -> R.string.subs_freq_weekly
    BillingFrequency.MONTHLY -> R.string.subs_freq_monthly
    BillingFrequency.QUARTERLY -> R.string.subs_freq_quarterly
    BillingFrequency.HALF_YEARLY -> R.string.subs_freq_half_yearly
    BillingFrequency.YEARLY -> R.string.subs_freq_yearly
    BillingFrequency.CUSTOM -> R.string.subs_freq_custom
}

@StringRes
internal fun IntervalUnit.labelRes(): Int = when (this) {
    IntervalUnit.DAY -> R.string.subs_unit_day
    IntervalUnit.WEEK -> R.string.subs_unit_week
    IntervalUnit.MONTH -> R.string.subs_unit_month
    IntervalUnit.YEAR -> R.string.subs_unit_year
}

@StringRes
internal fun SubscriptionStatus.labelRes(): Int = when (this) {
    SubscriptionStatus.ACTIVE -> R.string.subs_status_active
    SubscriptionStatus.PAUSED -> R.string.subs_status_paused
    SubscriptionStatus.CANCELLED -> R.string.subs_status_cancelled
    SubscriptionStatus.EXPIRED -> R.string.subs_status_expired
}

@StringRes
internal fun SubscriptionCategory.labelRes(): Int = when (this) {
    SubscriptionCategory.ENTERTAINMENT -> R.string.subs_cat_entertainment
    SubscriptionCategory.MUSIC -> R.string.subs_cat_music
    SubscriptionCategory.SOFTWARE -> R.string.subs_cat_software
    SubscriptionCategory.UTILITIES -> R.string.subs_cat_utilities
    SubscriptionCategory.HEALTH -> R.string.subs_cat_health
    SubscriptionCategory.EDUCATION -> R.string.subs_cat_education
    SubscriptionCategory.SHOPPING -> R.string.subs_cat_shopping
    SubscriptionCategory.NEWS -> R.string.subs_cat_news
    SubscriptionCategory.OTHER -> R.string.subs_cat_other
}

/** "Monthly", "Quarterly", or for a custom interval "Every 45 days". */
@Composable
internal fun frequencyLabel(sub: Subscription): String {
    if (sub.frequency != BillingFrequency.CUSTOM) return stringResource(sub.frequency.labelRes())
    val n = sub.customEvery
    return when (sub.customUnit) {
        IntervalUnit.DAY -> pluralStringResource(R.plurals.subs_every_day, n, n)
        IntervalUnit.WEEK -> pluralStringResource(R.plurals.subs_every_week, n, n)
        IntervalUnit.MONTH -> pluralStringResource(R.plurals.subs_every_month, n, n)
        IntervalUnit.YEAR -> pluralStringResource(R.plurals.subs_every_year, n, n)
    }
}

/** "Renews in 5 days", "Renews tomorrow", "Overdue by 2 days" and so on, relative to [today]. */
@Composable
internal fun renewalLabel(sub: Subscription, today: LocalDate): String {
    val days = SubscriptionLogic.daysUntil(sub, today)
    return when {
        days < 0 -> pluralStringResource(R.plurals.subs_overdue, -days, -days)
        days == 0 -> stringResource(R.string.subs_due_today)
        days == 1 -> stringResource(R.string.subs_due_tomorrow)
        else -> pluralStringResource(R.plurals.subs_due_in, days, days)
    }
}

internal fun SubscriptionValidationError.messageRes(): Int = when (this) {
    SubscriptionValidationError.NameEmpty -> R.string.subs_err_name_empty
    SubscriptionValidationError.NameTooLong -> R.string.subs_err_name_long
    SubscriptionValidationError.AmountNotPositive -> R.string.subs_err_amount_positive
    SubscriptionValidationError.AmountTooLarge -> R.string.subs_err_amount_large
    SubscriptionValidationError.CurrencyInvalid -> R.string.subs_err_currency
    SubscriptionValidationError.CustomIntervalInvalid -> R.string.subs_err_interval
    SubscriptionValidationError.PaymentTooLong -> R.string.subs_err_payment_long
    SubscriptionValidationError.NotesTooLong -> R.string.subs_err_notes_long
    SubscriptionValidationError.PayerMissing -> R.string.subs_err_payer
}
