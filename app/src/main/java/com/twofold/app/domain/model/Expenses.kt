package com.twofold.app.domain.model

import com.twofold.app.domain.text.CustomCategory
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.util.Currency
import java.util.Locale

/**
 * Money is always whole **minor units** (cents) in a `Long`, never a floating-point number, so adding, splitting and
 * comparing amounts is exact. How many decimals a currency has comes from the currency itself (euro 2, yen 0, dinar 3).
 */
object Money {
    /** Largest amount accepted anywhere (about a billion in a two-decimal currency). Mirrors `firestore.rules`. */
    const val MAX_MINOR = 99_999_999_999L

    fun isKnownCurrency(code: String): Boolean =
        code.length == 3 && code.all { it in 'A'..'Z' } && try {
            Currency.getInstance(code)
            true
        } catch (e: IllegalArgumentException) {
            false
        }

    /** Decimals of [currencyCode]; currencies without a defined number (like "XXX") count as 0. */
    fun fractionDigits(currencyCode: String): Int = Currency.getInstance(currencyCode).defaultFractionDigits.coerceAtLeast(0)

    /** The currency of [locale] (e.g. EUR for France), or null if it has none, so the app can suggest a default. */
    fun currencyOf(locale: Locale): String? = try {
        // getInstance can return null (no country) or throw (unknown country); both mean "no suggestion".
        Currency.getInstance(locale)?.currencyCode?.takeIf { isKnownCurrency(it) }
    } catch (e: IllegalArgumentException) {
        null
    }

    /** The one currency the app uses: Indian rupees. New budgets, expenses and subscriptions are always in it. */
    const val APP_CURRENCY = "INR"

    /** The currency every new record starts with. The phone's locale no longer matters: the app is rupees only. */
    @Suppress("UNUSED_PARAMETER")
    fun suggestedCurrency(locale: Locale): String = APP_CURRENCY

    /** Indian number style (lakh and crore grouping, 1,23,456.50) is used for rupees whatever the phone's language is. */
    private val INDIA: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    /**
     * Reads what a person typed ("12", "12.5", "12,50") as minor units, or null if it is not a plain amount.
     * Only digits and a single `.` or `,` are accepted; spaces are ignored. More decimals than [fractionDigits] are
     * rejected rather than rounded, so the app never silently changes an amount.
     */
    fun parse(text: String, fractionDigits: Int): Long? {
        val cleaned = text.filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return null
        val separators = cleaned.count { it == '.' || it == ',' }
        if (separators > 1 || cleaned.any { it !in '0'..'9' && it != '.' && it != ',' }) return null
        val whole = cleaned.substringBefore('.').substringBefore(',')
        val fraction = if (separators == 1) cleaned.substring(whole.length + 1) else ""
        if (whole.isEmpty() || whole.length > MAX_WHOLE_DIGITS) return null
        if (fraction.length > fractionDigits) return null
        var minor = whole.toLong()
        repeat(fractionDigits) { minor *= 10 }
        if (fraction.isNotEmpty()) minor += fraction.padEnd(fractionDigits, '0').toLong()
        return minor
    }

    /** The symbol of [currencyCode] for a text box prefix: ₹ for rupees. */
    fun symbolOf(currencyCode: String): String =
        Currency.getInstance(currencyCode).getSymbol(if (currencyCode == APP_CURRENCY) INDIA else Locale.getDefault())

    /** An amount for display in the user's language and currency style, e.g. "€12.50". */
    fun format(minor: Long, currencyCode: String, locale: Locale): String {
        val currency = Currency.getInstance(currencyCode)
        val digits = currency.defaultFractionDigits.coerceAtLeast(0)
        if (currencyCode == APP_CURRENCY) return formatRupees(minor, digits)
        val format = NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            // setCurrency changes the symbol but NOT the decimals, which would otherwise stay those of the locale's
            // own currency (yen would show ".00", dinar would lose its third decimal).
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
        return format.format(BigDecimal.valueOf(minor, digits))
    }

    /**
     * Rupees the Indian way: ₹ then the last three digits grouped, and every two digits before that (₹1,23,456.50). Done by hand
     * because the JVM's number formatter cannot do this grouping, so phone and tests would otherwise disagree.
     */
    private fun formatRupees(minor: Long, digits: Int): String {
        val text = BigDecimal.valueOf(Math.abs(minor), digits).toPlainString()
        val whole = text.substringBefore('.')
        val fraction = if (text.contains('.')) "." + text.substringAfter('.') else ""
        val grouped = if (whole.length <= 3) {
            whole
        } else {
            val head = whole.dropLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
        }
        return (if (minor < 0) "-" else "") + "₹" + grouped + fraction
    }

    /** An amount for an edit box: plain digits with a dot, e.g. "12.50" (no symbol, no grouping). */
    fun toEditText(minor: Long, currencyCode: String): String =
        BigDecimal.valueOf(minor, fractionDigits(currencyCode)).toPlainString()

    private const val MAX_WHOLE_DIGITS = 12
}

enum class ExpenseCategory(val key: String) {
    FOOD("food"),
    TRANSPORT("transport"),
    STAY("stay"),
    ACTIVITIES("activities"),
    SHOPPING("shopping"),
    OTHER("other"),
    ;

    companion object {
        fun fromKey(key: String?): ExpenseCategory? = entries.firstOrNull { it.key == key }
    }
}

/** Whether an expense is shared between the two partners. */
enum class ExpenseSplit(val key: String) {
    /** Shared: each partner's half counts towards "who owes whom". */
    EQUAL("equal"),

    /** Not shared: the payer's own spending; it counts towards the trip total but not the balance. */
    NONE("none"),
    ;

    companion object {
        fun fromKey(key: String?): ExpenseSplit? = entries.firstOrNull { it.key == key }
    }
}

data class Expense(
    val id: String,
    val tripId: String,
    val title: String,
    val amountMinor: Long,
    /** uid of the partner who paid. */
    val paidBy: String,
    val split: ExpenseSplit,
    val category: ExpenseCategory,
    /** The day it was spent; a calendar date with no time zone. */
    val date: LocalDate,
    /** Optional note; empty when there is none (and for expenses saved before notes existed). */
    val notes: String = "",
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
    /** The category typed under "Custom" (then [category] is OTHER); belongs to this expense only. */
    val customCategory: String? = null,
)

/** The user-editable part of an expense. */
data class ExpenseEdit(
    val title: String,
    val amountMinor: Long,
    val paidBy: String,
    val split: ExpenseSplit = ExpenseSplit.EQUAL,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val date: LocalDate,
    val notes: String = "",
    /** Text typed under "Custom"; only kept when [category] is OTHER. */
    val customCategory: String? = null,
)

enum class ExpenseValidationError {
    TitleEmpty,
    TitleTooLong,
    AmountNotPositive,
    AmountTooLarge,
    PayerMissing,
    NotesTooLong,
}

object ExpenseValidation {
    const val MAX_TITLE = 80
    const val MAX_NOTES = 500

    /** Mirrors the limits in `firestore.rules` (validExpense). */
    fun validate(edit: ExpenseEdit): ExpenseValidationError? = when {
        edit.title.trim().isEmpty() -> ExpenseValidationError.TitleEmpty
        edit.title.trim().length > MAX_TITLE -> ExpenseValidationError.TitleTooLong
        edit.amountMinor <= 0 -> ExpenseValidationError.AmountNotPositive
        edit.amountMinor > Money.MAX_MINOR -> ExpenseValidationError.AmountTooLarge
        edit.paidBy.isBlank() -> ExpenseValidationError.PayerMissing
        edit.notes.trim().length > MAX_NOTES -> ExpenseValidationError.NotesTooLong
        else -> null
    }

    fun normalize(edit: ExpenseEdit): ExpenseEdit = edit.copy(
        title = edit.title.trim(),
        notes = edit.notes.trim(),
        customCategory = if (edit.category == ExpenseCategory.OTHER) {
            CustomCategory.customText(CustomCategory.encode(ExpenseCategory.OTHER.key, edit.customCategory))
        } else {
            null
        },
    )
}

sealed class ExpenseException(message: String) : Exception(message) {
    class NoActiveSpace : ExpenseException("No active couple space")
    class NotFound : ExpenseException("Expense not found")
    class TripNotFound : ExpenseException("Trip not found")
    class Invalid(val error: ExpenseValidationError) : ExpenseException("Invalid expense: $error")
}

/** A trip's currency and optional budget. One per trip (its id is the trip's id). */
data class TripBudget(
    val tripId: String,
    /** ISO 4217 code, e.g. "EUR". Fixed once the trip has expenses. */
    val currency: String,
    /** The most the couple wants to spend on the trip, or null for "no budget". */
    val budgetMinor: Long?,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

/** The user-editable part of a [TripBudget]. */
data class BudgetEdit(val currency: String, val budgetMinor: Long?)

enum class BudgetValidationError {
    CurrencyInvalid,
    BudgetNotPositive,
    BudgetTooLarge,
}

object BudgetValidation {
    fun validate(edit: BudgetEdit): BudgetValidationError? = when {
        !Money.isKnownCurrency(edit.currency) -> BudgetValidationError.CurrencyInvalid
        edit.budgetMinor != null && edit.budgetMinor <= 0 -> BudgetValidationError.BudgetNotPositive
        edit.budgetMinor != null && edit.budgetMinor > Money.MAX_MINOR -> BudgetValidationError.BudgetTooLarge
        else -> null
    }

    /** Currency codes are upper case; people may type "eur". */
    fun normalize(edit: BudgetEdit): BudgetEdit = edit.copy(currency = edit.currency.trim().uppercase())
}

sealed class BudgetException(message: String) : Exception(message) {
    class NoActiveSpace : BudgetException("No active couple space")
    class TripNotFound : BudgetException("Trip not found")

    /** The currency cannot change while the trip has expenses, or every amount would silently change meaning. */
    class CurrencyLocked : BudgetException("Currency is fixed once a trip has expenses")
    class Invalid(val error: BudgetValidationError) : BudgetException("Invalid budget: $error")
}

/** How the spending compares with the budget. [remainingMinor] is negative when over budget. */
data class BudgetStatus(val spentMinor: Long, val budgetMinor: Long?) {
    val hasBudget: Boolean get() = budgetMinor != null
    val remainingMinor: Long? get() = budgetMinor?.minus(spentMinor)
    val isOver: Boolean get() = budgetMinor != null && spentMinor > budgetMinor

    /** Share of the budget spent, 0-100 and beyond when over; 0 with no budget. */
    val percent: Int get() = if (budgetMinor == null || budgetMinor == 0L) 0 else (spentMinor * 100 / budgetMinor).toInt()
}

object ExpenseLogic {
    /** Newest day first; within a day, the one added last first. Ties fall back to id so the order is stable. */
    fun ordered(expenses: List<Expense>): List<Expense> = expenses.sortedWith(
        compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt }.thenBy { it.id },
    )

    fun total(expenses: List<Expense>): Long = expenses.sumOf { it.amountMinor }

    fun byCategory(expenses: List<Expense>): Map<ExpenseCategory, Long> =
        expenses.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }

    /** One line of the "spending by category" breakdown: what a category cost and its share of the total (0-100). */
    data class CategoryShare(val category: ExpenseCategory, val amountMinor: Long, val percent: Int)

    /**
     * The breakdown of [expenses] by category, biggest first (ties in the built-in category order), leaving out categories
     * with nothing spent. The percentages are of the total, rounded to the nearest whole number.
     */
    fun breakdown(expenses: List<Expense>): List<CategoryShare> {
        val total = total(expenses)
        if (total == 0L) return emptyList()
        return byCategory(expenses)
            .map { (category, amount) -> CategoryShare(category, amount, ((amount * 100 + total / 2) / total).toInt()) }
            .sortedWith(compareByDescending<CategoryShare> { it.amountMinor }.thenBy { it.category.ordinal })
    }

    fun status(expenses: List<Expense>, budgetMinor: Long?): BudgetStatus = BudgetStatus(total(expenses), budgetMinor)

    /** The half of a shared expense that the partner who did not pay owes. An odd cent stays with the payer. */
    fun otherHalf(amountMinor: Long): Long = amountMinor / 2

    /**
     * Who owes whom, from [me]'s point of view, counting only equally split expenses: positive means the partner owes
     * me that much, negative means I owe the partner, zero means all square.
     */
    fun balanceFor(me: String, expenses: List<Expense>): Long = expenses
        .filter { it.split == ExpenseSplit.EQUAL }
        .sumOf { if (it.paidBy == me) otherHalf(it.amountMinor) else -otherHalf(it.amountMinor) }
}
