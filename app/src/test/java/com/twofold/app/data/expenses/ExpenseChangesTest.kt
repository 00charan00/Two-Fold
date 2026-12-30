package com.twofold.app.data.expenses

import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.TripBudgetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseChangesTest {
    private val base = ExpenseEntity(
        id = "e1", coupleId = "c1", tripId = "t1", title = "Dinner", amountMinor = 4550, paidBy = "alice",
        split = "equal", category = "food", date = "2027-07-02", notes = "", createdBy = "alice", createdAtMs = 10L,
        updatedAtMs = 10L, pendingSync = false,
    )

    @Test
    fun identicalEntities_produceNoChanges_soNoWriteIsSent() {
        assertTrue(expenseChanges(base, base.copy(pendingSync = true, updatedAtMs = 99L)).isEmpty())
    }

    @Test
    fun onlyChangedFieldsAreIncluded_andTheAmountStaysAWholeNumber() {
        val changes = expenseChanges(base, base.copy(amountMinor = 5000, split = "none", date = "2027-07-03"))
        assertEquals(setOf(ExpenseFields.AMOUNT_MINOR, ExpenseFields.SPLIT, ExpenseFields.DATE), changes.keys)
        assertEquals(5000L, changes[ExpenseFields.AMOUNT_MINOR])
        assertTrue(changes[ExpenseFields.AMOUNT_MINOR] is Long)
        assertEquals("2027-07-03", changes[ExpenseFields.DATE])
    }

    @Test
    fun everyEditableFieldIsSentWhenItChanges() {
        val changes = expenseChanges(
            base,
            base.copy(
                title = "Lunch", amountMinor = 1, paidBy = "bob", split = "none", category = "stay", date = "2027-08-01",
                notes = "receipt",
            ),
        )
        assertEquals(
            setOf(
                ExpenseFields.TITLE, ExpenseFields.AMOUNT_MINOR, ExpenseFields.PAID_BY, ExpenseFields.SPLIT,
                ExpenseFields.CATEGORY, ExpenseFields.DATE, ExpenseFields.NOTES,
            ),
            changes.keys,
        )
    }

    @Test
    fun identityFields_areNeverSent() {
        val changes = expenseChanges(
            base,
            base.copy(id = "x", coupleId = "y", tripId = "other", createdBy = "bob", createdAtMs = 1L, title = "New"),
        )
        assertEquals(setOf(ExpenseFields.TITLE), changes.keys)
    }

    private val budget = TripBudgetEntity(
        tripId = "t1", coupleId = "c1", currency = "EUR", budgetMinor = 150_000, createdBy = "alice",
        createdAtMs = 10L, updatedAtMs = 10L, pendingSync = false,
    )

    @Test
    fun budget_noChange_noWrite() {
        assertTrue(budgetChanges(budget, budget.copy(pendingSync = true, updatedAtMs = 5L)).isEmpty())
    }

    @Test
    fun budget_changingTheAmountSendsOnlyThat() {
        val changes = budgetChanges(budget, budget.copy(budgetMinor = 200_000))
        assertEquals(setOf(BudgetFields.BUDGET_MINOR), changes.keys)
        assertEquals(200_000L, changes[BudgetFields.BUDGET_MINOR])
    }

    @Test
    fun budget_removingItSendsAnExplicitNull_andSettingItAgainSendsTheValue() {
        val cleared = budgetChanges(budget, budget.copy(budgetMinor = null))
        assertTrue("clearing must be sent, not skipped", cleared.containsKey(BudgetFields.BUDGET_MINOR))
        assertNull(cleared[BudgetFields.BUDGET_MINOR])

        val set = budgetChanges(budget.copy(budgetMinor = null), budget)
        assertEquals(150_000L, set[BudgetFields.BUDGET_MINOR])
    }

    @Test
    fun budget_changingTheCurrencySendsOnlyThat() {
        val changes = budgetChanges(budget, budget.copy(currency = "USD"))
        assertEquals(setOf(BudgetFields.CURRENCY), changes.keys)
    }
}
