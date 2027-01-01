package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.BudgetEdit
import com.twofold.app.domain.model.BudgetException
import com.twofold.app.domain.model.BudgetStatus
import com.twofold.app.domain.model.Expense
import com.twofold.app.domain.model.ExpenseLogic
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.repository.BudgetRepository
import com.twofold.app.domain.repository.ExpenseRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class BudgetUiState(
    /** The trip's currency, or the phone's suggestion until the trip has a budget record. */
    val currency: String = "USD",
    val status: BudgetStatus = BudgetStatus(spentMinor = 0, budgetMinor = null),
    /** Newest first. */
    val expenses: List<Expense> = emptyList(),
    /** Where the money went: each category that has spending, biggest first, with its share of the total. */
    val breakdown: List<ExpenseLogic.CategoryShare> = emptyList(),
    /**
     * From my point of view: positive means my partner owes me, negative means I owe my partner, zero means square.
     * Only equally split expenses count.
     */
    val balanceMinor: Long = 0,
    val partnerName: String? = null,
    val myUid: String? = null,
    /** uid -> display name, for "Paid by ...". */
    val names: Map<String, String> = emptyMap(),
    /** True once the trip has expenses: the currency can no longer change. */
    val currencyLocked: Boolean = false,
    val isLoading: Boolean = true,
    /** True once we know the trip does not exist (e.g. your partner deleted it), so the screen should close. */
    val missing: Boolean = false,
)

@HiltViewModel
class BudgetViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val budgets: BudgetRepository,
    private val expenses: ExpenseRepository,
    tripRepository: TripRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
) : ViewModel() {

    private val tripId: String = checkNotNull(savedStateHandle[ARG_TRIP_ID]) { "tripId is required" }

    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<BudgetUiState> = combine(
        tripRepository.observe(tripId),
        budgets.observe(tripId),
        expenses.observeForTrip(tripId),
        directory.names,
        holder.space,
    ) { trip, budget, list, names, space ->
        if (trip == null) {
            BudgetUiState(isLoading = false, missing = true)
        } else {
            val me = space?.uid
            BudgetUiState(
                currency = budget?.currency ?: Money.suggestedCurrency(Locale.getDefault()),
                status = ExpenseLogic.status(list, budget?.budgetMinor),
                expenses = ExpenseLogic.ordered(list),
                breakdown = ExpenseLogic.breakdown(list),
                balanceMinor = if (me == null) 0 else ExpenseLogic.balanceFor(me, list),
                partnerName = names.entries.firstOrNull { it.key != me }?.value,
                myUid = me,
                names = names,
                currencyLocked = list.isNotEmpty(),
                isLoading = false,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState())

    /** The delete icon on an expense. Expenses are shared, so the repository asks the partner first. */
    fun deleteExpense(expense: Expense) {
        viewModelScope.launch { expenses.delete(expense.id) }
    }

    /** Saves the currency and budget (null budget = none). The dialog has already checked the input. */
    fun saveBudget(currency: String, budgetMinor: Long?) {
        viewModelScope.launch {
            budgets.save(tripId, BudgetEdit(currency, budgetMinor)).onFailure {
                messageChannel.send(it.messageRes())
            }
        }
    }

    @StringRes
    private fun Throwable.messageRes(): Int = when (this) {
        is BudgetException.CurrencyLocked -> R.string.budget_err_locked
        is BudgetException.Invalid -> error.messageRes()
        is BudgetException.TripNotFound -> R.string.trip_err_not_found
        is BudgetException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}
