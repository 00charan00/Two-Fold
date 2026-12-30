package com.twofold.app.domain

import com.twofold.app.domain.model.BudgetEdit
import com.twofold.app.domain.model.BudgetStatus
import com.twofold.app.domain.model.BudgetValidation
import com.twofold.app.domain.model.BudgetValidationError
import com.twofold.app.domain.model.Expense
import com.twofold.app.domain.model.ExpenseCategory
import com.twofold.app.domain.model.ExpenseEdit
import com.twofold.app.domain.model.ExpenseLogic
import com.twofold.app.domain.model.ExpenseSplit
import com.twofold.app.domain.model.ExpenseValidation
import com.twofold.app.domain.model.ExpenseValidationError
import com.twofold.app.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

class ExpensesModelTest {
    private val me = "alice"
    private val partner = "bob"

    private fun expense(
        id: String,
        amount: Long = 1000,
        paidBy: String = me,
        split: ExpenseSplit = ExpenseSplit.EQUAL,
        category: ExpenseCategory = ExpenseCategory.FOOD,
        date: LocalDate = LocalDate.of(2027, 7, 2),
        createdAtMs: Long = 0,
    ) = Expense(
        id = id, tripId = "t", title = "Item $id", amountMinor = amount, paidBy = paidBy, split = split,
        category = category, date = date, createdBy = me, createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun edit(
        title: String = "Dinner",
        amount: Long = 4550,
        paidBy: String = me,
    ) = ExpenseEdit(title = title, amountMinor = amount, paidBy = paidBy, date = LocalDate.of(2027, 7, 2))

    // ---- parsing what people type -------------------------------------------------------------

    @Test
    fun parse_readsWholeAndDecimalAmounts_withDotOrComma() {
        assertEquals(1200L, Money.parse("12", 2))
        assertEquals(1250L, Money.parse("12.5", 2))
        assertEquals(1250L, Money.parse("12,50", 2))
        assertEquals(1205L, Money.parse("12.05", 2))
        assertEquals(1200L, Money.parse("12.", 2))
        assertEquals(5L, Money.parse("0.05", 2))
        assertEquals(1250L, Money.parse(" 12 . 5 ", 2))
    }

    @Test
    fun parse_respectsTheCurrencysDecimals() {
        assertEquals(500L, Money.parse("500", 0))
        assertNull("yen has no decimals", Money.parse("500.5", 0))
        assertEquals(1234L, Money.parse("1.234", 3))
        assertEquals(1230L, Money.parse("1.23", 3))
    }

    @Test
    fun parse_rejectsAnythingThatIsNotAPlainAmount_insteadOfGuessing() {
        listOf("", "  ", "abc", "12a", "-5", "+5", ".5", ",5", "1,234.50", "1.2.3", "12.505", "1e3", "€12").forEach {
            assertNull("\"$it\" should not parse", Money.parse(it, 2))
        }
    }

    @Test
    fun parse_rejectsAmountsTooBigToStore_andAcceptsZeroForValidationToCatch() {
        // 12 digits is the most that can be read; the result may exceed MAX_MINOR, which validation then rejects.
        assertEquals(99_999_999_999_900L, Money.parse("999999999999", 2))
        assertNull(Money.parse("1000000000000", 2))
        assertEquals(0L, Money.parse("0", 2))
    }

    // ---- showing money ------------------------------------------------------------------------

    @Test
    fun toEditText_isPlainDigitsWithTheRightDecimals() {
        assertEquals("12.50", Money.toEditText(1250, "EUR"))
        assertEquals("0.05", Money.toEditText(5, "EUR"))
        assertEquals("500", Money.toEditText(500, "JPY"))
        assertEquals("1.234", Money.toEditText(1234, "KWD"))
    }

    @Test
    fun toEditText_roundTripsThroughParse() {
        listOf(1L, 5L, 99L, 100L, 1250L, 99_999_999_999L).forEach {
            assertEquals(it, Money.parse(Money.toEditText(it, "EUR"), 2))
        }
    }

    @Test
    fun format_showsTheCurrencysDecimals() {
        assertTrue(Money.format(1250, "EUR", Locale.US).contains("12.50"))
        assertTrue(Money.format(1250, "USD", Locale.US).contains("12.50"))
        val yen = Money.format(500, "JPY", Locale.US)
        assertTrue(yen, yen.contains("500") && !yen.contains("."))
        assertTrue(Money.format(1234, "KWD", Locale.US).contains("1.234"))
    }

    @Test
    fun format_showsLargeAmountsExactly() {
        assertTrue(Money.format(99_999_999_999L, "EUR", Locale.US).contains("999,999,999.99"))
    }

    // ---- currencies ---------------------------------------------------------------------------

    @Test
    fun isKnownCurrency_acceptsRealUpperCaseCodesOnly() {
        assertTrue(Money.isKnownCurrency("EUR"))
        assertTrue(Money.isKnownCurrency("USD"))
        assertTrue(Money.isKnownCurrency("JPY"))
        assertFalse(Money.isKnownCurrency("eur"))
        assertFalse(Money.isKnownCurrency("EU"))
        assertFalse(Money.isKnownCurrency("EURO"))
        assertFalse(Money.isKnownCurrency("XYZ"))
        assertFalse(Money.isKnownCurrency(""))
    }

    @Test
    fun rupeesUseTheRupeeSignAndIndianGroupingWhateverThePhoneLanguageIs() {
        // 1,23,456.50: the first group is three digits, the rest are two (lakh and crore style).
        assertEquals("₹1,23,456.50", Money.format(12_345_650, "INR", Locale.US))
        assertEquals("₹1,23,456.50", Money.format(12_345_650, "INR", Locale.FRANCE))
        assertEquals("₹12.00", Money.format(1200, "INR", Locale.US))
        assertEquals("₹1,00,00,000.00", Money.format(1_000_000_000, "INR", Locale.US))
        assertEquals("₹", Money.symbolOf("INR"))
        // Other currencies are unchanged.
        assertTrue(Money.format(1250, "USD", Locale.US).startsWith("$"))
    }

    @Test
    fun everyNewRecordStartsInRupeesWhateverThePhoneLocale() {
        assertEquals("INR", Money.APP_CURRENCY)
        assertEquals("INR", Money.suggestedCurrency(Locale.US))
        assertEquals("INR", Money.suggestedCurrency(Locale.FRANCE))
        assertEquals("INR", Money.suggestedCurrency(Locale.ROOT))
    }

    @Test
    fun currencyOf_suggestsTheLocalesCurrency_orNothing() {
        assertEquals("EUR", Money.currencyOf(Locale.FRANCE))
        assertEquals("USD", Money.currencyOf(Locale.US))
        assertNull(Money.currencyOf(Locale.ROOT))
    }

    @Test
    fun fractionDigits_followTheCurrency() {
        assertEquals(2, Money.fractionDigits("EUR"))
        assertEquals(0, Money.fractionDigits("JPY"))
        assertEquals(3, Money.fractionDigits("KWD"))
    }

    // ---- validation ---------------------------------------------------------------------------

    @Test
    fun validExpense_hasNoError() {
        assertNull(ExpenseValidation.validate(edit()))
    }

    @Test
    fun expense_needsATitle_andAPositiveAmountThatFits_andAPayer() {
        assertEquals(ExpenseValidationError.TitleEmpty, ExpenseValidation.validate(edit(title = "  ")))
        assertEquals(ExpenseValidationError.TitleTooLong, ExpenseValidation.validate(edit(title = "x".repeat(81))))
        assertNull(ExpenseValidation.validate(edit(title = "x".repeat(80))))
        assertEquals(ExpenseValidationError.AmountNotPositive, ExpenseValidation.validate(edit(amount = 0)))
        assertEquals(ExpenseValidationError.AmountNotPositive, ExpenseValidation.validate(edit(amount = -1)))
        assertNull(ExpenseValidation.validate(edit(amount = Money.MAX_MINOR)))
        assertEquals(ExpenseValidationError.AmountTooLarge, ExpenseValidation.validate(edit(amount = Money.MAX_MINOR + 1)))
        assertEquals(ExpenseValidationError.PayerMissing, ExpenseValidation.validate(edit(paidBy = " ")))
    }

    @Test
    fun notes_areOptional_andLimitedToFiveHundredCharacters() {
        val base = edit()
        assertNull(ExpenseValidation.validate(base.copy(notes = "")))
        assertNull(ExpenseValidation.validate(base.copy(notes = "x".repeat(500))))
        assertEquals(ExpenseValidationError.NotesTooLong, ExpenseValidation.validate(base.copy(notes = "x".repeat(501))))
        // Spaces around the note do not count against the limit, and are removed when it is saved.
        assertNull(ExpenseValidation.validate(base.copy(notes = "  " + "x".repeat(500) + "  ")))
        assertEquals("receipt in bag", ExpenseValidation.normalize(base.copy(notes = "  receipt in bag ")).notes)
    }

    @Test
    fun budget_needsARealCurrency_andAPositiveBudgetOrNone() {
        assertNull(BudgetValidation.validate(BudgetEdit("EUR", 150_000)))
        assertNull(BudgetValidation.validate(BudgetEdit("EUR", null)))
        assertEquals(BudgetValidationError.CurrencyInvalid, BudgetValidation.validate(BudgetEdit("EU", 1)))
        assertEquals(BudgetValidationError.CurrencyInvalid, BudgetValidation.validate(BudgetEdit("XYZ", 1)))
        assertEquals(BudgetValidationError.BudgetNotPositive, BudgetValidation.validate(BudgetEdit("EUR", 0)))
        assertEquals(BudgetValidationError.BudgetTooLarge, BudgetValidation.validate(BudgetEdit("EUR", Money.MAX_MINOR + 1)))
    }

    @Test
    fun budget_normalizeUpperCasesAndTrimsTheCurrency() {
        assertEquals("EUR", BudgetValidation.normalize(BudgetEdit(" eur ", null)).currency)
        assertNull(BudgetValidation.validate(BudgetValidation.normalize(BudgetEdit(" eur ", 5))))
    }

    // ---- totals, categories and the budget ----------------------------------------------------

    @Test
    fun ordered_putsTheNewestDayFirst_thenTheLastAddedOnThatDay() {
        val oldDay = expense("old", date = LocalDate.of(2027, 7, 1))
        val earlier = expense("a", date = LocalDate.of(2027, 7, 3), createdAtMs = 10)
        val later = expense("b", date = LocalDate.of(2027, 7, 3), createdAtMs = 20)
        assertEquals(listOf("b", "a", "old"), ExpenseLogic.ordered(listOf(oldDay, earlier, later)).map { it.id })
    }

    @Test
    fun total_andByCategory_addUpExactly() {
        val list = listOf(
            expense("a", 1999, category = ExpenseCategory.FOOD),
            expense("b", 1, category = ExpenseCategory.FOOD),
            expense("c", 5000, category = ExpenseCategory.STAY),
        )
        assertEquals(7000L, ExpenseLogic.total(list))
        assertEquals(mapOf(ExpenseCategory.FOOD to 2000L, ExpenseCategory.STAY to 5000L), ExpenseLogic.byCategory(list))
        assertEquals(0L, ExpenseLogic.total(emptyList()))
    }

    @Test
    fun breakdown_listsEachCategoryBiggestFirst_withItsShareOfTheTotal() {
        val list = listOf(
            expense("a", 2500, category = ExpenseCategory.FOOD),
            expense("b", 5000, category = ExpenseCategory.STAY),
            expense("c", 2500, category = ExpenseCategory.TRANSPORT),
        )
        val breakdown = ExpenseLogic.breakdown(list)
        assertEquals(listOf(ExpenseCategory.STAY, ExpenseCategory.FOOD, ExpenseCategory.TRANSPORT), breakdown.map { it.category })
        assertEquals(listOf(5000L, 2500L, 2500L), breakdown.map { it.amountMinor })
        assertEquals(listOf(50, 25, 25), breakdown.map { it.percent })
    }

    @Test
    fun breakdown_addsUpExpensesOfTheSameCategory_andSkipsEmptyOnes() {
        val list = listOf(
            expense("a", 1000, category = ExpenseCategory.FOOD),
            expense("b", 1000, category = ExpenseCategory.FOOD),
        )
        val breakdown = ExpenseLogic.breakdown(list)
        assertEquals(1, breakdown.size)
        assertEquals(2000L, breakdown.single().amountMinor)
        assertEquals(100, breakdown.single().percent)
    }

    @Test
    fun breakdown_breaksTiesInTheBuiltInCategoryOrder_andRoundsPercentages() {
        val list = listOf(
            expense("a", 1, category = ExpenseCategory.SHOPPING),
            expense("b", 1, category = ExpenseCategory.FOOD),
            expense("c", 1, category = ExpenseCategory.STAY),
        )
        val breakdown = ExpenseLogic.breakdown(list)
        assertEquals(listOf(ExpenseCategory.FOOD, ExpenseCategory.STAY, ExpenseCategory.SHOPPING), breakdown.map { it.category })
        assertEquals(listOf(33, 33, 33), breakdown.map { it.percent }) // each is one third of the total
    }

    @Test
    fun breakdown_ofNothingIsEmpty() {
        assertTrue(ExpenseLogic.breakdown(emptyList()).isEmpty())
    }

    @Test
    fun budgetStatus_withinOverAndNone() {
        val within = BudgetStatus(spentMinor = 25_000, budgetMinor = 100_000)
        assertEquals(75_000L, within.remainingMinor)
        assertEquals(25, within.percent)
        assertFalse(within.isOver)

        val over = BudgetStatus(spentMinor = 120_000, budgetMinor = 100_000)
        assertEquals(-20_000L, over.remainingMinor)
        assertEquals(120, over.percent)
        assertTrue(over.isOver)

        assertFalse(BudgetStatus(100_000, 100_000).isOver)

        val none = BudgetStatus(spentMinor = 5_000, budgetMinor = null)
        assertFalse(none.hasBudget)
        assertNull(none.remainingMinor)
        assertEquals(0, none.percent)
        assertFalse(none.isOver)
    }

    @Test
    fun budgetStatus_percentDoesNotOverflowOnHugeAmounts() {
        assertEquals(100, BudgetStatus(Money.MAX_MINOR, Money.MAX_MINOR).percent)
    }

    // ---- who owes whom ------------------------------------------------------------------------

    @Test
    fun balance_whenIPaidASharedExpense_thePartnerOwesMeHalf() {
        assertEquals(500L, ExpenseLogic.balanceFor(me, listOf(expense("a", 1000, paidBy = me))))
    }

    @Test
    fun balance_whenThePartnerPaid_iOweHalf() {
        assertEquals(-500L, ExpenseLogic.balanceFor(me, listOf(expense("a", 1000, paidBy = partner))))
    }

    @Test
    fun balance_isTheMirrorImageForThePartner() {
        val list = listOf(expense("a", 1000, paidBy = me), expense("b", 300, paidBy = partner))
        assertEquals(350L, ExpenseLogic.balanceFor(me, list))
        assertEquals(-350L, ExpenseLogic.balanceFor(partner, list))
    }

    @Test
    fun balance_anOddCentStaysWithThePayer() {
        assertEquals(50L, ExpenseLogic.otherHalf(101))
        assertEquals(50L, ExpenseLogic.balanceFor(me, listOf(expense("a", 101, paidBy = me))))
        assertEquals(-50L, ExpenseLogic.balanceFor(me, listOf(expense("a", 101, paidBy = partner))))
    }

    @Test
    fun balance_ignoresExpensesThatAreNotShared() {
        val list = listOf(
            expense("a", 9999, paidBy = me, split = ExpenseSplit.NONE),
            expense("b", 8888, paidBy = partner, split = ExpenseSplit.NONE),
        )
        assertEquals(0L, ExpenseLogic.balanceFor(me, list))
    }

    @Test
    fun balance_canBeSquare_andIsZeroWithNoExpenses() {
        assertEquals(0L, ExpenseLogic.balanceFor(me, emptyList()))
        val list = listOf(expense("a", 1000, paidBy = me), expense("b", 1000, paidBy = partner))
        assertEquals(0L, ExpenseLogic.balanceFor(me, list))
    }

    @Test
    fun keys_roundTrip() {
        ExpenseCategory.entries.forEach { assertEquals(it, ExpenseCategory.fromKey(it.key)) }
        ExpenseSplit.entries.forEach { assertEquals(it, ExpenseSplit.fromKey(it.key)) }
        assertNull(ExpenseCategory.fromKey("drinks"))
        assertNull(ExpenseSplit.fromKey(null))
    }
}
