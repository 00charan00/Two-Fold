package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.BudgetValidationError
import com.twofold.app.domain.model.ExpenseCategory
import com.twofold.app.domain.model.ExpenseValidationError
import com.twofold.app.domain.model.Money

/** An amount in the user's language and currency style, e.g. "€12.50". */
@Composable
internal fun moneyText(minor: Long, currency: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(minor, currency, locale) { Money.format(minor, currency, locale) }
}

@Composable
internal fun categoryLabel(category: ExpenseCategory): String = stringResource(
    when (category) {
        ExpenseCategory.FOOD -> R.string.expense_cat_food
        ExpenseCategory.TRANSPORT -> R.string.expense_cat_transport
        ExpenseCategory.STAY -> R.string.expense_cat_stay
        ExpenseCategory.ACTIVITIES -> R.string.expense_cat_activities
        ExpenseCategory.SHOPPING -> R.string.expense_cat_shopping
        ExpenseCategory.OTHER -> R.string.expense_cat_other
    },
)

@StringRes
internal fun ExpenseValidationError.messageRes(): Int = when (this) {
    ExpenseValidationError.TitleEmpty -> R.string.expense_err_title_empty
    ExpenseValidationError.TitleTooLong -> R.string.expense_err_title_long
    ExpenseValidationError.AmountNotPositive -> R.string.expense_err_amount_zero
    ExpenseValidationError.AmountTooLarge -> R.string.expense_err_amount_big
    ExpenseValidationError.PayerMissing -> R.string.expense_err_payer
    ExpenseValidationError.NotesTooLong -> R.string.expense_err_notes_long
}

@StringRes
internal fun BudgetValidationError.messageRes(): Int = when (this) {
    BudgetValidationError.CurrencyInvalid -> R.string.budget_err_currency
    BudgetValidationError.BudgetNotPositive -> R.string.budget_err_amount_zero
    BudgetValidationError.BudgetTooLarge -> R.string.budget_err_amount_big
}
