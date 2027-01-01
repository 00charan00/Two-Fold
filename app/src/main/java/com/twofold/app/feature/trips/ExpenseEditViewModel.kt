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
import com.twofold.app.domain.model.ExpenseCategory
import com.twofold.app.domain.model.ExpenseEdit
import com.twofold.app.domain.model.ExpenseException
import com.twofold.app.domain.model.ExpenseSplit
import com.twofold.app.domain.model.ExpenseValidation
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.repository.BudgetRepository
import com.twofold.app.domain.repository.ExpenseRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

data class ExpenseFormState(
    val title: String = "",
    /** What the user typed, e.g. "12.50"; turned into minor units only when saving. */
    val amountText: String = "",
    /** uid of who paid. */
    val paidBy: String = "",
    val split: ExpenseSplit = ExpenseSplit.EQUAL,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    /** Null while a listed category is chosen; the typed text (maybe empty) while "Custom" is chosen. */
    val customCategory: String? = null,
    val date: LocalDate = LocalDate.of(1970, 1, 1),
    val notes: String = "",
    val currency: String = "USD",
    val myUid: String = "",
    val partnerUid: String? = null,
    val partnerName: String? = null,
    val isNew: Boolean = true,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the trip or expense no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class ExpenseEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ExpenseRepository,
    private val budgets: BudgetRepository,
    private val tripRepository: TripRepository,
    private val directory: MemberDirectory,
    private val holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private var tripId: String = checkNotNull(savedStateHandle[ARG_TRIP_ID]) { "tripId is required" }

    /** Null when adding a new expense. */
    private val expenseId: String? = savedStateHandle[ARG_EXPENSE_ID]

    /** Whether the trip already has a budget (currency) record; if not, the first new expense creates it. */
    private var hasBudgetRecord = false

    private val _state = MutableStateFlow(ExpenseFormState(isNew = expenseId == null))
    val state: StateFlow<ExpenseFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val existing = expenseId?.let { repository.get(it) }
        if (expenseId != null && existing == null) return closeBecauseMissing()
        if (existing != null) tripId = existing.tripId
        tripRepository.get(tripId) ?: return closeBecauseMissing()
        val space = holder.space.value ?: return closeBecauseMissing()
        val names = directory.names.first { it.isNotEmpty() }
        val budget = budgets.observe(tripId).first()
        hasBudgetRecord = budget != null
        val currency = budget?.currency ?: Money.suggestedCurrency(Locale.getDefault())
        val partner = names.entries.firstOrNull { it.key != space.uid }
        _state.update {
            it.copy(
                title = existing?.title.orEmpty(),
                amountText = existing?.let { e -> Money.toEditText(e.amountMinor, currency) }.orEmpty(),
                paidBy = existing?.paidBy ?: space.uid,
                split = existing?.split ?: ExpenseSplit.EQUAL,
                category = existing?.category ?: ExpenseCategory.OTHER,
                customCategory = existing?.customCategory,
                date = existing?.date ?: LocalDate.now(clock),
                notes = existing?.notes.orEmpty(),
                currency = currency,
                myUid = space.uid,
                partnerUid = partner?.key,
                partnerName = partner?.value,
                isNew = existing == null,
                isLoading = false,
            )
        }
    }

    private fun closeBecauseMissing() = _state.update { it.copy(isLoading = false, finished = true) }

    fun onTitleChange(value: String) = edit { copy(title = value) }
    fun onAmountChange(value: String) = edit { copy(amountText = value) }
    fun onPaidByChange(uid: String) = edit { copy(paidBy = uid) }
    fun onSplitChange(value: ExpenseSplit) = edit { copy(split = value) }
    fun onCategoryChange(value: ExpenseCategory, custom: String?) = edit { copy(category = value, customCategory = custom) }
    fun onDateChange(value: LocalDate) = edit { copy(date = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }

    private fun edit(change: ExpenseFormState.() -> ExpenseFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val minor = Money.parse(form.amountText, Money.fractionDigits(form.currency))
        if (minor == null) {
            _state.update { it.copy(errorRes = R.string.expense_err_amount) }
            return
        }
        val edit = ExpenseEdit(
            title = form.title,
            amountMinor = minor,
            paidBy = form.paidBy,
            split = form.split,
            category = form.category,
            customCategory = form.customCategory,
            date = form.date,
            notes = form.notes,
        )
        ExpenseValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (expenseId == null) {
                // The first expense fixes the trip's currency for good, so record it before the amount exists.
                val ensured = if (hasBudgetRecord) Result.success(Unit) else budgets.save(tripId, BudgetEdit(form.currency, null))
                ensured.onSuccess { hasBudgetRecord = true }
                ensured.fold({ repository.add(tripId, edit).map { } }, { Result.failure(it) })
            } else {
                repository.update(expenseId, edit)
            }
            finish(result)
        }
    }

    fun delete() {
        val id = expenseId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch { finish(repository.delete(id)) }
    }

    private fun finish(result: Result<Unit>) = _state.update {
        if (result.isSuccess) {
            it.copy(isSaving = false, finished = true)
        } else {
            it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
        }
    }

    private fun Throwable?.errorRes(): Int = when (this) {
        is ExpenseException.Invalid -> error.messageRes()
        is ExpenseException.NotFound -> R.string.expense_err_not_found
        is ExpenseException.TripNotFound -> R.string.trip_err_not_found
        is ExpenseException.NoActiveSpace -> R.string.reminder_err_no_space
        is BudgetException.TripNotFound -> R.string.trip_err_not_found
        is BudgetException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
        const val ARG_EXPENSE_ID = "expenseId"
    }
}
